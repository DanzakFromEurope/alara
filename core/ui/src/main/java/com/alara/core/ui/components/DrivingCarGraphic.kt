package com.alara.core.ui.components

import com.alara.core.ui.theme.AppIcons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.alara.core.model.VehiclePaint
import com.alara.core.model.matchSkodaPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Normalized wheel circle in bitmap coordinates (0..1 relative to bitmap width/height). */
private data class NormalizedWheel(
    val cxFraction: Float,
    val cyFraction: Float,
    val radiusHeightFraction: Float,
)

private data class LoadedCarArt(
    val image: ImageBitmap,
    val wheels: List<NormalizedWheel>,
    /** Body colour sampled from the render, 0xRRGGBB. */
    val colour: Int?,
)

/** Bounded in-memory LRU cache of cropped car renders + detected wheel circles keyed by renderUrl. */
private val carArtCache = LruCache<String, LoadedCarArt>(6)

/**
 * Folder for renders processed in an earlier run. The suffix is a format version: bump it when the
 * crop, the wheel detection or the stored fields change, so stale files are never paired with new
 * processing.
 */
private const val CAR_ART_DIR = "car-art-v4"

/**
 * Filename stem for [renderUrl]. Only the path is hashed, because tokens in the query string are
 * refreshed by the API and must not orphan an otherwise identical render.
 */
private fun carArtKey(renderUrl: String): String =
    renderUrl.substringBefore('?').substringBefore('#').hashCode().toUInt().toString(16)

private fun carArtFile(context: Context, key: String, extension: String) =
    File(File(context.cacheDir, CAR_ART_DIR), "$key.$extension")

/** Leaving the screen: starts from rest and keeps picking up speed the whole way out. */
private val accelerateEasing = CubicBezierEasing(0.4f, 0.0f, 1.0f, 1.0f)

/**
 * Arriving after a swipe: already rolling at a calm pace and settling, the way a car rolls up and
 * stops. Deliberately gentler than [departEasing], so the departure reads quicker to the eye than
 * the car that follows it in.
 */
private val arriveEasing = CubicBezierEasing(0.3f, 0.4f, 0.3f, 1.0f)

/**
 * Leaving after a swipe: the flick already gave the car momentum, so it continues at that speed and
 * keeps accelerating off the edge.
 */
private val departEasing = CubicBezierEasing(0.2f, 0.45f, 0.8f, 0.75f)

/**
 * Loads [renderUrl] and saves the result, so the expensive part — cropping and wheel detection —
 * happens once per car and later runs only decode the crop.
 */
private suspend fun loadCarArt(
    context: Context,
    imageLoader: ImageLoader,
    renderUrl: String,
): LoadedCarArt? {
    val key = carArtKey(renderUrl)
    readSavedCarArt(context, key)?.let { return it }
    val art = fetchCarArt(context, imageLoader, renderUrl) ?: return null
    saveCarArt(context, key, art)
    return art
}

/** Downloads [renderUrl], crops the empty padding around the car and detects its wheels. */
private suspend fun fetchCarArt(
    context: Context,
    imageLoader: ImageLoader,
    renderUrl: String,
): LoadedCarArt? = withContext(Dispatchers.Default) {
    val request = ImageRequest.Builder(context)
        .data(renderUrl)
        .allowHardware(false)
        .build()
    val result = imageLoader.execute(request)
    if (result is SuccessResult) {
        val rawBmp = result.image.toBitmap()
        val cropped = cropTransparentPadding(rawBmp)
        val wheels = detectWheelCircles(cropped)
        LoadedCarArt(
            image = cropped.asImageBitmap(),
            wheels = wheels,
            colour = sampleBodyColour(cropped, wheels),
        )
    } else {
        null
    }
}

/** Crop and wheels saved by an earlier run, or null when there is nothing usable to reuse. */
private suspend fun readSavedCarArt(context: Context, key: String): LoadedCarArt? =
    withContext(Dispatchers.IO) {
        val png = carArtFile(context, key, "png")
        val wheels = carArtFile(context, key, "wheels")
        if (!png.exists() || !wheels.exists()) return@withContext null
        runCatching {
            val bitmap = requireNotNull(BitmapFactory.decodeFile(png.absolutePath))
            val circles = wheels.readLines()
                .filter { it.isNotBlank() }
                .map { line ->
                    val (cx, cy, radius) = line.split(',').map { it.toFloat() }
                    NormalizedWheel(cx, cy, radius)
                }
            val colour = carArtFile(context, key, "colour")
                .takeIf { it.exists() }
                ?.readText()
                ?.trim()
                ?.toIntOrNull(16)
            LoadedCarArt(bitmap.asImageBitmap(), circles, colour)
        }.getOrNull()
    }

private suspend fun saveCarArt(context: Context, key: String, art: LoadedCarArt) {
    withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, CAR_ART_DIR).apply { mkdirs() }
            FileOutputStream(File(dir, "$key.png")).use { out ->
                art.image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            File(dir, "$key.wheels").writeText(
                art.wheels.joinToString("\n") { wheel ->
                    "${wheel.cxFraction},${wheel.cyFraction},${wheel.radiusHeightFraction}"
                },
            )
            art.colour?.let { File(dir, "$key.colour").writeText("%06X".format(it)) }
        }
    }
}

/**
 * Warms the art cache for a car that is about to be swiped in, so its entrance starts with the art
 * already on stage instead of holding the stage while the render downloads.
 */
suspend fun preloadCarArt(renderUrl: String?, context: Context, imageLoader: ImageLoader) {
    if (renderUrl.isNullOrBlank() || carArtCache[renderUrl] != null) return
    val loaded = loadCarArt(context, imageLoader, renderUrl) ?: return
    carArtCache.put(renderUrl, loaded)
}

/** True once [renderUrl]'s art is ready to draw, so a caller can wait instead of loading it twice. */
fun isCarArtReady(renderUrl: String?): Boolean = renderUrl != null && carArtCache[renderUrl] != null

/**
 * Paint named from the colour sampled off [renderUrl]'s render, or null while the art has not been
 * processed. Waits a few seconds for the stage to finish its crop, so a caller that composes before
 * the render is ready still gets an answer instead of an empty row.
 */
suspend fun sampledCarPaint(context: Context, renderUrl: String?): VehiclePaint? {
    if (renderUrl.isNullOrBlank()) return null
    val key = carArtKey(renderUrl)
    repeat(24) {
        val colour = carArtCache[renderUrl]?.colour ?: readSavedColour(context, key)
        colour?.let { return matchSkodaPaint(it) }
        delay(150)
    }
    return null
}

private suspend fun readSavedColour(context: Context, key: String): Int? = withContext(Dispatchers.IO) {
    runCatching {
        val file = carArtFile(context, key, "colour")
        if (file.exists()) file.readText().trim().toIntOrNull(16) else null
    }.getOrNull()
}

/** Running sums for one colour bucket, so a bucket needs no per-pixel list. */
private class ColourBucket {
    var count = 0
    var red = 0L
    var green = 0L
    var blue = 0L

    fun add(other: ColourBucket) {
        count += other.count
        red += other.red
        green += other.green
        blue += other.blue
    }

    fun averageRgb(): Int? {
        if (count == 0) return null
        val r = (red / count).toInt()
        val g = (green / count).toInt()
        val b = (blue / count).toInt()
        return (r shl 16) or (g shl 8) or b
    }
}

/** Bands of luminance for neutral paint, so the lit part of the body can be averaged on its own. */
private const val NEUTRAL_BANDS = 24

/**
 * Body colour of a render as 0xRRGGBB: the most common strongly coloured tone, or the average
 * neutral tone for white, silver and black cars. Tyres, rims, glass and highlights are skipped, so
 * the result is the paint rather than the trim. Neutral paint is averaged over the lit part of the
 * body only, because shading drags a white car down into silver.
 */
private fun sampleBodyColour(bitmap: Bitmap, wheels: List<NormalizedWheel>): Int? {
    val width = bitmap.width
    val height = bitmap.height
    if (width < 16 || height < 16) return null
    val step = max(1, width / 160)
    val aspect = width.toFloat() / height
    val hueBuckets = Array(24) { ColourBucket() }
    val neutralBands = Array(NEUTRAL_BANDS) { ColourBucket() }
    val hsv = FloatArray(3)
    var considered = 0
    var coloured = 0
    var y = 0
    while (y < height) {
        var x = 0
        while (x < width) {
            val pixel = bitmap.getPixel(x, y)
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha > 200 && !insideWheel(wheels, x.toFloat() / width, y.toFloat() / height, aspect)) {
                val red = (pixel shr 16) and 0xFF
                val green = (pixel shr 8) and 0xFF
                val blue = pixel and 0xFF
                Color.RGBToHSV(red, green, blue, hsv)
                val value = hsv[2]
                val saturation = hsv[1]
                if (value > 0.10f) {
                    considered++
                    if (saturation >= 0.18f && value <= 0.97f) {
                        val bucket = hueBuckets[(hsv[0] / 15f).toInt().coerceIn(0, 23)]
                        bucket.count++
                        bucket.red += red
                        bucket.green += green
                        bucket.blue += blue
                        coloured++
                    } else if (saturation < 0.18f && value in 0.12f..0.96f) {
                        val bucket = neutralBands[(value * NEUTRAL_BANDS).toInt().coerceIn(0, NEUTRAL_BANDS - 1)]
                        bucket.count++
                        bucket.red += red
                        bucket.green += green
                        bucket.blue += blue
                    }
                }
            }
            x += step
        }
        y += step
    }
    if (considered == 0) return null
    if (coloured >= considered * 0.12) {
        // Score over neighbouring bins too, so a red sitting near 355° is not split in half.
        var bestHue = 0
        var bestScore = -1
        for (hue in 0 until 24) {
            val score = hueBuckets[(hue + 23) % 24].count + hueBuckets[hue].count +
                hueBuckets[(hue + 1) % 24].count
            if (score > bestScore) {
                bestScore = score
                bestHue = hue
            }
        }
        val sum = ColourBucket()
        for (offset in -1..1) sum.add(hueBuckets[(bestHue + offset + 24) % 24])
        return sum.averageRgb()
    }
    val neutralCount = neutralBands.sumOf { it.count }
    if (neutralCount == 0) return null
    val wanted = (neutralCount * 0.4).toInt().coerceAtLeast(1)
    var kept = 0
    var first = NEUTRAL_BANDS - 1
    while (first > 0 && kept < wanted) {
        kept += neutralBands[first].count
        if (kept < wanted) first--
    }
    val lit = ColourBucket()
    for (band in first until NEUTRAL_BANDS) lit.add(neutralBands[band])
    return lit.averageRgb()
}

private fun insideWheel(
    wheels: List<NormalizedWheel>,
    x: Float,
    y: Float,
    aspect: Float,
): Boolean = wheels.any { wheel ->
    val dx = (x - wheel.cxFraction) * aspect
    val dy = y - wheel.cyFraction
    hypot(dx, dy) < wheel.radiusHeightFraction * 1.25f
}

/** How the car arrives on the stage when it first appears. */
enum class CarEntrance {
    /** Cold entry: rolls in from the right edge and brakes to a stop. */
    DriveIn,

    /** Swiped to the next car, so the row kept moving left: this car rolls in from the right. */
    RollIn,

    /** Swiped to the previous car, so the row moved right: this car reverses in from the left. */
    ReverseIn,

    /** Already on stage (e.g. the stage was re-composed by scrolling back to the top). */
    Parked,
}

/**
 * Top-of-screen car stage inspired by the official MySkoda app:
 * - Drives in from the right edge and brakes to a stop ~2/3 across from the right.
 * - Spins the car's actual wheels in sync with horizontal travel (zero slip).
 * - When [exitRequested] becomes true, sprints off the left edge and calls
 *   [onExitAnimationFinished] so the caller can switch tabs.
 *
 * @param entrance where the car comes from when the stage appears; [CarEntrance.Parked] places
 *   it at rest instead, so a stage that was disposed and re-composed (scrolling back to the top)
 *   does not replay the entrance.
 * @param onEntranceFinished called once the entrance has finished, so the caller can remember it.
 */
@Composable
fun DrivingCarStage(
    renderUrl: String?,
    imageLoader: ImageLoader,
    exitRequested: Boolean,
    onExitAnimationFinished: () -> Unit,
    modifier: Modifier = Modifier,
    entrance: CarEntrance = CarEntrance.DriveIn,
    onEntranceFinished: () -> Unit = {},
    carCount: Int = 1,
    currentCarIndex: Int = 0,
    onSwipeNextCar: (() -> Unit)? = null,
    onSwipePreviousCar: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var carArt by remember(renderUrl) {
        mutableStateOf<LoadedCarArt?>(renderUrl?.let { carArtCache[it] })
    }
    // True once the load attempt is over, whether it produced art or not.
    var artSettled by remember(renderUrl) { mutableStateOf(false) }

    LaunchedEffect(renderUrl, imageLoader) {
        artSettled = false
        if (renderUrl.isNullOrBlank()) {
            carArt = null
            artSettled = true
            return@LaunchedEffect
        }
        carArtCache[renderUrl]?.let { cached ->
            carArt = cached
            artSettled = true
            return@LaunchedEffect
        }
        val loaded = loadCarArt(context, imageLoader, renderUrl)
        if (loaded != null) {
            carArtCache.put(renderUrl, loaded)
        }
        carArt = loaded
        artSettled = true
    }

    val latestOnExit by rememberUpdatedState(onExitAnimationFinished)
    val latestOnEntrance by rememberUpdatedState(onEntranceFinished)
    val latestOnNext by rememberUpdatedState(onSwipeNextCar)
    val latestOnPrev by rememberUpdatedState(onSwipePreviousCar)
    val fallbackTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    val dotActive = MaterialTheme.colorScheme.primary
    val dotIdle = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val scope = rememberCoroutineScope()
    val canSwipe = carCount > 1 && (onSwipeNextCar != null || onSwipePreviousCar != null)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val stageWidthPx = with(density) { maxWidth.toPx() }
        val stageHeightPx = with(density) { maxHeight.toPx() }
        val swipeThresholdPx = with(density) { 56.dp.toPx() }

        // Normalized horizontal progress:
        //  +1.0 = off-screen right
        //   0.0 = resting position (~2/3 across from right)
        //  -1.0 = off-screen left
        val travelProgress = remember { Animatable(1f) }
        var isSwipingOut by remember { mutableStateOf(false) }

        // Same linear rolling speed (px/s) for both drive-in and drive-off.
        val speedPxPerSec = (stageWidthPx * 0.42f).coerceAtLeast(180f)
        val approxDrawW = stageWidthPx * 1.32f
        val driveInDistPx = approxDrawW * (2f / 3f + 0.05f)
        val driveOutDistPx = stageWidthPx + approxDrawW * (1.05f - 2f / 3f)
        val driveInMs = ((driveInDistPx / speedPxPerSec) * 1000f).roundToInt().coerceIn(900, 2600)
        // Leaving covers more ground than arriving, so it needs its own (much higher) speed
        // to stay out of the way of whatever comes next.
        val driveOutMs = ((driveOutDistPx / (speedPxPerSec * 7f)) * 1000f).roundToInt().coerceIn(220, 420)
        // Swipes use two speeds, both measured over the short right-hand distance: the car rolls in
        // over it in 1.17 s and leaves over it in 0.2 s, so the departure is nearly 6x quicker.
        // The opposite direction gets proportionally longer because the distance differs: to the
        // right only the nose has to clear the edge, to the left the whole body has to.
        val distanceRatio = driveOutDistPx / driveInDistPx
        val arriveFromRightMs = 1170
        val leaveToRightMs = 200
        val arriveFromLeftMs = (arriveFromRightMs * distanceRatio).roundToInt()
        val leaveToLeftMs = (leaveToRightMs * distanceRatio).roundToInt()

        // Entrance when the stage first appears. Waits for the art: otherwise the animation
        // plays behind the placeholder and the car pops into its resting spot at the end.
        LaunchedEffect(carArt != null) {
            if (carArt == null) return@LaunchedEffect
            when (entrance) {
                CarEntrance.Parked -> travelProgress.snapTo(0f)
                CarEntrance.DriveIn -> {
                    // Steady natural roll to a gentle stop.
                    travelProgress.snapTo(1f)
                    travelProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = driveInMs,
                            easing = CubicBezierEasing(0.22f, 0.78f, 0.36f, 1.0f),
                        ),
                    )
                    latestOnEntrance()
                }
                CarEntrance.RollIn -> {
                    // The row kept moving left, so this car comes in from the right the same way.
                    travelProgress.snapTo(1f)
                    travelProgress.animateTo(0f, tween(arriveFromRightMs, easing = arriveEasing))
                    latestOnEntrance()
                }
                CarEntrance.ReverseIn -> {
                    // The row moved right, so this car backs into frame from the left.
                    travelProgress.snapTo(-1f)
                    travelProgress.animateTo(0f, tween(arriveFromLeftMs, easing = arriveEasing))
                    latestOnEntrance()
                }
            }
        }

        // Drive-off animation before switching away from the Car tab.
        LaunchedEffect(exitRequested) {
            if (exitRequested && !isSwipingOut) {
                travelProgress.animateTo(
                    targetValue = -1f,
                    animationSpec = tween(
                        durationMillis = driveOutMs,
                        easing = accelerateEasing,
                    ),
                )
                latestOnExit()
            }
        }

        val swipeModifier = if (canSwipe) {
            Modifier.pointerInput(carCount) {
                var totalDragPx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDragPx = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        if (isSwipingOut || exitRequested) return@detectHorizontalDragGestures
                        totalDragPx += dragAmount
                        // Follow the finger 1:1 — a step to the left spans more pixels per
                        // unit of progress than a step to the right, since the whole body
                        // has to clear the edge there.
                        val dragDistPx = if (dragAmount < 0f) driveOutDistPx else driveInDistPx
                        val deltaProgress = (dragAmount / dragDistPx)
                        scope.launch {
                            travelProgress.snapTo((travelProgress.value + deltaProgress).coerceIn(-0.45f, 0.45f))
                        }
                    },
                    onDragCancel = {
                        if (isSwipingOut || exitRequested) return@detectHorizontalDragGestures
                        scope.launch {
                            travelProgress.animateTo(0f, tween(220))
                        }
                    },
                    onDragEnd = {
                        if (isSwipingOut || exitRequested) return@detectHorizontalDragGestures
                        when {
                            totalDragPx <= -swipeThresholdPx && latestOnNext != null -> {
                                isSwipingOut = true
                                scope.launch {
                                    travelProgress.animateTo(
                                        targetValue = -1f,
                                        animationSpec = tween(
                                            durationMillis = leaveToLeftMs,
                                            easing = departEasing,
                                        ),
                                    )
                                    latestOnNext?.invoke()
                                }
                            }
                            totalDragPx >= swipeThresholdPx && latestOnPrev != null -> {
                                isSwipingOut = true
                                scope.launch {
                                    travelProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(
                                            durationMillis = leaveToRightMs,
                                            easing = departEasing,
                                        ),
                                    )
                                    latestOnPrev?.invoke()
                                }
                            }
                            else -> {
                                scope.launch {
                                    travelProgress.animateTo(0f, tween(220))
                                }
                            }
                        }
                    },
                )
            }
        } else {
            Modifier
        }

        val art = carArt
        if (art == null) {
            // A swipe entrance keeps the car off stage until the art arrives, so the stage stays
            // empty instead of parking a placeholder where the car is about to land. Cold starts
            // and failed loads get the placeholder while the rest of the screen fills in.
            val showPlaceholder = entrance == CarEntrance.DriveIn || artSettled
            Box(Modifier.fillMaxSize().then(swipeModifier), contentAlignment = Alignment.Center) {
                if (showPlaceholder) {
                    Icon(
                        AppIcons.DirectionsCar,
                        contentDescription = null,
                        tint = fallbackTint,
                        modifier = Modifier.fillMaxSize(0.45f),
                    )
                }
            }
            return@BoxWithConstraints
        }

        val clipPath = remember { Path() }

        Canvas(modifier = Modifier.fillMaxSize().then(swipeModifier)) {
            val bmpW = art.image.width.toFloat().coerceAtLeast(1f)
            val bmpH = art.image.height.toFloat().coerceAtLeast(1f)
            val aspect = bmpW / bmpH

            // On large screens (tablets >= 600dp), show the full car centered with comfortable
            // margins instead of the phone's 2/3rds side-crop.
            val isWideStage = maxWidth >= 600.dp
            val maxCarHeight = stageHeightPx * 0.88f
            val targetCarWidth = if (isWideStage) stageWidthPx * 0.78f else stageWidthPx * 1.32f
            var drawW = targetCarWidth
            var drawH = drawW / aspect
            if (drawH > maxCarHeight) {
                drawH = maxCarHeight
                drawW = drawH * aspect
            }

            // Resting X: centered on tablets; on phones show ~2/3 of long estates while aligning
            // shorter hatchbacks to ~14% left nose margin.
            val restLeftX = if (isWideStage) {
                (stageWidthPx - drawW) * 0.5f
            } else {
                (stageWidthPx - drawW * (2f / 3f)).coerceAtMost(stageWidthPx * 0.14f)
            }
            val offRightX = stageWidthPx + drawW * 0.05f
            val offLeftX = -drawW * 1.05f

            val p = travelProgress.value
            val currentLeftX = if (p >= 0f) {
                restLeftX + (offRightX - restLeftX) * p
            } else {
                restLeftX + (restLeftX - offLeftX) * p
            }
            val topY = (stageHeightPx - drawH) * 0.5f

            // Physical wheel rotation coupled to horizontal travel distance (zero slip).
            // The detected radius is the alloy rim (~75% of the full tire rolling radius).
            val deltaX = currentLeftX - restLeftX
            val rimRadiusPx = (art.wheels.firstOrNull()?.radiusHeightFraction ?: 0.155f) * drawH
            val rollingRadiusPx = rimRadiusPx / 0.75f
            val wheelAngleDeg = if (rollingRadiusPx > 1f) {
                ((deltaX / rollingRadiusPx) * (180.0 / PI)).toFloat()
            } else {
                0f
            }

            val dstOffset = IntOffset(currentLeftX.roundToInt(), topY.roundToInt())
            val dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))

            // 1. Draw the full car body.
            drawImage(
                image = art.image,
                dstOffset = dstOffset,
                dstSize = dstSize,
            )

            // 2. Overlay each wheel circle rotated by wheelAngleDeg so the real rims spin.
            if (wheelAngleDeg != 0f) {
                art.wheels.forEach { wheel ->
                    val cx = currentLeftX + wheel.cxFraction * drawW
                    val cy = topY + wheel.cyFraction * drawH
                    val radius = wheel.radiusHeightFraction * drawH
                    clipPath.reset()
                    clipPath.addOval(Rect(center = Offset(cx, cy), radius = radius))
                    clipPath(clipPath) {
                        rotate(degrees = wheelAngleDeg, pivot = Offset(cx, cy)) {
                            drawImage(
                                image = art.image,
                                dstOffset = dstOffset,
                                dstSize = dstSize,
                            )
                        }
                    }
                }
            }
        }

        if (carCount > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(carCount) { idx ->
                    Box(
                        modifier = Modifier
                            .size(if (idx == currentCarIndex) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (idx == currentCarIndex) dotActive else dotIdle),
                    )
                }
            }
        }
    }
}

/**
 * Crops excess transparent padding around a side-profile car render so sizing and
 * 2/3 framing are based on the actual car body rather than empty canvas margins, then
 * fades the ground shadow back out at the edge the crop just made.
 */
private fun cropTransparentPadding(bitmap: Bitmap): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 16 || h < 16) return bitmap

    val step = max(1, w / 240)
    var minX = w
    var maxX = 0
    var minY = h
    var maxY = 0
    for (y in 0 until h step step) {
        for (x in 0 until w step step) {
            if (((bitmap.getPixel(x, y) ushr 24) and 0xFF) > 16) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }
    if (maxX <= minX || maxY <= minY) return bitmap
    val pad = step * 2
    val left = (minX - pad).coerceAtLeast(0)
    val top = (minY - pad).coerceAtLeast(0)
    val right = (maxX + pad).coerceAtMost(w - 1)
    val bottom = (maxY + pad).coerceAtMost(h - 1)
    val cropW = (right - left + 1).coerceAtLeast(1)
    val cropH = (bottom - top + 1).coerceAtLeast(1)
    val cropped = if (cropW == w && cropH == h) {
        bitmap
    } else {
        Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
    }
    return fadeShadowEdges(cropped)
}

/** Alpha at or below this is ground shadow rather than paint, glass or rubber. */
private const val SHADOW_ALPHA = 64

/**
 * Fades the ground shadow out towards the left and right edges. The crop follows the car body, so it
 * slices the shadow's thin tail mid-gradient and that cut reads as a straight line under the nose and
 * tail — plainest on a short car like the Citigo, whose shadow reaches well past the body. The ramp
 * covers three quarters of the gap to the body, so no part of the car itself is touched.
 */
private fun fadeShadowEdges(bitmap: Bitmap): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 8 || h < 2) return bitmap
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    fun gapToBody(direction: Int): Int {
        var x = if (direction > 0) 0 else w - 1
        var gap = 0
        while (gap < w / 8) {
            var strongest = 0
            for (y in 0 until h) {
                val alpha = (pixels[y * w + x] ushr 24) and 0xFF
                if (alpha > strongest) strongest = alpha
            }
            // Nothing left to soften at a clean edge, and anything opaque is the car.
            if (strongest == 0 || strongest > SHADOW_ALPHA) break
            gap++
            x += direction
        }
        return gap
    }

    val leftFade = gapToBody(1) * 3 / 4
    val rightFade = gapToBody(-1) * 3 / 4
    if (leftFade == 0 && rightFade == 0) return bitmap
    for (y in 0 until h) {
        val row = y * w
        for (i in 0 until leftFade) {
            pixels[row + i] = pixels[row + i].withAlphaScaled(i.toFloat() / leftFade)
        }
        for (i in 0 until rightFade) {
            val at = row + w - 1 - i
            pixels[at] = pixels[at].withAlphaScaled(i.toFloat() / rightFade)
        }
    }
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { faded ->
        faded.setPixels(pixels, 0, w, 0, 0, w, h)
    }
}

private fun Int.withAlphaScaled(factor: Float): Int {
    val alpha = (((this ushr 24) and 0xFF) * factor).toInt()
    return (this and 0x00FFFFFF) or (alpha shl 24)
}

/**
 * Two-stage universal wheel-rim detector:
 * 1. Coarse dark-tire localization on a ~260px downsampled image.
 * 2. Full-resolution inward radial scan (96 rays from the dark rubber tire to the outermost
 *    machined rim-lip edge) + RANSAC & Kasa least-squares circle fit for sub-pixel hub & rim accuracy.
 */
private fun detectWheelCircles(bitmap: Bitmap): List<NormalizedWheel> {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 32 || h < 32) return defaultWheels()

    // Extract full-res luma & alpha once for fast O(1) ray lookups.
    val fullPixels = IntArray(w * h)
    bitmap.getPixels(fullPixels, 0, w, 0, 0, w, h)
    val fullAlpha = IntArray(w * h)
    val fullLuma = FloatArray(w * h)
    for (i in fullPixels.indices) {
        val p = fullPixels[i]
        fullAlpha[i] = (p ushr 24) and 0xFF
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF
        fullLuma[i] = 0.299f * r + 0.587f * g + 0.114f * b
    }

    // --- Stage 1: Coarse localization on ~260px wide downsample ---
    val sw = min(w, 260)
    val scale = sw.toFloat() / w.toFloat()
    val sh = (h * scale).roundToInt().coerceAtLeast(16)
    val small = if (sw == w && sh == h) bitmap else Bitmap.createScaledBitmap(bitmap, sw, sh, true)
    val sPixels = IntArray(sw * sh)
    small.getPixels(sPixels, 0, sw, 0, 0, sw, sh)
    if (small !== bitmap) small.recycle()

    val sAlpha = IntArray(sw * sh)
    val sLuma = FloatArray(sw * sh)
    for (i in sPixels.indices) {
        val p = sPixels[i]
        sAlpha[i] = (p ushr 24) and 0xFF
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF
        sLuma[i] = 0.299f * r + 0.587f * g + 0.114f * b
    }

    val dirsC = 24
    val cosC = FloatArray(dirsC) { i -> cos(2.0 * PI * i / dirsC).toFloat() }
    val sinC = FloatArray(dirsC) { i -> sin(2.0 * PI * i / dirsC).toFloat() }

    fun coarseScore(cx: Float, cy: Float, tireR: Float): Float {
        val rRub = tireR * 0.88f
        val rIn = tireR * 0.52f
        var dark = 0f
        var sumIn = 0f
        var sumInSq = 0f
        for (i in 0 until dirsC) {
            val rx = (cx + cosC[i] * rRub).roundToInt()
            val ry = (cy + sinC[i] * rRub).roundToInt()
            if (rx !in 0 until sw || ry !in 0 until sh) return -1e6f
            val rIdx = ry * sw + rx
            if (sAlpha[rIdx] < 210) return -1e6f
            val lr = sLuma[rIdx]
            dark += when {
                lr < 55f -> 2.0f
                lr < 85f -> 0.5f
                else -> -3.0f
            }
            val ix = (cx + cosC[i] * rIn).roundToInt().coerceIn(0, sw - 1)
            val iy = (cy + sinC[i] * rIn).roundToInt().coerceIn(0, sh - 1)
            val li = sLuma[iy * sw + ix]
            sumIn += li
            sumInSq += li * li
        }
        val meanIn = sumIn / dirsC
        val stdIn = sqrt(((sumInSq / dirsC) - meanIn * meanIn).coerceAtLeast(0f))
        return dark * 3.0f + stdIn * 0.6f + (meanIn - 30f).coerceAtLeast(0f) * 0.15f
    }

    fun locateCoarse(xMinFrac: Float, xMaxFrac: Float): Triple<Float, Float, Float> {
        val x0 = (sw * xMinFrac).roundToInt().coerceAtLeast(4)
        val x1 = (sw * xMaxFrac).roundToInt().coerceAtMost(sw - 5)
        val y0 = (sh * 0.56f).roundToInt().coerceAtLeast(4)
        val y1 = (sh * 0.82f).roundToInt().coerceAtMost(sh - 5)
        val rMin = (sh * 0.17f).coerceAtLeast(6f)
        val rMax = (sh * 0.27f).coerceAtLeast(rMin + 2f)

        var bestS = -1e9f
        var bestCx = sw * (xMinFrac + xMaxFrac) * 0.5f
        var bestCy = sh * 0.72f
        var bestR = sh * 0.21f

        var r = rMin
        while (r <= rMax + 0.05f) {
            for (cy in y0..y1 step 2) {
                for (cx in x0..x1 step 2) {
                    val s = coarseScore(cx.toFloat(), cy.toFloat(), r)
                    if (s > bestS) {
                        bestS = s
                        bestCx = cx.toFloat()
                        bestCy = cy.toFloat()
                        bestR = r
                    }
                }
            }
            r += 1.5f
        }
        return Triple(bestCx / scale, bestCy / scale, bestR / scale)
    }

    // --- Stage 2: Full-res inward radial rim-lip detection + RANSAC + Kasa circle fit ---
    val nRays = 96
    val cosR = DoubleArray(nRays) { i -> cos(2.0 * PI * i / nRays) }
    val sinR = DoubleArray(nRays) { i -> sin(2.0 * PI * i / nRays) }

    fun refineFullRes(initCx: Float, initCy: Float, initTireR: Float): NormalizedWheel {
        var cxEst = initCx.toDouble()
        var cyEst = initCy.toDouble()
        val tireR = initTireR.toDouble()

        var bestCx = cxEst
        var bestCy = cyEst
        var bestRimR = tireR * 0.72

        for (it in 0 until 2) {
            val ptsX = DoubleArray(nRays)
            val ptsY = DoubleArray(nRays)
            var nPts = 0

            val rStart = (tireR * (if (it == 0) 0.94 else 0.90)).roundToInt()
            val rEnd = (tireR * 0.50).roundToInt()

            for (i in 0 until nRays) {
                val c = cosR[i]
                val s = sinR[i]
                var darkRun = 0
                for (rr in rStart downTo rEnd) {
                    val px = (cxEst + c * rr).roundToInt()
                    val py = (cyEst + s * rr).roundToInt()
                    if (px < 2 || px >= w - 2 || py < 2 || py >= h - 2) break
                    val idx = py * w + px
                    if (fullAlpha[idx] < 210) {
                        darkRun = 0
                        continue
                    }
                    val lCur = fullLuma[idx]
                    if (lCur < 62f) {
                        darkRun++
                    } else if (darkRun >= 4) {
                        val ox = (cxEst + c * (rr + 3)).roundToInt()
                        val oy = (cyEst + s * (rr + 3)).roundToInt()
                        if (ox in 0 until w && oy in 0 until h && (lCur - fullLuma[oy * w + ox]) > 22f) {
                            ptsX[nPts] = cxEst + c * rr
                            ptsY[nPts] = cyEst + s * rr
                            nPts++
                            break
                        } else {
                            darkRun = 0
                        }
                    } else {
                        darkRun = 0
                    }
                }
            }

            if (nPts < 12) break

            val rng = Random(42 + it)
            val rLo = tireR * 0.56
            val rHi = tireR * 0.86
            val inlierTol = max(1.5, tireR * 0.018)

            var bestCount = 0
            var bestMeanErr = 1e9
            var bestInliers: BooleanArray? = null

            for (trial in 0 until 400) {
                val i1 = rng.nextInt(nPts)
                var i2 = rng.nextInt(nPts - 1)
                if (i2 >= i1) i2++
                var i3 = rng.nextInt(nPts - 2)
                val lo = min(i1, i2)
                val hi = max(i1, i2)
                if (i3 >= lo) i3++
                if (i3 >= hi) i3++

                val x1 = ptsX[i1]; val y1 = ptsY[i1]
                val x2 = ptsX[i2]; val y2 = ptsY[i2]
                val x3 = ptsX[i3]; val y3 = ptsY[i3]
                val d = 2.0 * (x1 * (y2 - y3) + x2 * (y3 - y1) + x3 * (y1 - y2))
                if (abs(d) < 1e-6) continue
                val u1 = x1 * x1 + y1 * y1
                val u2 = x2 * x2 + y2 * y2
                val u3 = x3 * x3 + y3 * y3
                val ccx = (u1 * (y2 - y3) + u2 * (y3 - y1) + u3 * (y1 - y2)) / d
                val ccy = (u1 * (x3 - x2) + u2 * (x1 - x3) + u3 * (x2 - x1)) / d
                val cr = hypot(ccx - x1, ccy - y1)
                if (cr !in rLo..rHi) continue
                if (hypot(ccx - cxEst, ccy - cyEst) > tireR * 0.25) continue

                var cnt = 0
                var errSum = 0.0
                for (k in 0 until nPts) {
                    val err = abs(hypot(ptsX[k] - ccx, ptsY[k] - ccy) - cr)
                    if (err <= inlierTol) {
                        cnt++
                        errSum += err
                    }
                }
                val meanErr = if (cnt > 0) errSum / cnt else 1e9
                if (cnt > bestCount || (cnt == bestCount && meanErr < bestMeanErr)) {
                    bestCount = cnt
                    bestMeanErr = meanErr
                    val mask = BooleanArray(nPts) { k ->
                        abs(hypot(ptsX[k] - ccx, ptsY[k] - ccy) - cr) <= inlierTol
                    }
                    bestInliers = mask
                }
            }

            val inliers = bestInliers
            if (inliers != null && bestCount >= 10) {
                val fitted = fitCircleKasa(ptsX, ptsY, nPts, inliers)
                if (fitted != null) {
                    cxEst = fitted.first
                    cyEst = fitted.second
                    bestCx = fitted.first
                    bestCy = fitted.second
                    bestRimR = fitted.third
                }
            }
        }

        // +1.5px includes the outer machined edge of the rim lip cleanly inside the clip.
        return NormalizedWheel(
            cxFraction = (bestCx / w.toDouble()).toFloat(),
            cyFraction = (bestCy / h.toDouble()).toFloat(),
            radiusHeightFraction = ((bestRimR + 1.5) / h.toDouble()).toFloat(),
        )
    }

    val (lcx, lcy, lr) = locateCoarse(0.10f, 0.34f)
    val (rcx, rcy, rr) = locateCoarse(0.66f, 0.90f)
    return listOf(refineFullRes(lcx, lcy, lr), refineFullRes(rcx, rcy, rr))
}

/** Algebraic Kasa least-squares circle fit on inlier points using a 3x3 normal-equation solve. */
private fun fitCircleKasa(
    ptsX: DoubleArray,
    ptsY: DoubleArray,
    nPts: Int,
    inliers: BooleanArray,
): Triple<Double, Double, Double>? {
    // Solve [2x, 2y, 1] * [cx, cy, c]^T = x^2 + y^2 via normal equations A^T A u = A^T b.
    var s00 = 0.0; var s01 = 0.0; var s02 = 0.0
    var s11 = 0.0; var s12 = 0.0; var s22 = 0.0
    var b0 = 0.0; var b1 = 0.0; var b2 = 0.0

    for (k in 0 until nPts) {
        if (!inliers[k]) continue
        val a0 = 2.0 * ptsX[k]
        val a1 = 2.0 * ptsY[k]
        val rhs = ptsX[k] * ptsX[k] + ptsY[k] * ptsY[k]
        s00 += a0 * a0; s01 += a0 * a1; s02 += a0
        s11 += a1 * a1; s12 += a1; s22 += 1.0
        b0 += a0 * rhs; b1 += a1 * rhs; b2 += rhs
    }

    val det = s00 * (s11 * s22 - s12 * s12) -
        s01 * (s01 * s22 - s12 * s02) +
        s02 * (s01 * s12 - s11 * s02)
    if (abs(det) < 1e-9) return null

    val cx = (b0 * (s11 * s22 - s12 * s12) -
        s01 * (b1 * s22 - s12 * b2) +
        s02 * (b1 * s12 - s11 * b2)) / det
    val cy = (s00 * (b1 * s22 - s12 * b2) -
        b0 * (s01 * s22 - s12 * s02) +
        s02 * (s01 * b2 - b1 * s02)) / det
    val c = (s00 * (s11 * b2 - b1 * s12) -
        s01 * (s01 * b2 - b1 * s02) +
        b0 * (s01 * s12 - s11 * s02)) / det

    val rSq = c + cx * cx + cy * cy
    if (rSq <= 1.0) return null
    return Triple(cx, cy, sqrt(rSq))
}

private fun defaultWheels(): List<NormalizedWheel> = listOf(
    NormalizedWheel(cxFraction = 0.225f, cyFraction = 0.74f, radiusHeightFraction = 0.135f),
    NormalizedWheel(cxFraction = 0.775f, cyFraction = 0.74f, radiusHeightFraction = 0.135f),
)
