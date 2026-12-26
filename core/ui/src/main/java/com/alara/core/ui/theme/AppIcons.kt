package com.alara.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.alara.core.ui.R

/**
 * Custom 24x24 automotive icon set (1.9dp stroke, rounded caps & joins).
 * Drop-in replacement for Material Icons across all modules.
 */
object AppIcons {
    // Bottom Navigation
    val DirectionsCar: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_nav_car)
    val Map: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_nav_map)
    val BarChart: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_nav_metrics)
    val Build: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_nav_service)
    val Settings: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_nav_settings)

    // Vehicle & Telemetry
    val Lock: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_lock)
    val LockOpen: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_lock_open)
    val EvStation: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_ev_station)
    val BatteryChargingFull: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_battery_charging)
    val LocalGasStation: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_fuel_station)
    val Thermostat: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_thermostat)
    val WbCloudy: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_aux_heating_campfire)
    val AuxHeating: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_aux_heating_campfire)
    val Air: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_air)
    val Power: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_power)
    val Highlight: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_lights)
    val Speed: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_speed)
    val Info: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_info)
    val Garage: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_garage)
    val Key: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_key)

    // Map & Places
    val LocationOn: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_location_on)
    val MyLocation: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_my_location)
    val Directions: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_directions)
    val Radar: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_radar)
    val Place: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_place)
    val Route: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_route)
    val History: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_history)

    // Settings, Sync & Alerts
    val DarkMode: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_dark_mode)
    val Straighten: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_units)
    val Notifications: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_notifications)
    val CloudSync: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_cloud_sync)
    val CalendarMonth: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_calendar)

    // Common UI Controls & Status
    val Add: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_add)
    val Remove: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_remove)
    val Edit: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_edit)
    val Delete: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_delete)
    val Close: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_close)
    val Refresh: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_refresh)
    val ArrowBack: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_arrow_back)
    val ArrowUpward: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_arrow_upward)
    val ChevronRight: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_chevron_right)
    val KeyboardArrowRight: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_chevron_right)
    val ArrowDropDown: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_arrow_drop_down)
    val ExpandMore: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_expand_more)
    val ExpandLess: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_expand_less)
    val Star: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_star)
    val StarBorder: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_star_border)
    val ContentCopy: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_copy)
    val Share: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_share)
    val OpenInNew: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_open_in_new)
    val Visibility: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_visibility)
    val VisibilityOff: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_visibility_off)
    val CheckCircle: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_check_circle)
    val Warning: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_warning)
    val ErrorOutline: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_error_outline)
    val Shield: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_shield)
}
