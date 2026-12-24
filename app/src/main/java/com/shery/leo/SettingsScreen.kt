package com.shery.leo

import android.Manifest
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import kotlin.math.abs
import kotlin.math.sin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

private val LANGUAGES = listOf("auto" to "Auto", "ur" to "Urdu", "hi" to "Hindi", "en" to "English")

@Composable
fun SwitchRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Pal.text)
            Text(description, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Pal.accent,
                uncheckedThumbColor = Pal.textMuted,
                uncheckedTrackColor = Pal.surface2,
                uncheckedBorderColor = Pal.outline,
            ),
        )
    }
}

@Composable
internal fun Segmented(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (code, label) ->
            val on = selected == code
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
                    .clip(shape)
                    .background(if (on) Pal.accent else Color.Transparent)
                    .border(1.dp, if (on) Pal.accent else Pal.outline, shape)
                    .clickable { onSelect(code) }
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) Pal.onAccent else Pal.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = Pal.text)
}

/** The chosen globe, cycling through listening, thinking and speaking so all three colours show. */
@Composable
private fun GlobePreview(style: GlobeStyle) {
    val clock = rememberClock()
    val step = (clock.floatValue / 2.6f).toInt() % 3
    val phase = when (step) {
        0 -> Phase.LISTENING
        1 -> Phase.THINKING
        else -> Phase.SPEAKING
    }
    val level = if (phase == Phase.SPEAKING) 0.45f * abs(sin(clock.floatValue * 6f)) else 0.08f
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Orb(phase = phase, level = level, style = style, modifier = Modifier.fillMaxWidth().height(230.dp))
        Text(phaseLabel(phase), style = MaterialTheme.typography.labelMedium, color = phaseColor(phase))
    }
}

/** RIYA's own lock, the owner's face, and Guard mode. Every control saves at once. */
@Composable
private fun SecuritySection(
    prefs: Prefs,
    tick: Int,
    onGuardToggle: (Boolean) -> Boolean,
    onEnrollFace: () -> Unit,
    onOpenIntruders: () -> Unit,
    onRequestCamera: () -> Unit,
    onCallPermissions: () -> Unit,
    onAccessibility: () -> Unit,
    onOpenLockApps: () -> Unit,
) {
    val ctx = LocalContext.current
    var lockOthers by remember { mutableStateOf(prefs.lockOtherApps) }
    var lockGrace by remember { mutableStateOf(prefs.lockOtherGrace.toString()) }
    var lockAlert by remember { mutableStateOf(prefs.lockAlert) }
    var lock by remember { mutableStateOf(prefs.appLock) }
    var method by remember { mutableStateOf(prefs.lockMethod) }
    var timeout by remember { mutableStateOf(prefs.lockTimeout.toString()) }
    var hide by remember { mutableStateOf(prefs.hideRecents) }
    var guard by remember { mutableStateOf(prefs.guardOn) }
    var owner by remember { mutableStateOf(prefs.ownerName) }
    var number by remember { mutableStateOf(prefs.guardNumber) }
    var call by remember { mutableStateOf(prefs.guardCall) }
    var speak by remember { mutableStateOf(prefs.guardSpeak) }
    var sens by remember { mutableStateOf(prefs.guardSensitivity.toFloat()) }
    var hook by remember { mutableStateOf(prefs.webhookUrl) }
    var secret by remember { mutableStateOf(prefs.webhookSecret) }
    var hookPhoto by remember { mutableStateOf(prefs.webhookPhoto) }
    var note by remember { mutableStateOf("") }

    val refresh = tick
    val enrolled = FaceStore.isEnrolled()
    val camOk = cameraGranted(ctx)
    val smsOk = ctx.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    Section("App lock", "Locks RIYA itself. Needs no special permission and works offline.") {
        SwitchRow("Lock RIYA", "Asks for your fingerprint, face or phone PIN when RIYA opens.", lock) { want ->
            if (want && !AppLock.usable(ctx, prefs)) {
                note = "Set a screen lock (PIN, pattern or fingerprint) on your phone first, or register your face below and choose RIYA face."
            } else {
                note = ""
                lock = want
                prefs.appLock = want
            }
        }
        Label("Unlock with")
        Segmented(listOf("system" to "Phone lock", "face" to "RIYA face"), method) { pick ->
            if (pick == "face" && !enrolled) {
                note = "Register your face first."
            } else {
                note = ""
                method = pick
                prefs.lockMethod = pick
            }
        }
        Label("Lock again after")
        Segmented(listOf("0" to "Every time", "30" to "30 sec", "300" to "5 min"), timeout) {
            timeout = it
            prefs.lockTimeout = it.toInt()
        }
        SwitchRow("Hide RIYA in recent apps", "Also blocks screenshots of RIYA.", hide) {
            hide = it
            prefs.hideRecents = it
            UiState.secureWindow = it
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Your face", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                Text(
                    if (enrolled && refresh >= 0) "Registered on this phone." else "Not registered.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enrolled) Pal.success else Pal.textMuted,
                )
            }
            LeoOutlinedButton(onClick = onEnrollFace) { Text(if (enrolled) "Redo" else "Register") }
            if (enrolled) {
                LeoOutlinedButton(onClick = {
                    FaceStore.clear()
                    if (method == "face") {
                        method = "system"
                        prefs.lockMethod = "system"
                    }
                    if (guard) {
                        guard = onGuardToggle(false)
                    }
                }) { Text("Remove") }
            }
        }
        Text(
            "The face check is basic and works offline. It is good at telling you apart from someone else, but it is not as strong as your phone's own fingerprint or face unlock, and a photo can fool it.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
        )
    }

    if (BuildConfig.FULL) {
        val accessibilityOn = LeoAccessibilityService.instance != null && refresh >= 0
        Section(
            "Lock other apps",
            "RIYA puts its lock (fingerprint, face or PIN) on top of the apps you choose, such as WhatsApp or Gallery. " +
                "It needs RIYA's Accessibility service. Which apps you open is never saved or sent anywhere.",
        ) {
            SwitchRow("Lock other apps", "Chosen apps ask for your unlock before they open.", lockOthers) { want ->
                when {
                    want && !AppLock.usable(ctx, prefs) ->
                        note = "Set a screen lock on your phone first, or register your face below and choose RIYA face."
                    want && !accessibilityOn -> {
                        note = "Turn on RIYA's Accessibility service first."
                        onAccessibility()
                    }
                    else -> {
                        note = ""
                        lockOthers = want
                        prefs.lockOtherApps = want
                    }
                }
            }
            if (!accessibilityOn) {
                Text("Accessibility is off, so no app is locked right now.", style = MaterialTheme.typography.bodySmall, color = Pal.error)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Apps to lock", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                    Text("${prefs.lockedApps.size} chosen", style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
                }
                LeoOutlinedButton(onClick = onOpenLockApps) { Text("Choose") }
            }
            Label("Lock again after you leave an app")
            Segmented(listOf("0" to "Every time", "30" to "30 sec", "300" to "5 min"), lockGrace) {
                lockGrace = it
                prefs.lockOtherGrace = it.toInt()
            }
            SwitchRow(
                "Warn and alert strangers",
                "If someone cannot unlock an app, RIYA warns them out loud and alerts you, as in Guard mode below.",
                lockAlert,
            ) {
                lockAlert = it
                prefs.lockAlert = it
            }
            Text(
                "Tip: also lock the Settings app, so nobody can turn off RIYA's Accessibility service.",
                style = MaterialTheme.typography.bodySmall,
                color = Pal.textMuted,
            )
        }
    }

    Section("Guard mode", "If someone else uses your phone, RIYA warns them, takes a picture and tells you.") {
        OutlinedTextField(
            value = owner,
            onValueChange = { owner = it; prefs.ownerName = it },
            label = { Text("Your name (RIYA says it out loud)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = number,
            onValueChange = { number = it; prefs.guardNumber = it },
            label = { Text("Your other number (gets the SMS)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
        )
        SwitchRow("Also call that number", "Needs \"Display over other apps\" to start the call from the background.", call) {
            call = it
            prefs.guardCall = it
        }
        SwitchRow("Say the warning aloud", "\"You are not " + owner.ifBlank { "..." } + ". Please give the phone to " + owner.ifBlank { "..." } + ", otherwise I will take your picture and call or message " + owner.ifBlank { "..." } + ".\"", speak) {
            speak = it
            prefs.guardSpeak = it
        }
        Label("Strictness: " + sens.toInt() + " of 5")
        Slider(
            value = sens,
            onValueChange = { sens = it; prefs.guardSensitivity = it.toInt() },
            valueRange = 1f..5f,
            steps = 3,
            colors = SliderDefaults.colors(thumbColor = Pal.accent, activeTrackColor = Pal.accent, inactiveTrackColor = Pal.surface2),
        )
        Text(
            "Higher = fewer strangers slip through, but you may be flagged more often. Test it with the Register screen.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
        )
        OutlinedTextField(
            value = hook,
            onValueChange = { hook = it; prefs.webhookUrl = it },
            label = { Text("Alert webhook URL (optional, for your own bot)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = secret,
            onValueChange = { secret = it; prefs.webhookSecret = it },
            label = { Text("Webhook secret") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        SwitchRow("Send the picture to the webhook too", "Off by default: the picture then leaves the phone.", hookPhoto) {
            hookPhoto = it
            prefs.webhookPhoto = it
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Camera", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                Text(if (camOk) "Allowed." else "Needed to see who is using the phone.", style = MaterialTheme.typography.bodySmall, color = if (camOk) Pal.success else Pal.textMuted)
            }
            if (!camOk) LeoOutlinedButton(onClick = onRequestCamera) { Text("Allow") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("SMS", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                Text(if (smsOk) "Allowed." else "Needed to message your other number.", style = MaterialTheme.typography.bodySmall, color = if (smsOk) Pal.success else Pal.textMuted)
            }
            if (!smsOk) LeoOutlinedButton(onClick = onCallPermissions) { Text("Allow") }
        }
        SwitchRow("Guard mode on", "It sleeps until the phone is picked up or the screen turns on. The camera light shows when it looks.", guard) { want ->
            val actual = onGuardToggle(want)
            guard = actual
            note = if (want && !actual) "Could not start Guard mode: register your face and allow the camera first." else ""
        }
        LeoOutlinedButton(
            onClick = {
                val worker = Thread({ GuardEngine.speakWarning(ctx, prefs) }, "leo-guard-test")
                worker.isDaemon = true
                worker.start()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Test the warning") }
        LeoOutlinedButton(onClick = onOpenIntruders, modifier = Modifier.fillMaxWidth()) { Text("View intruder log") }
        if (note.isNotEmpty()) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = Pal.error)
        }
    }
}

/** WhatsApp and call secretary. Every control saves at once, so leaving the page loses nothing. */
@Composable
private fun SecretarySection(
    prefs: Prefs,
    tick: Int,
    onOpenContacts: () -> Unit,
    onOpenLog: () -> Unit,
    onNotificationAccess: () -> Unit,
    onCallPermissions: () -> Unit,
) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(prefs.secretaryOn) }
    var wa by remember { mutableStateOf(prefs.waReply) }
    var replyMode by remember { mutableStateOf(prefs.replyMode) }
    var boss by remember { mutableStateOf(prefs.bossName) }
    var callMode by remember { mutableStateOf(prefs.callMode) }
    var cooldown by remember { mutableStateOf(prefs.cooldownMin.toFloat()) }
    var notify by remember { mutableStateOf(prefs.notifyMe) }
    var unknown by remember { mutableStateOf(prefs.handleUnknown) }

    // Re-checked when the user comes back from a system page.
    val refresh = tick
    val listenerOk = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    val callPerms = listOf(
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.ANSWER_PHONE_CALLS,
        Manifest.permission.SEND_SMS,
    )
    val callOk = callPerms.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    Section("Secretary", "RIYA answers WhatsApp messages and calls for you, only for the people you choose.") {
        SwitchRow("Secretary on", "Master switch for everything below.", on) {
            on = it
            prefs.secretaryOn = it
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("People she answers for", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                Text(
                    prefs.secretaryContacts.size.toString() + " selected. Groups are never answered.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Pal.textMuted,
                )
            }
            LeoOutlinedButton(onClick = onOpenContacts) { Text("Choose") }
        }
        OutlinedTextField(
            value = boss,
            onValueChange = { boss = it; prefs.bossName = it },
            label = { Text("What she calls you when she speaks for you") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Label("WhatsApp messages")
        SwitchRow("Auto-reply on WhatsApp", "Replies to selected contacts. She says she is your assistant, never that she is you.", wa) {
            wa = it
            prefs.waReply = it
        }
        Segmented(listOf("ai" to "AI reply", "fixed" to "Fixed message"), replyMode) {
            replyMode = it
            prefs.replyMode = it
        }
        Text(
            if (replyMode == "ai") "She reads the message and answers it, briefly, in the same language."
            else "She always sends the same short \"Boss is busy\" message.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
        )
        Label("The same person gets a new reply only after: " + cooldown.toInt() + " min")
        Slider(
            value = cooldown,
            onValueChange = { cooldown = it; prefs.cooldownMin = it.toInt() },
            valueRange = 5f..120f,
            colors = SliderDefaults.colors(thumbColor = Pal.accent, activeTrackColor = Pal.accent, inactiveTrackColor = Pal.surface2),
        )

        Label("Phone calls")
        Segmented(
            listOf("off" to "Off", "reject" to "Reject + SMS", "answer" to "Answer"),
            callMode,
        ) {
            callMode = it
            prefs.callMode = it
        }
        Text(
            when (callMode) {
                "reject" -> "The call is declined and the caller gets an SMS: she is your assistant, you are busy, she will tell you."
                "answer" -> "Experimental. She picks up, switches on the speaker and says the message aloud, then hangs up. Android does not let apps talk into a call, so the caller hears it only through your phone's mic. Works only while a RIYA call is running; otherwise she declines and sends the SMS."
                else -> "Calls are left alone."
            },
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
        )
        SwitchRow("Unknown numbers too", "Also handle callers who are not in your contacts.", unknown) {
            unknown = it
            prefs.handleUnknown = it
        }

        SwitchRow("Tell me about each one", "A notification for every message or call she handles.", notify) {
            notify = it
            prefs.notifyMe = it
        }

        Label("Permissions")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Notification access", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                Text(
                    if (listenerOk) "On: she can read and answer WhatsApp." else "Off: needed to see WhatsApp messages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (listenerOk) Pal.success else Pal.textMuted,
                )
            }
            if (!listenerOk && refresh >= 0) LeoOutlinedButton(onClick = onNotificationAccess) { Text("Open") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Call and SMS permissions", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                Text(
                    if (callOk) "Allowed." else "Needed to see incoming calls, decline or answer them, and send the SMS.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (callOk) Pal.success else Pal.textMuted,
                )
            }
            if (!callOk) LeoOutlinedButton(onClick = onCallPermissions) { Text("Allow") }
        }
        LeoOutlinedButton(onClick = onOpenLog, modifier = Modifier.fillMaxWidth()) { Text("View secretary log") }
    }
}

/** Call mode: every control here saves at once. */
@Composable
private fun CallModeSection(prefs: Prefs, tick: Int, onBattery: () -> Unit, onOverlay: () -> Unit) {
    val ctx = LocalContext.current
    var idle by remember { mutableStateOf(prefs.callIdleMin.toString()) }
    var gate by remember { mutableStateOf(prefs.voiceGate) }
    var bubble by remember { mutableStateOf(prefs.floatBubble) }
    val overlayOk = remember(tick) { android.provider.Settings.canDrawOverlays(ctx) }
    val batteryOk = remember(tick) {
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    }
    Section(
        "Call mode",
        "Tap the mic on the home screen to start a call. It keeps running with the screen off or the app closed. " +
            "Tap again or press Hang up in the notification to end it.",
    ) {
        Label("Hang up after silence")
        Segmented(listOf("0" to "Never", "5" to "5 min", "15" to "15 min", "30" to "30 min"), idle) {
            idle = it
            prefs.callIdleMin = it.toInt()
        }
        SwitchRow("Save data: send my voice only when I speak", "Quiet moments are not sent to Gemini.", gate) {
            gate = it
            prefs.voiceGate = it
        }
        SwitchRow(
            "Floating call button",
            "While you use other apps, a small globe stays on screen. Drag it anywhere. Tap it to hang up, or to call again.",
            bubble,
        ) {
            bubble = it
            prefs.floatBubble = it
        }
        if (bubble) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Display over other apps", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                    Text(
                        if (overlayOk) "On: the button can show over other apps." else "Off: needed for the floating button and the edge light.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (overlayOk) Pal.success else Pal.textMuted,
                    )
                }
                if (!overlayOk) LeoOutlinedButton(onClick = onOverlay) { Text("Allow") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Unrestricted battery", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                Text(
                    if (batteryOk) "On: calls are not stopped to save battery." else "Off: Android may stop a long call.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (batteryOk) Pal.success else Pal.textMuted,
                )
            }
            if (!batteryOk) LeoOutlinedButton(onClick = onBattery) { Text("Allow") }
        }
    }
}

@Composable
fun SettingsScreen(
    prefs: Prefs,
    tools: PhoneTools,
    tick: Int,
    onBack: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenLog: () -> Unit,
    onNotificationAccess: () -> Unit,
    onCallPermissions: () -> Unit,
    onBattery: () -> Unit,
    onGuardToggle: (Boolean) -> Boolean,
    onEnrollFace: () -> Unit,
    onOpenIntruders: () -> Unit,
    onRequestCamera: () -> Unit,
    onExport: (String) -> Unit,
    onImport: (String) -> Unit,
    onOpenApps: () -> Unit,
    onOpenSetup: () -> Unit,
    onLanguageChanged: () -> Unit,
    onAccessibility: () -> Unit,
    onOverlay: () -> Unit,
    onOpenLockApps: () -> Unit,
    onPickMedia: (Array<String>, (android.net.Uri?) -> Unit) -> Unit,
    startPage: SettingsPage? = null,
) {
    var page by remember(startPage) { mutableStateOf<SettingsPage?>(startPage) }
    var gemini by remember { mutableStateOf(prefs.geminiKey) }
    var groq by remember { mutableStateOf(prefs.groqKey) }
    var name by remember { mutableStateOf(prefs.assistantName) }
    var personality by remember { mutableStateOf(prefs.personality) }
    var style by remember { mutableStateOf(prefs.style) }
    var voice by remember { mutableStateOf(prefs.voice) }
    var language by remember { mutableStateOf(prefs.language) }
    var speed by remember { mutableStateOf(prefs.speed) }
    var volume by remember { mutableStateOf(prefs.volume) }
    var autoListen by remember { mutableStateOf(prefs.autoListen) }
    var country by remember { mutableStateOf(prefs.countryCode) }
    var model by remember { mutableStateOf(prefs.model) }
    var groqModel by remember { mutableStateOf(prefs.groqModel) }
    var imageModel by remember { mutableStateOf(prefs.imageModel) }
    var pass by remember { mutableStateOf("") }
    var personalityMenu by remember { mutableStateOf(false) }
    var voiceMenu by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    val appCount = if (prefs.appsConfigured) "${prefs.selectedApps.size} apps allowed" else "All apps allowed"

    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    val steps = remember { mutableStateListOf<KeyCheck.Step>() }
    val scroll = rememberScrollState()
    LaunchedEffect(page) { scroll.scrollTo(0) }
    BackHandler(enabled = page != null) { page = null }

    val save = {
        prefs.geminiKey = gemini
        prefs.groqKey = groq
        prefs.assistantName = name
        prefs.personality = personality
        prefs.style = style
        prefs.voice = voice
        prefs.language = language
        prefs.speed = speed
        prefs.volume = volume
        prefs.autoListen = autoListen
        prefs.countryCode = country
        prefs.model = model
        prefs.groqModel = groqModel
        prefs.imageModel = imageModel
        saved = true
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(page?.title ?: "Settings", { if (page != null) page = null else onBack() }, trailing = {})
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp),
        ) {
            when (page) {
                null -> SettingsMenu { page = it }
                SettingsPage.LOOK -> {
                    Section("Look", "Theme, globe and screen-edge light. Changes apply right away.") {
                        Label("Theme")
                        ThemePicker(prefs)
                        Label("Globe")
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlobeStyle.values().forEach { g ->
                                val pick = {
                                    UiState.globe = g
                                    prefs.globe = g.id
                                }
                                if (UiState.globe == g) LeoButton(onClick = pick) { Text(g.title) }
                                else LeoOutlinedButton(onClick = pick) { Text(g.title) }
                            }
                        }
                        GlobePreview(UiState.globe)
                        SwitchRow(
                            "Glowing screen edge",
                            "A coloured light runs around the screen edge. In the background it needs \"Display over other apps\".",
                            UiState.edgeGlow,
                        ) {
                            UiState.edgeGlow = it
                            prefs.edgeGlow = it
                            LeoRuntime.syncGlow()
                        }
                    }


                }
                SettingsPage.USAGE -> UsagePage(prefs)
                SettingsPage.PRIVACY -> PrivacyPage(prefs, tick)
                SettingsPage.ABOUT -> AboutPage(prefs)
                SettingsPage.WALLPAPER -> WallpaperPage(prefs, onPickMedia)
                SettingsPage.CHARACTER -> CharacterPage(prefs, tick, onPickMedia, onOverlay)
                SettingsPage.VOICE -> {
                    VoiceEngineSection(prefs)
                    Section("Voice") {
                        Label("Voice")
                        Box {
                            LeoOutlinedButton(onClick = { voiceMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                val v = RIYA_VOICES.firstOrNull { it.name == voice }
                                Text(if (v == null) voice else v.name + "  -  " + tr(if (v.female) "Female" else "Male") + "  -  " + tr(v.style))
                            }
                            DropdownMenu(expanded = voiceMenu, onDismissRequest = { voiceMenu = false }) {
                                RIYA_VOICES.forEach { v ->
                                    DropdownMenuItem(
                                        text = { Text(v.name + "  -  " + tr(if (v.female) "Female" else "Male") + "  -  " + tr(v.style)) },
                                        onClick = {
                                            voice = v.name
                                            voiceMenu = false
                                            saved = false
                                        },
                                    )
                                }
                            }
                        }
                        Text(
                            "She speaks as a woman with a female voice and as a man with a male voice. A new voice starts the next time you tap the mic.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Pal.textMuted,
                        )
                        Label("She speaks in")
                        Segmented(LANGUAGES, language) { language = it; saved = false }
                        Label("Speed: " + "%.1f".format(speed) + "x")
                        Slider(
                            value = speed,
                            onValueChange = { speed = it; saved = false },
                            valueRange = 0.8f..2f,
                            colors = SliderDefaults.colors(thumbColor = Pal.accent, activeTrackColor = Pal.accent, inactiveTrackColor = Pal.surface2),
                        )
                        Label("Volume: " + (volume * 100).toInt() + "%")
                        Slider(
                            value = volume,
                            onValueChange = { volume = it; saved = false },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(thumbColor = Pal.accent, activeTrackColor = Pal.accent, inactiveTrackColor = Pal.surface2),
                        )
                        SwitchRow("Start a call when the app opens", "A call with RIYA starts as soon as you open the app.", autoListen) {
                            autoListen = it
                            saved = false
                        }
                    }


                }
                SettingsPage.KEYS -> {
                    Section("Connections", "Your keys stay on this phone.") {
                        OutlinedTextField(
                            value = gemini,
                            onValueChange = { gemini = it; saved = false },
                            label = { Text("Gemini API key (voice, images)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = groq,
                            onValueChange = { groq = it; saved = false },
                            label = { Text("Groq API keys (typed chat)") },
                            supportingText = { Text("Several keys? Separate with commas; they take turns.") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        KeyChecker(
                            busy = checking,
                            steps = steps,
                            onCheck = {
                                checking = true
                                steps.clear()
                                scope.launch(Dispatchers.IO) {
                                    val keys = groq.split(',', '\n', ' ').map { it.trim() }.filter { it.isNotEmpty() }
                                    KeyCheck(prefs).run(gemini, keys) { step ->
                                        Handler(Looper.getMainLooper()).post { steps.add(step) }
                                    }
                                    Handler(Looper.getMainLooper()).post {
                                        // The check may have found better models: show them, so Save does not undo it.
                                        groqModel = prefs.groqModel
                                        checking = false
                                    }
                                }
                            },
                        )
                    }


                }
                SettingsPage.ASSISTANT -> {
                    Section("Assistant") {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it; saved = false },
                            label = { Text("Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Label("Personality")
                        Box {
                            LeoOutlinedButton(onClick = { personalityMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(tr(personalityOf(personality).title) + "  -  " + tr(personalityOf(personality).blurb), maxLines = 1)
                            }
                            DropdownMenu(expanded = personalityMenu, onDismissRequest = { personalityMenu = false }) {
                                PERSONALITIES.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(tr(p.title) + "  -  " + tr(p.blurb)) },
                                        onClick = {
                                            personality = p.id
                                            personalityMenu = false
                                            saved = false
                                        },
                                    )
                                }
                            }
                        }
                        Label("Reply length")
                        Segmented(RESPONSE_STYLES, style) { style = it; saved = false }
                    }


                }
                SettingsPage.LANGUAGE -> LanguagePage(prefs, tools, onLanguageChanged)
                SettingsPage.CALL -> CallModeSection(prefs, tick, onBattery, onOverlay)
                SettingsPage.PHONE -> {
                    Section("Phone control") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Apps RIYA can open", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                                Text(appCount, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
                            }
                            LeoOutlinedButton(onClick = onOpenApps) { Text("Choose") }
                        }
                        LeoOutlinedButton(onClick = onOpenSetup, modifier = Modifier.fillMaxWidth()) {
                            Text("Permissions and setup")
                        }
                    }
                    if (BuildConfig.FULL) FilesSection(prefs, tick)
                }
                SettingsPage.TASKS -> TasksPage()
                SettingsPage.VISION -> VisionSettings(prefs, tick, onRequestCamera, onAccessibility)
                SettingsPage.SECRETARY -> if (BuildConfig.FULL) {
                    SecretarySection(prefs, tick, onOpenContacts, onOpenLog, onNotificationAccess, onCallPermissions)
                }
                SettingsPage.SECURITY ->
                    SecuritySection(
                        prefs, tick, onGuardToggle, onEnrollFace, onOpenIntruders, onRequestCamera, onCallPermissions,
                        onAccessibility, onOpenLockApps,
                    )
                SettingsPage.ADVANCED -> {
                    EmergencySection(prefs, tick)
                    Section("Advanced") {
                        OutlinedTextField(
                            value = country,
                            onValueChange = { country = it.filter { c -> c.isDigit() }; saved = false },
                            label = { Text("Country code (for WhatsApp numbers)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = model,
                            onValueChange = { model = it; saved = false },
                            label = { Text("Live voice model (empty = automatic)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = groqModel,
                            onValueChange = { groqModel = it; saved = false },
                            label = { Text("Chat model (Groq)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = imageModel,
                            onValueChange = { imageModel = it; saved = false },
                            label = { Text("Image model (Gemini)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }


                }
                SettingsPage.BACKUP -> {
                    Section("Backup", "Your keys and settings, locked with a passphrase you choose.") {
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text("Passphrase (at least 6 characters)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            LeoOutlinedButton(onClick = { onExport(pass) }, modifier = Modifier.weight(1f)) { Text("Back up") }
                            LeoOutlinedButton(onClick = { onImport(pass) }, modifier = Modifier.weight(1f)) { Text("Restore") }
                        }
                    }

                }
            }
            Box(modifier = Modifier.padding(8.dp))
        }

        // Pages whose fields need saving show their own Save button; the others save at once.
        if (page?.needsSave == true) {
            LeoButton(
                onClick = { save() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            ) { Text(if (saved) "Saved" else "Save changes") }
        }
    }
}
