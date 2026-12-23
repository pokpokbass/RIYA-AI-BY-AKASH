package com.shery.leo

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Look settings that the screens watch: changing them redraws immediately. */
object UiState {
    var globe by mutableStateOf(GlobeStyle.CLASSIC)
    var edgeGlow by mutableStateOf(true)
    var secureWindow by mutableStateOf(false)

    fun load(prefs: Prefs) {
        globe = globeOf(prefs.globe)
        edgeGlow = prefs.edgeGlow
        secureWindow = prefs.hideRecents
        Pal.apply(themeById(prefs.theme))
    }
}

/** The one set of long-lived objects shared by the screen and the background service. */
object LeoRuntime {
    val ui = LeoUi()

    /** True while the RIYA screen is on top; then the in-app border light is used instead of the overlay. */
    @Volatile var appVisible = false

    /** True while the call service runs. */
    @Volatile var serviceRunning = false
    private lateinit var appContext: Context

    private var ready = false
    lateinit var prefs: Prefs
    lateinit var tools: PhoneTools
    lateinit var live: LiveClient
    lateinit var groq: GroqVoice

    /** Gemini Live failed to connect this many times in a row (it forgets after 30 minutes). */
    @Volatile var liveFailures = 0
    @Volatile private var liveFailedAt = 0L

    fun noteLiveFailure() {
        liveFailures++
        liveFailedAt = SystemClock.elapsedRealtime()
    }

    private fun liveFailing(): Boolean =
        liveFailures >= 3 && SystemClock.elapsedRealtime() - liveFailedAt < 30 * 60 * 1000L

    /** True when a call should use the Groq voice engine: chosen, or Live keeps failing, or there is no Gemini key. */
    fun useGroqVoice(): Boolean {
        val hasGroq = prefs.groqKeys().isNotEmpty()
        return when (prefs.voiceEngine) {
            "groq" -> true
            "live" -> false
            else -> hasGroq && (prefs.geminiKey.isBlank() || liveFailing())
        }
    }

    /** A call is running, with whichever engine. */
    fun callActive(): Boolean = live.isActive() || groq.isActive()

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        val app = context.applicationContext
        appContext = app
        prefs = Prefs(app)
        UiState.load(prefs)
        SecretaryStore.init(app)
        FaceStore.init(app)
        IntruderStore.init(app)
        TaskStore.init(app)
        MemoryStore.init(app)
        UsageStore.attach(app, prefs)
        tools = PhoneTools(app, prefs)
        live = LiveClient(app, prefs, tools, ui)
        groq = GroqVoice(app, prefs, ui, tools)
        tools.warmUp()
        ready = true
    }

    /** Show the border light over other apps only while RIYA runs in the background. Main thread. */
    fun syncGlow() {
        if (!ready) return
        EdgeGlowOverlay.sync(appContext, prefs.edgeGlow && serviceRunning && !appVisible)
        BubbleOverlay.sync(appContext, prefs, serviceRunning, appVisible)
        CharacterOverlay.sync(appContext, prefs, serviceRunning, appVisible)
    }
}
