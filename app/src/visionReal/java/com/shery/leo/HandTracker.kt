package com.shery.leo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Watches the front camera (about 15 pictures a second) and reports where the user's hand is, how open it
 * is, and when it swipes up or down. Needs the model from [VisionModel]. Nothing is recorded or sent anywhere.
 */
class HandTracker(
    private val context: Context,
    private val sensitivity: () -> Float,
    private val onState: (HandState) -> Unit,
    private val onSwipe: (Swipe) -> Unit,
) {
    private val executor = Executors.newSingleThreadExecutor()
    private var landmarker: HandLandmarker? = null
    private var provider: ProcessCameraProvider? = null
    private var lastFrameAt = 0L

    // Openness: a range learned during the first two seconds of a visible hand, then smoothed.
    private var handSince = 0L
    private var lastSeen = 0L
    private var lo = DEFAULT_LO
    private var hi = DEFAULT_HI
    private var openness = 0f

    // Swipe: the last few palm heights with their times.
    private val ys = FloatArray(HISTORY)
    private val ts = LongArray(HISTORY)
    private var count = 0
    private var lastSwipeAt = 0L

    fun start(owner: LifecycleOwner, preview: PreviewView?) {
        if (landmarker != null) return
        VisionHub.error = null
        VisionHub.frames = 0
        VisionHub.cameraOn = false
        landmarker = try {
            create()
        } catch (t: Throwable) {
            // Not only Exception: a missing native library is an Error.
            VisionHub.error = "Hand tracking could not start: " + describe(t)
            return
        }
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val p = future.get()
                provider = p
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(executor) { proxy -> analyze(proxy) }
                p.unbindAll()
                if (preview != null) {
                    val view = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
                    p.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, view, analysis)
                } else {
                    p.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                }
                VisionHub.cameraOn = true
            } catch (t: Throwable) {
                VisionHub.error = "The front camera could not start: " + describe(t)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun stop() {
        try { provider?.unbindAll() } catch (_: Exception) {}
        provider = null
        landmarker?.close()
        landmarker = null
        executor.shutdown()
    }

    private fun create(): HandLandmarker {
        val bytes = VisionModel.file(context).readBytes()
        val buffer = ByteBuffer.allocateDirect(bytes.size).put(bytes)
        buffer.rewind()
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(buffer).build())
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumHands(1)
            .setMinHandDetectionConfidence(0.5f)
            .setMinHandPresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setResultListener { result, _ -> onResult(result) }
            .setErrorListener { e -> VisionHub.error = "Hand tracking error: " + (e.message ?: e.javaClass.simpleName) }
            .build()
        return HandLandmarker.createFromOptions(context, options)
    }

    private fun analyze(proxy: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val lm = landmarker
        if (lm == null || now - lastFrameAt < FRAME_GAP_MS) {
            proxy.close()
            return
        }
        lastFrameAt = now
        try {
            val raw = proxy.toBitmap()
            // Upright and mirrored, so moving your hand right moves it right on the screen.
            val m = Matrix().apply {
                postRotate(proxy.imageInfo.rotationDegrees.toFloat())
                postScale(-1f, 1f)
            }
            val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            lm.detectAsync(BitmapImageBuilder(upright).build(), now)
            VisionHub.frames++
        } catch (t: Throwable) {
            VisionHub.error = "Looking at the camera picture failed: " + describe(t)
        } finally {
            proxy.close()
        }
    }

    private fun onResult(result: HandLandmarkerResult) {
        val now = SystemClock.elapsedRealtime()
        val hand = result.landmarks().firstOrNull()
        if (hand == null || hand.size < 21) {
            if (now - lastSeen > 1000) {
                handSince = 0L
                count = 0
            }
            onState(HandState(present = false))
            return
        }
        lastSeen = now
        if (handSince == 0L) {
            handSince = now
            lo = DEFAULT_LO
            hi = DEFAULT_HI
        }
        val wrist = hand[0]
        val palm = max(dist(wrist, hand[9]), 1e-4f)
        var sum = 0f
        for (tip in FINGER_TIPS) sum += dist(wrist, hand[tip]) / palm
        val raw = sum / FINGER_TIPS.size
        if (now - handSince < CALIBRATION_MS) {
            lo = min(lo, raw)
            hi = max(hi, raw)
        }
        val target = ((raw - lo) / max(hi - lo, 0.5f)).coerceIn(0f, 1f)
        openness += (target - openness) * 0.4f
        val pinch = 1f - ((dist(hand[4], hand[8]) / palm - 0.15f) / 0.85f).coerceIn(0f, 1f)
        val x = hand[9].x()
        val y = hand[9].y()
        detectSwipe(y, now)
        onState(HandState(true, openness, x, y, pinch))
    }

    private fun detectSwipe(y: Float, now: Long) {
        if (count == HISTORY) {
            System.arraycopy(ys, 1, ys, 0, HISTORY - 1)
            System.arraycopy(ts, 1, ts, 0, HISTORY - 1)
            count--
        }
        ys[count] = y
        ts[count] = now
        count++
        if (now - lastSwipeAt < SWIPE_COOLDOWN_MS) return
        // Compare with the oldest picture that is still inside the 250 ms window.
        for (i in 0 until count - 1) {
            if (now - ts[i] <= SWIPE_WINDOW_MS) {
                val dy = y - ys[i]
                val threshold = SWIPE_DISTANCE / sensitivity().coerceIn(0.4f, 2f)
                if (abs(dy) > threshold) {
                    lastSwipeAt = now
                    count = 0
                    onSwipe(if (dy < 0) Swipe.UP else Swipe.DOWN)
                }
                return
            }
        }
    }

    private fun dist(a: NormalizedLandmark, b: NormalizedLandmark): Float = hypot(a.x() - b.x(), a.y() - b.y())

    companion object {
        const val supported = true

        /** Short, readable description of a failure. */
        fun describe(t: Throwable): String {
            val hint = if (t is UnsatisfiedLinkError) " (the tracking library does not fit this phone's processor)" else ""
            return ((t.javaClass.simpleName + (t.message?.let { ": $it" } ?: "")).take(180)) + hint
        }

        /**
         * Loads the model and looks at one blank picture, to find out whether hand tracking can run on this
         * phone. Returns null when it works, otherwise the reason. Blocking: call from a background thread.
         */
        fun selfTest(context: Context): String? {
            if (!VisionModel.isInstalled(context)) return "The tracking model is not installed."
            return try {
                val bytes = VisionModel.file(context).readBytes()
                val buffer = ByteBuffer.allocateDirect(bytes.size).put(bytes)
                buffer.rewind()
                val options = HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(buffer).build())
                    .setRunningMode(RunningMode.IMAGE)
                    .setNumHands(1)
                    .build()
                val landmarker = HandLandmarker.createFromOptions(context, options)
                try {
                    landmarker.detect(BitmapImageBuilder(Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)).build())
                } finally {
                    landmarker.close()
                }
                null
            } catch (t: Throwable) {
                describe(t)
            }
        }

        private val FINGER_TIPS = intArrayOf(8, 12, 16, 20)
        private const val DEFAULT_LO = 1.1f
        private const val DEFAULT_HI = 1.9f
        private const val CALIBRATION_MS = 2000L
        private const val FRAME_GAP_MS = 66L // about 15 pictures a second
        private const val HISTORY = 8
        private const val SWIPE_WINDOW_MS = 250L
        private const val SWIPE_COOLDOWN_MS = 700L
        private const val SWIPE_DISTANCE = 0.18f
    }
}
