package com.alara.app.navigation

import com.alara.core.ui.theme.AppIcons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.alara.core.ui.components.AppOutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.alara.core.common.formatEpochMs
import com.alara.core.data.VehicleRepository
import com.alara.core.model.DistanceUnit
import com.alara.core.ui.components.CardNote
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.components.MicroLabel
import com.alara.core.ui.components.ScreenTitle
import com.alara.core.ui.theme.LocalAppCurrency
import com.alara.core.ui.theme.LocalDistanceUnit
import com.alara.core.ui.components.ScrollToTopButton
import com.alara.core.ui.components.Stat
import com.alara.core.ui.components.StatStrip
import com.alara.core.ui.components.StatusPill
import com.alara.core.ui.components.StatusTone
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * Per-vehicle maintenance, technical inspection, repair, and problem logbook.
 * Stored locally on the phone (zero API quota).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceScreen(
    repository: VehicleRepository,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val homeCurrency = LocalAppCurrency.current
    val accounts by repository.accounts.collectAsState(initial = emptyList())
    val selectedVin by repository.lastVehicleVin.collectAsState(initial = null)
    val cached by remember(selectedVin) {
        if (selectedVin != null) repository.cachedVehicle(selectedVin!!) else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)

    val prefs = remember { context.getSharedPreferences("service_log_ui", Context.MODE_PRIVATE) }
    var allEntries by remember { mutableStateOf<List<ServiceEntry>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf<ServiceCategory?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ServiceEntry?>(null) }
    var pendingCalendarEntry by remember { mutableStateOf<ServiceEntry?>(null) }

    fun setFilter(category: ServiceCategory?) {
        selectedCategory = category
        prefs.edit().putString("filter_category", category?.name).apply()
    }

    LaunchedEffect(Unit) {
        allEntries = ServiceLogStore.loadAll(context)
        selectedCategory = prefs.getString("filter_category", null)?.let {
            runCatching { ServiceCategory.valueOf(it) }.getOrNull()
        }
    }

    val vin = selectedVin
    val account = accounts.find { vin != null && vin in it.vehicleVins }
    val carLabel = account?.label?.takeIf { it.isNotBlank() } ?: cached?.state?.name ?: vin ?: "Service log"
    val currentMileage = cached?.state?.odometer?.mileageInKm

    val carEntries = remember(allEntries, vin) {
        if (vin == null) emptyList() else allEntries.filter { it.vin == vin }
    }
    val visibleEntries = remember(carEntries, selectedCategory) {
        if (selectedCategory == null) carEntries else carEntries.filter { it.category == selectedCategory }
    }
    val openProblems = remember(carEntries) {
        carEntries.count { it.category == ServiceCategory.PROBLEM && !it.resolved }
    }
    val totalSpent = remember(carEntries) {
        carEntries.mapNotNull { it.cost }.sum()
    }
    val lastEntryMileage = remember(carEntries) {
        carEntries.mapNotNull { it.mileageKm }.firstOrNull()
    }
    val defaultMileage = listOfNotNull(currentMileage, lastEntryMileage).maxOrNull()

    val reminders = remember(carEntries, currentMileage) {
        val now = System.currentTimeMillis()
        carEntries
            .mapNotNull { computeReminderInfo(it, currentMileage, now) }
            .sortedBy { it.sortKey }
    }

    val listState = rememberLazyListState()
    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            ScreenTitle(
                title = "Service",
                caption = carLabel,
                trailing = if (vin != null) {
                    {
                        FilterChip(
                            selected = false,
                            onClick = { showAddSheet = true },
                            label = { Text("Add") },
                            leadingIcon = {
                                Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                } else null,
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (vin == null) {
                    item(key = "no-car") {
                        CardNote(
                            "Select a car first to track maintenance, inspections, repairs, and problems.",
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                } else {
                    item(key = "stats") {
                        StatStrip(
                            stats = listOf(
                                Stat("Entries", "${carEntries.size}", null),
                                Stat("Open issues", "$openProblems", null),
                                Stat(
                                    "Spent",
                                    if (totalSpent % 1.0 == 0.0) {
                                        String.format(Locale.ROOT, "%.0f", totalSpent)
                                    } else {
                                        String.format(Locale.ROOT, "%.2f", totalSpent)
                                    },
                                    homeCurrency.symbol,
                                ),
                            ),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }

                    if (reminders.isNotEmpty()) {
                        item(key = "reminders") {
                            UpcomingRemindersCard(
                                reminders = reminders,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }

                    item(key = "filters") {
                        ScrollHintRow(
                            fadeColor = MaterialTheme.colorScheme.background,
                            horizontalPadding = 16.dp,
                        ) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { setFilter(null) },
                                label = { Text("All") },
                            )
                            ServiceCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { setFilter(if (selectedCategory == cat) null else cat) },
                                    label = { Text(cat.label) },
                                )
                            }
                        }
                    }

                    if (visibleEntries.isEmpty()) {
                        item(key = "empty") {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text("No entries yet", style = MaterialTheme.typography.titleMedium)
                                    CardNote(
                                        "Log oil changes, tire swaps, STK / technical inspections, repairs, or track open problems.",
                                    )
                                }
                            }
                        }
                    } else {
                        items(visibleEntries, key = { it.id }) { entry ->
                            ServiceEntryCard(
                                entry = entry,
                                currentMileageKm = currentMileage,
                                onToggleResolved = if (entry.category == ServiceCategory.PROBLEM) {
                                    {
                                        val updated = allEntries.map {
                                            if (it.id == entry.id) it.copy(resolved = !it.resolved) else it
                                        }
                                        allEntries = updated
                                        scope.launch { ServiceLogStore.saveAll(context, updated) }
                                    }
                                } else null,
                                onDelete = { pendingDelete = entry },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }

            ScrollToTopButton(
                listState = listState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete entry?") },
            text = {
                Text(
                    "\"${entry.title}\" will be permanently removed from the logbook.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        val updated = allEntries.filterNot { it.id == entry.id }
                        allEntries = updated
                        scope.launch { ServiceLogStore.saveAll(context, updated) }
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    pendingCalendarEntry?.let { entry ->
        val years = entry.maxAgeYears ?: 0
        val targetDate = addYearsTo(entry.dateEpochMs, years)
        val eventTitle = "Replace ${entry.title} tires — $carLabel"
        AlertDialog(
            onDismissRequest = { pendingCalendarEntry = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    AppIcons.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = { Text("Add replacement reminder?") },
            text = {
                Text(
                    "Add \"$eventTitle\" to your calendar for ${formatEpochMs(targetDate, "d MMM yyyy")}? " +
                        "Your calendar app will ask you to confirm before anything is saved.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingCalendarEntry = null
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_INSERT)
                                    .setData(CalendarContract.Events.CONTENT_URI)
                                    .putExtra(CalendarContract.Events.TITLE, eventTitle)
                                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, targetDate)
                                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, targetDate + DAY_MS)
                                    .putExtra(CalendarContract.Events.ALL_DAY, true)
                                    .putExtra(
                                        CalendarContract.Events.DESCRIPTION,
                                        "Tire replacement reminder from Alara: ${entry.title} " +
                                            "($years-year age threshold" +
                                            (entry.maxDistanceKm?.let { ", ${it / 1000}k km distance threshold" } ?: "") +
                                            ").",
                                    ),
                            )
                        }
                    },
                ) {
                    Text("Add to calendar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCalendarEntry = null }) {
                    Text("Not now")
                }
            },
        )
    }

    if (showAddSheet && vin != null) {
        AddServiceEntrySheet(
            vin = vin,
            defaultMileageKm = defaultMileage,
            onDismiss = { showAddSheet = false },
            onSave = { entry ->
                showAddSheet = false
                val updated = listOf(entry) + allEntries
                allEntries = updated
                scope.launch { ServiceLogStore.saveAll(context, updated) }
                if (entry.category == ServiceCategory.TIRES && entry.maxAgeYears != null) {
                    pendingCalendarEntry = entry
                }
            },
        )
    }
}

@Composable
private fun ServiceEntryCard(
    entry: ServiceEntry,
    currentMileageKm: Long?,
    onToggleResolved: (() -> Unit)?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isOpenProblem = entry.category == ServiceCategory.PROBLEM && !entry.resolved
    val reminderInfo = remember(entry, currentMileageKm) {
        computeReminderInfo(entry, currentMileageKm, System.currentTimeMillis())
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(
            1.dp,
            if (isOpenProblem) scheme.error.copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.7f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isOpenProblem) AppIcons.Warning else AppIcons.Build,
                    contentDescription = null,
                    tint = if (isOpenProblem) scheme.error else scheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val distUnit = LocalDistanceUnit.current
                    val homeCurrency = LocalAppCurrency.current
                    val meta = buildList {
                        add(formatEpochMs(entry.dateEpochMs, "d MMM yyyy"))
                        entry.mileageKm?.let { add(distUnit.formatDistance(it)) }
                        entry.cost?.let { add(homeCurrency.format(it, 2)) }
                    }.joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                if (onToggleResolved != null) {
                    IconButton(onClick = onToggleResolved, modifier = Modifier.size(32.dp)) {
                        Icon(
                            AppIcons.CheckCircle,
                            contentDescription = if (entry.resolved) "Mark open" else "Mark resolved",
                            tint = if (entry.resolved) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        AppIcons.Delete,
                        contentDescription = "Delete entry",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(entry.category.label, StatusTone.Neutral)
                if (entry.category == ServiceCategory.PROBLEM) {
                    StatusPill(
                        if (entry.resolved) "Resolved" else "Open",
                        if (entry.resolved) StatusTone.Active else StatusTone.Alert,
                    )
                }
                reminderInfo?.let { info ->
                    val distUnit = LocalDistanceUnit.current
                    Text(
                        text = reminderBadgeText(info, distUnit),
                        style = MaterialTheme.typography.labelSmall,
                        color = reminderBadgeColor(info, scheme),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            entry.notes?.takeIf { it.isNotBlank() }?.let {
                Hairline()
                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddServiceEntrySheet(
    vin: String,
    defaultMileageKm: Long?,
    onDismiss: () -> Unit,
    onSave: (ServiceEntry) -> Unit,
) {
    var category by remember { mutableStateOf(ServiceCategory.MAINTENANCE) }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var mileage by remember { mutableStateOf(defaultMileageKm?.toString().orEmpty()) }
    var cost by remember { mutableStateOf("") }
    var dueDateEpochMs by remember { mutableStateOf<Long?>(null) }
    var dueMileage by remember { mutableStateOf("") }
    var maxAgeYears by remember { mutableStateOf("") }
    var maxDistanceKm by remember { mutableStateOf("") }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("New logbook entry", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

                ScrollHintRow(
                    fadeColor = MaterialTheme.colorScheme.surface,
                    horizontalPadding = 0.dp,
                ) {
                    ServiceCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                        )
                    }
                }

                AppOutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("e.g. Oil change, Winter tires, Rattling door") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AppOutlinedTextField(
                        value = mileage,
                        onValueChange = { s -> mileage = s.filter { it.isDigit() } },
                        label = { Text("Odometer (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    AppOutlinedTextField(
                        value = cost,
                        onValueChange = { s -> cost = s.filter { it.isDigit() || it == '.' || it == ',' } },
                        label = { Text("Cost (${LocalAppCurrency.current.symbol}, optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                AppOutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    placeholder = { Text("Workshop, part numbers, symptoms...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (category == ServiceCategory.TIRES) {
                    Hairline()

                    Text(
                        "Tire replacement reminder (optional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppOutlinedTextField(
                            value = maxAgeYears,
                            onValueChange = { s -> maxAgeYears = s.filter { it.isDigit() }.take(2) },
                            label = { Text("Replace after (years)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        AppOutlinedTextField(
                            value = maxDistanceKm,
                            onValueChange = { s -> maxDistanceKm = s.filter { it.isDigit() }.take(6) },
                            label = { Text("Replace after (km)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    ScrollHintRow(
                        fadeColor = MaterialTheme.colorScheme.surface,
                        horizontalPadding = 0.dp,
                    ) {
                        listOf(4, 6, 8).forEach { years ->
                            FilterChip(
                                selected = false,
                                onClick = { maxAgeYears = years.toString() },
                                label = { Text("${years} yr") },
                            )
                        }
                        listOf(30_000, 40_000, 60_000).forEach { km ->
                            FilterChip(
                                selected = false,
                                onClick = { maxDistanceKm = km.toString() },
                                label = { Text("${km / 1000}k km") },
                            )
                        }
                        if (maxAgeYears.isNotBlank() || maxDistanceKm.isNotBlank()) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    maxAgeYears = ""
                                    maxDistanceKm = ""
                                },
                                label = { Text("Clear") },
                            )
                        }
                    }

                    Text(
                        "Measured from the entry date (install date) and the odometer above. " +
                            "A due badge appears as the set approaches either threshold.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Hairline()

                Text(
                    "Next due reminder (optional)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                ScrollHintRow(
                    fadeColor = MaterialTheme.colorScheme.surface,
                    horizontalPadding = 0.dp,
                ) {
                    FilterChip(
                        selected = false,
                        onClick = { dueDateEpochMs = addMonthsToNow(6) },
                        label = { Text("+6 mo") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = { dueDateEpochMs = addMonthsToNow(12) },
                        label = { Text("+1 yr") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = { dueDateEpochMs = addMonthsToNow(24) },
                        label = { Text("+2 yr") },
                    )
                    if (dueDateEpochMs != null) {
                        FilterChip(
                            selected = false,
                            onClick = { dueDateEpochMs = null },
                            label = { Text("Clear") },
                        )
                    }
                }

                dueDateEpochMs?.let { due ->
                    Text(
                        "Due: ${formatEpochMs(due, "d MMM yyyy")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val baseMileage = mileage.toLongOrNull() ?: defaultMileageKm
                AppOutlinedTextField(
                    value = dueMileage,
                    onValueChange = { s -> dueMileage = s.filter { it.isDigit() } },
                    label = { Text("Next due odometer (km, optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (baseMileage != null) {
                    ScrollHintRow(
                        fadeColor = MaterialTheme.colorScheme.surface,
                        horizontalPadding = 0.dp,
                    ) {
                        listOf(10_000L, 15_000L, 30_000L).forEach { delta ->
                            FilterChip(
                                selected = false,
                                onClick = { dueMileage = (baseMileage + delta).toString() },
                                label = { Text("+${delta / 1000}k") },
                            )
                        }
                        if (dueMileage.isNotBlank()) {
                            FilterChip(
                                selected = false,
                                onClick = { dueMileage = "" },
                                label = { Text("Clear") },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            ServiceEntry(
                                vin = vin,
                                category = category,
                                title = title.trim(),
                                notes = notes.trim().takeIf { it.isNotBlank() },
                                mileageKm = mileage.toLongOrNull(),
                                dueDateEpochMs = dueDateEpochMs,
                                dueMileageKm = dueMileage.toLongOrNull(),
                                cost = cost.replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0.0 },
                                resolved = category != ServiceCategory.PROBLEM,
                                maxAgeYears = maxAgeYears.toIntOrNull()?.takeIf { it > 0 },
                                maxDistanceKm = maxDistanceKm.toIntOrNull()?.takeIf { it > 0 },
                            ),
                        )
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}

/** Computed reminder state for a single service entry. */
private data class ReminderInfo(
    val entry: ServiceEntry,
    val daysLeft: Long?,
    val kmLeft: Long?,
    val dateProgress: Float?,
    val mileageProgress: Float?,
    val sortKey: Double,
)

private const val DAY_MS = 86_400_000L
private const val SOON_DAYS = 14L
private const val SOON_KM = 500L

/** Returns null when the entry has no due date and no due mileage. */
private fun computeReminderInfo(
    entry: ServiceEntry,
    currentMileageKm: Long?,
    now: Long,
): ReminderInfo? {
    // Tire sets can carry custom replacement thresholds: an explicit due date/odometer wins,
    // otherwise the threshold is derived from the install date / install odometer.
    val effectiveDueDate = entry.dueDateEpochMs
        ?: entry.maxAgeYears?.let { addYearsTo(entry.dateEpochMs, it) }
    val effectiveDueMileage = entry.dueMileageKm
        ?: entry.maxDistanceKm?.let { max -> entry.mileageKm?.let { installed -> installed + max } }

    if (effectiveDueDate == null && effectiveDueMileage == null) return null

    val daysLeft = effectiveDueDate?.let { (it - now) / DAY_MS }
    val kmLeft = if (effectiveDueMileage != null && currentMileageKm != null) {
        effectiveDueMileage - currentMileageKm
    } else {
        null
    }

    val dateProgress = effectiveDueDate?.let { due ->
        val total = due - entry.dateEpochMs
        if (total > 0L) {
            ((now - entry.dateEpochMs).toFloat() / total.toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }
    }

    val mileageProgress = if (effectiveDueMileage != null && currentMileageKm != null && entry.mileageKm != null) {
        val total = effectiveDueMileage - entry.mileageKm
        if (total > 0L) {
            ((currentMileageKm - entry.mileageKm).toFloat() / total.toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }
    } else {
        null
    }

    // Normalise km remaining to "equivalent days" (500 km ≈ 14 days) so date and
    // mileage urgencies can be compared on one axis; lower = more urgent.
    val dateKey = daysLeft?.toDouble() ?: Double.MAX_VALUE
    val kmKey = kmLeft?.let { (it.toDouble() / SOON_KM.toDouble()) * SOON_DAYS.toDouble() }
        ?: Double.MAX_VALUE

    return ReminderInfo(
        entry = entry,
        daysLeft = daysLeft,
        kmLeft = kmLeft,
        dateProgress = dateProgress,
        mileageProgress = mileageProgress,
        sortKey = minOf(dateKey, kmKey),
    )
}

private fun addMonthsToNow(months: Int): Long {
    val cal = Calendar.getInstance()
    cal.add(Calendar.MONTH, months)
    return cal.timeInMillis
}

private fun addYearsTo(epochMs: Long, years: Int): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = epochMs
    cal.add(Calendar.YEAR, years)
    return cal.timeInMillis
}

private fun daysLeftText(daysLeft: Long): String = when {
    daysLeft < 0L -> "Overdue by ${-daysLeft}d"
    daysLeft == 0L -> "Due today"
    daysLeft <= SOON_DAYS -> "Due in ${daysLeft}d"
    else -> "In ${daysLeft}d"
}

private fun kmLeftText(kmLeft: Long, unit: DistanceUnit): String {
    val formatted = unit.formatDistance(kotlin.math.abs(kmLeft))
    return if (kmLeft < 0L) "Overdue by $formatted" else "$formatted left"
}

private fun reminderBadgeText(info: ReminderInfo, unit: DistanceUnit): String {
    val parts = buildList {
        info.daysLeft?.let { add(daysLeftText(it)) }
        info.kmLeft?.let { add(kmLeftText(it, unit)) }
    }
    return if (parts.isEmpty()) "Reminder set" else parts.joinToString(" · ")
}

private fun reminderBadgeColor(info: ReminderInfo, scheme: ColorScheme): Color {
    val overdue = (info.daysLeft != null && info.daysLeft < 0L) ||
        (info.kmLeft != null && info.kmLeft < 0L)
    if (overdue) return scheme.error
    val soon = (info.daysLeft != null && info.daysLeft <= SOON_DAYS) ||
        (info.kmLeft != null && info.kmLeft <= SOON_KM)
    return if (soon) scheme.tertiary else scheme.onSurfaceVariant
}

@Composable
private fun UpcomingRemindersCard(
    reminders: List<ReminderInfo>,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.CalendarMonth,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Upcoming reminders",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            reminders.forEach { info ->
                ReminderRow(info = info)
            }
        }
    }
}

@Composable
private fun ReminderRow(
    info: ReminderInfo,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val distUnit = LocalDistanceUnit.current
    val entry = info.entry
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    entry.category.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            info.daysLeft?.let { days ->
                Text(
                    daysLeftText(days),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        days < 0L -> scheme.error
                        days <= SOON_DAYS -> scheme.tertiary
                        else -> scheme.onSurfaceVariant
                    },
                )
            }
            info.kmLeft?.let { km ->
                Text(
                    kmLeftText(km, distUnit),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        km < 0L -> scheme.error
                        km <= SOON_KM -> scheme.tertiary
                        else -> scheme.onSurfaceVariant
                    },
                )
            }
        }
        val progressValue = info.dateProgress ?: info.mileageProgress
        if (progressValue != null) {
            val isOverdue = (info.daysLeft != null && info.daysLeft < 0L) ||
                (info.kmLeft != null && info.kmLeft < 0L)
            val isSoon = (info.daysLeft != null && info.daysLeft <= SOON_DAYS) ||
                (info.kmLeft != null && info.kmLeft <= SOON_KM)
            LinearProgressIndicator(
                progress = { progressValue },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = when {
                    isOverdue -> scheme.error
                    isSoon -> scheme.tertiary
                    else -> scheme.primary
                },
                trackColor = scheme.outlineVariant.copy(alpha = 0.4f),
            )
        }
    }
}

/**
 * Horizontally scrollable chip row with edge fades that appear only when there is
 * more content to scroll to, hinting that the row continues off-screen.
 * Fades are drawn on top of the row content (drawWithContent) because overlay
 * layout nodes cannot fill the height inside a lazy list item (unbounded max height).
 */
@Composable
private fun ScrollHintRow(
    fadeColor: Color,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scrollState = rememberScrollState()
    val fadeWidthPx = with(LocalDensity.current) { 24.dp.toPx() }
    Box(
        modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                if (scrollState.canScrollBackward) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(fadeColor, Color.Transparent),
                            startX = 0f,
                            endX = fadeWidthPx,
                        ),
                        topLeft = Offset.Zero,
                        size = Size(fadeWidthPx, size.height),
                    )
                }
                if (scrollState.canScrollForward) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, fadeColor),
                            startX = size.width - fadeWidthPx,
                            endX = size.width,
                        ),
                        topLeft = Offset(size.width - fadeWidthPx, 0f),
                        size = Size(fadeWidthPx, size.height),
                    )
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}
