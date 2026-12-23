package com.shery.leo

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Covers the whole app until the owner unlocks it. Swallows every touch. */
@Composable
fun LockScreen(
    prefs: Prefs,
    hasCamera: Boolean,
    onRequestCamera: () -> Unit,
    /** Called instead of unlocking RIYA itself (used when this screen guards another app). */
    onUnlocked: (() -> Unit)? = null,
    /** Called once when someone fails to get in several times: a stranger. Gets their last picture, if any. */
    onIntruder: ((android.graphics.Bitmap?) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val activity = ctx.findFragmentActivity()
    val faceReady = prefs.lockMethod == "face" && FaceStore.isEnrolled()
    var showFace by remember { mutableStateOf(faceReady) }
    var message by remember { mutableStateOf("") }
    var good by remember { mutableIntStateOf(0) }
    var misses by remember { mutableIntStateOf(0) }
    var alerted by remember { mutableStateOf(false) }
    val lastPhoto = remember { arrayOfNulls<android.graphics.Bitmap>(1) }

    fun unlockNow() {
        if (onUnlocked != null) onUnlocked() else AppLock.unlock()
    }

    fun miss() {
        misses += 1
        if (misses >= 4 && !alerted && onIntruder != null) {
            alerted = true
            onIntruder(lastPhoto[0])
        }
    }

    fun unlockWithPhone() {
        if (activity == null) {
            message = "Cannot show the phone lock here."
            return
        }
        AppLock.prompt(activity, "Unlock " + prefs.assistantName) { ok ->
            if (ok) unlockNow() else {
                message = "Not unlocked. Try again."
                miss()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!showFace && AppLock.systemAvailable(ctx)) unlockWithPhone()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Pal.bg)
            .pointerInput(Unit) {
                awaitEachGesture {
                    // Take every touch so nothing underneath can be used while locked.
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconBadge(Icons.Rounded.Lock, size = 72)
            Text(prefs.assistantName, style = MaterialTheme.typography.headlineMedium, color = Pal.text)
            Text("Locked", style = MaterialTheme.typography.bodyMedium, color = Pal.textMuted)

            if (showFace) {
                if (!hasCamera) {
                    Text("Camera permission is needed for the face check.", color = Pal.error, textAlign = TextAlign.Center)
                    LeoButton(onClick = onRequestCamera, modifier = Modifier.fillMaxWidth()) { Text("Allow camera") }
                } else {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(24.dp)).background(Pal.surface),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        FaceCamera(
                            onDescriptor = { d ->
                                if (d == null) {
                                    good = 0
                                    message = "Look at the camera"
                                } else if (FaceStore.ratio(d, prefs.guardSensitivity) <= 1f) {
                                    good += 1
                                    message = "Hello"
                                    if (good >= 2) unlockNow()
                                } else {
                                    good = 0
                                    message = "Not recognised"
                                    miss()
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            onPhoto = { lastPhoto[0] = it },
                        )
                    }
                }
                if (AppLock.systemAvailable(ctx)) {
                    LeoOutlinedButton(
                        onClick = {
                            showFace = false
                            unlockWithPhone()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Use phone lock instead") }
                }
            } else {
                LeoButton(onClick = { unlockWithPhone() }, modifier = Modifier.fillMaxWidth()) { Text("Unlock") }
                if (faceReady) {
                    LeoOutlinedButton(onClick = { showFace = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Unlock with my face")
                    }
                }
            }
            if (message.isNotEmpty()) {
                Text(message, style = MaterialTheme.typography.bodyMedium, color = Pal.textMuted, textAlign = TextAlign.Center)
            }
        }
    }
}
