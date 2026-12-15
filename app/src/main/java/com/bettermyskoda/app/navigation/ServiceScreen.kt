package com.bettermyskoda.app.navigation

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import com.bettermyskoda.core.ui.components.AppOutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bettermyskoda.core.common.formatEpochMs
import com.bettermyskoda.core.data.VehicleRepository
import com.bettermyskoda.core.ui.components.CardNote
import com.bettermyskoda.core.ui.components.Hairline
import com.bettermyskoda.core.ui.components.MicroLabel
import com.bettermyskoda.core.ui.theme.LocalDistanceUnit
import com.bettermyskoda.core.ui.components.ScrollToTopButton
import com.bettermyskoda.core.ui.components.Stat
import com.bettermyskoda.core.ui.components.StatStrip
import com.bettermyskoda.core.ui.components.StatusPill
import com.bettermyskoda.core.ui.components.StatusTone
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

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
    val accounts by repository.accounts.collectAsState(initial = emptyList())
    val selectedVin by repository.lastVehicleVin.collectAsState(initial = null)
    val cached by remember(selectedVin) {
        if (selectedVin != null) repository.cachedVehicle(selectedVin!!) else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)

    var allEntries by remember { mutableStateOf<List<ServiceEntry>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf<ServiceCategory?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        allEntries = ServiceLogStore.loadAll(context)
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

    val listState = rememberLazyListState()
    Scaffold(contentWindowInsets = WindowInsets.statusBars) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 16.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            MicroLabel("SERVICE & LOGBOOK")
                            Text(carLabel, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        }
                        if (vin != null) {
                            Button(onClick = { showAddSheet = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add")
                            }
                        }
                    }
                }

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
                                Stat("Spent", "${totalSpent.roundToInt()}", null),
                            ),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }

                    item(key = "filters") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("All") },
                            )
                            ServiceCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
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
                                onToggleResolved = if (entry.category == ServiceCategory.PROBLEM) {
                                    {
                                        val updated = allEntries.map {
                                            if (it.id == entry.id) it.copy(resolved = !it.resolved) else it
                                        }
                                        allEntries = updated
                                        scope.launch { ServiceLogStore.saveAll(context, updated) }
                                    }
                                } else null,
                                onDelete = {
                                    val updated = allEntries.filterNot { it.id == entry.id }
                                    allEntries = updated
                                    scope.launch { ServiceLogStore.saveAll(context, updated) }
                                },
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

    if (showAddSheet && vin != null) {
        AddServiceEntrySheet(
            vin = vin,
            defaultMileageKm = currentMileage,
            onDismiss = { showAddSheet = false },
            onSave = { entry ->
                showAddSheet = false
                val updated = listOf(entry) + allEntries
                allEntries = updated
                scope.launch { ServiceLogStore.saveAll(context, updated) }
            },
        )
    }
}

@Composable
private fun ServiceEntryCard(
    entry: ServiceEntry,
    onToggleResolved: (() -> Unit)?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isOpenProblem = entry.category == ServiceCategory.PROBLEM && !entry.resolved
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
                    imageVector = if (isOpenProblem) Icons.Default.Warning else Icons.Default.Build,
                    contentDescription = null,
                    tint = if (isOpenProblem) scheme.error else scheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val distUnit = LocalDistanceUnit.current
                    val meta = buildList {
                        add(formatEpochMs(entry.dateEpochMs, "d MMM yyyy"))
                        entry.mileageKm?.let { add(distUnit.formatDistance(it)) }
                        entry.cost?.let { add(String.format(Locale.ROOT, "%.0f", it)) }
                    }.joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                if (onToggleResolved != null) {
                    IconButton(onClick = onToggleResolved, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = if (entry.resolved) "Mark open" else "Mark resolved",
                            tint = if (entry.resolved) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete entry",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(entry.category.label, StatusTone.Neutral)
                if (entry.category == ServiceCategory.PROBLEM) {
                    StatusPill(
                        if (entry.resolved) "Resolved" else "Open",
                        if (entry.resolved) StatusTone.Active else StatusTone.Alert,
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

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("New logbook entry", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    label = { Text("Cost (optional)") },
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

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                                cost = cost.replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0.0 },
                                resolved = category != ServiceCategory.PROBLEM,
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
