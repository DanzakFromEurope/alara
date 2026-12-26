package com.alara.feature.vehicle

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import com.alara.core.ui.theme.AppIcons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WbCloudy
import android.content.Context
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import com.alara.core.ui.components.AppOutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import com.alara.core.model.RefuelEvent
import com.alara.core.model.refuelEvents
import com.alara.core.model.recentChargePowerKw
import java.util.Locale
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.alara.core.common.formatEpochMs
import com.alara.core.model.CachedVehicle
import com.alara.core.model.CapacityUnit
import com.alara.core.model.VehicleCapacity
import com.alara.core.model.VehiclePaint
import com.alara.core.model.VehicleCommand
import com.alara.core.model.VehicleOperation
import com.alara.core.model.VehicleError
import com.alara.core.model.DistanceUnit
import com.alara.core.model.VehicleSpec
import com.alara.core.ui.theme.LocalAppCurrency
import com.alara.core.ui.theme.LocalDistanceUnit
import com.alara.core.model.VehicleState
import com.alara.core.model.VinValidator
import com.alara.core.storage.ChargeLimitPreset
import com.alara.core.storage.SmartChargeScheduleConfig
import com.alara.core.storage.SmartChargeScheduleStore
import com.alara.core.storage.VirtualChargeLimitConfig
import com.alara.core.storage.VirtualChargeLimitStore
import com.alara.core.model.burnsFuel
import com.alara.core.model.dailyDistances
import com.alara.core.model.estimatedConsumptionPer100Km
import com.alara.core.model.distanceSince
import com.alara.core.model.resolveCapacity
import com.alara.core.ui.components.CardNote
import com.alara.core.ui.components.CarEntrance
import com.alara.core.ui.components.ChargingProgressGauge
import com.alara.core.ui.components.ClimateThermalVisual
import com.alara.core.ui.components.DrivingCarStage
import com.alara.core.ui.components.EnergyLevelBar
import com.alara.core.ui.components.Footnote
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.components.HeroPanel
import com.alara.core.ui.components.MicroLabel
import com.alara.core.ui.components.ScrollToTopButton
import com.alara.core.ui.components.Stat
import com.alara.core.ui.components.StatStrip
import com.alara.core.ui.components.StatusTone
import com.alara.core.ui.components.VehicleStatusDiagram
import com.alara.core.ui.components.sampledCarPaint
import kotlinx.coroutines.delay
import java.time.Instant
import kotlin.math.roundToInt
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VehicleScreen(
    vin: String,
    imageLoader: ImageLoader,
    viewModel: VehicleViewModel = viewModel(),
    exitRequested: Boolean = false,
    onExitAnimationFinished: () -> Unit = {},
    entrance: CarEntrance = CarEntrance.DriveIn,
    carCount: Int = 1,
    currentCarIndex: Int = 0,
    pendingWidgetAction: String? = null,
    onWidgetActionConsumed: () -> Unit = {},
    onSwipeNextCar: (() -> Unit)? = null,
    onSwipePreviousCar: (() -> Unit)? = null,
    onSchedulesChanged: () -> Unit = {},
) {
    val state = viewModel.state
    val vehicle = state.cached?.state
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var activeDialog by remember { mutableStateOf<CommandDialog?>(null) }
    var showSpecDialog by remember { mutableStateOf(false) }
    var showCarDetailsSheet by remember { mutableStateOf(false) }
    var showReorderActionsDialog by remember { mutableStateOf(false) }
    var refuelPromptEvent by remember { mutableStateOf<RefuelEvent?>(null) }
    var confirmStopCharging by remember { mutableStateOf(false) }
    LaunchedEffect(pendingWidgetAction) {
        when (pendingWidgetAction) {
            "stop_charge" -> {
                confirmStopCharging = true
                onWidgetActionConsumed()
            }
            "aux_heat" -> {
                activeDialog = CommandDialog.StartAuxiliaryHeating
                onWidgetActionConsumed()
            }
            "ventilate" -> {
                activeDialog = CommandDialog.StartAuxiliaryVentilation
                onWidgetActionConsumed()
            }
        }
    }
    var showManagePresetsDialog by remember { mutableStateOf(false) }

    fun dispatchCommand(command: VehicleCommand) {
        if (command is VehicleCommand.StopCharging) {
            confirmStopCharging = true
        } else {
            viewModel.sendCommand(command)
        }
    }
    // Lives above the LazyColumn so the drive-in is not replayed when the car stage is
    // disposed by scrolling down and then composed again on the way back up.
    var carDroveIn by remember { mutableStateOf(false) }
    // The API has no paint colour, so it is sampled off the render; null until the art is processed.
    val context = LocalContext.current
    // Virtual charge limit for cars without a native setChargingLimit — per-VIN config.
    var vclConfig by remember(vin) { mutableStateOf(VirtualChargeLimitStore.load(context, vin)) }

    fun updateVclConfig(updated: VirtualChargeLimitConfig) {
        vclConfig = updated
        VirtualChargeLimitStore.save(context, vin, updated)
    }

    var paint by remember(vehicle?.renderUrl) { mutableStateOf<VehiclePaint?>(null) }
    LaunchedEffect(vehicle?.renderUrl) {
        paint = sampledCarPaint(context, vehicle?.renderUrl)
    }

    // Prompt once when a newly finished refuel/recharge event appears in local history (within 24h).
    val isCurrentlyCharging = vehicle?.charging?.state?.equals("CHARGING", ignoreCase = true) == true
    // Charge limit support: native setChargingLimit (official) or stopCharging-based virtual limit.
    val operationNames = vehicle?.operations?.map { it.name }?.toSet().orEmpty()
    val supportsNativeLimit = "setChargingLimit" in operationNames &&
        vehicle?.charging?.targetSocInPercent != null
    val supportsVirtualLimit = "stopCharging" in operationNames && !supportsNativeLimit
    val supportsChargeLimit = supportsNativeLimit || supportsVirtualLimit
    LaunchedEffect(vin, vehicle != null, state.history.size, isCurrentlyCharging) {
        if (vehicle == null) return@LaunchedEffect
        val latest = state.history.refuelEvents(maxEvents = 1).firstOrNull() ?: return@LaunchedEffect
        if (latest.isElectric && isCurrentlyCharging) return@LaunchedEffect
        val isRecent = System.currentTimeMillis() - latest.ts < 24L * 60 * 60 * 1000
        if (!isRecent) return@LaunchedEffect
        val prefs = context.getSharedPreferences("refuel_prompts", Context.MODE_PRIVATE)
        val lastPrompted = prefs.getLong("last_$vin", 0L)
        if (latest.ts > lastPrompted) {
            prefs.edit().putLong("last_$vin", latest.ts).apply()
            refuelPromptEvent = latest
        }
    }

    // If the car stage is not currently composed (still loading or scrolled off-screen),
    // finish the exit immediately so tab switching never stalls.
    val carStageVisible = !(vehicle == null && state.isLoading) && listState.firstVisibleItemIndex == 0
    LaunchedEffect(exitRequested, carStageVisible) {
        if (exitRequested && !carStageVisible) {
            onExitAnimationFinished()
        }
    }

    LaunchedEffect(state.snackbar) {
        state.snackbar?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = 84.dp),
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (vehicle == null && state.isLoading) {
                // A cached car fills the page almost at once, so the spinner waits a beat rather
                // than flashing up and vanishing between two frames.
                var showSpinner by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    delay(120)
                    showSpinner = true
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AnimatedVisibility(
                        visible = showSpinner,
                        enter = fadeIn(tween(220)),
                        exit = fadeOut(tween(160)),
                    ) {
                        CircularProgressIndicator()
                    }
                }
                return@PullToRefreshBox
            }
            // Reached once the car is in hand. The page is rebuilt for every car, so this runs per
            // build and eases the content up under the loader instead of swapping it in.
            val appearance = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                appearance.animateTo(1f, tween(340, easing = LinearOutSlowInEasing))
            }
            val distUnit = LocalDistanceUnit.current
            val quickOrderPrefs = remember(context) {
                context.getSharedPreferences("quick_actions_order_v1", android.content.Context.MODE_PRIVATE)
            }
            var customActionOrder by remember(vin) {
                mutableStateOf(
                    quickOrderPrefs.getString(vin, null)
                        ?.split(",")
                        ?.filter { it.isNotBlank() }
                        .orEmpty(),
                )
            }
            val rawQuickActions = vehicle?.let { buildQuickActions(it) }.orEmpty()
            val quickActions = remember(rawQuickActions, customActionOrder) {
                if (customActionOrder.isEmpty()) {
                    rawQuickActions
                } else {
                    val rank = customActionOrder.withIndex().associate { it.value to it.index }
                    rawQuickActions.sortedBy { rank[it.slotId] ?: Int.MAX_VALUE }
                }
            }
            if (showReorderActionsDialog && quickActions.size > 1) {
                ReorderQuickActionsDialog(
                    actions = quickActions,
                    onDismiss = { showReorderActionsDialog = false },
                    onSave = { newOrder ->
                        customActionOrder = newOrder
                        quickOrderPrefs.edit().putString(vin, newOrder.joinToString(",")).apply()
                        showReorderActionsDialog = false
                    },
                    onReset = {
                        customActionOrder = emptyList()
                        quickOrderPrefs.edit().remove(vin).apply()
                        showReorderActionsDialog = false
                    },
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    // Only while easing in — once settled no layer sits between list and screen.
                    .then(
                        if (appearance.value < 1f) {
                            Modifier.graphicsLayer {
                                alpha = appearance.value
                                translationY = (1f - appearance.value) * 14.dp.toPx()
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentPadding = PaddingValues(top = 8.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    DrivingCarStage(
                        renderUrl = vehicle?.renderUrl,
                        imageLoader = imageLoader,
                        exitRequested = exitRequested,
                        onExitAnimationFinished = onExitAnimationFinished,
                        entrance = if (carDroveIn) CarEntrance.Parked else entrance,
                        onEntranceFinished = { carDroveIn = true },
                        carCount = carCount,
                        currentCarIndex = currentCarIndex,
                        onSwipeNextCar = onSwipeNextCar,
                        onSwipePreviousCar = onSwipePreviousCar,
                    )
                }
                val heroStats = heroStats(vehicle, distUnit)
                item {
                    VehicleHero(
                        vehicle = vehicle,
                        accountLabel = state.accountLabel,
                        stats = heroStats,
                        onShowDetails = if (vehicle != null) {
                            { showCarDetailsSheet = true }
                        } else {
                            null
                        },
                        chargeLimitTargetPercent = if (isCurrentlyCharging) {
                            when {
                                supportsNativeLimit -> vehicle?.charging?.targetSocInPercent
                                vclConfig.enabled && vclConfig.targetPercent < 100 -> vclConfig.targetPercent
                                else -> null
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (state.isReadOnly && vehicle != null) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    AppIcons.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "View-only shared car · remote controls disabled by owner",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else if (vehicle != null && quickActions.isNotEmpty()) {
                    item {
                        QuickActionsBar(
                            actions = quickActions,
                            pendingCommand = state.pendingCommand,
                            onCommand = ::dispatchCommand,
                            onRequestDialog = { activeDialog = it },
                            onLongPressReorder = {
                                if (quickActions.size > 1) showReorderActionsDialog = true
                            },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                item {
                    val errorColor = MaterialTheme.colorScheme.error
                    Column(
                        modifier = Modifier.padding(horizontal = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        state.quota?.let { quota ->
                            MicroLabel(
                                "API quota ${quota.remaining}/${quota.limit} per key · resets " +
                                    formatEpochMs(quota.resetAtEpochMs, "HH:mm"),
                            )
                        }
                        if (state.rateLimited) {
                            MicroLabel("Quota exhausted — showing cached data", color = errorColor)
                        }
                        state.error?.let { MicroLabel(it, color = errorColor) }
                    }
                }
                vehicle?.let { v ->
                    val modelHint = listOfNotNull(v.name, state.accountLabel).joinToString(" ")
                    val fuelCapacity = resolveCapacity(modelHint, state.spec.tankCapacityLitres, v.burnsFuel, trim = state.spec.trim, engine = state.spec.engine)
                    val evCapacity = resolveCapacity(modelHint, state.spec.tankCapacityLitres, burnsFuel = false, trim = state.spec.trim, engine = state.spec.engine)
                    v.status?.let { item { StatusSection(it) } }
                    v.fuelStatus?.let {
                        item { FuelSection(it, fuelCapacity, state.spec.energyPricePerUnit) }
                    }
                    v.charging?.let {
                        val canSetCurrent = !state.isReadOnly && v.operations.any { op -> op.name == "setChargingCurrent" }
                        val preferredOffPeakMode = if (state.isReadOnly) null else it.availableChargeModes?.firstOrNull { mode ->
                            mode.equals("PREFERRED_CHARGING_TIMES", ignoreCase = true) ||
                                mode.equals("HOME_STORAGE_CHARGING", ignoreCase = true)
                        }
                        val canSetMode = !state.isReadOnly && v.operations.any { op -> op.name == "setChargeMode" } &&
                            it.availableChargeModes?.isNotEmpty() == true
                        val supportsVirtualSchedule = !state.isReadOnly && preferredOffPeakMode == null &&
                            v.operations.any { op -> op.name == "startCharging" } &&
                            v.operations.any { op -> op.name == "stopCharging" }
                        item {
                            var chargeSchedConfig by remember(v.vin) {
                                mutableStateOf(SmartChargeScheduleStore.load(context, v.vin))
                            }
                            var showChargeSchedSheet by remember(v.vin) { mutableStateOf(false) }
                            ChargingSection(
                                it,
                                evCapacity,
                                state.spec.energyPricePerUnit,
                                state.history,
                                chargeLimitConfig = if (!state.isReadOnly && supportsChargeLimit) vclConfig else null,
                                supportsNativeLimit = supportsNativeLimit,
                                supportsVirtualLimit = supportsVirtualLimit,
                                canSetChargingCurrent = canSetCurrent,
                                canSetChargeMode = canSetMode,
                                nativeOffPeakModeName = preferredOffPeakMode,
                                supportsVirtualSchedule = supportsVirtualSchedule,
                                chargeScheduleConfig = chargeSchedConfig,
                                onChargeScheduleChange = { updated ->
                                    chargeSchedConfig = updated
                                    SmartChargeScheduleStore.save(context, v.vin, updated)
                                },
                                onEditChargeSchedule = { showChargeSchedSheet = true },
                                pendingCommand = state.pendingCommand,
                                onConfigChange = ::updateVclConfig,
                                onSendCommand = ::dispatchCommand,
                                onManagePresets = { showManagePresetsDialog = true },
                                onSetChargingCurrent = { activeDialog = CommandDialog.SetChargingCurrent },
                                onSetChargeMode = { activeDialog = CommandDialog.SetChargeMode },
                            )
                            if (showChargeSchedSheet) {
                                SmartChargeScheduleSheet(
                                    config = chargeSchedConfig,
                                    onDismiss = { showChargeSchedSheet = false },
                                    onSave = { updated ->
                                        chargeSchedConfig = updated
                                        SmartChargeScheduleStore.save(context, v.vin, updated)
                                        showChargeSchedSheet = false
                                    },
                                )
                            }
                        }
                    }
                    v.airConditioning?.let { item { AcSection(it, state.outsideTemperatureCelsius) } }
                    v.auxiliaryHeating?.let { item { AuxHeatingSection(it, state.outsideTemperatureCelsius) } }
                    // Scheduled climate runs need a start command this car supports without an
                    // S-PIN — the background worker cannot prompt for one.
                    val supportsScheduledAc = !state.isReadOnly && v.operations.any { it.name == "startAirConditioning" }
                    val supportsScheduledAux = !state.isReadOnly && v.operations.any { it.name == "startAuxiliaryHeating" && !it.requiresSpin }
                    if (supportsScheduledAc || supportsScheduledAux) {
                        item {
                            SmartClimateSection(
                                vin = v.vin,
                                supportsAirConditioning = supportsScheduledAc,
                                supportsAuxiliaryHeating = supportsScheduledAux,
                                hasChargingSection = v.charging != null,
                                onSchedulesChanged = onSchedulesChanged,
                            )
                        }
                    }
                    v.activeVentilation?.let { item { VentilationSection(it) } }
                    item {
                        DrivingDataSection(
                            history = state.history,
                            capacity = fuelCapacity,
                        )
                    }
                    v.chargingProfiles?.let {
                        item {
                            ProfilesSection(
                                p = it,
                                canEdit = v.operations.any { op -> op.name == "updateChargingProfile" },
                                onEditProfile = { id, name -> activeDialog = CommandDialog.SetProfileTarget(id, name) },
                            )
                        }
                    }
                    // Hide commands that are either unsupported by this car's data or already
                    // controlled by the top QuickActionsBar / inline ProfilesSection.
                    val quickOpNames = quickActions.map { it.opName }.toSet()
                    val coveredByQuickActions = buildSet {
                        if ("startAirConditioning" in quickOpNames || "stopAirConditioning" in quickOpNames) {
                            add("startAirConditioning"); add("stopAirConditioning")
                        }
                        if ("startAuxiliaryHeating" in quickOpNames || "stopAuxiliaryHeating" in quickOpNames) {
                            add("startAuxiliaryHeating"); add("stopAuxiliaryHeating")
                        }
                        if ("startActiveVentilation" in quickOpNames || "stopActiveVentilation" in quickOpNames) {
                            add("startActiveVentilation"); add("stopActiveVentilation")
                        }
                        if ("startCharging" in quickOpNames || "stopCharging" in quickOpNames) {
                            add("startCharging"); add("stopCharging")
                        }
                        if ("setChargingLimit" in quickOpNames || supportsNativeLimit) {
                            add("setChargingLimit")
                        }
                        if (v.charging != null) {
                            add("setChargingCurrent")
                            add("setChargeMode")
                        }
                        if (v.chargingProfiles != null) {
                            add("updateChargingProfile")
                        }
                    }
                    val supportedExtraOps = setOf(
                        "startCharging", "stopCharging", "setChargingCurrent", "setChargingLimit",
                        "setChargeMode", "startAirConditioning", "stopAirConditioning",
                        "startAuxiliaryHeating", "stopAuxiliaryHeating",
                        "startActiveVentilation", "stopActiveVentilation",
                    )
                    val commands = v.operations.filter { op ->
                        if (op.name in coveredByQuickActions) return@filter false
                        if (op.name !in supportedExtraOps) return@filter false
                        when (op.name) {
                            "setChargeMode" -> v.charging?.availableChargeModes?.isNotEmpty() == true
                            "setChargingLimit" -> v.charging?.targetSocInPercent != null
                            else -> true
                        }
                    }
                    v.odometer?.let { item { OdometerSection(it) } }
                    if (!state.isReadOnly && commands.isNotEmpty()) {
                        item {
                            OperationsSection(
                                ops = commands,
                                pendingCommand = state.pendingCommand,
                                onCommand = ::dispatchCommand,
                                onRequestDialog = { activeDialog = it },
                                onUnsupported = { op ->
                                    viewModel.showMessage("'$op' isn't supported by Alara yet")
                                },
                            )
                        }
                    }
                    if (v.apiErrors.isNotEmpty()) {
                        item { ApiErrorsSection(v.apiErrors) }
                    }
                    item {
                        Text(
                            "Fetched ${formatDateTime(v.fetchedAtEpochMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
            ScrollToTopButton(
                listState = listState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (showCarDetailsSheet && vehicle != null) {
            CarDetailsBottomSheet(
                v = vehicle,
                spec = state.spec,
                history = state.history,
                paint = paint,
                onDismiss = { showCarDetailsSheet = false },
                onEditSpec = {
                    showCarDetailsSheet = false
                    showSpecDialog = true
                },
            )
        }
        if (confirmStopCharging) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmStopCharging = false },
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Stop charging?") },
                text = { Text("This will stop the active charging session on your car.") },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            confirmStopCharging = false
                            viewModel.sendCommand(VehicleCommand.StopCharging)
                        },
                    ) { Text("Stop charge") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        onClick = { confirmStopCharging = false },
                    ) { Text("Cancel") }
                },
            )
        }
        if (showManagePresetsDialog) {
            ManageChargeLimitPresetsDialog(
                config = vclConfig,
                onConfigChange = ::updateVclConfig,
                onDismiss = { showManagePresetsDialog = false },
            )
        }
        refuelPromptEvent?.let { event ->
            val homeCurrency = LocalAppCurrency.current
            val modelHint = listOfNotNull(vehicle?.name, state.accountLabel).joinToString(" ")
            val capacity = resolveCapacity(
                modelHint,
                state.spec.tankCapacityLitres,
                burnsFuel = !event.isElectric,
                trim = state.spec.trim,
                engine = state.spec.engine,
            )
            val estimatedUnits = capacity?.value?.let { it * (event.deltaPercent / 100.0) }
            RefuelPricePromptDialog(
                event = event,
                currentPrice = state.spec.energyPricePerUnit,
                estimatedUnits = estimatedUnits,
                currencySymbol = homeCurrency.symbol,
                onDismiss = { refuelPromptEvent = null },
                onSave = { price, actualUnits ->
                    refuelPromptEvent = null
                    // Save price (and optional charger-reported kWh/l) to this specific session in session_costs_v1.
                    val prefs = context.getSharedPreferences("session_costs_v1", Context.MODE_PRIVATE)
                    val root = runCatching {
                        org.json.JSONObject(prefs.getString(vin, null) ?: "{}")
                    }.getOrElse { org.json.JSONObject() }
                    root.put(
                        event.sessionKey,
                        org.json.JSONObject().apply {
                            put("pricePerUnit", price)
                            put("currencyCode", homeCurrency.code)
                            put("homeCurrencyCode", homeCurrency.code)
                            put("rateToHome", 1.0)
                            if (actualUnits != null) put("actualUnits", actualUnits)
                        },
                    )
                    prefs.edit().putString(vin, root.toString()).apply()
                },
            )
        }
        if (showSpecDialog) {
            val decodedYear = vehicle?.vin?.let { VinValidator.decode(it)?.modelYear }
            SpecDialog(
                spec = state.spec,
                modelName = vehicle?.name,
                modelYear = decodedYear,
                burnsFuel = vehicle?.burnsFuel ?: true,
                defaultCapacity = resolveCapacity(
                    listOfNotNull(vehicle?.name, state.accountLabel).joinToString(" "),
                    null,
                    vehicle?.burnsFuel ?: true,
                    trim = state.spec.trim,
                    engine = state.spec.engine,
                ),
                detectedColour = paint?.name,
                onDismiss = { showSpecDialog = false },
                onSave = {
                    showSpecDialog = false
                    viewModel.saveSpec(it)
                },
            )
        }
        CommandDialogHost(
            dialog = activeDialog,
            vehicle = vehicle,
            operation = { name -> vehicle?.operations?.find { it.name == name } },
            outsideCelsius = state.outsideTemperatureCelsius,
            onDismiss = { activeDialog = null },
            onCommand = { command ->
                activeDialog = null
                viewModel.sendCommand(command)
            },
        )
    }
}

@Composable
private fun VehicleHero(
    vehicle: VehicleState?,
    accountLabel: String?,
    stats: List<Stat>,
    onShowDetails: (() -> Unit)?,
    chargeLimitTargetPercent: Int? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val lockedRaw = vehicle?.status?.overall?.get("locked")?.uppercase()
    val lockState = when (lockedRaw) {
        "YES" -> "Locked" to false
        "NO" -> "Unlocked" to true
        else -> null
    }
    val charging = vehicle?.charging
    val isCharging = charging?.state.equals("CHARGING", ignoreCase = true)
    val pulseTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "chargePulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1200),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    androidx.compose.material3.Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    val userLabel = accountLabel?.takeIf { it.isNotBlank() }
                    val modelName = vehicle?.name?.takeIf { it.isNotBlank() }
                    val eyebrow = if (userLabel != null && modelName != null && !modelName.equals(userLabel, ignoreCase = true)) {
                        modelName
                    } else {
                        null
                    }
                    eyebrow?.let { sub ->
                        Text(
                            text = sub.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = userLabel ?: modelName ?: vehicle?.vin ?: "My Car",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = scheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                lockState?.let { (label, isAlert) ->
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = if (isAlert) scheme.errorContainer else scheme.surface.copy(alpha = 0.65f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (isAlert) AppIcons.LockOpen else AppIcons.Lock,
                                contentDescription = null,
                                tint = if (isAlert) scheme.onErrorContainer else scheme.onPrimaryContainer,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                color = if (isAlert) scheme.onErrorContainer else scheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                if (onShowDetails != null) {
                    IconButton(
                        onClick = onShowDetails,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.Info,
                            contentDescription = "Car details",
                            tint = scheme.onPrimaryContainer.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (stats.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.HorizontalDivider(
                    color = scheme.onPrimaryContainer.copy(alpha = 0.14f),
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    stats.forEach { stat ->
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = stat.value,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    color = scheme.onPrimaryContainer,
                                    maxLines = 1,
                                )
                                stat.unit?.let { u ->
                                    Text(
                                        text = u,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                                        modifier = Modifier.padding(start = 3.dp, bottom = 2.dp),
                                        maxLines = 1,
                                    )
                                }
                            }
                            Text(
                                text = stat.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (isCharging && charging != null) {
                Spacer(Modifier.height(14.dp))
                androidx.compose.material3.Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = scheme.surface.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.BatteryChargingFull,
                                contentDescription = "Charging",
                                tint = scheme.primary.copy(alpha = pulseAlpha),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = buildString {
                                    append("Charging")
                                    charging.chargePowerInKw?.takeIf { it > 0.1 }?.let { kw ->
                                        append(" · ${String.format(java.util.Locale.ROOT, "%.1f", kw)} kW")
                                    }
                                    chargeLimitTargetPercent?.let { append(" · target $it%") }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                color = scheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.weight(1f))
                            charging.remainingTimeToFullInMinutes?.takeIf { it > 0 }?.let { mins ->
                                val h = mins / 60
                                val m = mins % 60
                                val etaText = if (h > 0) "${h}h ${m}m left" else "${m}m left"
                                Text(
                                    text = etaText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                                )
                            }
                        }
                        val socPct = (charging.batterySocInPercent ?: 0).coerceIn(0, 100) / 100f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(scheme.onPrimaryContainer.copy(alpha = 0.16f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(socPct.coerceAtLeast(0.03f))
                                    .height(6.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(scheme.primary.copy(alpha = 0.75f + 0.25f * pulseAlpha)),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Locked / doors / windows as status pills, skipping states the car does not report. */
private fun heroPills(vehicle: VehicleState?): List<Pair<String, StatusTone>> {
    val overall = vehicle?.status?.overall ?: return emptyList()
    val locked = when (overall["locked"]?.uppercase()) {
        "YES" -> "Locked" to StatusTone.Active
        "NO" -> "Unlocked" to StatusTone.Alert
        else -> null
    }
    val doors = when (overall["doors"]?.uppercase()) {
        "CLOSED" -> "Doors closed" to StatusTone.Active
        "OPEN" -> "Doors open" to StatusTone.Alert
        else -> null
    }
    val windows = when (overall["windows"]?.uppercase()) {
        "CLOSED" -> "Windows closed" to StatusTone.Active
        "OPEN" -> "Windows open" to StatusTone.Alert
        else -> null
    }
    return listOfNotNull(locked, doors, windows)
}

/** Range + energy level(s): 2 tiles for BEV/ICE, 3 tiles (Range · Battery · Fuel) for PHEV. */
private fun heroStats(vehicle: VehicleState?, distUnit: DistanceUnit): List<Stat> {
    val out = mutableListOf<Stat>()
    val rangeKm = vehicle?.fuelStatus?.totalRangeInKm
        ?: vehicle?.charging?.batteryRangeInMeters?.let { it / 1000.0 }
    rangeKm?.let { out += Stat("Range", "${distUnit.convert(it).roundToInt()}", distUnit.shortUnit) }

    val engines = listOfNotNull(
        vehicle?.fuelStatus?.primaryEngine,
        vehicle?.fuelStatus?.secondaryEngine,
    )
    val electricEngine = engines.firstOrNull { it.engineType == "ELECTRIC" }
    val fuelEngine = engines.firstOrNull { it.engineType != "ELECTRIC" }

    val batteryPct = electricEngine?.stateOfChargeInPercent
        ?: vehicle?.charging?.batterySocInPercent?.toDouble()
    val fuelPct = fuelEngine?.fuelLevelInPercent

    batteryPct?.let { out += Stat("Battery", "${it.roundToInt()}", "%") }
    fuelPct?.let { out += Stat("Fuel", "${it.roundToInt()}", "%") }
    return out
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    capturedAtEpochMs: Long?,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(18.dp), tint = scheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (capturedAtEpochMs == null) {
                    action?.invoke()
                } else {
                    MicroLabel(formatDateTime(capturedAtEpochMs).takeLast(5))
                    action?.invoke()
                }
            }
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun KV(label: String, value: String?) {
    if (value == null) return
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
    }
}

/** Like [KV], with a paint chip in front of a colour sampled or matched from the render. */
@Composable
private fun KVColour(label: String, value: String?, swatch: Int?) {
    if (value == null) return
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (swatch != null) {
                Box(
                    Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(Color(swatch or 0xFF000000.toInt()))
                        .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f), CircleShape),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/**
 * "38% SoC · 210 km" for electric engines, "38% fuel · 210 km" for combustion ones.
 * The API fills both fields on some cars, so pick by engineType, not by what's non-null.
 * [includeRange] is false for single-engine cars, where the range is already shown as
 * "Total range" above — hybrids keep it per engine.
 */
private fun engineSummary(e: com.alara.core.model.EngineRange, includeRange: Boolean): String? {
    val isElectric = e.engineType == "ELECTRIC"
    val pct = if (isElectric) e.stateOfChargeInPercent else e.fuelLevelInPercent
    val label = if (isElectric) "SoC" else "fuel"
    return buildString {
        pct?.let { append("${it.toInt()}% $label") }
        if (pct == null) {
            val other = if (isElectric) e.fuelLevelInPercent else e.stateOfChargeInPercent
            other?.let { append("${it.toInt()}%") }
        }
        if (includeRange) e.remainingRangeInKm?.let { append(" · ${it.toInt()} km") }
    }.trim().ifEmpty { null }
}

/** Enum-ish API value (YES, CONNECT_CABLE, startCharging...) -> readable text. */
private fun pretty(raw: String): String = when (raw) {
    "YES" -> "Yes"
    "NO" -> "No"
    "UNSUPPORTED" -> "Unsupported"
    else -> raw.split('_').joinToString(" ") { word ->
        word.lowercase().replaceFirstChar { it.uppercaseChar() }
    }
}

@Composable
private fun KVEnum(label: String, value: String?) = KV(label, value?.let { pretty(it) })

@Composable
private fun StatusSection(s: com.alara.core.model.StatusSection) {
    var expanded by remember { mutableStateOf(false) }
    SectionCard(
        title = "Vehicle status",
        icon = AppIcons.DirectionsCar,
        capturedAtEpochMs = s.capturedAtEpochMs,
        action = {
            IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(28.dp)) {
                Icon(
                    if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                    contentDescription = if (expanded) "Hide details" else "Show details",
                    modifier = Modifier.size(18.dp),
                )
            }
        },
    ) {
        VehicleStatusDiagram(status = s)
        if (expanded) {
            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(8.dp))
            KVEnum("Doors locked", s.overall["doorsLocked"])
            KVEnum("Locked", s.overall["locked"])
            KVEnum("Lock status", s.overall["reliableLockStatus"])
            KVEnum("Doors", s.overall["doors"])
            KVEnum("Windows", s.overall["windows"])
            KVEnum("Lights", s.overall["lights"])
            KVEnum("Sunroof", s.detail["sunroof"])
            KVEnum("Trunk", s.detail["trunk"])
            KVEnum("Bonnet", s.detail["bonnet"])
        }
    }
}

@Composable
private fun OdometerSection(o: com.alara.core.model.OdometerSection) {
    SectionCard("Odometer", AppIcons.Speed, o.capturedAtEpochMs) {
        val distUnit = LocalDistanceUnit.current
        KV("Mileage", o.mileageInKm?.let { distUnit.formatDistance(it) })
    }
}

@Composable
private fun FuelSection(
    f: com.alara.core.model.FuelSection,
    capacity: VehicleCapacity?,
    energyPricePerUnit: Double?,
) {
    SectionCard("Range & energy", AppIcons.LocalGasStation, f.capturedAtEpochMs) {
        val primary = f.primaryEngine
        val secondary = f.secondaryEngine
        val engines = listOfNotNull(primary, secondary)
        var renderedBar = false
        engines.forEachIndexed { idx, e ->
            val isElectric = e.engineType == "ELECTRIC"
            val pct = (if (isElectric) e.stateOfChargeInPercent else e.fuelLevelInPercent)
                ?: (if (isElectric) e.fuelLevelInPercent else e.stateOfChargeInPercent)
            if (pct != null) {
                if (renderedBar) Spacer(Modifier.height(12.dp))
                renderedBar = true
                EnergyLevelBar(
                    label = pretty(e.engineType ?: if (isElectric) "Battery" else "Fuel"),
                    percent = pct,
                    rangeKm = e.remainingRangeInKm ?: if (engines.size == 1) f.totalRangeInKm else null,
                )
            }
        }
        f.adBlueRangeInKm?.let { adBlueKm ->
            if (renderedBar) Spacer(Modifier.height(12.dp))
            renderedBar = true
            // Typical Škoda AdBlue tank yields ~12,000 km; clamp to 0..100% for the visual bar.
            val adBluePct = (adBlueKm / 12_000.0 * 100.0).coerceIn(0.0, 100.0)
            EnergyLevelBar(
                label = "AdBlue",
                percent = adBluePct,
                rangeKm = adBlueKm,
            )
        }
        val fuelPct = engines.firstOrNull { it.engineType != "ELECTRIC" }?.fuelLevelInPercent
        val fillUpEstimate = if (capacity != null && capacity.unit == CapacityUnit.Litres && fuelPct != null && fuelPct < 98.0) {
            val litres = (100.0 - fuelPct) / 100.0 * capacity.value
            val costStr = energyPricePerUnit?.let { " · ~${String.format(Locale.ROOT, "%.0f", litres * it)}" } ?: ""
            "~${String.format(Locale.ROOT, "%.1f", litres)} L$costStr"
        } else {
            null
        }
        val hasFooter = ((!renderedBar || engines.size > 1) && f.totalRangeInKm != null) || fillUpEstimate != null
        if (renderedBar && hasFooter) {
            Spacer(Modifier.height(10.dp))
        }
        if (!renderedBar || engines.size > 1) {
            val distUnit = LocalDistanceUnit.current
            KV("Total range", f.totalRangeInKm?.let { distUnit.formatDistance(it) })
        }
        KV("To full tank", fillUpEstimate)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChargingSection(
    c: com.alara.core.model.ChargingSection,
    capacity: VehicleCapacity?,
    energyPricePerUnit: Double?,
    history: List<com.alara.core.model.VehicleSnapshot>,
    chargeLimitConfig: VirtualChargeLimitConfig? = null,
    supportsNativeLimit: Boolean = false,
    supportsVirtualLimit: Boolean = false,
    canSetChargingCurrent: Boolean = false,
    canSetChargeMode: Boolean = false,
    nativeOffPeakModeName: String? = null,
    supportsVirtualSchedule: Boolean = false,
    chargeScheduleConfig: SmartChargeScheduleConfig = SmartChargeScheduleConfig(),
    onChargeScheduleChange: (SmartChargeScheduleConfig) -> Unit = {},
    onEditChargeSchedule: () -> Unit = {},
    pendingCommand: VehicleCommand? = null,
    onConfigChange: (VirtualChargeLimitConfig) -> Unit = {},
    onSendCommand: (VehicleCommand) -> Unit = {},
    onManagePresets: () -> Unit = {},
    onSetChargingCurrent: () -> Unit = {},
    onSetChargeMode: () -> Unit = {},
) {
    SectionCard("Charging", AppIcons.EvStation, c.capturedAtEpochMs) {
        ChargingProgressGauge(charging = c)
        Spacer(Modifier.height(10.dp))
        val currentSoc = c.batterySocInPercent
        val targetSoc = c.targetSocInPercent ?: 100
        val homeCurrency = LocalAppCurrency.current
        if (currentSoc != null && capacity != null && capacity.unit == CapacityUnit.KWh && targetSoc > currentSoc) {
            val kwhNeeded = (targetSoc - currentSoc) / 100.0 * capacity.value
            val costStr = energyPricePerUnit?.let { " · ~${homeCurrency.format(kwhNeeded * it, 0)}" } ?: ""
            KV("To $targetSoc%", "~${String.format(Locale.ROOT, "%.1f", kwhNeeded)} kWh$costStr")
        }
        Hairline()
        Spacer(Modifier.height(8.dp))
        val isCharging = c.state?.equals("CHARGING", ignoreCase = true) == true
        val distUnit = LocalDistanceUnit.current
        val capacityKwh = capacity?.takeIf { it.unit == CapacityUnit.KWh }?.value
        val kwhToTarget = if (currentSoc != null && capacityKwh != null && targetSoc > currentSoc) {
            (targetSoc - currentSoc) / 100.0 * capacityKwh
        } else null
        // Measured from our own snapshots first: a car that reports nothing still gets a figure
        // once we have watched its battery level climb for a few polls.
        val slopePowerKw = remember(history.size, capacityKwh, isCharging) {
            if (!isCharging) {
                null
            } else {
                history.recentChargePowerKw(
                    capacityKwh = capacityKwh,
                    windowMs = SLOPE_WINDOW_MS,
                    nowMs = System.currentTimeMillis(),
                )
            }
        }
        val estimatedPowerKw = if (c.chargePowerInKw == null && isCharging && kwhToTarget != null) {
            c.remainingTimeToFullInMinutes?.takeIf { it > 0 }?.let { mins ->
                (kwhToTarget / (mins / 60.0)).takeIf { it in 0.5..350.0 }
            }
        } else null
        val reportedPowerKw = c.chargePowerInKw?.takeIf { it > 0.0 }
        when {
            reportedPowerKw != null -> KV("Power", String.format(Locale.ROOT, "%.1f kW", reportedPowerKw))
            slopePowerKw != null -> KV("Power (est.)", "~${String.format(Locale.ROOT, "%.1f", slopePowerKw)} kW")
            estimatedPowerKw != null -> KV("Power (est.)", "~${String.format(Locale.ROOT, "%.1f", estimatedPowerKw)} kW")
            // Idle car: keep showing the reported figure, usually 0.
            c.chargePowerInKw != null -> KV("Power", String.format(Locale.ROOT, "%.1f kW", c.chargePowerInKw))
        }
        KV("Rate", c.chargingRateInKmPerHour?.takeIf { isCharging }?.let { distUnit.formatRate(it) })
        if (isCharging) {
            val now = System.currentTimeMillis()
            val etaMs = c.remainingTimeToFullInMinutes?.takeIf { it > 0 }?.let { mins ->
                (c.capturedAtEpochMs ?: now) + mins * 60_000L
            }?.takeIf { it > now }
                ?: c.fullyChargedAtEpochMs?.takeIf { it > now }
            KV("Full in", c.remainingTimeToFullInMinutes?.takeIf { it > 0 }?.let { "${it / 60}h ${it % 60}m" })
            KV("Fully charged at", etaMs?.let { formatDateTime(it) })
        }
        KVEnum("Plug", c.plugConnectionState)
        KVEnum("Plug lock", c.plugLockState)
        KVEnum("Charge type", c.chargeType)
        KV("Error", c.chargingErrorReason)
        KV("Target SoC", c.targetSocInPercent?.let { "$it%" })
        KV("Battery care target", c.batteryCareTargetInPercent?.let { "$it%" })
        KVEnum("Charge mode", c.preferredChargeMode)
        KV("Max current (AC)", c.maxChargeCurrentAcAmpere?.let { "$it A" } ?: c.maxChargeCurrentAc?.let { pretty(it) })
        KV("At saved location", c.isVehicleInSavedLocation?.let { if (it) "Yes" else "No" })
        if (canSetChargingCurrent || canSetChargeMode) {
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (canSetChargingCurrent) {
                    val currentLabel = c.maxChargeCurrentAcAmpere?.let { "$it A" }
                        ?: c.maxChargeCurrentAc?.let { pretty(it) }
                    AssistChip(
                        onClick = onSetChargingCurrent,
                        enabled = pendingCommand == null,
                        label = {
                            if (pendingCommand is VehicleCommand.SetChargingCurrent) {
                                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    if (currentLabel != null) "AC current · $currentLabel" else "Set AC current",
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        },
                    )
                }
                if (canSetChargeMode) {
                    val modeLabel = c.preferredChargeMode?.let { pretty(it) }
                    AssistChip(
                        onClick = onSetChargeMode,
                        enabled = pendingCommand == null,
                        label = {
                            if (pendingCommand is VehicleCommand.SetChargeMode) {
                                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    if (modeLabel != null) "Mode · $modeLabel" else "Set charge mode",
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        },
                    )
                }
            }
        }
        if (chargeLimitConfig != null) {
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))
            ChargeLimitSection(
                config = chargeLimitConfig,
                nativeTargetPercent = c.targetSocInPercent,
                supportsNativeLimit = supportsNativeLimit,
                supportsVirtualLimit = supportsVirtualLimit,
                pendingCommand = pendingCommand,
                onConfigChange = onConfigChange,
                onSendCommand = onSendCommand,
                onManagePresets = onManagePresets,
            )
        }
        if (nativeOffPeakModeName != null || supportsVirtualSchedule) {
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))
            ChargeScheduleSection(
                currentNativeMode = c.preferredChargeMode,
                nativeOffPeakModeName = nativeOffPeakModeName,
                config = chargeScheduleConfig,
                pendingCommand = pendingCommand,
                onConfigChange = onChargeScheduleChange,
                onSendCommand = onSendCommand,
                onEditWindow = onEditChargeSchedule,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChargeScheduleSection(
    currentNativeMode: String?,
    nativeOffPeakModeName: String?,
    config: SmartChargeScheduleConfig,
    pendingCommand: VehicleCommand?,
    onConfigChange: (SmartChargeScheduleConfig) -> Unit,
    onSendCommand: (VehicleCommand) -> Unit,
    onEditWindow: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isNative = nativeOffPeakModeName != null
    val isOffPeakActive = if (isNative) {
        currentNativeMode != null && !currentNativeMode.equals("MANUAL", ignoreCase = true)
    } else {
        config.offPeakOnly
    }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Charge schedule",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (isNative) {
                        if (isOffPeakActive) "Off-peak · car timer" else "Immediate when plugged in"
                    } else {
                        if (isOffPeakActive) {
                            "Off-peak · ${config.windowLabel()}${if (config.homeOnly) " · Home" else ""}"
                        } else {
                            "Immediate when plugged in"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (!isNative) {
                IconButton(onClick = onEditWindow) {
                    Icon(
                        AppIcons.Edit,
                        contentDescription = "Edit off-peak hours",
                        modifier = Modifier.size(18.dp),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilterChip(
                selected = !isOffPeakActive,
                onClick = {
                    if (!isOffPeakActive) return@FilterChip
                    if (isNative) {
                        onSendCommand(VehicleCommand.SetChargeMode("MANUAL"))
                    } else {
                        onConfigChange(config.copy(offPeakOnly = false))
                    }
                },
                enabled = pendingCommand == null,
                label = { Text("Immediate") },
            )
            FilterChip(
                selected = isOffPeakActive,
                onClick = {
                    if (isOffPeakActive) return@FilterChip
                    if (isNative && nativeOffPeakModeName != null) {
                        onSendCommand(VehicleCommand.SetChargeMode(nativeOffPeakModeName))
                    } else {
                        onConfigChange(config.copy(offPeakOnly = true))
                    }
                },
                enabled = pendingCommand == null,
                label = { Text("Off-peak only") },
            )
        }
        if (!isNative && isOffPeakActive) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Managed by Alara — pauses charging outside off-peak hours and resumes when off-peak starts.",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartChargeScheduleSheet(
    config: SmartChargeScheduleConfig,
    onDismiss: () -> Unit,
    onSave: (SmartChargeScheduleConfig) -> Unit,
) {
    var startHour by remember { mutableStateOf(config.startHour) }
    var endHour by remember { mutableStateOf(config.endHour) }
    var allDayWeekends by remember { mutableStateOf(config.allDayWeekends) }
    var homeOnly by remember { mutableStateOf(config.homeOnly) }
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Off-peak charging window",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Hairline()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Start hour", style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { startHour = (startHour + 23) % 24 }) { Text("−") }
                    Text(
                        "%02d:00".format(startHour),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = { startHour = (startHour + 1) % 24 }) { Text("+") }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("End hour", style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { endHour = (endHour + 23) % 24 }) { Text("−") }
                    Text(
                        "%02d:00".format(endHour),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = { endHour = (endHour + 1) % 24 }) { Text("+") }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("All-day weekends", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Allow charging any time on Saturday & Sunday",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Switch(checked = allDayWeekends, onCheckedChange = { allDayWeekends = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Home / Saved places only", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Never pause charging at public chargers away from saved places",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Switch(checked = homeOnly, onCheckedChange = { homeOnly = it })
            }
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
                            config.copy(
                                startHour = startHour,
                                endHour = endHour,
                                allDayWeekends = allDayWeekends,
                                homeOnly = homeOnly,
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}

/**
 * Unified charge limit UI for both native (setChargingLimit) and virtual (stopCharging)
 * cars. Named presets are shared via [VirtualChargeLimitConfig]; on native cars tapping
 * a preset also dispatches SetChargingLimit, on virtual cars it arms the sync worker.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChargeLimitSection(
    config: VirtualChargeLimitConfig,
    nativeTargetPercent: Int?,
    supportsNativeLimit: Boolean,
    supportsVirtualLimit: Boolean,
    pendingCommand: VehicleCommand?,
    onConfigChange: (VirtualChargeLimitConfig) -> Unit,
    onSendCommand: (VehicleCommand) -> Unit,
    onManagePresets: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val activeTarget = if (supportsNativeLimit) {
        nativeTargetPercent
    } else if (config.enabled) {
        config.targetPercent
    } else {
        null
    }
    var pendingNativeTarget by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(nativeTargetPercent, pendingNativeTarget) {
        val target = pendingNativeTarget ?: return@LaunchedEffect
        if (nativeTargetPercent == target) {
            pendingNativeTarget = null
        } else {
            kotlinx.coroutines.delay(15_000L)
            if (pendingNativeTarget == target) pendingNativeTarget = null
        }
    }
    // Header row: title + active target % (unified for native and virtual cars).
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "Charge limit",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                activeTarget?.let { "Target $it%" } ?: "Off",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    // One-tap preset chips + manage chip.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        config.presets.forEach { preset ->
            val isActive = if (supportsNativeLimit) {
                nativeTargetPercent == preset.targetPercent
            } else {
                config.enabled && config.activePresetId == preset.id
            }
            val isPending = (pendingCommand is VehicleCommand.SetChargingLimit &&
                pendingCommand.targetSocInPercent == preset.targetPercent) ||
                (supportsNativeLimit && pendingNativeTarget == preset.targetPercent && nativeTargetPercent != preset.targetPercent)
            FilterChip(
                selected = isActive,
                enabled = pendingCommand == null && pendingNativeTarget == null,
                border = if (isPending) {
                    BorderStroke(1.5.dp, scheme.primary)
                } else {
                    androidx.compose.material3.FilterChipDefaults.filterChipBorder(
                        enabled = pendingCommand == null && pendingNativeTarget == null,
                        selected = isActive,
                    )
                },
                onClick = {
                    if (isActive || isPending) return@FilterChip
                    if (supportsNativeLimit) {
                        pendingNativeTarget = preset.targetPercent
                        onConfigChange(config.copy(
                            activePresetId = preset.id,
                            targetPercent = preset.targetPercent,
                        ))
                        onSendCommand(VehicleCommand.SetChargingLimit(preset.targetPercent))
                    } else {
                        onConfigChange(config.copy(
                            activePresetId = preset.id,
                            targetPercent = preset.targetPercent,
                            enabled = preset.targetPercent < 100,
                        ))
                    }
                },
                leadingIcon = if (isPending) {
                    { CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = scheme.primary) }
                } else {
                    null
                },
                label = {
                    Text(
                        "${preset.name} · ${preset.targetPercent}%",
                        color = if (isPending) scheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
                    )
                },
            )
        }
        val showOffChip = supportsVirtualLimit || config.presets.none { it.targetPercent == 100 }
        if (showOffChip) {
            val isOffActive = if (supportsNativeLimit) {
                nativeTargetPercent == 100
            } else {
                !config.enabled
            }
            val isOffPending = supportsNativeLimit && (
                (pendingCommand is VehicleCommand.SetChargingLimit && pendingCommand.targetSocInPercent == 100) ||
                    (pendingNativeTarget == 100 && nativeTargetPercent != 100)
                )
            FilterChip(
                selected = isOffActive,
                enabled = pendingCommand == null && pendingNativeTarget == null,
                border = if (isOffPending) {
                    BorderStroke(1.5.dp, scheme.primary)
                } else {
                    androidx.compose.material3.FilterChipDefaults.filterChipBorder(
                        enabled = pendingCommand == null && pendingNativeTarget == null,
                        selected = isOffActive,
                    )
                },
                onClick = {
                    if (isOffActive || isOffPending) return@FilterChip
                    if (supportsNativeLimit) {
                        pendingNativeTarget = 100
                        onConfigChange(config.copy(activePresetId = null, targetPercent = 100))
                        onSendCommand(VehicleCommand.SetChargingLimit(100))
                    } else {
                        onConfigChange(config.copy(activePresetId = null, enabled = false))
                    }
                },
                leadingIcon = if (isOffPending) {
                    { CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = scheme.primary) }
                } else {
                    null
                },
                label = {
                    Text(
                        "Off",
                        color = if (isOffPending) scheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
                    )
                },
            )
        }
        FilterChip(
            selected = false,
            onClick = onManagePresets,
            label = { Text("Edit") },
            leadingIcon = { Icon(AppIcons.Edit, null, Modifier.size(16.dp)) },
        )
    }
    if (supportsVirtualLimit) {
        Spacer(Modifier.height(6.dp))
        Text(
            "Unofficial limit — Alara polls while charging and sends Stop charge at target.",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

/** Manage presets: rename, change %, set default (star), delete, add new. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageChargeLimitPresetsDialog(
    config: VirtualChargeLimitConfig,
    onConfigChange: (VirtualChargeLimitConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var editingPreset by remember { mutableStateOf<ChargeLimitPreset?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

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
                    AppIcons.BatteryChargingFull,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "Charge limit presets",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Hairline()

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                config.presets.forEach { preset ->
                    val isDefault = preset.id == config.defaultPresetId
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { onConfigChange(config.copy(defaultPresetId = preset.id)) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                if (isDefault) AppIcons.Star else AppIcons.StarBorder,
                                contentDescription = if (isDefault) "Default preset" else "Set as default",
                                tint = if (isDefault) scheme.primary else scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                preset.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                "${preset.targetPercent}%" + if (isDefault) " · Default" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { editingPreset = preset },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(AppIcons.Edit, "Edit preset", Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = {
                                val newPresets = config.presets.filter { it.id != preset.id }
                                onConfigChange(config.copy(
                                    presets = newPresets,
                                    activePresetId = if (config.activePresetId == preset.id) null else config.activePresetId,
                                    defaultPresetId = if (isDefault) {
                                        newPresets.firstOrNull()?.id ?: "daily"
                                    } else {
                                        config.defaultPresetId
                                    },
                                ))
                            },
                            enabled = config.presets.size > 1,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(AppIcons.Delete, "Delete preset", Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = { showAddDialog = true },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                ) {
                    Icon(AppIcons.Add, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add preset")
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
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Done")
                }
            }
        }
    }

    editingPreset?.let { preset ->
        EditChargeLimitPresetDialog(
            preset = preset,
            onDismiss = { editingPreset = null },
            onSave = { updated ->
                editingPreset = null
                onConfigChange(config.copy(
                    presets = config.presets.map { if (it.id == updated.id) updated else it },
                    targetPercent = if (config.activePresetId == updated.id) {
                        updated.targetPercent
                    } else {
                        config.targetPercent
                    },
                ))
            },
        )
    }

    if (showAddDialog) {
        EditChargeLimitPresetDialog(
            preset = null,
            onDismiss = { showAddDialog = false },
            onSave = { newPreset ->
                showAddDialog = false
                onConfigChange(config.copy(presets = config.presets + newPreset))
            },
        )
    }
}

/** Create or edit a named preset: name field + 50–100% slider in 5% steps. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditChargeLimitPresetDialog(
    preset: ChargeLimitPreset?,
    onDismiss: () -> Unit,
    onSave: (ChargeLimitPreset) -> Unit,
) {
    var name by remember(preset?.id) { mutableStateOf(preset?.name ?: "") }
    var target by remember(preset?.id) { mutableStateOf(preset?.targetPercent ?: 80) }
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    if (preset == null) AppIcons.Add else AppIcons.Edit,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    if (preset == null) "Add preset" else "Edit preset",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Hairline()

            AppOutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("$target%", style = MaterialTheme.typography.titleLarge)
            Slider(
                value = target.toFloat(),
                onValueChange = { target = it.roundToInt() },
                valueRange = 50f..100f,
                steps = 9, // 5% steps between 50% and 100%
            )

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
                    onClick = {
                        onSave(ChargeLimitPreset(
                            id = preset?.id ?: "custom_${System.currentTimeMillis()}",
                            name = name.trim(),
                            targetPercent = target,
                        ))
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}

/**
 * "Driving data" the official app gets from Skoda's private backend. We have no trip
 * endpoint, so this is rebuilt from the odometer snapshots recorded on every refresh —
 * history starts when the car was first seen by Alara.
 */
@Composable
private fun DrivingDataSection(
    history: List<com.alara.core.model.VehicleSnapshot>,
    capacity: VehicleCapacity?,
) {
    SectionCard("Driving data", AppIcons.Speed, history.lastOrNull()?.ts) {
        val monthly = history.distanceSince(System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000)
        val today = java.time.LocalDate.now()
        val todayKm = history.dailyDistances().lastOrNull { it.day == today }?.km
        val distUnit = LocalDistanceUnit.current
        KV("Last 30 days", if (history.isEmpty()) null else distUnit.formatDistance(monthly))
        KV("Today", todayKm?.let { distUnit.formatDistance(it) })
        val consumption = capacity?.let { history.estimatedConsumptionPer100Km(it) }
        val unit = capacity?.unitLabel ?: "l"
        KV(
            if (capacity?.unit == CapacityUnit.KWh) "Energy (est.)" else "Fuel (est.)",
            consumption?.let { "%.1f $unit/${distUnit.perHundredLabel}".format(distUnit.convertPer100(it)) },
        )
        KV("Tracked since", history.firstOrNull()?.ts?.let { formatEpochMs(it, "d MMM yyyy HH:mm") })
        Footnote(
            "Reconstructed locally from odometer readings (${history.size} samples) — the API has no trip data.",
        )
    }
}

/** Static vehicle data the public API actually provides (trim/engine specs are not in it). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarDetailsBottomSheet(
    v: VehicleState,
    spec: VehicleSpec,
    history: List<com.alara.core.model.VehicleSnapshot>,
    paint: VehiclePaint?,
    onDismiss: () -> Unit,
    onEditSpec: () -> Unit,
) {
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    AppIcons.DirectionsCar,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "Car details",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onEditSpec, modifier = Modifier.size(32.dp)) {
                    Icon(AppIcons.Edit, "Edit car details", Modifier.size(18.dp))
                }
            }
            Hairline()
            // From the API
            KV("Name / model", v.name)
            KV("VIN", v.vin)
            // Decoded from the VIN itself — the API does not publish either.
            val vin = remember(v.vin) { VinValidator.decode(v.vin) }
            vin?.modelYear?.let { KV("Model year", it.toString()) }
            vin?.plant?.let { KV("Built in", it) }
            KV("Number plate", v.licensePlate)
            val distUnit = LocalDistanceUnit.current
            KV("Mileage", v.odometer?.mileageInKm?.let { distUnit.formatDistance(it) })
            KV("Car type", v.fuelStatus?.carType)
            KV("Engine", v.fuelStatus?.primaryEngine?.engineType)
            // Entered by the owner — the public API has no technical spec sheet
            KV("Trim", spec.trim)
            KV("Engine (manual)", spec.engine)
            val defaultDims = remember(v.name, vin?.modelYear) {
                com.alara.core.model.SkodaCatalog.optionsFor(v.name, vin?.modelYear).dimensions
            }
            KV("Dimensions", spec.dimensions ?: defaultDims?.let { "$it (nominal)" })
            val capacity = resolveCapacity(v.name, spec.tankCapacityLitres, v.burnsFuel, trim = spec.trim, engine = spec.engine)
            val capacityDisplay = capacity?.let { cap ->
                val grossPart = cap.grossValue?.let { g ->
                    val gNum = if (g % 1.0 == 0.0) g.toInt().toString() else g.toString()
                    " · $gNum ${cap.unitLabel} gross"
                } ?: ""
                val usableTag = if (cap.unit == CapacityUnit.KWh) " usable" else ""
                val nominalTag = if (spec.tankCapacityLitres == null) " (factory)" else ""
                "${cap.label}$usableTag$grossPart$nominalTag"
            }
            KV("Tank / battery", capacityDisplay)
            if (capacity?.unit == CapacityUnit.KWh) {
                val context = LocalContext.current
                var calResetVersion by remember(v.vin) { mutableStateOf(0) }
                var confirmResetCal by remember { mutableStateOf(false) }
                val calibration = remember(v.vin, history.size, capacity.value, calResetVersion) {
                    val prefs = context.getSharedPreferences("session_costs_v1", Context.MODE_PRIVATE)
                    val calResetMs = prefs.getLong("cal_reset_${v.vin}", 0L)
                    val root = runCatching {
                        org.json.JSONObject(prefs.getString(v.vin, null) ?: "{}")
                    }.getOrElse { org.json.JSONObject() }
                    val calSessions = history.refuelEvents(maxEvents = 50).mapNotNull { ev ->
                        if (!ev.isElectric) return@mapNotNull null
                        val suffix = "_ev"
                        val obj = root.optJSONObject(ev.sessionKey) ?: run {
                            val windowStart = ev.startTs - 12L * 60 * 60 * 1000
                            val windowEnd = ev.ts + 60L * 60 * 1000
                            var best: Pair<Long, org.json.JSONObject>? = null
                            val keys = root.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                if (!k.endsWith(suffix)) continue
                                val ts = k.substringBefore('_').toLongOrNull() ?: continue
                                if (ts in windowStart..windowEnd) {
                                    val dist = kotlin.math.abs(ts - ev.startTs)
                                    val candidate = root.optJSONObject(k) ?: continue
                                    if (best == null || dist < best.first) best = dist to candidate
                                }
                            }
                            best?.second
                        }
                        val manual = obj?.optDouble("actualUnits")?.takeIf { !it.isNaN() && it > 0.0 }
                        val units = manual ?: ev.integratedKwh ?: return@mapNotNull null
                        val acOverride = if (obj != null && obj.has("acWasActiveOverride")) obj.optBoolean("acWasActiveOverride") else null
                        com.alara.core.model.CalibrationSession(
                            deltaPercent = ev.deltaPercent,
                            toPercent = ev.toPercent,
                            actualUnits = units,
                            acWasActive = acOverride ?: ev.acWasActive,
                            chargeType = ev.chargeType,
                            isManual = manual != null,
                            outsideTempC = ev.avgOutsideTempC,
                            ts = ev.ts,
                        )
                    }
                    com.alara.core.model.computeBatteryCalibration(
                        sessions = calSessions,
                        factoryUsableKwh = capacity.value,
                        resetAfterEpochMs = calResetMs,
                    )
                }
                val healthDisplay = if (calibration.estimatedUsableKwh != null) {
                    val estStr = String.format(Locale.ROOT, "~%.1f", calibration.estimatedUsableKwh)
                    val sohStr = calibration.estimatedSohPercent?.let { " (~${it.roundToInt()}% SoH)" } ?: ""
                    val grossSuffix = capacity.grossValue?.let { g ->
                        val gNum = if (g % 1.0 == 0.0) g.toInt().toString() else g.toString()
                        " · $gNum kWh gross"
                    } ?: ""
                    "$estStr / ${capacity.label}$sohStr$grossSuffix · ${calibration.healthSampleCount} charges"
                } else {
                    val grossPart = capacity.grossValue?.let { g ->
                        val gNum = if (g % 1.0 == 0.0) g.toInt().toString() else g.toString()
                        "$gNum kWh gross · "
                    } ?: ""
                    "${grossPart}${calibration.healthSampleCount}/3 clean charges (≥25%, <99%)"
                }
                KV("Battery health (est.)", healthDisplay)
                if (calibration.wallSampleCount > 0 || calibration.healthSampleCount > 0) {
                    TextButton(
                        onClick = { confirmResetCal = true },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    ) {
                        Text(
                            "Reset battery calibration",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (confirmResetCal) {
                    AlertDialog(
                        onDismissRequest = { confirmResetCal = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        shape = RoundedCornerShape(24.dp),
                        title = { Text("Reset battery calibration?") },
                        text = {
                            Text("Future battery health and kWh estimates will only use charges after today. Your charging history and saved costs won't be deleted.")
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    confirmResetCal = false
                                    context.getSharedPreferences("session_costs_v1", Context.MODE_PRIVATE)
                                        .edit()
                                        .putLong("cal_reset_${v.vin}", System.currentTimeMillis())
                                        .apply()
                                    calResetVersion += 1
                                },
                            ) { Text("Reset") }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmResetCal = false }) { Text("Cancel") }
                        },
                    )
                }
            }
            KVColour(
                label = "Colour",
                value = spec.colour ?: paint?.name?.let { "$it (from image)" },
                swatch = if (spec.colour == null) paint?.hex else null,
            )
            if (spec.isEmpty) {
                Footnote(
                    if (spec.colour == null && paint != null) {
                        "Trim and dimensions aren't in the API — tap the pencil to add them."
                    } else {
                        "Trim, colour and dimensions aren't in the API — tap the pencil to add them."
                    },
                )
            }
        }
    }
}

@Composable
private fun AcSection(a: com.alara.core.model.AcSection, outsideTemp: Double?) {
    SectionCard("Air conditioning", AppIcons.Thermostat, a.capturedAtEpochMs) {
        ClimateThermalVisual(
            state = a.state,
            outsideCelsius = outsideTemp,
            targetCelsius = a.targetTemperatureCelsius,
            reachEstimateEpochMs = a.reachEstimateEpochMs,
            windowHeatingFront = a.windowHeatingFront,
            windowHeatingRear = a.windowHeatingRear,
        )
        Spacer(Modifier.height(10.dp))
        Hairline()
        Spacer(Modifier.height(6.dp))
        KV("Without external power", a.withoutExternalPower?.let { if (it) "On" else "Off" })
        KV("At unlock", a.atUnlock?.let { if (it) "On" else "Off" })
        KV("Window heating", a.windowHeatingEnabled?.let { if (it) "On" else "Off" })
        KVEnum("Front window heating", a.windowHeatingFront)
        KVEnum("Rear window heating", a.windowHeatingRear)
    }
}

@Composable
private fun AuxHeatingSection(h: com.alara.core.model.AuxHeatingSection, outsideTemp: Double?) {
    SectionCard("Auxiliary heating", AppIcons.WbCloudy, h.capturedAtEpochMs) {
        ClimateThermalVisual(
            state = h.state,
            outsideCelsius = outsideTemp,
            targetCelsius = h.targetTemperatureCelsius,
            reachEstimateEpochMs = h.reachEstimateEpochMs,
        )
        Spacer(Modifier.height(10.dp))
        Hairline()
        Spacer(Modifier.height(6.dp))
        KVEnum("Start mode", h.startMode)
        KV("Duration", h.durationInSeconds?.let { "${it / 60} min" })
    }
}

@Composable
private fun VentilationSection(v: com.alara.core.model.VentilationSection) {
    SectionCard("Ventilation", AppIcons.Power, v.capturedAtEpochMs) {
        KVEnum("State", v.state)
        KV("Duration", v.durationInSeconds?.let { "${it / 60} min" })
    }
}

@Composable
private fun ProfilesSection(
    p: com.alara.core.model.ProfilesSection,
    canEdit: Boolean,
    onEditProfile: (id: Long, name: String?) -> Unit,
) {
    SectionCard("Charging profiles", AppIcons.BatteryChargingFull, p.capturedAtEpochMs) {
        p.currentPositionProfile?.let { KV("At current location", "${it.name} (${it.targetSocInPercent ?: "?"}%)") }
        p.profiles.forEach { profile ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Profile ${profile.id}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    "${profile.name} (${profile.targetSocInPercent ?: "?"}%)",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                )
                val profileId = profile.id
                if (canEdit && profileId != null) {
                    IconButton(
                        onClick = { onEditProfile(profileId.toLong(), profile.name) },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(AppIcons.Edit, "Set target SoC", Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun OperationsSection(
    ops: List<VehicleOperation>,
    pendingCommand: VehicleCommand?,
    onCommand: (VehicleCommand) -> Unit,
    onRequestDialog: (CommandDialog) -> Unit,
    onUnsupported: (String) -> Unit,
) {
    SectionCard("Remote commands", AppIcons.Power, null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ops.forEach { op ->
                AssistChip(
                    onClick = {
                        when (op.name) {
                            "startCharging" -> onCommand(VehicleCommand.StartCharging)
                            "stopCharging" -> onCommand(VehicleCommand.StopCharging)
                            "setChargingCurrent" -> onRequestDialog(CommandDialog.SetChargingCurrent)
                            "setChargingLimit" -> onRequestDialog(CommandDialog.SetChargingLimit)
                            "setChargeMode" -> onRequestDialog(CommandDialog.SetChargeMode)
                            "startAirConditioning" -> onRequestDialog(CommandDialog.StartAirConditioning)
                            "stopAirConditioning" -> onCommand(VehicleCommand.StopAirConditioning)
                            "startAuxiliaryHeating" -> onRequestDialog(CommandDialog.StartAuxiliaryHeating)
                            "stopAuxiliaryHeating" -> onCommand(VehicleCommand.StopAuxiliaryHeating)
                            "startActiveVentilation" -> onCommand(VehicleCommand.StartActiveVentilation)
                            "stopActiveVentilation" -> onCommand(VehicleCommand.StopActiveVentilation)
                            // updateChargingProfile is handled per-profile in the profiles section;
                            // anything else is a newer API operation we don't implement yet
                            else -> onUnsupported(op.name)
                        }
                    },
                    enabled = pendingCommand == null,
                    label = {
                        if (pendingCommand?.operationName() == op.name) {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Text(prettyCamel(op.name))
                        }
                    },
                    leadingIcon = if (op.requiresSpin) {
                        { Icon(AppIcons.Lock, "Requires S-PIN", Modifier.size(16.dp)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

private fun prettyCamel(raw: String): String =
    raw.replace(Regex("([a-z])([A-Z])"), "$1 $2")
        .replaceFirstChar { it.uppercaseChar() }

@Composable
private fun ApiErrorsSection(errors: List<VehicleError>) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    Surface(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Info,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${errors.size} ${if (errors.size == 1) "section" else "sections"} unavailable",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                    contentDescription = if (expanded) "Hide details" else "Show details",
                    modifier = Modifier.size(18.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(10.dp))
                Hairline()
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    errors.forEach { error ->
                        Column {
                            Text(
                                prettyApiError(error.type),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurface,
                            )
                            error.description?.takeIf { it.isNotBlank() }?.let {
                                CardNote(it)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** `VEHICLE_STATUS_DISABLED` -> "Vehicle status — unavailable". */
private fun prettyApiError(raw: String): String = when {
    raw.endsWith("_DISABLED") -> pretty(raw.removeSuffix("_DISABLED")) + " — unavailable"
    else -> pretty(raw)
}

private data class QuickActionItem(
    val opName: String,
    val label: String,
    val icon: ImageVector,
    val active: Boolean,
    val directCommand: VehicleCommand? = null,
    val dialog: CommandDialog? = null,
) {
    /** Stable slot identity across active/inactive toggle states (e.g. Charge / Stop charge). */
    val slotId: String
        get() = when (opName) {
            "startAirConditioning", "stopAirConditioning" -> "climate"
            "startAuxiliaryHeating", "stopAuxiliaryHeating" -> "aux_heat"
            "startActiveVentilation", "stopActiveVentilation",
            "startAuxiliaryVentilation", "stopAuxiliaryVentilation" -> "ventilate"
            "startCharging", "stopCharging" -> "charge"
            "setChargingLimit" -> "limit"
            else -> opName
        }
}

@Composable
private fun buildQuickActions(v: VehicleState): List<QuickActionItem> {
    val opNames = v.operations.map { it.name }.toSet()
    val out = mutableListOf<QuickActionItem>()

    val acRunning = v.airConditioning?.state?.equals("ON", ignoreCase = true) == true
    if (acRunning && "stopAirConditioning" in opNames) {
        out += QuickActionItem("stopAirConditioning", "Stop A/C", AppIcons.Thermostat, true, directCommand = VehicleCommand.StopAirConditioning)
    } else if ("startAirConditioning" in opNames) {
        out += QuickActionItem("startAirConditioning", "Climate", AppIcons.Thermostat, false, dialog = CommandDialog.StartAirConditioning)
    }

    val auxRunning = v.auxiliaryHeating?.state?.equals("ON", ignoreCase = true) == true
    val auxIsVentilation = v.auxiliaryHeating?.startMode?.equals("VENTILATION", ignoreCase = true) == true
    if (auxRunning && !auxIsVentilation && "stopAuxiliaryHeating" in opNames) {
        out += QuickActionItem("stopAuxiliaryHeating", "Stop heat", AppIcons.AuxHeating, true, directCommand = VehicleCommand.StopAuxiliaryHeating)
    } else if ("startAuxiliaryHeating" in opNames) {
        out += QuickActionItem("startAuxiliaryHeating", "Aux heat", AppIcons.AuxHeating, false, dialog = CommandDialog.StartAuxiliaryHeating)
    }

    val ventRunning = v.activeVentilation?.state?.equals("ON", ignoreCase = true) == true
    if (ventRunning && "stopActiveVentilation" in opNames) {
        out += QuickActionItem("stopActiveVentilation", "Stop vent", AppIcons.Air, true, directCommand = VehicleCommand.StopActiveVentilation)
    } else if ("startActiveVentilation" in opNames) {
        out += QuickActionItem("startActiveVentilation", "Ventilate", AppIcons.Air, false, directCommand = VehicleCommand.StartActiveVentilation)
    } else if (auxRunning && auxIsVentilation && "stopAuxiliaryHeating" in opNames) {
        out += QuickActionItem("stopAuxiliaryVentilation", "Stop vent", AppIcons.Air, true, directCommand = VehicleCommand.StopAuxiliaryHeating)
    } else if ("startAuxiliaryHeating" in opNames) {
        out += QuickActionItem("startAuxiliaryVentilation", "Ventilate", AppIcons.Air, false, dialog = CommandDialog.StartAuxiliaryVentilation)
    }

    val charging = v.charging?.state?.equals("CHARGING", ignoreCase = true) == true
    if (charging && "stopCharging" in opNames) {
        out += QuickActionItem("stopCharging", "Stop charge", AppIcons.EvStation, true, directCommand = VehicleCommand.StopCharging)
    } else if ("startCharging" in opNames) {
        out += QuickActionItem("startCharging", "Charge", AppIcons.EvStation, false, directCommand = VehicleCommand.StartCharging)
    }

    if (out.size < 4 && "setChargingLimit" in opNames && v.charging?.targetSocInPercent != null) {
        out += QuickActionItem("setChargingLimit", "Limit", AppIcons.BatteryChargingFull, false, dialog = CommandDialog.SetChargingLimit)
    }

    return out.take(4)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickActionsBar(
    actions: List<QuickActionItem>,
    pendingCommand: VehicleCommand?,
    onCommand: (VehicleCommand) -> Unit,
    onRequestDialog: (CommandDialog) -> Unit,
    onLongPressReorder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        actions.forEach { action ->
            val isPending = pendingCommand?.operationName() == action.opName
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (action.active) scheme.primaryContainer else scheme.surfaceContainerLow,
                border = if (action.active) null else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.large)
                    .combinedClickable(
                        enabled = pendingCommand == null,
                        onClick = {
                            if (pendingCommand != null) return@combinedClickable
                            action.directCommand?.let(onCommand)
                            action.dialog?.let(onRequestDialog)
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressReorder()
                        },
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isPending) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = action.icon,
                            contentDescription = action.label,
                            tint = if (action.active) scheme.onPrimaryContainer else scheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (action.active) scheme.onPrimaryContainer else scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReorderQuickActionsDialog(
    actions: List<QuickActionItem>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
    onReset: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var ordered by remember(actions) { mutableStateOf(actions) }
    var draggedSlotId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableStateOf(0f) }
    var slotWidthPx by remember { mutableStateOf(1f) }
    val latestOrdered by androidx.compose.runtime.rememberUpdatedState(ordered)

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
                    AppIcons.Edit,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "Reorder quick actions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onReset) { Text("Reset") }
            }
            Hairline()
            Text(
                "Drag the buttons left or right to arrange them for this car.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            var rowWidthPx by remember { mutableStateOf(1f) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        if (coords.size.width > 0) rowWidthPx = coords.size.width.toFloat()
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                val list = latestOrdered
                                if (list.isEmpty()) return@detectHorizontalDragGestures
                                val slotW = (rowWidthPx / list.size).coerceAtLeast(1f)
                                slotWidthPx = slotW
                                val idx = (startOffset.x / slotW).toInt().coerceIn(0, list.lastIndex)
                                draggedSlotId = list[idx].slotId
                                dragOffsetX = 0f
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = {
                                draggedSlotId = null
                                dragOffsetX = 0f
                            },
                            onDragCancel = {
                                draggedSlotId = null
                                dragOffsetX = 0f
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val activeId = draggedSlotId ?: return@detectHorizontalDragGestures
                                dragOffsetX += dragAmount
                                val curList = latestOrdered
                                val curIdx = curList.indexOfFirst { it.slotId == activeId }
                                if (curIdx >= 0) {
                                    val slotW = (rowWidthPx / curList.size).coerceAtLeast(1f)
                                    val threshold = slotW * 0.5f
                                    if (dragOffsetX > threshold && curIdx < curList.lastIndex) {
                                        val next = curList.toMutableList()
                                        val moved = next.removeAt(curIdx)
                                        next.add(curIdx + 1, moved)
                                        ordered = next
                                        dragOffsetX -= slotW
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (dragOffsetX < -threshold && curIdx > 0) {
                                        val next = curList.toMutableList()
                                        val moved = next.removeAt(curIdx)
                                        next.add(curIdx - 1, moved)
                                        ordered = next
                                        dragOffsetX += slotW
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                        )
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ordered.forEach { action ->
                    val isDragged = draggedSlotId == action.slotId
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = if (isDragged || action.active) scheme.primaryContainer else scheme.surfaceContainerLow,
                        border = when {
                            isDragged -> BorderStroke(1.5.dp, scheme.primary)
                            action.active -> null
                            else -> BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.7f))
                        },
                        shadowElevation = if (isDragged) 8.dp else 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .zIndex(if (isDragged) 2f else 0f)
                            .graphicsLayer {
                                if (isDragged) {
                                    translationX = dragOffsetX
                                    scaleX = 1.05f
                                    scaleY = 1.05f
                                }
                            },
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = action.label,
                                tint = if (isDragged || action.active) scheme.onPrimaryContainer else scheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isDragged || action.active) scheme.onPrimaryContainer else scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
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
                    onClick = { onSave(ordered.map { it.slotId }) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}

private fun formatDateTime(epochMs: Long): String =
    DateTimeFormatter.ofPattern("d MMM HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMs))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RefuelPricePromptDialog(
    event: RefuelEvent,
    currentPrice: Double?,
    estimatedUnits: Double?,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (price: Double, actualUnits: Double?) -> Unit,
) {
    val unit = if (event.isElectric) "kWh" else "L"
    val kind = if (event.isElectric) "Recharge" else "Refuel"
    var text by remember(currentPrice) {
        mutableStateOf(currentPrice?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "")
    }
    var unitsText by remember(event.sessionKey) { mutableStateOf("") }
    val parsedPrice = text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
    val parsedUnits = unitsText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
    val unitsInvalid = unitsText.isNotBlank() && parsedUnits == null
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    if (event.isElectric) AppIcons.EvStation else AppIcons.LocalGasStation,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "$kind detected (+${event.deltaPercent.roundToInt()}%)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Hairline()

            Text(
                "Save the price per 1 $unit ($currencySymbol) for this session (${event.fromPercent.roundToInt()}% → ${event.toPercent.roundToInt()}%).",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            AppOutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Price per 1 $unit ($currencySymbol)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            AppOutlinedTextField(
                value = unitsText,
                onValueChange = { unitsText = it },
                label = { Text("Amount charged ($unit, optional)") },
                placeholder = {
                    Text(
                        estimatedUnits?.let { "Est. ${String.format(Locale.ROOT, "%.1f", it)} $unit" }
                            ?: "Actual $unit billed",
                    )
                },
                supportingText = {
                    Text(
                        if (unitsInvalid) {
                            "Enter a valid number or leave blank for estimate"
                        } else {
                            "Leave blank to use estimate, or enter charger's reported $unit"
                        },
                    )
                },
                isError = unitsInvalid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Not now")
                }
                Button(
                    onClick = { parsedPrice?.let { onSave(it, parsedUnits) } },
                    enabled = parsedPrice != null && !unitsInvalid,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}

/** How far back the snapshot-slope power estimate looks for a charging trend. */
private const val SLOPE_WINDOW_MS = 45 * 60 * 1000L
