package com.shery.leo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

class MainActivity : FragmentActivity() {
    companion object {
        /** Sent by the "Start call" launcher shortcut. */
        const val ACTION_START_CALL = "com.shery.leo.START_CALL"
    }

    private lateinit var prefs: Prefs
    private lateinit var ui: LeoUi

    // Bumped whenever we come back from a system page, so the setup checklist re-checks.
    private var tick by mutableIntStateOf(0)
    private var afterMicGranted: (() -> Unit)? = null
    private var pendingPass = ""
    private var pendingHtml: String? = null
    private var pendingImage: File? = null
    private var autoStarted = false
    private var callFromShortcut = false
    private lateinit var chatEngine: ChatEngine
    private lateinit var imageGen: ImageGen

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            tick++
            val next = afterMicGranted
            afterMicGranted = null
            if (next != null) {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    next()
                } else {
                    ui.error = "RIYA cannot listen without microphone permission."
                }
            }
        }

    private var mediaCallback: ((android.net.Uri?) -> Unit)? = null

    private val mediaPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val callback = mediaCallback
            mediaCallback = null
            callback?.invoke(uri)
        }

    /** Lets a settings page ask for a picture or video from the phone (the system file picker). */
    private fun pickMedia(types: Array<String>, callback: (android.net.Uri?) -> Unit) {
        mediaCallback = callback
        mediaPicker.launch(types)
    }

    private var pendingText = ""

    private val textExportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri == null) return@registerForActivityResult
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(pendingText.toByteArray(Charsets.UTF_8)) }
                Toast.makeText(this, "Saved.", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Could not save: ${e.message ?: e.javaClass.simpleName}", Toast.LENGTH_LONG).show()
            }
            pendingText = ""
        }

    /** Asks where to save [text] (the system file picker), then writes it. */
    private fun exportText(name: String, text: String) {
        pendingText = text
        textExportLauncher.launch(name)
    }

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) writeBackup(uri)
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) readBackup(uri)
        }

    private val saveHtmlLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
            val html = pendingHtml
            pendingHtml = null
            if (uri != null && html != null) {
                val ok = try {
                    contentResolver.openOutputStream(uri, "wt")?.use { it.write(html.toByteArray(Charsets.UTF_8)) }
                    true
                } catch (_: Exception) {
                    false
                }
                Toast.makeText(this, if (ok) "Website saved." else "Could not save.", Toast.LENGTH_LONG).show()
            }
        }

    private val saveImageLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
            val file = pendingImage
            pendingImage = null
            if (uri != null && file != null) {
                val ok = try {
                    contentResolver.openOutputStream(uri, "wt")?.use { it.write(file.readBytes()) }
                    true
                } catch (_: Exception) {
                    false
                }
                Toast.makeText(this, if (ok) "Picture saved." else "Could not save.", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        callFromShortcut = savedInstanceState == null && intent?.action == ACTION_START_CALL
        LeoRuntime.init(this)
        prefs = LeoRuntime.prefs
        ui = LeoRuntime.ui
        I18n.use(this, prefs.appLang)
        WallState.init(this, prefs)
        // Lock RIYA on a fresh launch (not when the screen is merely rotated).
        if (savedInstanceState == null) AppLock.coldStart(this, prefs)
        ChatStore.init(this)
        chatEngine = ChatEngine(prefs, LeoRuntime.tools)
        imageGen = ImageGen(prefs, File(filesDir, "images"))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
          CompositionLocalProvider(
            LocalLayoutDirection provides if (I18n.isRtl()) LayoutDirection.Rtl else LayoutDirection.Ltr,
          ) {
            LeoTheme {
                AppRoot(
                    onPickMedia = ::pickMedia,
                    onExportText = ::exportText,
                    onLanguageChanged = { recreate() },
                    ui = ui,
                    prefs = prefs,
                    engine = chatEngine,
                    imageGen = imageGen,
                    tick = tick,
                    onMic = ::toggleSession,
                    onOrb = {
                        LeoRuntime.live.interrupt()
                        LeoRuntime.groq.interrupt()
                    },
                    onExport = ::startExport,
                    onImport = ::startImport,
                    onPermissions = ::askPermissions,
                    onOverlay = {
                        startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                        )
                    },
                    onBattery = {
                        startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
                        )
                    },
                    onAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    onSaveHtml = { html ->
                        pendingHtml = html
                        saveHtmlLauncher.launch("leo-website.html")
                    },
                    onSaveImage = { file ->
                        pendingImage = file
                        saveImageLauncher.launch("leo-image.png")
                    },
                    onGuardToggle = ::applyGuard,
                    onRequestCamera = ::requestCamera,
                    onNotificationAccess = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onCallPermissions = {
                        val need = listOf(
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.READ_CALL_LOG,
                            Manifest.permission.ANSWER_PHONE_CALLS,
                            Manifest.permission.SEND_SMS,
                        ).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                        if (need.isNotEmpty()) permissionLauncher.launch(need.toTypedArray())
                    },
                )
            }
          }
        }
    }

    override fun onStart() {
        super.onStart()
        LeoRuntime.appVisible = true
        LeoRuntime.syncGlow()
        AppLock.onStart(this, prefs)
    }

    override fun onStop() {
        LeoRuntime.appVisible = false
        LeoRuntime.syncGlow()
        AppLock.onStop()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        tick++
        // Hand scrolling was left on: bring it back (a camera service cannot start by itself after a restart).
        if (prefs.visionControl && !VisionService.running && VisionModel.isInstalled(this) && cameraGranted(this)) {
            VisionService.start(this)
        }
        // Guard mode was left on: bring the watcher back (it cannot start by itself after a restart).
        if (prefs.guardOn && !GuardService.running && FaceStore.isEnrolled() && cameraGranted(this)) {
            GuardService.start(this)
        }
        // "Start a call when the app opens" or the launcher shortcut: once per launch, after setup.
        if (!autoStarted && (prefs.autoListen || callFromShortcut) && prefs.setupDone && !LeoRuntime.callActive()) {
            autoStarted = true
            toggleSession()
        }
    }

    private fun missingPermissions(): List<String> {
        val wanted = ArrayList<String>()
        wanted.add(Manifest.permission.RECORD_AUDIO)
        wanted.add(Manifest.permission.READ_CONTACTS)
        wanted.add(Manifest.permission.CALL_PHONE)
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        return wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    }

    private fun askPermissions() {
        val missing = missingPermissions()
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }

    /** Runs [action] once the microphone permission is there (asking for all permissions first). */
    private fun withMic(action: () -> Unit) {
        val missing = missingPermissions()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            action()
            // Ask for the rest too (contacts, calls) without blocking the conversation.
            if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
        } else {
            afterMicGranted = action
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun requestCamera() {
        permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
    }

    /** Switches Guard mode on or off. Returns what the state really is afterwards. */
    private fun applyGuard(on: Boolean): Boolean {
        if (!on) {
            GuardService.stop(this)
            prefs.guardOn = false
            return false
        }
        if (!FaceStore.isEnrolled()) {
            Toast.makeText(this, "Register your face first.", Toast.LENGTH_LONG).show()
            return false
        }
        if (!cameraGranted(this)) {
            requestCamera()
            return false
        }
        GuardService.start(this)
        prefs.guardOn = true
        return true
    }

    private fun toggleSession() {
        if (LeoRuntime.callActive()) {
            LeoService.send(this, LeoService.ACTION_SESSION_STOP)
        } else {
            withMic { LeoService.send(this, LeoService.ACTION_SESSION_START) }
        }
    }

    private fun startExport(pass: String) {
        if (pass.length < 6) {
            Toast.makeText(this, "Enter a passphrase of at least 6 characters.", Toast.LENGTH_LONG).show()
            return
        }
        pendingPass = pass
        exportLauncher.launch("leo-backup.json")
    }

    private fun startImport(pass: String) {
        if (pass.isEmpty()) {
            Toast.makeText(this, "Enter the backup passphrase first.", Toast.LENGTH_LONG).show()
            return
        }
        pendingPass = pass
        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    private fun writeBackup(uri: Uri) {
        val message = try {
            val text = Backup.export(prefs, pendingPass)
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            "Backup saved."
        } catch (e: Exception) {
            "Backup failed: ${e.message ?: e.javaClass.simpleName}"
        }
        pendingPass = ""
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun readBackup(uri: Uri) {
        val message = try {
            val text = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            if (text == null) {
                "The file could not be opened."
            } else {
                Backup.import(prefs, text, pendingPass) ?: "Restored. Open Settings again."
            }
        } catch (e: Exception) {
            "Restore failed: ${e.message ?: e.javaClass.simpleName}"
        }
        pendingPass = ""
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun AppRoot(
    onPickMedia: (Array<String>, (android.net.Uri?) -> Unit) -> Unit,
    onExportText: (String, String) -> Unit,
    onLanguageChanged: () -> Unit,
    ui: LeoUi,
    prefs: Prefs,
    engine: ChatEngine,
    imageGen: ImageGen,
    tick: Int,
    onMic: () -> Unit,
    onOrb: () -> Unit,
    onExport: (String) -> Unit,
    onImport: (String) -> Unit,
    onPermissions: () -> Unit,
    onOverlay: () -> Unit,
    onBattery: () -> Unit,
    onAccessibility: () -> Unit,
    onSaveHtml: (String) -> Unit,
    onSaveImage: (File) -> Unit,
    onNotificationAccess: () -> Unit,
    onCallPermissions: () -> Unit,
    onGuardToggle: (Boolean) -> Boolean,
    onRequestCamera: () -> Unit,
) {
    val ctx = LocalContext.current
    var showEnroll by remember { mutableStateOf(false) }
    var enrollVersion by remember { mutableStateOf(0) }
    val hasCam = remember(tick, enrollVersion) { cameraGranted(ctx) }

    // Hide RIYA in recent apps and block screenshots when the owner asked for it.
    LaunchedEffect(UiState.secureWindow) {
        val w = ctx.findActivity()?.window
        if (UiState.secureWindow) w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    var screen by remember { mutableStateOf(Screen.HOME) }
    var pendingChat by remember { mutableStateOf<String?>(null) }
    var showOnboarding by remember { mutableStateOf(!prefs.setupDone) }
    var settingsStart by remember { mutableStateOf<SettingsPage?>(null) }
    var showPrivacyNotice by remember { mutableStateOf(!prefs.privacySeen) }
    androidx.compose.runtime.LaunchedEffect(screen) {
        if (screen != Screen.SETTINGS) settingsStart = null
    }
    val goHome = { screen = Screen.HOME }
    val tools = LeoRuntime.tools

    BackHandler(enabled = screen != Screen.HOME && !showOnboarding) {
        screen = if (screen == Screen.APPS || screen == Screen.CONTACTS || screen == Screen.SECRETARY_LOG || screen == Screen.INTRUDERS) Screen.SETTINGS else Screen.HOME
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Pal.bgTop, Pal.bg, Pal.bg))),
    ) {
        ThemeBackground(Pal.def)
        WallpaperLayer()
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (screen) {
                    Screen.HOME -> HomeScreen(
                        ui = ui,
                        name = prefs.assistantName,
                        onOrb = onOrb,
                        onAsk = { text ->
                            ChatStore.newChat()
                            pendingChat = text
                            screen = Screen.CHAT
                        },
                        onOpen = { screen = it },
                        onMic = onMic,
                    )
                    Screen.SUPPORT -> SupportScreen(onBack = goHome)
                    Screen.CHAT -> ChatScreen(
                        engine = engine,
                        prefs = prefs,
                        pending = pendingChat,
                        onPendingUsed = { pendingChat = null },
                        onBack = goHome,
                    )
                    Screen.HISTORY -> HistoryScreen(onOpen = { screen = Screen.CHAT }, onBack = goHome)
                    Screen.WRITE -> WriteScreen(engine = engine, prefs = prefs, onBack = goHome)
                    Screen.WEBSITE -> WebsiteScreen(engine = engine, onSave = onSaveHtml, onBack = goHome)
                    Screen.IMAGE -> ImageScreen(generator = imageGen, onSave = onSaveImage, onBack = goHome)
                    Screen.VISION -> Unit // drawn full screen on top, below
                    Screen.DASHBOARD -> DashboardScreen(ui = ui, onBack = goHome)
                    Screen.TERMINAL -> TerminalScreen(onBack = goHome, onExport = onExportText)
                    Screen.MEMORY -> MemoryScreen(onBack = goHome, onExport = onExportText)
                    Screen.SETTINGS -> SettingsScreen(
                        prefs = prefs,
                        tools = tools,
                        tick = tick + enrollVersion,
                        onGuardToggle = onGuardToggle,
                        onEnrollFace = { showEnroll = true },
                        onOpenIntruders = { screen = Screen.INTRUDERS },
                        onRequestCamera = onRequestCamera,
                        onOpenContacts = { screen = Screen.CONTACTS },
                        onOpenLog = { screen = Screen.SECRETARY_LOG },
                        onNotificationAccess = onNotificationAccess,
                        onCallPermissions = onCallPermissions,
                        onBack = goHome,
                        onBattery = onBattery,
                        onExport = onExport,
                        onImport = onImport,
                        onOpenApps = { screen = Screen.APPS },
                        onOpenSetup = { showOnboarding = true },
                        onLanguageChanged = onLanguageChanged,
                        onAccessibility = onAccessibility,
                        onOverlay = onOverlay,
                        onOpenLockApps = { screen = Screen.LOCK_APPS },
                        onPickMedia = onPickMedia,
                        startPage = settingsStart,
                    )
                    Screen.APPS -> AppPickerScreen(tools = tools, prefs = prefs, onBack = { screen = Screen.SETTINGS })
                    Screen.LOCK_APPS -> LockAppsScreen(tools = tools, prefs = prefs, onBack = { screen = Screen.SETTINGS })
                    Screen.CONTACTS -> ContactPickerScreen(prefs = prefs, onBack = { screen = Screen.SETTINGS })
                    Screen.SECRETARY_LOG -> SecretaryLogScreen(onBack = { screen = Screen.SETTINGS })
                    Screen.INTRUDERS -> IntruderLogScreen(onBack = { screen = Screen.SETTINGS })
                }
            }
            BottomBar(
                current = screen,
                micActive = ui.phase != Phase.IDLE,
                phase = ui.phase,
                level = ui.level,
                globe = UiState.globe,
                onNav = { screen = it },
                onMic = onMic,
            )
        }
        if (screen == Screen.VISION) VisionScreen(prefs = prefs, onRequestCamera = onRequestCamera, onBack = goHome)
        if (UiState.edgeGlow) EdgeGlow(phase = ui.phase)
    }

    if (showOnboarding) {
        OnboardingScreen(
            prefs = prefs,
            tools = tools,
            tick = tick,
            onPermissions = onPermissions,
            onOverlay = onOverlay,
            onBattery = onBattery,
            onAccessibility = onAccessibility,
            onRequestCamera = onRequestCamera,
            onEnrollFace = { showEnroll = true },
            onDone = {
                showOnboarding = false
                screen = Screen.HOME
            },
        )
    }

    if (showEnroll) {
        FaceEnrollScreen(
            hasCamera = hasCam,
            onRequestCamera = onRequestCamera,
            onDone = {
                showEnroll = false
                enrollVersion += 1
            },
            onCancel = {
                showEnroll = false
                enrollVersion += 1
            },
        )
    }

    // The privacy notice is shown once, after setup.
    if (showPrivacyNotice && !showOnboarding && !AppLock.locked) {
        PrivacyNotice(
            onDetails = {
                prefs.privacySeen = true
                showPrivacyNotice = false
                settingsStart = SettingsPage.PRIVACY
                screen = Screen.SETTINGS
            },
            onOk = {
                prefs.privacySeen = true
                showPrivacyNotice = false
            },
        )
    }

    // The lock sits on top of everything, so nothing in RIYA can be seen or touched until it opens.
    if (AppLock.locked) {
        val lockCtx = androidx.compose.ui.platform.LocalContext.current
        LockScreen(
            prefs = prefs,
            hasCamera = hasCam,
            onRequestCamera = onRequestCamera,
            onIntruder = if (prefs.lockAlert) ({ photo: android.graphics.Bitmap? ->
                GuardEngine.warn(lockCtx)
                GuardEngine.alert(lockCtx, photo)
            }) else null,
        )
    }
}
