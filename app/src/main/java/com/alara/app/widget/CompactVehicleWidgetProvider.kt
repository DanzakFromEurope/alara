package com.alara.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent

/**
 * Compact 2×2 home screen widget showing the selected car's battery/fuel %, range,
 * lock indicator, and one-tap Climate + Refresh buttons. Delegates rendering and actions
 * to [VehicleWidgetProvider] so both widgets stay perfectly in sync.
 */
class CompactVehicleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        VehicleWidgetProvider.updateCompactWidgetsAsync(context, appWidgetManager, appWidgetIds, goAsync())
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        VehicleWidgetProvider.handleSharedAction(context, intent)
    }
}
