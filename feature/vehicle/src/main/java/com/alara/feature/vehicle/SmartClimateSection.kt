package com.alara.feature.vehicle

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alara.core.storage.ClimateActionType
import com.alara.core.storage.SavedPlaceOption
import com.alara.core.storage.SmartClimateSchedule
import com.alara.core.storage.SmartClimateScheduleStore
import com.alara.core.ui.components.AppOutlinedTextField
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.components.MicroLabel
import com.alara.core.ui.theme.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/**
 * "Smart schedules" card on the vehicle screen: automated climate runs stored per VIN via
 * [SmartClimateScheduleStore]. Saving, deleting or toggling a schedule notifies
 * [onSchedulesChanged] so the app module can re-arm the background worker (the feature
 * module cannot depend on it).
 */
@Composable
fun SmartClimateSection(
    vin: String,
    supportsAirConditioning: Boolean,
    supportsAuxiliaryHeating: Boolean,
    hasChargingSection: Boolean,
    onSchedulesChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var schedules by remember(vin) { mutableStateOf(SmartClimateScheduleStore.load(context, vin)) }
    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SmartClimateSchedule?>(null) }

    fun persist(updated: List<SmartClimateSchedule>) {
        schedules = updated
        SmartClimateScheduleStore.save(context, vin, updated)
        onSchedulesChanged()
    }

    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.CalendarMonth, null, Modifier.size(18.dp), tint = scheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Smart schedules",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        editing = null
                        editorOpen = true
                    },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                ) {
                    Icon(AppIcons.Add, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))
            if (schedules.isEmpty()) {
                Text(
                    "No schedules yet — tap Add to pre-heat or cool the car automatically, " +
                        "e.g. weekdays at 07:30 only when it's cold and the battery is above 30%.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    schedules.forEach { schedule ->
                        SmartClimateScheduleItem(
                            schedule = schedule,
                            onToggle = {
                                persist(
                                    schedules.map {
                                        if (it.id == schedule.id) it.copy(enabled = !it.enabled) else it
                                    },
                                )
                            },
                            onClick = {
                                editing = schedule
                                editorOpen = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (editorOpen) {
        SmartClimateEditorDialog(
            schedule = editing,
            supportsAirConditioning = supportsAirConditioning,
            supportsAuxiliaryHeating = supportsAuxiliaryHeating,
            hasChargingSection = hasChargingSection,
            onDismiss = {
                editorOpen = false
                editing = null
            },
            onSave = { saved ->
                persist(
                    if (schedules.any { it.id == saved.id }) {
                        schedules.map { if (it.id == saved.id) saved else it }
                    } else {
                        schedules + saved
                    },
                )
                editorOpen = false
                editing = null
            },
            onDelete = { id ->
                persist(schedules.filter { it.id != id })
                editorOpen = false
                editing = null
            },
        )
    }
}

@Composable
private fun SmartClimateScheduleItem(
    schedule: SmartClimateSchedule,
    onToggle: () -> Unit,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    schedule.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (schedule.enabled) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${formatTime(schedule.hour, schedule.minute)} · ${daysSummary(schedule.daysOfWeek)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    conditionsSummary(schedule),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                schedule.lastOutcomeSummary?.let { summary ->
                    Text(
                        summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.primary,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = schedule.enabled, onCheckedChange = { onToggle() })
        }
    }
}

private enum class OutsideTempMode { ANY, COLD, WARM }

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SmartClimateEditorDialog(
    schedule: SmartClimateSchedule?,
    supportsAirConditioning: Boolean,
    supportsAuxiliaryHeating: Boolean,
    hasChargingSection: Boolean,
    onDismiss: () -> Unit,
    onSave: (SmartClimateSchedule) -> Unit,
    onDelete: (String) -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme

    var name by remember(schedule?.id) { mutableStateOf(schedule?.name ?: "") }
    var hour by remember(schedule?.id) { mutableStateOf(schedule?.hour ?: 7) }
    var minute by remember(schedule?.id) { mutableStateOf(schedule?.minute ?: 30) }
    var days by remember(schedule?.id) { mutableStateOf(schedule?.daysOfWeek ?: setOf(1, 2, 3, 4, 5)) }
    var actionType by remember(schedule?.id) {
        mutableStateOf(
            schedule?.actionType
                ?: if (supportsAirConditioning) {
                    ClimateActionType.AIR_CONDITIONING
                } else {
                    ClimateActionType.AUXILIARY_HEATING
                },
        )
    }
    var targetTemp by remember(schedule?.id) { mutableStateOf(schedule?.targetTempCelsius ?: 21.0) }
    var outsideMode by remember(schedule?.id) {
        mutableStateOf(
            when {
                schedule == null -> OutsideTempMode.ANY
                schedule.maxOutsideTempC != null -> OutsideTempMode.COLD
                schedule.minOutsideTempC != null -> OutsideTempMode.WARM
                else -> OutsideTempMode.ANY
            },
        )
    }
    var outsideThreshold by remember(schedule?.id) {
        mutableStateOf(schedule?.maxOutsideTempC ?: schedule?.minOutsideTempC ?: 5.0)
    }
    var placeId by remember(schedule?.id) { mutableStateOf(schedule?.requiredPlaceId) }
    var placeName by remember(schedule?.id) { mutableStateOf(schedule?.requiredPlaceName) }
    var minBatteryEnabled by remember(schedule?.id) { mutableStateOf(schedule?.minBatteryPercent != null) }
    var minBattery by remember(schedule?.id) { mutableStateOf(schedule?.minBatteryPercent ?: 30) }
    var requirePluggedIn by remember(schedule?.id) { mutableStateOf(schedule?.requirePluggedIn ?: false) }

    var places by remember { mutableStateOf(emptyList<SavedPlaceOption>()) }
    LaunchedEffect(Unit) {
        places = withContext(Dispatchers.IO) {
            SmartClimateScheduleStore.loadSavedPlaceOptions(context)
        }
    }

    fun adjustTime(deltaMinutes: Int) {
        val total = ((hour * 60 + minute + deltaMinutes) % 1440 + 1440) % 1440
        hour = total / 60
        minute = total % 60
    }

    fun buildSchedule(): SmartClimateSchedule {
        val supported = buildSet {
            if (supportsAirConditioning) add(ClimateActionType.AIR_CONDITIONING)
            if (supportsAuxiliaryHeating) {
                add(ClimateActionType.AUXILIARY_HEATING)
                add(ClimateActionType.VENTILATION)
            }
        }
        val action = if (actionType in supported) {
            actionType
        } else {
            supported.firstOrNull() ?: ClimateActionType.AIR_CONDITIONING
        }
        return (schedule ?: SmartClimateSchedule(name = "")).copy(
            name = name.trim(),
            hour = hour,
            minute = minute,
            daysOfWeek = days,
            actionType = action,
            targetTempCelsius = targetTemp,
            maxOutsideTempC = if (outsideMode == OutsideTempMode.COLD) outsideThreshold else null,
            minOutsideTempC = if (outsideMode == OutsideTempMode.WARM) outsideThreshold else null,
            requiredPlaceId = placeId,
            requiredPlaceName = placeName,
            minBatteryPercent = if (hasChargingSection && minBatteryEnabled) minBattery else null,
            requirePluggedIn = hasChargingSection && requirePluggedIn,
        )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    AppIcons.Thermostat,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    if (schedule == null) "Add schedule" else "Edit schedule",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (schedule != null) {
                    TextButton(onClick = { onDelete(schedule.id) }) {
                        Text("Delete", color = scheme.error)
                    }
                }
            }
            Hairline()

            AppOutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                MicroLabel("Time")
                ScrollableTimePicker(
                    hour = hour,
                    minute = minute,
                    onHourChange = { hour = it },
                    onMinuteChange = { minute = it },
                )

                MicroLabel("Repeat")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    DAY_CHIP_LABELS.forEach { (day, label) ->
                        DayToggleChip(
                            label = label,
                            selected = day in days,
                            onClick = { days = if (day in days) days - day else days + day },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { days = setOf(1, 2, 3, 4, 5) }) { Text("Weekdays") }
                    TextButton(onClick = { days = setOf(1, 2, 3, 4, 5, 6, 7) }) { Text("Daily") }
                    TextButton(onClick = { days = emptySet() }) { Text("Once") }
                }

                val supportedActionCount =
                    (if (supportsAirConditioning) 1 else 0) + (if (supportsAuxiliaryHeating) 2 else 0)
                if (supportedActionCount > 1) {
                    MicroLabel("Action")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (supportsAirConditioning) {
                            FilterChip(
                                selected = actionType == ClimateActionType.AIR_CONDITIONING,
                                onClick = { actionType = ClimateActionType.AIR_CONDITIONING },
                                label = { Text("Climate") },
                            )
                        }
                        if (supportsAuxiliaryHeating) {
                            FilterChip(
                                selected = actionType == ClimateActionType.AUXILIARY_HEATING,
                                onClick = { actionType = ClimateActionType.AUXILIARY_HEATING },
                                label = { Text("Aux heat") },
                            )
                            FilterChip(
                                selected = actionType == ClimateActionType.VENTILATION,
                                onClick = { actionType = ClimateActionType.VENTILATION },
                                label = { Text("Ventilate") },
                            )
                        }
                    }
                }
                if (actionType != ClimateActionType.VENTILATION) {
                    Text(
                        "Target ${String.format(Locale.ROOT, "%.1f", targetTemp)}°C",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Slider(
                        value = targetTemp.toFloat().coerceIn(16f, 28f),
                        onValueChange = { targetTemp = 16.0 + ((it - 16f) * 2).roundToInt() / 2.0 },
                        valueRange = 16f..28f,
                        steps = 23, // 0.5°C steps between 16°C and 28°C
                    )
                }

                MicroLabel("Conditions")
                Text(
                    "Outside temperature",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = outsideMode == OutsideTempMode.ANY,
                        onClick = { outsideMode = OutsideTempMode.ANY },
                        label = { Text("Any") },
                    )
                    FilterChip(
                        selected = outsideMode == OutsideTempMode.COLD,
                        onClick = { outsideMode = OutsideTempMode.COLD },
                        label = { Text("Cold ≤") },
                    )
                    FilterChip(
                        selected = outsideMode == OutsideTempMode.WARM,
                        onClick = { outsideMode = OutsideTempMode.WARM },
                        label = { Text("Warm ≥") },
                    )
                }
                if (outsideMode != OutsideTempMode.ANY) {
                    Text(
                        if (outsideMode == OutsideTempMode.COLD) {
                            "Only when it's ≤ ${outsideThreshold.roundToInt()}°C outside"
                        } else {
                            "Only when it's ≥ ${outsideThreshold.roundToInt()}°C outside"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Slider(
                        value = outsideThreshold.toFloat().coerceIn(-15f, 35f),
                        onValueChange = { outsideThreshold = it.roundToInt().toDouble() },
                        valueRange = -15f..35f,
                        steps = 49, // 1°C steps between -15°C and 35°C
                    )
                }
                Text(
                    "Parked at",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = placeId == null,
                        onClick = {
                            placeId = null
                            placeName = null
                        },
                        label = { Text("Any place") },
                    )
                    places.forEach { place ->
                        FilterChip(
                            selected = placeId == place.id,
                            onClick = {
                                placeId = place.id
                                placeName = place.name
                            },
                            label = { Text(place.name) },
                        )
                    }
                }
                if (hasChargingSection) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Minimum battery",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = minBatteryEnabled,
                            onCheckedChange = { minBatteryEnabled = it },
                        )
                    }
                    if (minBatteryEnabled) {
                        Text(
                            "At least $minBattery%",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Slider(
                            value = minBattery.toFloat().coerceIn(20f, 80f),
                            onValueChange = { minBattery = it.roundToInt() },
                            valueRange = 20f..80f,
                            steps = 11, // 5% steps between 20% and 80%
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Only when plugged in",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = requirePluggedIn,
                            onCheckedChange = { requirePluggedIn = it },
                        )
                    }
                }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = name.isNotBlank(),
                    onClick = { onSave(buildSchedule()) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@Composable
private fun ScrollableTimePicker(
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val itemHeight = 40.dp
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight * 3)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.primaryContainer.copy(alpha = 0.65f)),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                TimeWheelColumn(
                    count = 24,
                    selected = hour,
                    itemHeight = itemHeight,
                    onSelectedChange = onHourChange,
                    modifier = Modifier.width(88.dp),
                )
                Text(
                    ":",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                TimeWheelColumn(
                    count = 60,
                    selected = minute,
                    itemHeight = itemHeight,
                    onSelectedChange = onMinuteChange,
                    modifier = Modifier.width(88.dp),
                )
            }
        }
    }
}

@Composable
private fun TimeWheelColumn(
    count: Int,
    selected: Int,
    itemHeight: androidx.compose.ui.unit.Dp,
    onSelectedChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val repeatFactor = 200
    val baseOffset = (repeatFactor / 2) * count
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = baseOffset + selected)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    val centerIndex by remember {
        derivedStateOf {
            val idx = listState.firstVisibleItemIndex +
                if (listState.firstVisibleItemScrollOffset > 40) 1 else 0
            ((idx % count) + count) % count
        }
    }
    LaunchedEffect(centerIndex) {
        if (centerIndex != selected) onSelectedChange(centerIndex)
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = itemHeight),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.height(itemHeight * 3),
    ) {
        items(count * repeatFactor) { index ->
            val value = index % count
            val isSelected = value == centerIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = String.format(Locale.ROOT, "%02d", value),
                    style = if (isSelected) {
                        MaterialTheme.typography.headlineSmall
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    modifier = Modifier.alpha(if (isSelected) 1f else 0.45f),
                )
            }
        }
    }
}

@Composable
private fun DayToggleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
        border = if (selected) null else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.size(36.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            )
        }
    }
}

/** ISO day of week (1 = Monday) to the single letter shown on the day toggle chips. */
private val DAY_CHIP_LABELS = listOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "S")

private fun formatTime(hour: Int, minute: Int): String =
    String.format(Locale.ROOT, "%02d:%02d", hour, minute)

private fun dayShortName(isoDay: Int): String = when (isoDay) {
    1 -> "Mon"
    2 -> "Tue"
    3 -> "Wed"
    4 -> "Thu"
    5 -> "Fri"
    6 -> "Sat"
    7 -> "Sun"
    else -> "?"
}

private fun daysSummary(days: Set<Int>): String = when {
    days.isEmpty() -> "Once"
    days == setOf(1, 2, 3, 4, 5) -> "Mon–Fri"
    days == setOf(6, 7) -> "Weekends"
    days.size == 7 -> "Daily"
    else -> days.sorted().joinToString(", ") { dayShortName(it) }
}

private fun actionLabel(type: ClimateActionType): String = when (type) {
    ClimateActionType.AIR_CONDITIONING -> "Climate"
    ClimateActionType.AUXILIARY_HEATING -> "Aux heat"
    ClimateActionType.VENTILATION -> "Ventilate"
}

/** "Climate 21.0°C · ≤ 5°C · Home · ≥ 30%" — action plus every configured condition. */
private fun conditionsSummary(schedule: SmartClimateSchedule): String = buildList {
    add(
        buildString {
            append(actionLabel(schedule.actionType))
            if (schedule.actionType != ClimateActionType.VENTILATION) {
                append(" ")
                append(String.format(Locale.ROOT, "%.1f", schedule.targetTempCelsius))
                append("°C")
            }
        },
    )
    schedule.maxOutsideTempC?.let { add("≤ ${it.roundToInt()}°C") }
    schedule.minOutsideTempC?.let { add("≥ ${it.roundToInt()}°C") }
    schedule.requiredPlaceName?.let { add(it) }
    schedule.minBatteryPercent?.let { add("≥ $it%") }
    if (schedule.requirePluggedIn) add("plugged in")
}.joinToString(" · ")
