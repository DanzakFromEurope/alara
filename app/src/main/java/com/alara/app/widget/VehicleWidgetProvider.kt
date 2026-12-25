package com.alara.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.alara.app.AlaraApplication
import com.alara.app.MainActivity
import com.alara.app.R
import com.alara.app.sync.VehicleSyncWorker
import com.alara.core.common.formatEpochMs
import com.alara.core.model.CommandOutcome
import com.alara.core.model.ThemeMode
import com.alara.core.model.VehicleCommand
import com.alara.core.model.VehicleState
import com.alara.core.model.VinValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * 4×2 home screen widget showing one cached vehicle card, live charging progress,
 * one-tap quick actions (Climate toggle, Start Charge / open-app-to-stop), and car
 * switcher chevrons. Also powers the companion 2×2 [CompactVehicleWidgetProvider].
 */
class VehicleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pending = goAsync()
        scope.launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        handleSharedAction(context, intent)
    }

    companion object {
        /** VIN the widget's card opens, so a tap lands on the car whose data is shown. */
        const val EXTRA_VIN = "com.alara.app.widget.EXTRA_VIN"
        /** Optional dialog action to open immediately in VehicleScreen ("stop_charge", "aux_heat", "ventilate"). */
        const val EXTRA_WIDGET_ACTION = "com.alara.app.widget.EXTRA_WIDGET_ACTION"
        const val WIDGET_ACTION_STOP_CHARGE = "stop_charge"
        const val WIDGET_ACTION_AUX_HEAT = "aux_heat"
        const val WIDGET_ACTION_VENTILATE = "ventilate"

        private const val ACTION_REFRESH = "com.alara.app.widget.ACTION_REFRESH"
        private const val ACTION_PAGE = "com.alara.app.widget.ACTION_PAGE"
        private const val ACTION_TOGGLE_CLIMATE = "com.alara.app.widget.ACTION_TOGGLE_CLIMATE"
        private const val ACTION_START_CHARGING = "com.alara.app.widget.ACTION_START_CHARGING"
        private const val EXTRA_STEP = "step"
        private const val EXTRA_WIDGET_ID = "widget_id"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Triggers an immediate redraw of all active Alara widgets (both 4×2 and 2×2). */
        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val fullIds = manager.getAppWidgetIds(ComponentName(context, VehicleWidgetProvider::class.java))
            if (fullIds.isNotEmpty()) {
                context.sendBroadcast(
                    Intent(context, VehicleWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, fullIds)
                    },
                )
            }
            val compactIds = manager.getAppWidgetIds(ComponentName(context, CompactVehicleWidgetProvider::class.java))
            if (compactIds.isNotEmpty()) {
                context.sendBroadcast(
                    Intent(context, CompactVehicleWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, compactIds)
                    },
                )
            }
        }

        fun updateCompactWidgetsAsync(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray,
            pending: BroadcastReceiver.PendingResult,
        ) {
            scope.launch {
                try {
                    updateCompactWidgets(context, manager, widgetIds)
                } finally {
                    pending.finish()
                }
            }
        }

        fun handleSharedAction(context: Context, intent: Intent) {
            val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            when (intent.action) {
                ACTION_REFRESH -> refreshShownCar(context, widgetId)
                ACTION_PAGE -> pageTo(context, intent.getIntExtra(EXTRA_STEP, 0), widgetId)
                ACTION_TOGGLE_CLIMATE -> toggleClimate(context, widgetId)
                ACTION_START_CHARGING -> startCharging(context, widgetId)
            }
        }

        private fun refreshShownCar(context: Context, widgetId: Int) {
            scope.launch {
                val app = context.applicationContext as? AlaraApplication ?: return@launch
                val vin = widgetState(context, widgetId)?.vin ?: return@launch
                WidgetPrefs.setStatus(context, "Refreshing…")
                requestUpdate(context)
                runCatching { app.container.vehicleRepository.refreshByVin(vin) }
                WidgetPrefs.clearStatus(context)
                requestUpdate(context)
            }
        }

        private fun pageTo(context: Context, step: Int, widgetId: Int) {
            if (step == 0) return
            scope.launch {
                val state = widgetState(context, widgetId)
                val repo = (context.applicationContext as? AlaraApplication)
                    ?.container?.vehicleRepository
                if (repo != null && state != null && state.vins.size > 1) {
                    val index = state.vins.indexOf(state.vin).coerceAtLeast(0)
                    val nextVin = state.vins[(index + step).mod(state.vins.size)]
                    if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        WidgetPrefs.saveVinForWidget(context, widgetId, nextVin)
                    } else {
                        repo.setWidgetVehicleVin(nextVin)
                    }
                }
                requestUpdate(context)
            }
        }

        private fun toggleClimate(context: Context, widgetId: Int) {
            scope.launch {
                val app = context.applicationContext as? AlaraApplication ?: return@launch
                val repo = app.container.vehicleRepository
                val state = widgetState(context, widgetId) ?: return@launch
                val vin = state.vin ?: return@launch
                val vehicle = state.vehicle ?: return@launch
                val account = repo.accounts.first().find { acc ->
                    acc.vehicleVins.any { VinValidator.normalize(it) == vin }
                } ?: return@launch

                val ops = vehicle.operations.associateBy { it.name }
                val supportsAc = "startAirConditioning" in ops
                val supportsAux = ops["startAuxiliaryHeating"]?.let { !it.requiresSpin } == true
                val acActive = vehicle.airConditioning?.state?.equals("ON", ignoreCase = true) == true
                val auxActive = vehicle.auxiliaryHeating?.state?.equals("ON", ignoreCase = true) == true
                val targetTemp = WidgetPrefs.loadClimateTemp(context)

                val command: VehicleCommand = when {
                    supportsAc && acActive -> VehicleCommand.StopAirConditioning
                    supportsAc -> VehicleCommand.StartAirConditioning(targetTemperatureCelsius = targetTemp)
                    supportsAux && auxActive -> VehicleCommand.StopAuxiliaryHeating
                    supportsAux -> VehicleCommand.StartAuxiliaryHeating(targetTemperatureCelsius = targetTemp)
                    else -> return@launch
                }

                WidgetPrefs.setStatus(context, "${command.label()}…")
                requestUpdate(context)

                val outcome = repo.sendCommand(account, vin, command)
                val statusMsg = when (outcome) {
                    is CommandOutcome.Accepted -> "${command.label()} sent"
                    is CommandOutcome.Rejected -> "Failed: ${outcome.error.message ?: "rejected"}"
                }
                WidgetPrefs.setStatus(context, statusMsg)
                requestUpdate(context)
                if (outcome is CommandOutcome.Accepted) {
                    enqueueSingleCarRefresh(context, vin, delaySeconds = 6L)
                }
            }
        }

        private fun startCharging(context: Context, widgetId: Int) {
            scope.launch {
                val app = context.applicationContext as? AlaraApplication ?: return@launch
                val repo = app.container.vehicleRepository
                val state = widgetState(context, widgetId) ?: return@launch
                val vin = state.vin ?: return@launch
                val account = repo.accounts.first().find { acc ->
                    acc.vehicleVins.any { VinValidator.normalize(it) == vin }
                } ?: return@launch

                WidgetPrefs.setStatus(context, "Starting charge…")
                requestUpdate(context)

                val outcome = repo.sendCommand(account, vin, VehicleCommand.StartCharging)
                val statusMsg = when (outcome) {
                    is CommandOutcome.Accepted -> "Start charging sent"
                    is CommandOutcome.Rejected -> "Failed: ${outcome.error.message ?: "rejected"}"
                }
                WidgetPrefs.setStatus(context, statusMsg)
                requestUpdate(context)
                if (outcome is CommandOutcome.Accepted) {
                    enqueueSingleCarRefresh(context, vin, delaySeconds = 6L)
                }
            }
        }

        private fun enqueueSingleCarRefresh(context: Context, vin: String, delaySeconds: Long) {
            val builder = OneTimeWorkRequestBuilder<VehicleSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setInputData(workDataOf(VehicleSyncWorker.KEY_VIN to vin))
            if (delaySeconds > 0L) {
                builder.setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            }
            WorkManager.getInstance(context).enqueue(builder.build())
        }

        private data class WidgetPalette(
            val isDark: Boolean,
            val cardBgRes: Int,
            val actionBgRes: Int,
            val accentColor: Int,
            val textPrimary: Int,
            val textSecondary: Int,
            val lockedColor: Int,
            val unlockedColor: Int,
        )

        private suspend fun resolvePalette(context: Context): WidgetPalette {
            val app = context.applicationContext as? AlaraApplication
            val mode = app?.container?.settingsStore?.themeMode?.first() ?: ThemeMode.System
            val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val isDark = when (mode) {
                ThemeMode.MambaLime, ThemeMode.Dark -> true
                ThemeMode.ItalyBlue, ThemeMode.Light -> false
                ThemeMode.System -> systemDark
            }
            return if (isDark) {
                WidgetPalette(
                    isDark = true,
                    cardBgRes = R.drawable.widget_bg_rs_dark,
                    actionBgRes = R.drawable.widget_action_bg_dark,
                    accentColor = Color.parseColor("#FFA3E635"),
                    textPrimary = Color.parseColor("#FFF1F5F9"),
                    textSecondary = Color.parseColor("#FF94A3B8"),
                    lockedColor = Color.parseColor("#FF10B981"),
                    unlockedColor = Color.parseColor("#FFF59E0B"),
                )
            } else {
                WidgetPalette(
                    isDark = false,
                    cardBgRes = R.drawable.widget_bg_rs_light,
                    actionBgRes = R.drawable.widget_action_bg_light,
                    accentColor = Color.parseColor("#FF0B69A3"),
                    textPrimary = Color.parseColor("#FF121417"),
                    textSecondary = Color.parseColor("#FF5B6573"),
                    lockedColor = Color.parseColor("#FF16A34A"),
                    unlockedColor = Color.parseColor("#FFD97706"),
                )
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray,
        ) {
            val palette = resolvePalette(context)
            widgetIds.forEach { widgetId ->
                val state = widgetState(context, widgetId) ?: return@forEach
                val vehicle = state.vehicle
                val views = RemoteViews(context.packageName, R.layout.widget_vehicle)

            // Apply theme colors
            views.setInt(R.id.widget_root, "setBackgroundResource", palette.cardBgRes)
            views.setInt(R.id.widget_lock_pill, "setBackgroundResource", palette.actionBgRes)
            views.setInt(R.id.widget_action_climate, "setBackgroundResource", palette.actionBgRes)
            views.setInt(R.id.widget_action_charge, "setBackgroundResource", palette.actionBgRes)
            views.setTextColor(R.id.widget_car_name, palette.textPrimary)
            views.setTextColor(R.id.widget_range_value, palette.accentColor)
            views.setTextColor(R.id.widget_range_label, palette.textSecondary)
            views.setTextColor(R.id.widget_energy_value, palette.textPrimary)
            views.setTextColor(R.id.widget_energy_label, palette.textSecondary)
            views.setTextColor(R.id.widget_mileage_value, palette.textPrimary)
            views.setTextColor(R.id.widget_mileage_label, palette.textSecondary)
            views.setTextColor(R.id.widget_charging_text, palette.accentColor)
            views.setTextColor(R.id.widget_updated, palette.textSecondary)
            views.setTextColor(R.id.widget_page_label, palette.textSecondary)
            views.setInt(R.id.widget_refresh_btn, "setColorFilter", palette.textSecondary)
            views.setInt(R.id.widget_prev, "setColorFilter", palette.textSecondary)
            views.setInt(R.id.widget_next, "setColorFilter", palette.textSecondary)

            val rcBase = widgetId * 20
            val openPending = openAppPendingIntent(context, state.vin, requestCode = rcBase)
            views.setOnClickPendingIntent(R.id.widget_root, openPending)
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, broadcastIntent(context, ACTION_REFRESH, rcBase + 1, widgetId))

            if (state.vins.size > 1) {
                val index = state.vins.indexOf(state.vin).coerceAtLeast(0)
                views.setViewVisibility(R.id.widget_pager, View.VISIBLE)
                views.setTextViewText(R.id.widget_page_label, "${index + 1}/${state.vins.size}")
                views.setOnClickPendingIntent(R.id.widget_prev, pageIntent(context, -1, rcBase + 2, widgetId))
                views.setOnClickPendingIntent(R.id.widget_next, pageIntent(context, 1, rcBase + 3, widgetId))
            } else {
                views.setViewVisibility(R.id.widget_pager, View.GONE)
            }

            if (vehicle == null) {
                views.setTextViewText(R.id.widget_car_name, "Alara")
                views.setViewVisibility(R.id.widget_lock_pill, View.GONE)
                views.setViewVisibility(R.id.widget_charging_row, View.GONE)
                views.setViewVisibility(R.id.widget_charging_icon, View.GONE)
                views.setViewVisibility(R.id.widget_actions_row, View.GONE)
                views.setTextViewText(R.id.widget_range_value, "—")
                views.setTextViewText(R.id.widget_energy_value, "—")
                views.setTextViewText(R.id.widget_mileage_value, "—")
                views.setTextViewText(R.id.widget_updated, "Open app to add a vehicle")
            } else {
                val title = state.accountLabel?.takeIf { it.isNotBlank() } ?: vehicle.name ?: vehicle.vin
                views.setTextViewText(R.id.widget_car_name, title)

                val lockedRaw = vehicle.status?.overall?.get("locked")?.uppercase()
                when (lockedRaw) {
                    "YES" -> {
                        views.setViewVisibility(R.id.widget_lock_pill, View.VISIBLE)
                        views.setTextViewText(R.id.widget_lock_pill, "Locked")
                        views.setTextColor(R.id.widget_lock_pill, palette.lockedColor)
                    }
                    "NO" -> {
                        views.setViewVisibility(R.id.widget_lock_pill, View.VISIBLE)
                        views.setTextViewText(R.id.widget_lock_pill, "Unlocked")
                        views.setTextColor(R.id.widget_lock_pill, palette.unlockedColor)
                    }
                    else -> views.setViewVisibility(R.id.widget_lock_pill, View.GONE)
                }

                val rangeKm = vehicle.fuelStatus?.totalRangeInKm
                    ?: vehicle.charging?.batteryRangeInMeters?.let { it / 1000.0 }
                views.setTextViewText(
                    R.id.widget_range_value,
                    rangeKm?.let { "${it.roundToInt()} km" } ?: "—",
                )

                val engine = vehicle.fuelStatus?.primaryEngine ?: vehicle.fuelStatus?.secondaryEngine
                val isElectric = engine?.engineType == "ELECTRIC" || vehicle.charging?.batterySocInPercent != null
                val pct = if (isElectric) {
                    engine?.stateOfChargeInPercent ?: vehicle.charging?.batterySocInPercent?.toDouble()
                } else {
                    engine?.fuelLevelInPercent
                }
                views.setTextViewText(R.id.widget_energy_label, if (isElectric) "BATTERY" else "FUEL")
                views.setTextViewText(
                    R.id.widget_energy_value,
                    pct?.let { "${it.roundToInt()}%" } ?: "—",
                )

                val mileage = vehicle.odometer?.mileageInKm
                views.setTextViewText(
                    R.id.widget_mileage_value,
                    mileage?.let { "$it km" } ?: "—",
                )

                // Live charging progress bar
                val charging = vehicle.charging
                val isCharging = charging?.state?.equals("CHARGING", ignoreCase = true) == true
                if (isCharging && charging != null) {
                    val soc = charging.batterySocInPercent ?: pct?.roundToInt() ?: 0
                    val parts = buildList {
                        add("Charging")
                        charging.chargePowerInKw?.takeIf { it > 0.0 }?.let {
                            add(String.format(Locale.ROOT, "%.1f kW", it))
                        }
                        charging.remainingTimeToFullInMinutes?.takeIf { it > 0L }?.let { mins ->
                            val h = mins / 60
                            val m = mins % 60
                            add(if (h > 0) "${h}h ${m}m" else "${m}m")
                        }
                        charging.targetSocInPercent?.let { add("→ $it%") }
                    }
                    views.setViewVisibility(R.id.widget_charging_row, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_charging_icon, View.VISIBLE)
                    views.setInt(R.id.widget_charging_icon, "setColorFilter", palette.accentColor)
                    views.setTextViewText(R.id.widget_charging_text, parts.joinToString(" · "))
                    views.setProgressBar(R.id.widget_charging_progress, 100, soc.coerceIn(0, 100), false)
                } else {
                    views.setViewVisibility(R.id.widget_charging_row, View.GONE)
                    views.setViewVisibility(R.id.widget_charging_icon, View.GONE)
                }

                // Capability-aware quick actions (EV, PHEV, and ICE with Aux heat / Ventilate)
                val ops = vehicle.operations.associateBy { it.name }
                val supportsAc = "startAirConditioning" in ops
                val auxOp = ops["startAuxiliaryHeating"]
                val supportsAux = auxOp != null
                val auxNeedsSpin = auxOp?.requiresSpin == true
                val climateActive = vehicle.airConditioning?.state?.equals("ON", ignoreCase = true) == true
                val auxActive = vehicle.auxiliaryHeating?.state?.equals("ON", ignoreCase = true) == true
                val supportsCharge = "startCharging" in ops || "stopCharging" in ops

                if (supportsAc || supportsAux || supportsCharge) {
                    views.setViewVisibility(R.id.widget_actions_row, View.VISIBLE)
                    when {
                        supportsAc -> {
                            val tempStr = String.format(Locale.ROOT, "%.0f°", WidgetPrefs.loadClimateTemp(context))
                            views.setViewVisibility(R.id.widget_action_climate, View.VISIBLE)
                            views.setTextViewText(
                                R.id.widget_action_climate,
                                if (climateActive) "Stop climate" else "Climate $tempStr",
                            )
                            views.setTextColor(
                                R.id.widget_action_climate,
                                if (climateActive) palette.accentColor else palette.textPrimary,
                            )
                            views.setOnClickPendingIntent(
                                R.id.widget_action_climate,
                                broadcastIntent(context, ACTION_TOGGLE_CLIMATE, rcBase + 4, widgetId),
                            )
                        }
                        supportsAux -> {
                            views.setViewVisibility(R.id.widget_action_climate, View.VISIBLE)
                            views.setTextViewText(
                                R.id.widget_action_climate,
                                if (auxActive) "Stop heat" else "Aux heat",
                            )
                            views.setTextColor(
                                R.id.widget_action_climate,
                                if (auxActive) palette.accentColor else palette.textPrimary,
                            )
                            views.setOnClickPendingIntent(
                                R.id.widget_action_climate,
                                if (auxNeedsSpin && !auxActive) {
                                    openAppPendingIntent(context, state.vin, rcBase + 4, WIDGET_ACTION_AUX_HEAT)
                                } else {
                                    broadcastIntent(context, ACTION_TOGGLE_CLIMATE, rcBase + 4, widgetId)
                                },
                            )
                        }
                        else -> views.setViewVisibility(R.id.widget_action_climate, View.GONE)
                    }

                    when {
                        supportsCharge -> {
                            views.setViewVisibility(R.id.widget_action_charge, View.VISIBLE)
                            if (isCharging) {
                                views.setTextViewText(R.id.widget_action_charge, "Stop charge")
                                views.setTextColor(R.id.widget_action_charge, palette.accentColor)
                                views.setOnClickPendingIntent(
                                    R.id.widget_action_charge,
                                    openAppPendingIntent(
                                        context,
                                        state.vin,
                                        requestCode = rcBase + 5,
                                        widgetAction = WIDGET_ACTION_STOP_CHARGE,
                                    ),
                                )
                            } else {
                                views.setTextViewText(R.id.widget_action_charge, "Start charge")
                                views.setTextColor(R.id.widget_action_charge, palette.textPrimary)
                                views.setOnClickPendingIntent(
                                    R.id.widget_action_charge,
                                    broadcastIntent(context, ACTION_START_CHARGING, rcBase + 6, widgetId),
                                )
                            }
                        }
                        supportsAux -> {
                            views.setViewVisibility(R.id.widget_action_charge, View.VISIBLE)
                            views.setTextViewText(R.id.widget_action_charge, "Ventilate")
                            views.setTextColor(R.id.widget_action_charge, palette.textPrimary)
                            views.setOnClickPendingIntent(
                                R.id.widget_action_charge,
                                openAppPendingIntent(
                                    context,
                                    state.vin,
                                    requestCode = rcBase + 6,
                                    widgetAction = WIDGET_ACTION_VENTILATE,
                                ),
                            )
                        }
                        else -> views.setViewVisibility(R.id.widget_action_charge, View.GONE)
                    }
                } else {
                    views.setViewVisibility(R.id.widget_actions_row, View.GONE)
                }

                val statusText = WidgetPrefs.activeStatus(context)
                    ?: "Updated ${formatEpochMs(vehicle.fetchedAtEpochMs, "d MMM, HH:mm")}"
                views.setTextViewText(R.id.widget_updated, statusText)
            }

                manager.updateAppWidget(widgetId, views)
            }
        }

        private suspend fun updateCompactWidgets(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray,
        ) {
            val palette = resolvePalette(context)
            widgetIds.forEach { widgetId ->
                val state = widgetState(context, widgetId) ?: return@forEach
                val vehicle = state.vehicle
                val views = RemoteViews(context.packageName, R.layout.widget_vehicle_compact)
                val rcBase = widgetId * 20

                views.setInt(R.id.widget_compact_root, "setBackgroundResource", palette.cardBgRes)
                views.setInt(R.id.widget_compact_climate_btn, "setBackgroundResource", palette.actionBgRes)
                views.setInt(R.id.widget_compact_refresh_btn, "setBackgroundResource", palette.actionBgRes)
                views.setTextColor(R.id.widget_compact_name, palette.textPrimary)
                views.setTextColor(R.id.widget_compact_energy, palette.accentColor)
                views.setTextColor(R.id.widget_compact_range, palette.textSecondary)
                views.setTextColor(R.id.widget_compact_updated, palette.textSecondary)
                views.setInt(R.id.widget_compact_refresh_btn, "setColorFilter", palette.textSecondary)
                views.setInt(R.id.widget_compact_next, "setColorFilter", palette.textSecondary)

                views.setOnClickPendingIntent(
                    R.id.widget_compact_root,
                    openAppPendingIntent(context, state.vin, requestCode = rcBase + 10),
                )
                views.setOnClickPendingIntent(
                    R.id.widget_compact_refresh_btn,
                    broadcastIntent(context, ACTION_REFRESH, rcBase + 11, widgetId),
                )

                if (state.vins.size > 1) {
                    views.setViewVisibility(R.id.widget_compact_next, View.VISIBLE)
                    views.setOnClickPendingIntent(
                        R.id.widget_compact_next,
                        pageIntent(context, 1, rcBase + 13, widgetId),
                    )
                } else {
                    views.setViewVisibility(R.id.widget_compact_next, View.GONE)
                }

                if (vehicle == null) {
                    views.setTextViewText(R.id.widget_compact_name, "Alara")
                    views.setViewVisibility(R.id.widget_compact_lock, View.GONE)
                    views.setTextViewText(R.id.widget_compact_energy, "—")
                    views.setTextViewText(R.id.widget_compact_range, "Open app")
                    views.setViewVisibility(R.id.widget_compact_charging_progress, View.GONE)
                    views.setViewVisibility(R.id.widget_compact_charging_icon, View.GONE)
                    views.setViewVisibility(R.id.widget_compact_climate_btn, View.INVISIBLE)
                } else {
                    val title = state.accountLabel?.takeIf { it.isNotBlank() } ?: vehicle.name ?: vehicle.vin
                    views.setTextViewText(R.id.widget_compact_name, title)

                    val lockedRaw = vehicle.status?.overall?.get("locked")?.uppercase()
                    when (lockedRaw) {
                        "YES" -> {
                            views.setViewVisibility(R.id.widget_compact_lock, View.VISIBLE)
                            views.setTextColor(R.id.widget_compact_lock, palette.lockedColor)
                        }
                        "NO" -> {
                            views.setViewVisibility(R.id.widget_compact_lock, View.VISIBLE)
                            views.setTextColor(R.id.widget_compact_lock, palette.unlockedColor)
                        }
                        else -> views.setViewVisibility(R.id.widget_compact_lock, View.GONE)
                    }

                    val engine = vehicle.fuelStatus?.primaryEngine ?: vehicle.fuelStatus?.secondaryEngine
                    val isElectric = engine?.engineType == "ELECTRIC" || vehicle.charging?.batterySocInPercent != null
                    val pct = if (isElectric) {
                        engine?.stateOfChargeInPercent ?: vehicle.charging?.batterySocInPercent?.toDouble()
                    } else {
                        engine?.fuelLevelInPercent
                    }
                    val isCharging = vehicle.charging?.state?.equals("CHARGING", ignoreCase = true) == true
                    views.setViewVisibility(
                        R.id.widget_compact_charging_icon,
                        if (isCharging) View.VISIBLE else View.GONE,
                    )
                    if (isCharging) {
                        views.setInt(R.id.widget_compact_charging_icon, "setColorFilter", palette.accentColor)
                    }
                    views.setTextViewText(
                        R.id.widget_compact_energy,
                        pct?.let { "${it.roundToInt()}%" } ?: "—",
                    )

                    if (pct != null) {
                        val level = (vehicle.charging?.batterySocInPercent ?: pct.roundToInt()).coerceIn(0, 100)
                        views.setViewVisibility(R.id.widget_compact_charging_progress, View.VISIBLE)
                        views.setProgressBar(R.id.widget_compact_charging_progress, 100, level, false)
                    } else {
                        views.setViewVisibility(R.id.widget_compact_charging_progress, View.GONE)
                    }

                    val rangeKm = vehicle.fuelStatus?.totalRangeInKm
                        ?: vehicle.charging?.batteryRangeInMeters?.let { it / 1000.0 }
                    val rangeText = rangeKm?.let { "${it.roundToInt()} km" } ?: "—"
                    views.setTextViewText(
                        R.id.widget_compact_range,
                        if (isCharging) "Charging · $rangeText" else rangeText,
                    )
                    val updatedText = WidgetPrefs.activeStatus(context)
                        ?: "Updated ${formatEpochMs(vehicle.fetchedAtEpochMs, "HH:mm")}"
                    views.setTextViewText(R.id.widget_compact_updated, updatedText)

                    val ops = vehicle.operations.associateBy { it.name }
                    val supportsClimate = "startAirConditioning" in ops ||
                        ops["startAuxiliaryHeating"]?.let { !it.requiresSpin } == true
                    val climateActive = vehicle.airConditioning?.state?.equals("ON", ignoreCase = true) == true ||
                        vehicle.auxiliaryHeating?.state?.equals("ON", ignoreCase = true) == true
                    if (supportsClimate) {
                        val tempStr = String.format(Locale.ROOT, "%.0f°", WidgetPrefs.loadClimateTemp(context))
                        views.setViewVisibility(R.id.widget_compact_climate_btn, View.VISIBLE)
                        views.setTextViewText(
                            R.id.widget_compact_climate_btn,
                            if (climateActive) "Stop AC" else "AC $tempStr",
                        )
                        views.setTextColor(
                            R.id.widget_compact_climate_btn,
                            if (climateActive) palette.accentColor else palette.textPrimary,
                        )
                        views.setOnClickPendingIntent(
                            R.id.widget_compact_climate_btn,
                            broadcastIntent(context, ACTION_TOGGLE_CLIMATE, rcBase + 12, widgetId),
                        )
                    } else {
                        views.setViewVisibility(R.id.widget_compact_climate_btn, View.INVISIBLE)
                    }
                }

                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun openAppPendingIntent(
            context: Context,
            vin: String?,
            requestCode: Int,
            widgetAction: String? = null,
        ): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (vin != null) putExtra(EXTRA_VIN, vin)
                if (widgetAction != null) putExtra(EXTRA_WIDGET_ACTION, widgetAction)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun broadcastIntent(
            context: Context,
            action: String,
            requestCode: Int,
            widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
        ): PendingIntent {
            val intent = Intent(context, VehicleWidgetProvider::class.java).apply {
                this.action = action
                putExtra(EXTRA_WIDGET_ID, widgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun pageIntent(
            context: Context,
            step: Int,
            requestCode: Int,
            widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
        ): PendingIntent {
            val intent = Intent(context, VehicleWidgetProvider::class.java).apply {
                action = ACTION_PAGE
                putExtra(EXTRA_STEP, step)
                putExtra(EXTRA_WIDGET_ID, widgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private suspend fun widgetState(
            context: Context,
            widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
        ): WidgetState? {
            val app = context.applicationContext as? AlaraApplication ?: return null
            val repo = app.container.vehicleRepository
            val accounts = repo.accounts.first()
            val cache = repo.vehicleCache.first()
            val vins = accounts.flatMap { account -> account.vehicleVins.map(VinValidator::normalize) }.distinct()
            val vin = WidgetPrefs.loadVinForWidget(context, widgetId)?.takeIf { it in vins }
                ?: repo.widgetVehicleVin.first()?.takeIf { it in vins }
                ?: repo.lastVehicleVin.first()?.takeIf { it in vins }
                ?: vins.firstOrNull()
            val account = accounts.find { account ->
                vin != null && account.vehicleVins.any { VinValidator.normalize(it) == vin }
            }
            return WidgetState(
                vins = vins,
                vin = vin,
                vehicle = vin?.let { cache[it]?.state },
                accountLabel = account?.label,
            )
        }

        private data class WidgetState(
            val vins: List<String>,
            val vin: String?,
            val vehicle: VehicleState?,
            val accountLabel: String?,
        )
    }
}
