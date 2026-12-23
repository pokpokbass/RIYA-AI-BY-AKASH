package com.shery.leo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

private fun granted(ctx: Context, permission: String) =
    ctx.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun PermRow(done: Boolean, title: String, description: String, button: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) Pal.success else Pal.textMuted,
            modifier = Modifier.size(26.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Pal.text)
            Text(description, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
        }
        if (!done) LeoOutlinedButton(onClick = onClick) { Text(button) }
    }
}

/** First launch: 1) your keys, 2) permissions, 3) which apps RIYA may open. */
@Composable
fun OnboardingScreen(
    prefs: Prefs,
    tools: PhoneTools,
    tick: Int,
    onPermissions: () -> Unit,
    onOverlay: () -> Unit,
    onBattery: () -> Unit,
    onAccessibility: () -> Unit,
    onRequestCamera: () -> Unit,
    onEnrollFace: () -> Unit,
    onDone: () -> Unit,
) {
    val ctx = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var gemini by remember { mutableStateOf(prefs.geminiKey) }
    var groq by remember { mutableStateOf(prefs.groqKey) }
    var selection by remember { mutableStateOf(if (prefs.appsConfigured) prefs.selectedApps else emptySet()) }

    // Reading `tick` re-checks everything after the user returns from a system settings page.
    val refresh = tick
    val micOk = granted(ctx, Manifest.permission.RECORD_AUDIO)
    val contactsOk = granted(ctx, Manifest.permission.READ_CONTACTS)
    val callOk = granted(ctx, Manifest.permission.CALL_PHONE)
    val notifOk = Build.VERSION.SDK_INT < 33 || granted(ctx, Manifest.permission.POST_NOTIFICATIONS)
    val overlayOk = Settings.canDrawOverlays(ctx)
    val batteryOk = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    val a11yOk = LeoAccessibilityService.instance != null
    val cameraOk = granted(ctx, Manifest.permission.CAMERA)
    var lockOn by remember { mutableStateOf(prefs.appLock) }
    var owner by remember { mutableStateOf(prefs.ownerName) }
    var lockNote by remember { mutableStateOf("") }

    val titles = listOf("Connect your AI", "Permissions", "Choose your apps", "Protect RIYA")
    val last = step == 3

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Pal.bgTop, Pal.bg)))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Text(
                "Welcome to " + prefs.assistantName,
                style = MaterialTheme.typography.headlineMedium,
                color = Pal.text,
                modifier = Modifier.padding(top = 24.dp),
            )
            Text(
                "Step " + (step + 1) + " of 4  -  " + titles[step],
                style = MaterialTheme.typography.bodyMedium,
                color = Pal.textMuted,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            LinearProgressIndicator(
                progress = { (step + 1) / 4f },
                modifier = Modifier.fillMaxWidth(),
                color = Pal.accent,
                trackColor = Pal.surface2,
            )

            Column(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
                when (step) {
                    0 -> Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            "RIYA talks and chats through your own keys. They stay on this phone. " +
                                "Gemini is needed for live voice. Groq gives fast typed chat.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Pal.textMuted,
                        )
                        OutlinedTextField(
                            value = gemini,
                            onValueChange = { gemini = it },
                            label = { Text("Gemini API key") },
                            supportingText = { Text("Free at aistudio.google.com/apikey") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = groq,
                            onValueChange = { groq = it },
                            label = { Text("Groq API key (optional)") },
                            supportingText = { Text("Free at console.groq.com/keys. Several keys: separate with commas.") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    1 -> Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        PermRow(
                            micOk && contactsOk && callOk && notifOk,
                            "Microphone, contacts, calls, notifications",
                            "To hear you, find people you name, and place calls.",
                            "Allow",
                            onPermissions,
                        )
                        PermRow(
                            overlayOk,
                            "Display over other apps",
                            "Lets RIYA open apps for you while it runs in the background.",
                            "Allow",
                            onOverlay,
                        )
                        PermRow(
                            batteryOk,
                            "Unrestricted battery",
                            "Keeps calls alive with the screen off.",
                            "Allow",
                            onBattery,
                        )
                        PermRow(
                            cameraOk,
                            "Camera",
                            "For checking that it is you (face lock and Guard mode). Pictures stay on the phone.",
                            "Allow",
                            onRequestCamera,
                        )
                        PermRow(
                            a11yOk,
                            "Accessibility",
                            "Lets RIYA read the screen, tap, type and scroll when you ask. Screen text goes to the AI only when you ask it to read. If the switch is greyed out: Settings, Apps, RIYA, three dots, Allow restricted settings.",
                            "Open",
                            onAccessibility,
                        )
                        Text(
                            "You can skip any of these and change them later in Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Pal.textMuted,
                        )
                    }
                    3 -> Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            "Protect RIYA and your phone. All of this works offline. You can skip it and change it later in Settings.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Pal.textMuted,
                        )
                        SwitchRow("Lock RIYA", "Asks for your fingerprint, face or phone PIN when RIYA opens.", lockOn) { want ->
                            if (want && !AppLock.usable(ctx, prefs)) {
                                lockNote = "Set a screen lock on your phone first (PIN, pattern or fingerprint)."
                            } else {
                                lockNote = ""
                                lockOn = want
                                prefs.appLock = want
                            }
                        }
                        if (lockNote.isNotEmpty()) {
                            Text(lockNote, style = MaterialTheme.typography.bodySmall, color = Pal.error)
                        }
                        OutlinedTextField(
                            value = owner,
                            onValueChange = { owner = it; prefs.ownerName = it },
                            label = { Text("Your name") },
                            supportingText = { Text("RIYA says it when someone else uses your phone (Guard mode).") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        PermRow(
                            FaceStore.isEnrolled() && refresh >= 0,
                            "Your face",
                            "Register it so RIYA can tell you from someone else. Stays on this phone.",
                            "Register",
                            onEnrollFace,
                        )
                    }
                    else -> Column(modifier = Modifier.fillMaxSize()) {
                        Text(
                            "Tick the apps RIYA may open for you. They open instantly, even without internet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Pal.textMuted,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        AppPickerContent(
                            tools = tools,
                            prefs = prefs,
                            selection = selection,
                            onSelection = { selection = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (step > 0) {
                    LeoOutlinedButton(onClick = { step -= 1 }, modifier = Modifier.weight(1f)) { Text("Back") }
                }
                LeoButton(
                    onClick = {
                        if (step == 0) {
                            prefs.geminiKey = gemini
                            prefs.groqKey = groq
                        }
                        if (last) {
                            prefs.selectedApps = selection
                            prefs.appsConfigured = true
                            prefs.setupDone = true
                            onDone()
                        } else {
                            step += 1
                        }
                    },
                    modifier = Modifier.weight(if (step > 0) 2f else 1f),
                ) { Text(if (last) "Finish" else if (refresh >= 0) "Continue" else "") }
            }
        }
    }
}
