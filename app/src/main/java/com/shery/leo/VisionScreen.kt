package com.shery.leo

import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** The dots of the globe and their motion. All arrays are made once; drawing allocates nothing. */
private class DotCloud(private val n: Int) {
    private val bx = FloatArray(n)
    private val by = FloatArray(n)
    private val bz = FloatArray(n)
    private val dx = FloatArray(n)
    private val dy = FloatArray(n)
    private val dz = FloatArray(n)
    private val speed = FloatArray(n)
    private val phase = FloatArray(n)

    /** Screen positions, grouped far / middle / near so each group is drawn in one call. */
    val points = Array(3) { FloatArray(n * 2) }
    val counts = IntArray(3)

    var explode = 0f
    private var velocity = 0f
    private var time = 0f

    init {
        val random = Random(7)
        val golden = (Math.PI * (3.0 - sqrt(5.0))).toFloat()
        for (i in 0 until n) {
            // A fibonacci sphere: evenly spread dots.
            val y = 1f - 2f * (i + 0.5f) / n
            val r = sqrt(1f - y * y)
            val a = golden * i
            bx[i] = cos(a) * r
            by[i] = y
            bz[i] = sin(a) * r
            // Each dot flies off in its own fixed direction, at its own speed.
            var vx: Float
            var vy: Float
            var vz: Float
            var len: Float
            do {
                vx = random.nextFloat() * 2f - 1f
                vy = random.nextFloat() * 2f - 1f
                vz = random.nextFloat() * 2f - 1f
                len = sqrt(vx * vx + vy * vy + vz * vz)
            } while (len < 0.2f || len > 1f)
            dx[i] = vx / len
            dy[i] = vy / len
            dz[i] = vz / len
            speed[i] = 0.4f + 0.6f * random.nextFloat()
            phase[i] = random.nextFloat() * 6.2832f
        }
    }

    /** Moves `explode` towards [target] like a spring (a little overshoot, then it settles). */
    fun step(dt: Float, target: Float) {
        time += dt
        velocity += ((target - explode) * 70f - velocity * 11f) * dt
        explode = (explode + velocity * dt).coerceIn(-0.05f, 1.1f)
    }

    fun project(w: Float, h: Float, yaw: Float, pitch: Float, zoom: Float) {
        val e = explode.coerceAtLeast(0f)
        val radius = minOf(w, h) * 0.30f * zoom
        val cx = w / 2f
        val cy = h / 2f
        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val cosP = cos(pitch)
        val sinP = sin(pitch)
        counts[0] = 0
        counts[1] = 0
        counts[2] = 0
        for (i in 0 until n) {
            val s = speed[i]
            val k = 1f + e * s * 2.2f
            val jitter = 0.012f * (1f + e * 2f) * sin(time * 2.3f + phase[i])
            val x = bx[i] * k + dx[i] * e * 1.5f + jitter
            val y = by[i] * k + dy[i] * e * 1.5f + jitter
            val z = bz[i] * k + dz[i] * e * 1.5f
            val x1 = x * cosY + z * sinY
            val z1 = -x * sinY + z * cosY
            val y2 = y * cosP - z1 * sinP
            val z2 = y * sinP + z1 * cosP
            val persp = 1f / (1f - z2.coerceIn(-2f, 2f) * 0.18f)
            val group = if (z2 < -0.33f) 0 else if (z2 > 0.33f) 2 else 1
            val arr = points[group]
            val at = counts[group]
            arr[at] = cx + x1 * radius * persp
            arr[at + 1] = cy + y2 * radius * persp
            counts[group] = at + 2
        }
    }
}

/**
 * Full-screen Vision mode: a globe of dots that follows your hand. Open hand: the globe breaks apart. Fist:
 * the dots pull back together. Pinch zooms, moving the hand tilts the globe.
 */
@Composable
fun VisionScreen(prefs: Prefs, onRequestCamera: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val owner = ctx.findFragmentActivity()
    val cloud = remember { DotCloud(1400) }
    var frame by remember { mutableLongStateOf(0L) }
    var installed by remember { mutableStateOf(VisionModel.isInstalled(ctx)) }
    var granted by remember { mutableStateOf(cameraGranted(ctx)) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var error by remember { mutableStateOf<String?>(null) }
    var trackerError by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    val serviceOn = VisionService.running
    val showPreview = prefs.visionPreview && !serviceOn
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    // The camera permission may be given while this screen is open.
    LaunchedEffect(granted) {
        while (!granted) {
            delay(800)
            granted = cameraGranted(ctx)
        }
    }

    // Our own tracker, unless the Vision service already has the camera.
    DisposableEffect(installed, granted, serviceOn, showPreview) {
        var tracker: HandTracker? = null
        if (HandTracker.supported && installed && granted && !serviceOn && owner != null) {
            tracker = HandTracker(ctx, { prefs.swipeSens }, { VisionHub.state = it }, { })
            tracker.start(owner, if (showPreview) previewView else null)
        }
        onDispose {
            tracker?.stop()
            if (!VisionService.running) VisionHub.reset()
        }
    }

    // One frame loop: spring the globe towards the hand, then ask for a redraw.
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(Unit) {
        var last = 0L
        var spin = 0f
        var counter = 0
        while (true) {
            androidx.compose.runtime.withFrameNanos { t ->
                val dt = if (last == 0L) 0.016f else ((t - last) / 1_000_000_000f).coerceAtMost(0.05f)
                last = t
                val hand = VisionHub.state
                cloud.step(dt, if (hand.present) hand.openness else 0f)
                spin += dt * 0.25f
                val tiltX = if (hand.present) (hand.palmX - 0.5f) * 1.4f else 0f
                val tiltY = if (hand.present) (hand.palmY - 0.5f) * 1.0f else 0f
                yaw += (spin + tiltX - yaw) * 0.12f
                pitch += (tiltY - pitch) * 0.12f
                zoom += ((1f + (if (hand.present) hand.pinch else 0f) * 0.6f) - zoom) * 0.12f
                frame = t
                if (++counter % 30 == 0) {
                    // Twice a second: what the tracker is doing, so a problem can be seen and reported.
                    status = (if (VisionHub.cameraOn) "Camera on" else "Camera starting") + " - " + VisionHub.frames +
                        " pictures - hand " + (if (hand.present) "seen" else "not seen")
                    trackerError = VisionHub.error
                }
            }
        }
    }

    val dotColor = Pal.accent.toArgb()
    val paints = remember { Array(3) { Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND } } }
    val glowColor = Pal.accent
    // Plain holders (not state): the glow is rebuilt only when the screen size changes.
    val glowBrush = remember { arrayOfNulls<Brush>(1) }
    val glowSize = remember { FloatArray(1) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Pal.bg)
            .pointerInput(Unit) { detectTapGestures { } }, // keeps taps from reaching the screen underneath
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (frame < 0L) return@Canvas // reading it redraws on every frame without recomposing
            val min = minOf(size.width, size.height)
            if (glowBrush[0] == null || glowSize[0] != min) {
                glowSize[0] = min
                glowBrush[0] = Brush.radialGradient(
                    listOf(glowColor.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = min * 0.62f,
                )
            }
            glowBrush[0]?.let { drawCircle(brush = it, radius = min * 0.62f, center = Offset(size.width / 2f, size.height / 2f)) }
            cloud.project(size.width, size.height, yaw, pitch, zoom)
            val fade = 1f - 0.45f * cloud.explode.coerceIn(0f, 1f)
            val shrink = 1f - 0.3f * cloud.explode.coerceIn(0f, 1f)
            val baseWidth = min / 130f
            drawIntoCanvas { canvas ->
                for (g in 0 until 3) {
                    val p = paints[g]
                    p.color = (dotColor and 0x00FFFFFF) or (((70 + g * 70) * fade).toInt().coerceIn(0, 255) shl 24)
                    p.strokeWidth = baseWidth * (0.55f + g * 0.45f) * shrink
                    canvas.nativeCanvas.drawPoints(cloud.points[g], 0, cloud.counts[g], p)
                }
            }
        }

        if (showPreview && installed && granted) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .size(width = 84.dp, height = 112.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, Pal.outline, RoundedCornerShape(14.dp)),
            )
        }

        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Pal.text)
        }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(24.dp).padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                !HandTracker.supported -> Note("Hand tracking is not part of this edition.")
                !installed -> {
                    Note("Hand tracking needs a small download, about 8 MB, saved on this phone.")
                    if (progress >= 0f) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Pal.accent)
                    } else {
                        LeoButton(onClick = {
                            error = null
                            progress = 0f
                            scope.launch(Dispatchers.IO) {
                                val failure = try {
                                    VisionModel.download(ctx) { p -> Handler(Looper.getMainLooper()).post { progress = p } }
                                    null
                                } catch (e: Exception) {
                                    e.message ?: "The download failed."
                                }
                                Handler(Looper.getMainLooper()).post {
                                    progress = -1f
                                    installed = VisionModel.isInstalled(ctx)
                                    error = failure
                                }
                            }
                        }) { Text("Install hand tracking") }
                    }
                }
                !granted -> {
                    Note("Vision needs the camera to see your hand. The camera light will show.")
                    LeoButton(onClick = onRequestCamera) { Text("Allow camera") }
                }
                serviceOn -> Note("Hand control of other apps is on, so the globe follows your hand from there.")
                trackerError != null -> {
                    Text(trackerError ?: "", style = MaterialTheme.typography.bodyMedium, color = Pal.error, textAlign = TextAlign.Center)
                    Note("Open Settings > Vision and press \"Check hand tracking\" to see more.")
                }
                else -> {
                    Note(
                        if (VisionHub.state.present) "Open hand: the globe breaks apart. Fist: it pulls back together."
                        else "Show your hand to the front camera. Good light helps.",
                    )
                    if (status.isNotEmpty()) {
                        Text(status, style = MaterialTheme.typography.labelSmall, color = Pal.textMuted, textAlign = TextAlign.Center)
                    }
                }
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Pal.error, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Pal.textMuted, textAlign = TextAlign.Center)
}
