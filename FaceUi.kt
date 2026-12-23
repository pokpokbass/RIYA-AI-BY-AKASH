package com.shery.leo

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/**
 * The front camera with the face check running on it. [onDescriptor] gets the outline of the face
 * in view about twice a second, or null when there is no face. Needs the camera permission.
 */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun FaceCamera(
    onDescriptor: (FloatArray?) -> Unit,
    modifier: Modifier = Modifier,
    onPhoto: ((android.graphics.Bitmap) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val detector = remember { FaceAnalyzer.newDetector() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val current by rememberUpdatedState(onDescriptor)
    val photoSink by rememberUpdatedState(onPhoto)

    DisposableEffect(Unit) {
        onDispose {
            try {
                ProcessCameraProvider.getInstance(ctx).get().unbindAll()
            } catch (_: Exception) {
            }
            detector.close()
            executor.shutdown()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { c ->
            val view = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
            val future = ProcessCameraProvider.getInstance(c)
            future.addListener({
                try {
                    val provider = future.get()
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                    var last = 0L
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(executor) { proxy ->
                        val now = SystemClock.elapsedRealtime()
                        val media = proxy.image
                        if (media == null || now - last < 450) {
                            proxy.close()
                        } else {
                            last = now
                            photoSink?.let { sink ->
                                // The latest picture, upright, for an intruder alert.
                                try {
                                    val raw = proxy.toBitmap()
                                    val m = android.graphics.Matrix().apply { postRotate(proxy.imageInfo.rotationDegrees.toFloat()) }
                                    sink(android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true))
                                } catch (_: Exception) {
                                }
                            }
                            val input = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                            detector.process(input)
                                .addOnSuccessListener { faces ->
                                    val face = FaceAnalyzer.biggest(faces)
                                    val d = if (face == null) null else FaceAnalyzer.descriptor(face)
                                    main.post { current(d) }
                                }
                                .addOnFailureListener { main.post { current(null) } }
                                .addOnCompleteListener { proxy.close() }
                        }
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
                } catch (_: Exception) {
                    main.post { current(null) }
                }
            }, ContextCompat.getMainExecutor(c))
            view
        },
    )
}

private val ENROLL_PROMPTS = listOf(
    "Look straight at the camera",
    "Turn your head a little to the left",
    "Turn your head a little to the right",
    "Tilt your head up a little",
    "Tilt your head down a little",
    "Look straight again",
    "Smile",
    "Look straight again, a little closer",
)

/**
 * Registers the owner's face: eight quick pictures with a different pose each. Afterwards it shows a
 * live "this is you / this is not you" so the owner can check it works, then Done.
 * Everything stays on the phone.
 */
@Composable
fun FaceEnrollScreen(
    hasCamera: Boolean,
    onRequestCamera: () -> Unit,
    onDone: () -> Unit,
    onCancel: () -> Unit,
) {
    val samples = remember { mutableStateListOf<FloatArray>() }
    var lastCapture by remember { mutableLongStateOf(0L) }
    var finished by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf("Look at the camera") }
    var sensitivity by remember { mutableStateOf(LeoRuntime.prefs.guardSensitivity) }

    Column(
        modifier = Modifier.fillMaxSize().background(Pal.bg).statusBarsPadding().navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Register your face", style = MaterialTheme.typography.titleLarge, color = Pal.text)
        Text(
            "Used only on this phone to tell you apart from someone else. No picture is saved or sent anywhere.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
        )
        if (!hasCamera) {
            Text("RIYA needs the camera permission for this.", style = MaterialTheme.typography.bodyMedium, color = Pal.error)
            LeoButton(onClick = onRequestCamera, modifier = Modifier.fillMaxWidth()) { Text("Allow camera") }
        } else {
            Box(
                modifier = Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(24.dp)).background(Pal.surface),
                contentAlignment = Alignment.BottomCenter,
            ) {
                FaceCamera(
                    onDescriptor = { d ->
                        val now = SystemClock.elapsedRealtime()
                        if (!finished) {
                            if (d != null && now - lastCapture > 1500) {
                                samples.add(d)
                                lastCapture = now
                                if (samples.size >= ENROLL_PROMPTS.size) {
                                    FaceStore.save(samples.toList())
                                    finished = true
                                }
                            }
                        } else {
                            live = if (d == null) "No face in view" else {
                                val r = FaceStore.ratio(d, sensitivity)
                                if (r <= 1f) "This is you  (" + "%.2f".format(r) + ")" else "This is NOT you  (" + "%.2f".format(r) + ")"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                Text(
                    if (!finished) ENROLL_PROMPTS[samples.size.coerceAtMost(ENROLL_PROMPTS.size - 1)]
                    else live,
                    style = MaterialTheme.typography.titleMedium,
                    color = Pal.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().background(Pal.bg.copy(alpha = 0.7f)).padding(12.dp),
                )
            }
            Text(
                if (!finished) "Picture " + (samples.size + 1).coerceAtMost(ENROLL_PROMPTS.size) + " of " + ENROLL_PROMPTS.size
                else "Registered. Look at the camera, then hand it to someone else to test.",
                style = MaterialTheme.typography.bodyMedium,
                color = Pal.textMuted,
            )
        }
        Column(modifier = Modifier.weight(1f)) {}
        if (finished) {
            LeoButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Done") }
        }
        LeoOutlinedButton(
            onClick = {
                if (finished) {
                    FaceStore.clear()
                    samples.clear()
                    finished = false
                } else {
                    onCancel()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (finished) "Register again" else "Cancel")
        }
    }
}

/** True when the camera permission is granted. */
fun cameraGranted(ctx: android.content.Context): Boolean =
    ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
