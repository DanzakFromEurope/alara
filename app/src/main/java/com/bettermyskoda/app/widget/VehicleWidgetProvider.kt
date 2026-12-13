package com.bettermyskoda.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.bettermyskoda.app.BetterMyskodaApplication
import com.bettermyskoda.app.MainActivity
import com.bettermyskoda.app.R
import com.bettermyskoda.app.sync.VehicleSyncWorker
import com.bettermyskoda.core.common.formatEpochMs
import com.bettermyskoda.core.model.VehicleState
import com.bettermyskoda.core.model.VinValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 4x2 home screen widget showing one cached vehicle card. The footer chevrons step
 * through the added cars (the choice is remembered in settings), so the card keeps its
 * full-bleed layout — widget collections such as StackView would swallow the card's own
 * taps. Drawing costs no API requests; tapping refresh enqueues a quota-aware
 * [VehicleSyncWorker] run for the car on screen only.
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
        when (intent.action) {
            ACTION_REFRESH -> refreshShownCar(context)
            ACTION_PAGE -> pageTo(context, intent.getIntExtra(EXTRA_STEP, 0))
        }
    }

    private fun refreshShownCar(context: Context) {
        val pending = goAsync()
        scope.launch {
            try {
                // Only the car on screen, so the other keys keep their quota.
                val vin = widgetState(context)?.vin
                if (vin != null) {
                    val request = OneTimeWorkRequestBuilder<VehicleSyncWorker>()
                        .setConstraints(
                            Constraints.Builder()
                                .setRequiredNetworkType(NetworkType.CONNECTED)
                                .build(),
                        )
                        .setInputData(workDataOf(VehicleSyncWorker.KEY_VIN to vin))
                        .build()
                    WorkManager.getInstance(context).enqueue(request)
                }
            } finally {
                pending.finish()
            }
            requestUpdate(context)
        }
    }

    private fun pageTo(context: Context, step: Int) {
        if (step == 0) return
        val pending = goAsync()
        scope.launch {
            try {
                val state = widgetState(context)
                val repo = (context.applicationContext as? BetterMyskodaApplication)
                    ?.container?.vehicleRepository
                if (repo != null && state != null && state.vins.size > 1) {
                    val index = state.vins.indexOf(state.vin).coerceAtLeast(0)
                    repo.setWidgetVehicleVin(state.vins[(index + step).mod(state.vins.size)])
                }
            } finally {
                pending.finish()
            }
            requestUpdate(context)
        }
    }

    private suspend fun updateWidgets(
        context: Context,
        manager: AppWidgetManager,
        widgetIds: IntArray,
    ) {
        val state = widgetState(context) ?: return
        val vehicle = state.vehicle
        val views = RemoteViews(context.packageName, R.layout.widget_vehicle)

        // Tap card -> open app on the car that is on screen
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (state.vin != null) putExtra(EXTRA_VIN, state.vin)
        }
        views.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )

        // Tap refresh -> quota-aware sync of the shown car
        views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshIntent(context))

        if (state.vins.size > 1) {
            val index = state.vins.indexOf(state.vin).coerceAtLeast(0)
            views.setViewVisibility(R.id.widget_pager, View.VISIBLE)
            views.setTextViewText(R.id.widget_page_label, "${index + 1}/${state.vins.size}")
            views.setOnClickPendingIntent(R.id.widget_prev, pageIntent(context, -1, 2))
            views.setOnClickPendingIntent(R.id.widget_next, pageIntent(context, 1, 3))
        } else {
            views.setViewVisibility(R.id.widget_pager, View.GONE)
        }

        if (vehicle == null) {
            views.setTextViewText(R.id.widget_car_name, "OurSkoda")
            views.setViewVisibility(R.id.widget_lock_pill, View.GONE)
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
                    views.setTextColor(R.id.widget_lock_pill, Color.parseColor("#FF78FAAE"))
                }
                "NO" -> {
                    views.setViewVisibility(R.id.widget_lock_pill, View.VISIBLE)
                    views.setTextViewText(R.id.widget_lock_pill, "Unlocked")
                    views.setTextColor(R.id.widget_lock_pill, Color.parseColor("#FFFFB4AB"))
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

            views.setTextViewText(
                R.id.widget_updated,
                "Updated ${formatEpochMs(vehicle.fetchedAtEpochMs, "d MMM, HH:mm")}",
            )
        }

        widgetIds.forEach { id -> manager.updateAppWidget(id, views) }
    }

    private fun refreshIntent(context: Context): PendingIntent {
        val intent = Intent(context, VehicleWidgetProvider::class.java).apply {
            action = ACTION_REFRESH
        }
        return PendingIntent.getBroadcast(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun pageIntent(context: Context, step: Int, requestCode: Int): PendingIntent {
        val intent = Intent(context, VehicleWidgetProvider::class.java).apply {
            action = ACTION_PAGE
            putExtra(EXTRA_STEP, step)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * Cars the widget can show (account order) plus the one on screen: the paged VIN when
     * it still exists, else the car last opened in the app, else the first one.
     */
    private suspend fun widgetState(context: Context): WidgetState? {
        val app = context.applicationContext as? BetterMyskodaApplication ?: return null
        val repo = app.container.vehicleRepository
        val accounts = repo.accounts.first()
        val cache = repo.vehicleCache.first()
        val vins = accounts.flatMap { account -> account.vehicleVins.map(VinValidator::normalize) }.distinct()
        val vin = repo.widgetVehicleVin.first()?.takeIf { it in vins }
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

    companion object {
        /** VIN the widget's card opens, so a tap lands on the car whose data is shown. */
        const val EXTRA_VIN = "com.bettermyskoda.app.widget.EXTRA_VIN"

        private const val ACTION_REFRESH = "com.bettermyskoda.app.widget.ACTION_REFRESH"
        private const val ACTION_PAGE = "com.bettermyskoda.app.widget.ACTION_PAGE"
        private const val EXTRA_STEP = "step"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Triggers an immediate redraw of all active OurSkoda home screen widgets. */
        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, VehicleWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val intent = Intent(context, VehicleWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }
    }
}
