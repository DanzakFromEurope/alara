package com.alara.app.navigation

import com.alara.core.ui.theme.AppIcons

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import com.alara.core.ui.components.AppOutlinedTextField
import androidx.compose.material3.rememberModalBottomSheetState
import com.alara.core.model.ParkingStop
import com.alara.core.model.haversineMeters
import com.alara.core.model.parkingStops
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.overlay.MapEventsOverlay
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.alara.app.R
import com.alara.core.common.formatEpochMs
import com.alara.core.data.RangePolygons
import com.alara.core.data.VehicleRepository
import com.alara.core.ui.components.Hairline
import com.alara.core.ui.components.MicroLabel
import com.alara.core.ui.theme.LocalDistanceUnit
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

/**
 * Parking position of the selected car on an OpenStreetMap map (osmdroid — no API key,
 * tiles from the OSM tile servers; the app identifies itself via User-Agent).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    repository: VehicleRepository,
) {
    val accounts by repository.accounts.collectAsState(initial = emptyList())
    val selectedVin by repository.lastVehicleVin.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var recenterKey by remember { mutableStateOf(0) }
    var showRange by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showPlacesSheet by remember { mutableStateOf(false) }
    var showSaveFavoriteDialog by remember { mutableStateOf(false) }
    var saveFavoriteTarget by remember { mutableStateOf<Triple<Double, Double, String?>?>(null) }
    var droppedPin by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var focusTarget by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var loadingRange by remember { mutableStateOf(false) }
    var rangePolygons by remember { mutableStateOf<RangePolygons?>(null) }
    var savedPlaces by remember { mutableStateOf<List<SavedPlace>>(emptyList()) }
    var mapView by remember { mutableStateOf<MapView?>(null) }
    val context = LocalContext.current

    androidx.compose.runtime.LaunchedEffect(Unit) {
        savedPlaces = SavedPlacesStore.load(context)
    }

    val vin = selectedVin
    val account = accounts.find { vin != null && vin in it.vehicleVins }
    val cached by remember(vin) {
        if (vin != null) repository.cachedVehicle(vin) else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)
    val history by remember(vin) {
        if (vin != null) repository.historyFor(vin) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val parkingStops = remember(history) { history.parkingStops() }
    val vehicle = cached?.state
    val parking = vehicle?.parkingPosition
    val latitude = parking?.latitude
    val longitude = parking?.longitude
    val totalRangeKm = vehicle?.fuelStatus?.totalRangeInKm
        ?: vehicle?.charging?.batteryRangeInMeters?.let { it / 1000.0 }
    val inMotion = parking?.state == "IN_MOTION"
    val label = account?.label?.takeIf { it.isNotBlank() } ?: vehicle?.name ?: "Your car"
    val matchingFavorite = remember(savedPlaces, latitude, longitude) {
        if (latitude == null || longitude == null) null
        else savedPlaces.firstOrNull { haversineMeters(it.latitude, it.longitude, latitude, longitude) <= 150.0 }
    }

    androidx.compose.runtime.LaunchedEffect(showRange, latitude, longitude, totalRangeKm) {
        if (!showRange || latitude == null || longitude == null || totalRangeKm == null || totalRangeKm < 2.0) {
            rangePolygons = null
            loadingRange = false
            return@LaunchedEffect
        }
        loadingRange = true
        try {
            rangePolygons = repository.rangePolygons(latitude, longitude, totalRangeKm)
        } finally {
            loadingRange = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (latitude != null && longitude != null) {
            OsmMap(
                latitude = latitude,
                longitude = longitude,
                label = label,
                markerVisible = !inMotion,
                recenterKey = recenterKey,
                rangePolygons = if (showRange) rangePolygons else null,
                fallbackRangeKm = if (showRange && !loadingRange && rangePolygons == null) totalRangeKm else null,
                historyStops = if (showHistory) parkingStops else emptyList(),
                savedPlaces = savedPlaces,
                droppedPin = droppedPin,
                onLongPress = { lat, lon -> droppedPin = lat to lon },
                focusTarget = focusTarget,
                onFocusConsumed = { focusTarget = null },
                modifier = Modifier.fillMaxSize(),
                onMapViewReady = { mapView = it },
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(32.dp),
                ) {
                    Icon(
                        AppIcons.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        if (vin == null) "No car selected" else "No parking position yet",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (vin == null) {
                            "Pick a car in the Garage tab and come back."
                        } else {
                            "The car has not reported a location. Pull to refresh in the Car tab."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // Floating header + map layer chips instead of a top app bar, so the map stays edge to edge.
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                        val distUnit = LocalDistanceUnit.current
                        val subtitleText = when {
                            showRange && loadingRange -> "Computing road range…"
                            showRange && rangePolygons != null -> {
                                val rp = rangePolygons!!
                                if (rp.roundTrip.isNotEmpty()) {
                                    "Road range · ${distUnit.formatDistance(rp.oneWayKm)} (round-trip ${distUnit.formatDistance(rp.roundTripKm)})"
                                } else {
                                    "Road range · ${distUnit.formatDistance(rp.oneWayKm)}"
                                }
                            }
                            showRange && totalRangeKm != null -> "Estimated radius · ${distUnit.formatDistance(totalRangeKm)}"
                            inMotion -> "In motion — location hidden"
                            matchingFavorite != null -> "Parked at ${matchingFavorite.name}"
                            else -> "Parking position"
                        }
                        MicroLabel(subtitleText)
                    }
                    FilledTonalIconButton(
                        onClick = {
                            if (vin != null && account != null && !refreshing) {
                                refreshing = true
                                scope.launch {
                                    try {
                                        repository.refreshVehicle(account, vin)
                                    } finally {
                                        refreshing = false
                                    }
                                }
                            }
                        },
                        enabled = vin != null && account != null && !refreshing,
                    ) {
                        if (refreshing) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(AppIcons.Refresh, contentDescription = "Refresh location")
                        }
                    }
                }
            }

            if (latitude != null && longitude != null) {
                val chipColors = FilterChipDefaults.elevatedFilterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    iconColor = MaterialTheme.colorScheme.primary,
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (totalRangeKm != null && totalRangeKm >= 2.0) {
                        ElevatedFilterChip(
                            selected = showRange,
                            onClick = { showRange = !showRange },
                            colors = chipColors,
                            elevation = FilterChipDefaults.elevatedFilterChipElevation(elevation = 4.dp),
                            label = { Text("Range") },
                            leadingIcon = {
                                if (loadingRange) {
                                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(AppIcons.Radar, contentDescription = null, Modifier.size(16.dp))
                                }
                            },
                        )
                    }
                    if (parkingStops.size > 1) {
                        ElevatedFilterChip(
                            selected = showHistory,
                            onClick = { showHistory = !showHistory },
                            colors = chipColors,
                            elevation = FilterChipDefaults.elevatedFilterChipElevation(elevation = 4.dp),
                            label = { Text("History") },
                            leadingIcon = {
                                Icon(AppIcons.History, contentDescription = null, Modifier.size(16.dp))
                            },
                        )
                    }
                    ElevatedFilterChip(
                        selected = showPlacesSheet || savedPlaces.isNotEmpty(),
                        onClick = { showPlacesSheet = true },
                        colors = chipColors,
                        elevation = FilterChipDefaults.elevatedFilterChipElevation(elevation = 4.dp),
                        label = {
                            Text(
                                if (savedPlaces.isEmpty()) "Places" else "Places (${savedPlaces.size})",
                            )
                        },
                        leadingIcon = {
                            Icon(AppIcons.Star, contentDescription = null, Modifier.size(16.dp))
                        },
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (latitude != null && longitude != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        "© OpenStreetMap",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SmallFloatingActionButton(
                            onClick = { mapView?.controller?.zoomIn() },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        ) {
                            Icon(AppIcons.Add, contentDescription = "Zoom in")
                        }
                        SmallFloatingActionButton(
                            onClick = { mapView?.controller?.zoomOut() },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        ) {
                            Icon(AppIcons.Remove, contentDescription = "Zoom out")
                        }
                        SmallFloatingActionButton(
                            onClick = { recenterKey++ },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        ) {
                            Icon(AppIcons.MyLocation, contentDescription = "Centre on car")
                        }
                    }
                }
            }
            droppedPin?.let { (pinLat, pinLon) ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    shadowElevation = 8.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Dropped pin", style = MaterialTheme.typography.titleSmall)
                            Text(
                                String.format(Locale.ROOT, "%.5f, %.5f", pinLat, pinLon),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                val uri = Uri.parse("geo:$pinLat,$pinLon?q=$pinLat,$pinLon(Dropped%20pin)")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                    .onFailure {
                                        Toast.makeText(context, "No maps app installed", Toast.LENGTH_SHORT).show()
                                    }
                            },
                        ) {
                            Icon(AppIcons.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Go")
                        }
                        FilledTonalIconButton(
                            onClick = {
                                saveFavoriteTarget = Triple(pinLat, pinLon, null)
                                showSaveFavoriteDialog = true
                            },
                        ) {
                            Icon(AppIcons.StarBorder, contentDescription = "Add to favorites")
                        }
                        IconButton(onClick = { droppedPin = null }, modifier = Modifier.size(32.dp)) {
                            Icon(AppIcons.Close, contentDescription = "Clear pin", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            LocationCard(
                title = label,
                model = vehicle?.name,
                address = parking?.formattedAddress,
                latitude = latitude,
                longitude = longitude,
                inMotion = inMotion,
                asOfEpochMs = vehicle?.fetchedAtEpochMs,
                isFavorite = matchingFavorite != null,
                onToggleFavorite = if (latitude != null && longitude != null && !inMotion) {
                    {
                        if (matchingFavorite != null) {
                            val updated = savedPlaces.filterNot { it.id == matchingFavorite.id }
                            savedPlaces = updated
                            scope.launch { SavedPlacesStore.save(context, updated) }
                        } else {
                            saveFavoriteTarget = Triple(latitude, longitude, parking?.formattedAddress)
                            showSaveFavoriteDialog = true
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                onDirections = {
                    if (latitude != null && longitude != null) {
                        val encodedLabel = Uri.encode(label)
                        val uri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            .onFailure {
                                Toast.makeText(context, "No maps app installed", Toast.LENGTH_SHORT).show()
                            }
                    }
                },
                onCopy = {
                    if (latitude != null && longitude != null) {
                        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        manager.setPrimaryClip(
                            ClipData.newPlainText("Coordinates", "$latitude, $longitude"),
                        )
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            Toast.makeText(context, "Coordinates copied", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }

        val favTarget = saveFavoriteTarget
        if (showSaveFavoriteDialog && favTarget != null) {
            SaveFavoriteDialog(
                defaultName = favTarget.third?.substringBefore(',') ?: "",
                onDismiss = {
                    showSaveFavoriteDialog = false
                    saveFavoriteTarget = null
                },
                onSave = { name ->
                    showSaveFavoriteDialog = false
                    val newPlace = SavedPlace(
                        name = name.trim(),
                        latitude = favTarget.first,
                        longitude = favTarget.second,
                        address = favTarget.third,
                    )
                    val updated = savedPlaces + newPlace
                    savedPlaces = updated
                    saveFavoriteTarget = null
                    droppedPin = null
                    scope.launch { SavedPlacesStore.save(context, updated) }
                },
            )
        }

        if (showPlacesSheet) {
            PlacesBottomSheet(
                savedPlaces = savedPlaces,
                parkingStops = parkingStops,
                onDismiss = { showPlacesSheet = false },
                onFocus = { lat, lon ->
                    showPlacesSheet = false
                    focusTarget = lat to lon
                },
                onDeleteFavorite = { place ->
                    val updated = savedPlaces.filterNot { it.id == place.id }
                    savedPlaces = updated
                    scope.launch { SavedPlacesStore.save(context, updated) }
                },
            )
        }
    }
}

private val invertTiles = ColorMatrix(
    floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f,
    ),
)

private val hueRotate180 = ColorMatrix(
    floatArrayOf(
        -0.574f, 1.430f, 0.144f, 0f, 0f,
        0.426f, 0.430f, 0.144f, 0f, 0f,
        0.426f, 1.430f, -0.856f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ),
)

/**
 * Raster OSM tiles have no night style, so they are inverted and the hue rotated back:
 * paper-white becomes near-black, roads and labels stay legible, parks keep their green.
 */
private val darkTileFilter = ColorMatrixColorFilter(
    ColorMatrix().apply {
        postConcat(invertTiles)
        postConcat(hueRotate180)
    },
)

@Composable
private fun OsmMap(
    latitude: Double,
    longitude: Double,
    label: String,
    markerVisible: Boolean,
    recenterKey: Int,
    rangePolygons: RangePolygons?,
    fallbackRangeKm: Double?,
    historyStops: List<ParkingStop>,
    savedPlaces: List<SavedPlace>,
    droppedPin: Pair<Double, Double>?,
    onLongPress: (Double, Double) -> Unit,
    focusTarget: Pair<Double, Double>?,
    onFocusConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    onMapViewReady: (MapView?) -> Unit = {},
) {
    val context = LocalContext.current
    // Follows the app-wide theme choice, not the raw device setting.
    val colorScheme = MaterialTheme.colorScheme
    val darkTheme = colorScheme.background.luminance() < 0.5f
    val pinBodyArgb = colorScheme.primaryContainer.toArgb()
    val pinGlyphArgb = if (darkTheme) colorScheme.primary.toArgb() else colorScheme.onPrimaryContainer.toArgb()
    val primaryArgb = colorScheme.primary.toArgb()
    val pinIcon = remember(context, pinBodyArgb, pinGlyphArgb) {
        buildThemedCarPin(context, pinBodyArgb, pinGlyphArgb)
    }
    val historyPinIcon = remember(context, pinBodyArgb, pinGlyphArgb) {
        buildThemedHistoryPin(context, pinBodyArgb, pinGlyphArgb)
    }
    val favoritePinIcon = remember(context) { context.getDrawable(R.drawable.map_pin_favorite) }
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setTilesScaledToDpi(true)
            overlays.add(
                MapEventsOverlay(
                    object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean = false
                        override fun longPressHelper(p: GeoPoint?): Boolean {
                            if (p != null) {
                                onLongPress(p.latitude, p.longitude)
                                return true
                            }
                            return false
                        }
                    },
                ),
            )
        }
    }
    val point = remember(latitude, longitude) { GeoPoint(latitude, longitude) }
    // Created once, then repositioned.
    val markers = remember { arrayOfNulls<Marker>(1) }
    val rangeOverlays = remember { mutableListOf<Polygon>() }
    val extraMarkers = remember { mutableListOf<Marker>() }
    var lastExtraSig by remember { mutableStateOf<String?>(null) }
    var lastRangeSignature by remember { mutableStateOf<String?>(null) }
    var centredKey by remember { mutableStateOf(-1) }
    var initialised by remember { mutableStateOf(false) }
    var lastPoint by remember { mutableStateOf<GeoPoint?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // Exposed so the zoom buttons outside the map can drive the controller.
    DisposableEffect(mapView) {
        onMapViewReady(mapView)
        onDispose { onMapViewReady(null) }
    }

    AndroidView(
        factory = { mapView },
        update = { map ->
            val pin = markers[0] ?: Marker(map).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setOnMarkerClickListener { _, _ -> true }
                markers[0] = this
                map.overlays.add(this)
            }
            pin.icon = pinIcon
            pin.position = point
            pin.title = label
            pin.setEnabled(markerVisible)
            // Night tiles: inverted + hue-rotated so the map does not glare behind the cards.
            map.overlayManager.tilesOverlay.setColorFilter(
                if (darkTheme) darkTileFilter else null,
            )

            // Update road-aware range polygons (or fallback circle) when toggled/loaded.
            val rangeSig = when {
                rangePolygons != null -> "road:${rangePolygons.oneWayKm}:${rangePolygons.oneWay.size}:${darkTheme}:$primaryArgb"
                fallbackRangeKm != null -> "circle:${fallbackRangeKm.roundToInt()}:${darkTheme}:$primaryArgb"
                else -> null
            }
            if (rangeSig != lastRangeSignature) {
                lastRangeSignature = rangeSig
                rangeOverlays.forEach { map.overlays.remove(it) }
                rangeOverlays.clear()

                val outerStroke = ColorUtils.setAlphaComponent(primaryArgb, 230)
                val outerFill = ColorUtils.setAlphaComponent(primaryArgb, 68)
                val innerStroke = ColorUtils.setAlphaComponent(primaryArgb, 215)
                val innerFill = ColorUtils.setAlphaComponent(primaryArgb, 100)

                var fitPoints: List<GeoPoint>? = null
                if (rangePolygons != null && rangePolygons.oneWay.size >= 3) {
                    val outerPts = rangePolygons.oneWay.map { GeoPoint(it.latitude, it.longitude) }
                    val outerPoly = Polygon(map).apply {
                        points = outerPts
                        fillPaint.color = outerFill
                        outlinePaint.color = outerStroke
                        outlinePaint.strokeWidth = 3.5f
                    }
                    rangeOverlays += outerPoly
                    map.overlays.add(0, outerPoly)
                    fitPoints = outerPts

                    if (rangePolygons.roundTrip.size >= 3) {
                        val innerPts = rangePolygons.roundTrip.map { GeoPoint(it.latitude, it.longitude) }
                        val innerPoly = Polygon(map).apply {
                            points = innerPts
                            fillPaint.color = innerFill
                            outlinePaint.color = innerStroke
                            outlinePaint.strokeWidth = 2.5f
                        }
                        rangeOverlays += innerPoly
                        map.overlays.add(1, innerPoly)
                    }
                } else if (fallbackRangeKm != null && fallbackRangeKm >= 2.0) {
                    val circlePts = Polygon.pointsAsCircle(point, fallbackRangeKm * 1000.0)
                    val circlePoly = Polygon(map).apply {
                        points = circlePts
                        fillPaint.color = outerFill
                        outlinePaint.color = outerStroke
                        outlinePaint.strokeWidth = 3.5f
                    }
                    rangeOverlays += circlePoly
                    map.overlays.add(0, circlePoly)
                    fitPoints = circlePts
                }

                if (fitPoints != null && fitPoints.size >= 3) {
                    val box = BoundingBox.fromGeoPoints(fitPoints)
                    map.post { map.zoomToBoundingBox(box, true, 120) }
                }
            }

            // Render past parking stop pins, saved favorite place pins, and any long-press dropped pin.
            val extraSig = "h:${historyStops.size}:${historyStops.firstOrNull()?.ts}|f:${savedPlaces.map { it.id }.joinToString(",")}|d:$droppedPin|t:$pinBodyArgb:$pinGlyphArgb"
            if (extraSig != lastExtraSig) {
                lastExtraSig = extraSig
                extraMarkers.forEach { map.overlays.remove(it) }
                extraMarkers.clear()

                // Skip the stop that overlaps the current car pin so they don't stack.
                historyStops.filter { stop ->
                    haversineMeters(stop.latitude, stop.longitude, latitude, longitude) > 80.0
                }.forEach { stop ->
                    val m = Marker(map).apply {
                        position = GeoPoint(stop.latitude, stop.longitude)
                        icon = historyPinIcon
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        title = stop.address?.substringBefore(',') ?: "Past stop"
                        snippet = formatEpochMs(stop.ts, "d MMM, HH:mm")
                    }
                    extraMarkers += m
                    map.overlays.add(m)
                }

                savedPlaces.forEach { place ->
                    val m = Marker(map).apply {
                        position = GeoPoint(place.latitude, place.longitude)
                        icon = favoritePinIcon
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = place.name
                        snippet = place.address?.substringBefore(',')
                    }
                    extraMarkers += m
                    map.overlays.add(m)
                }

                droppedPin?.let { (dLat, dLon) ->
                    val m = Marker(map).apply {
                        position = GeoPoint(dLat, dLon)
                        icon = favoritePinIcon
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = "Dropped pin"
                    }
                    extraMarkers += m
                    map.overlays.add(m)
                }
            }

            if (focusTarget != null) {
                val targetPoint = GeoPoint(focusTarget.first, focusTarget.second)
                map.controller.setZoom(16.5)
                map.controller.animateTo(targetPoint)
                onFocusConsumed()
            } else if (!initialised) {
                initialised = true
                lastPoint = point
                map.controller.setZoom(16.5)
                map.controller.setCenter(point)
            } else if (centredKey != recenterKey || lastPoint != point) {
                centredKey = recenterKey
                lastPoint = point
                map.controller.setZoom(16.5)
                map.controller.animateTo(point)
            }
            map.invalidate()
        },
        modifier = modifier,
    )
}

@Composable
private fun LocationCard(
    title: String,
    model: String?,
    address: String?,
    latitude: Double?,
    longitude: Double?,
    inMotion: Boolean,
    asOfEpochMs: Long?,
    isFavorite: Boolean,
    onToggleFavorite: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onDirections: () -> Unit,
    onCopy: () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    if (!model.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        MicroLabel(model)
                    }
                }
                MicroLabel(asOfEpochMs?.let { formatEpochMs(it, "HH:mm") } ?: "")
                if (onToggleFavorite != null) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (isFavorite) AppIcons.Star else AppIcons.StarBorder,
                            contentDescription = if (isFavorite) "Remove favorite" else "Save favorite",
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Hairline()
            Spacer(Modifier.height(12.dp))

            if (inMotion) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "The car is in motion, so its live location is hidden until it parks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                Text(
                    address ?: "Address not available",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (latitude != null && longitude != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        String.format(Locale.ROOT, "%.5f, %.5f", latitude, longitude),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onDirections,
                        enabled = latitude != null && longitude != null,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(AppIcons.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Directions")
                    }
                    FilledTonalButton(
                        onClick = onCopy,
                        enabled = latitude != null && longitude != null,
                    ) {
                        Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copy")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaveFavoriteDialog(
    defaultName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf(defaultName) }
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
                    AppIcons.Star,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "Save favorite place",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Hairline()

            Text(
                "Name this parking location (e.g. Home, Work) to pin it on the map.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            AppOutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Place name") },
                singleLine = true,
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
                    Text("Cancel")
                }
                Button(
                    onClick = { onSave(name) },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlacesBottomSheet(
    savedPlaces: List<SavedPlace>,
    parkingStops: List<ParkingStop>,
    onDismiss: () -> Unit,
    onFocus: (Double, Double) -> Unit,
    onDeleteFavorite: (SavedPlace) -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Favorite places", style = MaterialTheme.typography.titleMedium)
            if (savedPlaces.isEmpty()) {
                Text(
                    "No favorites yet — tap the star on the parking card to save the car's current spot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    savedPlaces.forEach { place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onFocus(place.latitude, place.longitude) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                AppIcons.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(place.name, style = MaterialTheme.typography.bodyMedium)
                                place.address?.takeIf { it.isNotBlank() }?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteFavorite(place) }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    AppIcons.Delete,
                                    contentDescription = "Delete favorite",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (parkingStops.isNotEmpty()) {
                Hairline()
                Text("Recent parking stops", style = MaterialTheme.typography.titleMedium)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    parkingStops.take(10).forEach { stop ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onFocus(stop.latitude, stop.longitude) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                AppIcons.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stop.address?.substringBefore(',') ?: "Parking stop",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                )
                                Text(
                                    buildString {
                                        append(formatEpochMs(stop.ts, "d MMM, HH:mm"))
                                        stop.mileageKm?.let { append(" · $it km") }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildThemedCarPin(
    context: Context,
    bodyArgb: Int,
    glyphArgb: Int,
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val w = (46f * density).roundToInt().coerceAtLeast(1)
    val h = (58f * density).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val sx = w / 46f
    val sy = h / 58f
    canvas.scale(sx, sy)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Soft ground shadow at pin tip
    paint.style = Paint.Style.FILL
    paint.color = 0x24000000
    canvas.drawOval(14f, 50.8f, 32f, 57.2f, paint)

    // Crisp white outer teardrop border
    val outerPath = Path().apply {
        moveTo(23f, 54f)
        cubicTo(23f, 54f, 42f, 34.5f, 42f, 21.5f)
        arcTo(4f, 2.5f, 42f, 40.5f, 0f, -180f, false)
        cubicTo(4f, 34.5f, 23f, 54f, 23f, 54f)
        close()
    }
    paint.color = android.graphics.Color.WHITE
    canvas.drawPath(outerPath, paint)

    // Theme-colored teardrop body
    val innerPath = Path().apply {
        moveTo(23f, 50.5f)
        cubicTo(23f, 50.5f, 39.2f, 33.2f, 39.2f, 21.5f)
        arcTo(6.8f, 5.3f, 39.2f, 37.7f, 0f, -180f, false)
        cubicTo(6.8f, 33.2f, 23f, 50.5f, 23f, 50.5f)
        close()
    }
    paint.color = bodyArgb
    canvas.drawPath(innerPath, paint)

    // Subtle accent inner ring
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1.2f
    paint.color = ColorUtils.setAlphaComponent(glyphArgb, 90)
    canvas.drawCircle(23f, 21.5f, 12.5f, paint)

    // Custom automotive car icon centered in the teardrop head
    val carDrawable = ContextCompat.getDrawable(
        context,
        com.alara.core.ui.R.drawable.ic_nav_car,
    )?.mutate()
    if (carDrawable != null) {
        DrawableCompat.setTint(carDrawable, glyphArgb)
        carDrawable.setBounds(13, 11, 33, 31)
        carDrawable.draw(canvas)
    }

    return BitmapDrawable(context.resources, bitmap)
}

private fun buildThemedHistoryPin(
    context: Context,
    bodyArgb: Int,
    glyphArgb: Int,
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val size = (24f * density).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val s = size / 24f
    canvas.scale(s, s)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(12f, 12f, 9f, paint)
    paint.color = bodyArgb
    canvas.drawCircle(12f, 12f, 6.5f, paint)
    paint.color = glyphArgb
    canvas.drawCircle(12f, 12f, 2.8f, paint)

    return BitmapDrawable(context.resources, bitmap)
}
