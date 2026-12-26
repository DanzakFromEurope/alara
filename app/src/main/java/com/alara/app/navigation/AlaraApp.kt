package com.alara.app.navigation

import com.alara.core.ui.theme.AppIcons

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Garage
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.alara.app.AppContainer
import com.alara.app.sync.SmartClimateScheduler
import com.alara.core.ui.components.CarEntrance
import com.alara.core.ui.components.isCarArtReady
import com.alara.core.ui.components.preloadCarArt
import com.alara.feature.garage.GarageScreen
import com.alara.feature.garage.GarageViewModelFactory
import com.alara.feature.onboarding.OnboardingScreen
import com.alara.feature.onboarding.OnboardingViewModelFactory
import com.alara.feature.vehicle.VehicleScreen
import com.alara.feature.vehicle.VehicleViewModelFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val ROUTE_GARAGE = "garage"
private const val ROUTE_SERVICE = "service"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_MAP = "map"
private const val ROUTE_METRICS = "metrics"
private const val ROUTE_ONBOARDING = "onboarding"
private const val ROUTE_VEHICLE = "vehicle/{vin}?fromSwipe={fromSwipe}"

@Composable
fun AlaraApp(
    container: AppContainer,
    startVin: String? = null,
    pendingWidgetAction: String? = null,
    onWidgetActionConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    val currentRoute by navController.currentBackStackEntryAsState()
    val route = currentRoute?.destination?.route
    val scope = rememberCoroutineScope()
    var pendingTabRoute by remember { mutableStateOf<String?>(null) }
    val accounts by container.vehicleRepository.accounts.collectAsState(initial = emptyList())
    val allVins = remember(accounts) { accounts.flatMap { it.vehicleVins }.distinct() }

    // Car is the main screen: start there when there is one, otherwise fall back to the
    // garage. Resolved before the NavHost composes so the garage never loads (and fetches)
    // just to be replaced. A widget card tap names the car to start on.
    var startDestination by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(startVin) {
        if (startDestination != null) return@LaunchedEffect
        val accounts = container.vehicleRepository.accounts.first()
        val lastVin = startVin ?: container.vehicleRepository.lastVehicleVin.first()
        if (startVin != null && accounts.any { startVin in it.vehicleVins }) {
            container.vehicleRepository.setLastVehicleVin(startVin)
        }
        startDestination = if (lastVin != null && accounts.any { lastVin in it.vehicleVins }) {
            "vehicle/$lastVin"
        } else {
            ROUTE_GARAGE
        }
    }
    LaunchedEffect(startVin, pendingWidgetAction) {
        if (startDestination != null && startVin != null && pendingWidgetAction != null) {
            navController.navigate("vehicle/$startVin") {
                launchSingleTop = true
            }
        }
    }

    /**
     * Switches to a top-level tab with a fresh back stack. (The previous
     * popUpTo(ROUTE_GARAGE)+saveState/restoreState idiom saved every popped stack under the
     * Garage destination, so "restoring" Garage could land on a vehicle screen.)
     */
    fun performNavigateTab(tabRoute: String) {
        navController.navigate(tabRoute) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    fun navigateTab(tabRoute: String) {
        if (route?.startsWith("vehicle/") == true) {
            // Let the car finish its drive-off animation before switching tabs.
            pendingTabRoute = tabRoute
            return
        }
        performNavigateTab(tabRoute)
    }

    /**
     * Steps to the neighbouring car in place, as a swipe does. Only the vehicle entry is replaced:
     * rebuilding the whole stack tore down the graph and left the screen blank for half a second
     * before the new car could compose.
     */
    fun navigateSwipeCar(vin: String, fromSwipe: String) {
        navController.navigate("vehicle/$vin?fromSwipe=$fromSwipe") {
            popUpTo(ROUTE_VEHICLE) { inclusive = true }
            launchSingleTop = true
        }
    }

    /** Car tab: open the last viewed vehicle if it still belongs to an account, else Garage. */
    fun openCar() {
        scope.launch {
            val accounts = container.vehicleRepository.accounts.first()
            val vin = container.vehicleRepository.lastVehicleVin.first()
            if (vin != null && accounts.any { vin in it.vehicleVins }) {
                performNavigateTab("vehicle/$vin")
            } else {
                navigateTab(ROUTE_GARAGE)
            }
        }
    }

    val start = startDestination
    if (start == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            NavHost(
                navController = navController,
                startDestination = start,
                enterTransition = { fadeIn(tween(180)) },
                exitTransition = { fadeOut(tween(180)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = { fadeOut(tween(180)) },
                modifier = Modifier.fillMaxSize(),
            ) {
            composable(ROUTE_GARAGE) {
                val context = LocalContext.current
                val syncStatus by container.cloudSyncManager.status.collectAsState()
                val linkedSources by container.cloudSyncManager.linkedSources.collectAsState()
                val linkedSharedVins = remember(linkedSources) {
                    linkedSources.flatMap { it.syncedVins }.toSet()
                }
                var sharingAccount by remember { mutableStateOf<com.alara.core.model.Account?>(null) }
                var showConnectCloudDialog by remember { mutableStateOf(false) }

                GarageScreen(
                    viewModel = viewModel(factory = GarageViewModelFactory(container.vehicleRepository)),
                    imageLoader = container.imageLoader,
                    onAddAccount = { navController.navigate(ROUTE_ONBOARDING) },
                    onVehicleClick = { vin -> navController.navigate("vehicle/$vin") },
                    linkedSharedVins = linkedSharedVins,
                    onShareAccount = { account ->
                        val canPublish = syncStatus.isConnected &&
                            syncStatus.providerType != com.alara.app.sync.SyncProviderType.LOCAL_SAF
                        if (canPublish) {
                            sharingAccount = account
                        } else {
                            showConnectCloudDialog = true
                        }
                    },
                )

                sharingAccount?.let { account ->
                    CreateOutgoingShareSheet(
                        manager = container.cloudSyncManager,
                        initialSelectedVins = account.vehicleVins.toSet(),
                        initialLabel = account.label,
                        onDismiss = { sharingAccount = null },
                        onCreated = { msg ->
                            sharingAccount = null
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        },
                    )
                }

                if (showConnectCloudDialog) {
                    AlertDialog(
                        onDismissRequest = { showConnectCloudDialog = false },
                        shape = RoundedCornerShape(24.dp),
                        containerColor = MaterialTheme.colorScheme.surface,
                        icon = {
                            Icon(
                                AppIcons.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        title = { Text("Connect cloud sync first") },
                        text = {
                            Text(
                                "To share a car with family or friends, connect Google Drive, OneDrive, or WebDAV in Settings → Cloud sync first.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showConnectCloudDialog = false
                                    navigateTab(ROUTE_SETTINGS)
                                },
                            ) {
                                Text("Open Settings")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showConnectCloudDialog = false }) {
                                Text("Cancel")
                            }
                        },
                    )
                }
            }
            composable(ROUTE_SETTINGS) {
                SettingsScreen(
                    viewModel = viewModel(factory = SettingsViewModelFactory(container.vehicleRepository)),
                    isDebug = container.isDebug,
                    onOpenGarage = { navController.navigate(ROUTE_GARAGE) },
                )
            }
            composable(ROUTE_SERVICE) {
                ServiceScreen(repository = container.vehicleRepository)
            }
            composable(ROUTE_MAP) {
                MapScreen(repository = container.vehicleRepository)
            }
            composable(ROUTE_METRICS) {
                MetricsScreen(
                    repository = container.vehicleRepository,
                    imageLoader = container.imageLoader,
                )
            }
            composable(ROUTE_ONBOARDING) {
                OnboardingScreen(
                    viewModel = viewModel(factory = OnboardingViewModelFactory(container.vehicleRepository)),
                    onNavigateUp = { navController.popBackStack() },
                    onDone = { navController.popBackStack() },
                )
            }
            composable(
                route = ROUTE_VEHICLE,
                arguments = listOf(
                    navArgument("vin") { type = NavType.StringType },
                    navArgument("fromSwipe") {
                        // "next" / "prev" when the car was swiped away; empty for a plain entry.
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
                // A swipe has already driven the old car off before navigating, so the screens swap
                // instantly; the default crossfade would hide the fastest part of the arrival and
                // add a visible pause between the two cars. Other entries keep the default.
                enterTransition = { if (isSwipeEntry(targetState)) EnterTransition.None else null },
                exitTransition = { if (isSwipeEntry(targetState)) ExitTransition.None else null },
            ) { backStackEntry ->
                val vin = backStackEntry.arguments?.getString("vin").orEmpty()
                val fromSwipe = backStackEntry.arguments?.getString("fromSwipe").orEmpty()
                LaunchedEffect(vin) {
                    if (vin.isNotBlank()) container.vehicleRepository.setLastVehicleVin(vin)
                }
                val currentIndex = allVins.indexOf(vin).coerceAtLeast(0)
                // Warm the renders of both neighbours while this car is on screen, so whichever
                // way the user swipes next the art is already there when the car comes in.
                val context = LocalContext.current
                LaunchedEffect(vin, allVins) {
                    if (allVins.size < 2) return@LaunchedEffect
                    suspend fun renderUrlOf(targetVin: String): String? =
                        container.vehicleRepository.cachedVehicle(targetVin).first()?.state?.renderUrl
                    val currentRenderUrl = renderUrlOf(vin) ?: return@LaunchedEffect
                    val neighbourUrls = listOf(
                        allVins[(currentIndex + 1) % allVins.size],
                        allVins[(currentIndex - 1 + allVins.size) % allVins.size],
                    ).distinct().mapNotNull { renderUrlOf(it) }
                    // The car on stage loads first: cropping and wheel detection are heavy, and
                    // the visible art should not compete with work nobody is looking at yet.
                    var waitedMs = 0
                    while (!isCarArtReady(currentRenderUrl) && waitedMs < 3000) {
                        delay(100)
                        waitedMs += 100
                    }
                    neighbourUrls.forEach { preloadCarArt(it, context, container.imageLoader) }
                }
                VehicleScreen(
                    vin = vin,
                    imageLoader = container.imageLoader,
                    pendingWidgetAction = pendingWidgetAction.takeIf { startVin == null || startVin == vin },
                    onWidgetActionConsumed = onWidgetActionConsumed,
                    viewModel = viewModel(
                        factory = VehicleViewModelFactory(
                            repository = container.vehicleRepository,
                            vin = vin,
                            refreshOnlyIfStale = fromSwipe.isNotEmpty(),
                        ),
                    ),
                    exitRequested = pendingTabRoute != null,
                    onExitAnimationFinished = {
                        val target = pendingTabRoute
                        pendingTabRoute = null
                        if (target != null) {
                            performNavigateTab(target)
                        }
                    },
                    carCount = allVins.size,
                    // A swipe keeps the row moving the way the finger went: the next car rolls in
                    // from the right, the previous one reverses in from the left.
                    entrance = when (fromSwipe) {
                        "next" -> CarEntrance.RollIn
                        "prev" -> CarEntrance.ReverseIn
                        else -> CarEntrance.DriveIn
                    },
                    currentCarIndex = currentIndex,
                    onSwipeNextCar = if (allVins.size > 1) {
                        {
                            val nextVin = allVins[(currentIndex + 1) % allVins.size]
                            navigateSwipeCar(nextVin, "next")
                        }
                    } else null,
                    onSwipePreviousCar = if (allVins.size > 1) {
                        {
                            val prevVin = allVins[(currentIndex - 1 + allVins.size) % allVins.size]
                            navigateSwipeCar(prevVin, "prev")
                        }
                    } else null,
                    onSchedulesChanged = { SmartClimateScheduler.rescheduleAll(context) },
                )
            }
        }

        // Floating pill bar overlay (TikTok-style), hidden during onboarding or when keyboard is open.
        val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        if (route != ROUTE_ONBOARDING && !imeVisible) Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 19.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    ),
                    shadowElevation = 14.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        FloatingTabItem(
                            selected = route?.startsWith("vehicle/") == true,
                            onClick = { openCar() },
                            icon = AppIcons.DirectionsCar,
                            label = "Car",
                        )
                        FloatingTabItem(
                            selected = route == ROUTE_MAP,
                            onClick = { navigateTab(ROUTE_MAP) },
                            icon = AppIcons.Map,
                            label = "Map",
                        )
                        FloatingTabItem(
                            selected = route == ROUTE_METRICS,
                            onClick = { navigateTab(ROUTE_METRICS) },
                            icon = AppIcons.BarChart,
                            label = "Metrics",
                        )
                        FloatingTabItem(
                            selected = route == ROUTE_SERVICE,
                            onClick = { navigateTab(ROUTE_SERVICE) },
                            icon = AppIcons.Build,
                            label = "Service",
                        )
                        FloatingTabItem(
                            selected = route == ROUTE_SETTINGS || route == ROUTE_GARAGE,
                            onClick = { navigateTab(ROUTE_SETTINGS) },
                            icon = AppIcons.Settings,
                            label = "Settings",
                        )
                    }
                }
            }
        }
    }
}

/** One pill-bar tab: selected icon sits on a filled rounded highlight, like the reference. */
@Composable
private fun FloatingTabItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    label: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.padding(horizontal = 4.dp),
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(20.dp),
            color = if (selected) colorScheme.primaryContainer else Color.Transparent,
            modifier = Modifier.size(width = 52.dp, height = 34.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                val iconSize = when (icon) {
                    AppIcons.Build -> 20.dp
                    AppIcons.BarChart -> 24.dp
                    else -> 22.dp
                }
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(iconSize),
                    tint = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
        )
    }
}

/** True when [entry] is a vehicle screen reached by swiping the car away rather than by relying on
 *  a navigation animation. */
private fun isSwipeEntry(entry: NavBackStackEntry): Boolean =
    entry.destination.route == ROUTE_VEHICLE &&
        !entry.arguments?.getString("fromSwipe").isNullOrEmpty()
