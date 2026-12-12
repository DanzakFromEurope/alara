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
import com.bettermyskoda.app.BetterMyskodaApplication
import com.bettermyskoda.app.MainActivity
import com.bettermyskoda.app.R
import com.bettermyskoda.app.sync.VehicleSyncWorker
import com.bettermyskoda.core.common.formatEpochMs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 4x2 home screen widget showing the selected vehicle's cached range, fuel/battery %,
 * mileage, and lock state — zero extra API calls on draw. Tapping refresh enqueues a
 * quota-aware [VehicleSyncWorker] run.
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
        if (intent.action == ACTION_REFRESH) {
            val request = OneTimeWorkRequestBuilder<VehicleSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueue(request)
            requestUpdate(context)
        }
    }

    private suspend fun updateWidgets(
        context: Context,
        manager: AppWidgetManager,
        widgetIds: IntArray,
    ) {
        val app = context.applicationContext as? BetterMyskodaApplication ?: return
        val repo = app.container.vehicleRepository
        val accounts = repo.accounts.first()
        val cache = repo.vehicleCache.first()
        val lastVin = repo.lastVehicleVin.first()

        val vin = lastVin?.takeIf { it in cache } ?: cache.keys.firstOrNull()
        val vehicle = vin?.let { cache[it]?.state }
        val account = accounts.find { vin != null && vin in it.vehicleVins }

        val views = RemoteViews(context.packageName, R.layout.widget_vehicle)

        // Tap card -> open app
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPi)

        // Tap refresh -> trigger quota-aware background sync
        val refreshIntent = Intent(context, VehicleWidgetProvider::class.java).apply {
            action = ACTION_REFRESH
        }
        val refreshPi = PendingIntent.getBroadcast(
            context,
            1,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

        if (vehicle == null) {
            views.setTextViewText(R.id.widget_car_name, "OurSkoda")
            views.setViewVisibility(R.id.widget_lock_pill, View.GONE)
            views.setTextViewText(R.id.widget_range_value, "—")
            views.setTextViewText(R.id.widget_energy_value, "—")
            views.setTextViewText(R.id.widget_mileage_value, "—")
            views.setTextViewText(R.id.widget_updated, "Open app to add a vehicle")
        } else {
            val title = account?.label?.takeIf { it.isNotBlank() } ?: vehicle.name ?: vehicle.vin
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

    companion object {
        private const val ACTION_REFRESH = "com.bettermyskoda.app.widget.ACTION_REFRESH"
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
