package com.shery.leo

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Settings > Vision. Every control here saves at once. */
@Composable
fun VisionSettings(prefs: Prefs, tick: Int, onRequestCamera: () -> Unit, onAccessibility: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var modelVersion by remember { mutableStateOf(0) }
    val installed = remember(modelVersion, tick) { VisionModel.isInstalled(ctx) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var message by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var checkDone by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf(prefs.visionPreview) }
    var control by remember { mutableStateOf(prefs.visionControl && VisionService.running) }
    var sens by remember { mutableFloatStateOf(prefs.swipeSens) }
    val accessibilityOn = LeoAccessibilityService.instance != null

    Section(
        "Hand tracking",
        "Vision follows your hand with the front camera. The tracking model is not inside RIYA: it is downloaded once, about 8 MB, and stays on this phone.",
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                Text("Tracking model", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                Text(
                    if (installed) "Installed (%.1f MB)".format(VisionModel.sizeMb(ctx)) else "Not installed",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (installed) Pal.success else Pal.textMuted,
                )
            }
            if (installed) {
                LeoOutlinedButton(onClick = {
                    VisionService.stop(ctx)
                    prefs.visionControl = false
                    control = false
                    VisionModel.remove(ctx)
                    modelVersion++
                }) { Text("Remove") }
            } else if (progress < 0f) {
                LeoOutlinedButton(onClick = {
                    message = null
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
                            message = failure
                            modelVersion++
                        }
                    }
                }) { Text("Install") }
            }
        }
        if (progress >= 0f) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Pal.accent)
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Pal.error) }
        if (installed) {
            LeoOutlinedButton(
                onClick = {
                    checking = true
                    checkResult = null
                    scope.launch(Dispatchers.Default) {
                        val r = HandTracker.selfTest(ctx)
                        Handler(Looper.getMainLooper()).post {
                            checkResult = r
                            checkDone = true
                            checking = false
                        }
                    }
                },
                enabled = !checking,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text(if (checking) "Checking..." else "Check hand tracking") }
            if (checkDone && !checking) {
                if (checkResult == null) {
                    Text("Hand tracking works on this phone.", style = MaterialTheme.typography.bodySmall, color = Pal.success)
                } else {
                    Text(checkResult ?: "", style = MaterialTheme.typography.bodySmall, color = Pal.error)
                }
            }
        }
    }

    Section("Options") {
        SwitchRow("Vision screen preview", "Show a tiny camera picture in the corner of the Vision screen.", preview) {
            preview = it
            prefs.visionPreview = it
        }
        SwitchRow(
            "Control other apps with my hand",
            "Swipe your hand up or down to scroll reels and pages in other apps. It never taps anything.",
            control,
        ) { on ->
            when {
                !on -> {
                    VisionService.stop(ctx)
                    prefs.visionControl = false
                    control = false
                }
                !installed -> message = "Install the tracking model first."
                !cameraGranted(ctx) -> onRequestCamera()
                else -> {
                    prefs.visionControl = true
                    control = true
                    VisionService.start(ctx)
                }
            }
        }
        if (control && !accessibilityOn) {
            Text(
                "Scrolling other apps also needs RIYA's Accessibility service.",
                style = MaterialTheme.typography.bodySmall,
                color = Pal.error,
                modifier = Modifier.padding(top = 4.dp),
            )
            LeoOutlinedButton(onClick = onAccessibility, modifier = Modifier.fillMaxWidth()) { Text("Open Accessibility settings") }
        }
        Text("Swipe sensitivity", style = MaterialTheme.typography.labelLarge, color = Pal.text, modifier = Modifier.padding(top = 8.dp))
        Slider(
            value = sens,
            onValueChange = {
                sens = it
                prefs.swipeSens = it
            },
            valueRange = 0.5f..1.5f,
            colors = SliderDefaults.colors(thumbColor = Pal.accent, activeTrackColor = Pal.accent, inactiveTrackColor = Pal.surface2),
        )
        Text("Lower needs a bigger swipe. Higher reacts to a small one.", style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
    }

    Section("Good to know") {
        Text(
            "While Vision control is on, the camera light stays visible and a notification is shown. " +
                "It uses extra battery and needs good light to see your hand. Nothing is recorded or sent anywhere.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
        )
    }
}
