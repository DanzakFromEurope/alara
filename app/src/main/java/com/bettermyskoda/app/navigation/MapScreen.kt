package com.bettermyskoda.app.navigation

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
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bettermyskoda.app.R
import com.bettermyskoda.core.common.formatEpochMs
import com.bettermyskoda.core.data.RangePolygons
import com.bettermyskoda.core.data.VehicleRepository
import com.bettermyskoda.core.ui.components.Hairline
import com.bettermyskoda.core.ui.components.MicroLabel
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
    var loadingRange by remember { mutableStateOf(false) }
    var rangePolygons by remember { mutableStateOf<RangePolygons?>(null) }
    var mapView by remember { mutableStateOf<MapView?>(null) }
    val context = LocalContext.current

    val vin = selectedVin
    val account = accounts.find { vin != null && vin in it.vehicleVins }
    val cached by remember(vin) {
        if (vin != null) repository.cachedVehicle(vin) else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)
    val vehicle = cached?.state
    val parking = vehicle?.parkingPosition
    val latitude = parking?.latitude
    val longitude = parking?.longitude
    val totalRangeKm = vehicle?.fuelStatus?.totalRangeInKm
        ?: vehicle?.charging?.batteryRangeInMeters?.let { it / 1000.0 }
    val inMotion = parking?.state == "IN_MOTION"
    val label = account?.label?.takeIf { it.isNotBlank() } ?: vehicle?.name ?: "Your car"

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
                        Icons.Default.LocationOn,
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

        // Floating header instead of a top app bar, so the map stays edge to edge.
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth(),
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
                    val subtitleText = when {
                        showRange && loadingRange -> "Computing road range…"
                        showRange && rangePolygons != null -> {
                            val rp = rangePolygons!!
                            if (rp.roundTrip.isNotEmpty()) {
                                "Road range · ${rp.oneWayKm.roundToInt()} km (round-trip ${rp.roundTripKm.roundToInt()} km)"
                            } else {
                                "Road range · ${rp.oneWayKm.roundToInt()} km"
                            }
                        }
                        showRange && totalRangeKm != null -> "Estimated radius · ${totalRangeKm.roundToInt()} km"
                        inMotion -> "In motion — location hidden"
                        else -> "Parking position"
                    }
                    MicroLabel(subtitleText)
                }
                if (latitude != null && longitude != null && totalRangeKm != null && totalRangeKm >= 2.0) {
                    FilterChip(
                        selected = showRange,
                        onClick = { showRange = !showRange },
                        label = { Text("Range") },
                        leadingIcon = {
                            if (loadingRange) {
                                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Radar, contentDescription = null, Modifier.size(16.dp))
                            }
                        },
                        modifier = Modifier.padding(end = 6.dp),
                    )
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
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh location")
                    }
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
                            Icon(Icons.Default.Add, contentDescription = "Zoom in")
                        }
                        SmallFloatingActionButton(
                            onClick = { mapView?.controller?.zoomOut() },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Zoom out")
                        }
                        SmallFloatingActionButton(
                            onClick = { recenterKey++ },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = "Centre on car")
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
    modifier: Modifier = Modifier,
    onMapViewReady: (MapView?) -> Unit = {},
) {
    val context = LocalContext.current
    // Follows the app-wide theme choice, not the raw device setting.
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pinIcon = remember(context) { context.getDrawable(R.drawable.map_pin) }
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setTilesScaledToDpi(true)
        }
    }
    val point = remember(latitude, longitude) { GeoPoint(latitude, longitude) }
    // Created once, then repositioned.
    val markers = remember { arrayOfNulls<Marker>(1) }
    val rangeOverlays = remember { mutableListOf<Polygon>() }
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
                icon = pinIcon
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setOnMarkerClickListener { _, _ -> true }
                markers[0] = this
                map.overlays.add(this)
            }
            pin.position = point
            pin.title = label
            pin.setEnabled(markerVisible)
            // Night tiles: inverted + hue-rotated so the map does not glare behind the cards.
            map.overlayManager.tilesOverlay.setColorFilter(
                if (darkTheme) darkTileFilter else null,
            )

            // Update road-aware range polygons (or fallback circle) when toggled/loaded.
            val rangeSig = when {
                rangePolygons != null -> "road:${rangePolygons.oneWayKm}:${rangePolygons.oneWay.size}:${darkTheme}"
                fallbackRangeKm != null -> "circle:${fallbackRangeKm.roundToInt()}:${darkTheme}"
                else -> null
            }
            if (rangeSig != lastRangeSignature) {
                lastRangeSignature = rangeSig
                rangeOverlays.forEach { map.overlays.remove(it) }
                rangeOverlays.clear()

                val outerStroke = if (darkTheme) android.graphics.Color.argb(230, 120, 250, 174) else android.graphics.Color.argb(230, 14, 58, 47)
                val outerFill = if (darkTheme) android.graphics.Color.argb(68, 120, 250, 174) else android.graphics.Color.argb(72, 14, 58, 47)
                val innerStroke = if (darkTheme) android.graphics.Color.argb(215, 120, 250, 174) else android.graphics.Color.argb(210, 14, 58, 47)
                val innerFill = if (darkTheme) android.graphics.Color.argb(104, 120, 250, 174) else android.graphics.Color.argb(96, 14, 58, 47)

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

            if (!initialised) {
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
                    Icons.Default.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    if (!model.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        MicroLabel(model)
                    }
                }
                MicroLabel(asOfEpochMs?.let { formatEpochMs(it, "HH:mm") } ?: "")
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
                        Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Directions")
                    }
                    FilledTonalButton(
                        onClick = onCopy,
                        enabled = latitude != null && longitude != null,
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copy")
                    }
                }
            }
        }
    }
}
