package com.shery.leo

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class Phase { IDLE, CONNECTING, LISTENING, THINKING, SPEAKING }

data class Line(val fromUser: Boolean, val text: String)

/** What the screen shows. Only ever changed on the main thread. */
class LeoUi {
    var phase by mutableStateOf(Phase.IDLE)
    var level by mutableFloatStateOf(0f)
    var error by mutableStateOf<String?>(null)
    /** A short note under the status line ("Reconnecting..."). */
    var status by mutableStateOf<String?>(null)
    /** SystemClock.elapsedRealtime() when the current call started; 0 when there is no call. */
    var callSince by mutableLongStateOf(0L)
    val lines = mutableStateListOf<Line>()
}

/**
 * One live voice conversation with Gemini: mic in, Gemini's voice out, phone tools in between.
 * Talks to the Gemini Live API over a WebSocket.
 */
class LiveClient(
    context: Context,
    private val prefs: Prefs,
    private val tools: PhoneTools,
    private val ui: LeoUi,
) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    /** Called on the main thread whenever a conversation ends, for any reason. */
    var onEnded: (() -> Unit)? = null

    @Volatile private var lastActivity = 0L

    private var socket: WebSocket? = null
    private var handledSocket: WebSocket? = null
    private var mic: MicCapture? = null
    private var speaker: Speaker? = null

    @Volatile private var active = false
    @Volatile private var setupDone = false

    // Call resilience: once a setup has worked, a dropped connection is rejoined quietly.
    @Volatile private var hadSetup = false
    private var callStartedAt = 0L
    private val callTranscript = StringBuilder()
    @Volatile private var resumeHandle: String? = null
    private var rejoinAttempts = 0

    // Only touched on the microphone thread.
    private val gate = VoiceGate(
        send = { buf, n -> sendFrame(buf, n) },
        streamEnd = { socket?.send("""{"realtimeInput":{"audioStreamEnd":true}}""") },
    )
    private var headsetCheckedAt = 0L
    private var headsetOn = false
    private var model = DEFAULT_MODEL
    private var candidates: List<String> = emptyList()
    private var candidateIdx = 0
    private var tries = 0
    // Setup fields the server said it does not know: (path inside setup, field name).
    private val dropped = ArrayList<Pair<List<String>, String>>()
    // What went wrong on each attempt, so the real reason is never hidden by a retry.
    private val attempts = ArrayList<String>()

    fun isActive(): Boolean = active

    private fun post(block: () -> Unit) {
        main.post(block)
    }

    // ── Start / stop ─────────────────────────────────────────────────────────

    fun start() {
        if (active) return
        val key = prefs.geminiKey
        if (key.isBlank()) {
            post { ui.error = "Add your Gemini API key in Settings first." }
            return
        }
        active = true
        lastActivity = android.os.SystemClock.elapsedRealtime()
        callStartedAt = lastActivity
        synchronized(callTranscript) { callTranscript.setLength(0) }
        ActivityLog.add(LogCat.CALL, "Call started with Gemini Live.")
        tries = 0
        candidateIdx = 0
        dropped.clear()
        attempts.clear()
        handledSocket = null
        hadSetup = false
        resumeHandle = null
        rejoinAttempts = 0
        post {
            ui.error = null
            ui.status = null
            ui.phase = Phase.CONNECTING
            ui.callSince = android.os.SystemClock.elapsedRealtime()
        }
        val t = Thread({
            val fixed = prefs.model
            candidates = if (fixed.isNotBlank()) listOf(fixed) else liveModels(key)
            model = candidates.first()
            if (active) connect(key)
        }, "leo-connect")
        t.isDaemon = true
        t.start()
    }

    fun stop(notifyEnded: Boolean = true) {
        if (!active && socket == null) return
        val wasActive = active
        if (wasActive) {
            val seconds = ((android.os.SystemClock.elapsedRealtime() - callStartedAt) / 1000).toInt()
            UsageStore.addCallSeconds(seconds)
            ActivityLog.add(LogCat.CALL, "Call ended after ${seconds / 60}:%02d.".format(seconds % 60))
            Summarizer.summarize("Call", synchronized(callTranscript) { callTranscript.toString() })
        }
        active = false
        setupDone = false
        hadSetup = false
        resumeHandle = null
        mic?.stop()
        mic = null
        speaker?.stop()
        speaker = null
        try { socket?.close(1000, "bye") } catch (_: Exception) {}
        socket = null
        post {
            ui.phase = Phase.IDLE
            ui.level = 0f
            ui.status = null
            ui.callSince = 0L
            if (wasActive && notifyEnded) onEnded?.invoke()
        }
    }

    /** Cut Leo off mid-sentence (tap on the orb). */
    fun interrupt() {
        speaker?.flush()
        post { if (ui.phase == Phase.SPEAKING) ui.phase = Phase.LISTENING }
    }

    private fun fail(message: String) {
        ActivityLog.add(LogCat.ERROR, message)
        val rt = LeoRuntime
        rt.noteLiveFailure()
        if (prefs.voiceEngine == "auto" && prefs.groqKeys().isNotEmpty() && rt.liveFailures >= 3) {
            // Gemini Live keeps failing: carry on with the Groq voice engine instead of ending the call.
            ActivityLog.add(LogCat.CALL, "Switching to the Groq voice engine.")
            stop(notifyEnded = false)
            post { rt.groq.start() }
            return
        }
        stop()
        post { ui.error = message }
    }

    // ── Model choice ─────────────────────────────────────────────────────────

    /** Live-capable models on this key, best first, so a Google rename doesn't break us. */
    private fun liveModels(key: String): List<String> {
        val ranked = ArrayList<String>()
        try {
            val client = http.newBuilder().readTimeout(15, TimeUnit.SECONDS).build()
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000")
                .header("x-goog-api-key", key)
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray("models")
                    val names = ArrayList<String>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val m = arr.getJSONObject(i)
                            val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
                            var live = false
                            for (j in 0 until methods.length()) {
                                if (methods.getString(j) == "bidiGenerateContent") live = true
                            }
                            if (live) names.add(m.optString("name").removePrefix("models/"))
                        }
                    }
                    fun score(n: String) = if (n.contains("live")) 2 else if (n.contains("native-audio")) 1 else 0
                    ranked.addAll(
                        names.filter { score(it) > 0 }
                            .sortedWith(compareBy<String> { score(it) }.thenBy { it })
                            .reversed(),
                    )
                }
            }
        } catch (_: Exception) {
        }
        for (fallback in FALLBACK_MODELS) if (!ranked.contains(fallback)) ranked.add(fallback)
        return ranked
    }

    // ── Connection ───────────────────────────────────────────────────────────

    private fun connect(key: String) {
        setupDone = false
        // A callback that fires before newWebSocket returns must not be mistaken for an old socket's.
        socket = null
        val url = "wss://generativelanguage.googleapis.com/ws/" +
            "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$key"
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(setupJson())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handle(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handle(bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                try { webSocket.close(1000, null) } catch (_: Exception) {}
                gone(webSocket, "$reason (code $code)")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                gone(webSocket, "$reason (code $code)")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                gone(webSocket, t.message ?: t.javaClass.simpleName)
            }
        }
        socket = http.newWebSocket(Request.Builder().url(url).build(), listener)
        if (!active) {
            // The call was hung up while we were connecting.
            try { socket?.cancel() } catch (_: Exception) {}
            socket = null
        }
    }

    private fun gone(ws: WebSocket, detail: String) {
        // onClosing and onClosed both land here; handle each connection only once, and ignore
        // leftovers from a connection we already replaced.
        if (!active || (socket != null && ws !== socket) || handledSocket === ws) return
        handledSocket = ws
        if (hadSetup) {
            rejoin()
            return
        }
        attempts.add("$model: ${detail.take(180)}")
        tries++

        // Google tells us exactly which setup field it doesn't know: drop it and try again.
        val unknown = UNKNOWN_FIELD.find(detail)
        if (unknown != null && tries < 8) {
            val name = unknown.groupValues[1].snakeToCamel()
            val path = unknown.groupValues[2].split(".").drop(1).filter { it.isNotBlank() }.map { it.snakeToCamel() }
            val entry = Pair(path, name)
            if (!dropped.contains(entry)) {
                dropped.add(entry)
                reconnect()
                return
            }
        }
        // Otherwise this model may simply not suit this key: try the next one.
        if (candidateIdx + 1 < candidates.size && candidateIdx < 2) {
            candidateIdx++
            model = candidates[candidateIdx]
            reconnect()
            return
        }
        fail("Gemini Live did not start:\n" + attempts.takeLast(3).joinToString("\n") { "- $it" })
    }

    /** The connection dropped during a call: join the same session again, a few times, before giving up. */
    private fun rejoin() {
        setupDone = false
        if (rejoinAttempts >= MAX_REJOIN) {
            fail("Connection lost. Tap the mic to call again.")
            return
        }
        rejoinAttempts++
        val attempt = rejoinAttempts
        ActivityLog.add(LogCat.CALL, "Connection lost. Reconnecting (try $attempt of $MAX_REJOIN).")
        speaker?.flush()
        post {
            ui.status = "Reconnecting..."
            ui.phase = Phase.CONNECTING
        }
        val t = Thread({
            val waited = try {
                Thread.sleep(REJOIN_STEP_MS * attempt)
                true
            } catch (_: InterruptedException) {
                false
            }
            if (waited && active) connect(prefs.geminiKey)
        }, "leo-rejoin")
        t.isDaemon = true
        t.start()
    }

    private fun reconnect() {
        val key = prefs.geminiKey
        val t = Thread({ if (active) connect(key) }, "leo-reconnect")
        t.isDaemon = true
        t.start()
    }

    private fun String.snakeToCamel(): String {
        val parts = split("_")
        return parts.first() + parts.drop(1).joinToString("") { it.replaceFirstChar { c -> c.uppercase() } }
    }

    private fun systemPrompt(): String {
        return personaPrompt(prefs, spoken = true) + " " +
            "The phone can do things through tools: open apps, call or WhatsApp a contact, " +
            "search YouTube or the web, play a video on YouTube, set alarms and timers, torch, " +
            "volume, tell the time. For \"play X on YouTube\" use youtube_play; use youtube_search " +
            "only when the user just wants to see the results. " +
            "When the user asks for one of these, call the tool right away without asking again, " +
            "then confirm in one short sentence. Never say something was done unless the tool " +
            "result says it worked. For WhatsApp you only prepare the message, so tell the user " +
            "to press send. If you do not know something, say so." +
            SCREEN_TOOL_HINT + RESEARCH_HINT + FILE_HINT + SMART_HINT + appsHint(tools.allowedAppLabels()) + MemoryStore.promptBlock(null)
    }

    private fun setupJson(): String = LiveSetup.build(
        model = model,
        voice = prefs.voice,
        systemPrompt = systemPrompt(),
        declarations = PhoneTools.declarations(),
        resumeHandle = if (hadSetup) resumeHandle else null,
        dropped = dropped,
    ).toString()

    // ── Messages from Gemini ─────────────────────────────────────────────────

    private fun handle(text: String) {
        try {
            val j = JSONObject(text)
            if (j.has("setupComplete")) {
                setupDone = true
                LeoRuntime.liveFailures = 0
                ActivityLog.add(LogCat.CALL, "Connected" + (if (hadSetup) " again" else "") + " ($model).")
                rejoinAttempts = 0
                lastActivity = android.os.SystemClock.elapsedRealtime()
                if (!hadSetup) {
                    hadSetup = true
                    startAudio()
                } else {
                    post {
                        ui.status = null
                        ui.phase = Phase.LISTENING
                    }
                }
                return
            }
            j.optJSONObject("sessionResumptionUpdate")?.let {
                val handle = it.optString("newHandle")
                if (it.optBoolean("resumable") && handle.isNotBlank()) resumeHandle = handle
            }
            if (j.has("goAway")) Log.d(TAG, "goAway: ${j.optJSONObject("goAway")}")
            j.optJSONObject("serverContent")?.let { serverContent(it) }
            j.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { runTools(it) }
        } catch (_: Exception) {
            // Ignore anything we can't read rather than dropping the whole conversation.
        }
    }

    private fun serverContent(sc: JSONObject) {
        sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
            for (i in 0 until parts.length()) {
                val data = parts.getJSONObject(i).optJSONObject("inlineData") ?: continue
                if (!data.optString("mimeType").startsWith("audio/")) continue
                lastActivity = android.os.SystemClock.elapsedRealtime()
                val pcm = Base64.decode(data.optString("data"), Base64.DEFAULT)
                speaker?.enqueue(pcm)
                post { ui.phase = Phase.SPEAKING }
            }
        }
        if (sc.optBoolean("interrupted")) speaker?.flush()
        sc.optJSONObject("inputTranscription")?.optString("text")?.let { if (it.isNotBlank()) addText(true, it) }
        sc.optJSONObject("outputTranscription")?.optString("text")?.let { if (it.isNotBlank()) addText(false, it) }
    }

    private fun addText(fromUser: Boolean, fragment: String) {
        lastActivity = android.os.SystemClock.elapsedRealtime()
        ActivityLog.transcript(fromUser, fragment)
        synchronized(callTranscript) {
            if (callTranscript.length < 12000) callTranscript.append(if (fromUser) "\nUser: " else "\nRIYA: ").append(fragment.trim())
        }
        post {
            val last = ui.lines.lastOrNull()
            if (last != null && last.fromUser == fromUser) {
                ui.lines[ui.lines.size - 1] = Line(fromUser, last.text + fragment)
            } else {
                ui.lines.add(Line(fromUser, fragment.trimStart()))
                while (ui.lines.size > 12) ui.lines.removeAt(0)
            }
            if (fromUser && ui.phase != Phase.SPEAKING) ui.phase = Phase.THINKING
        }
    }

    private fun runTools(calls: JSONArray) {
        post { ui.phase = Phase.THINKING }
        val t = Thread({
            val responses = JSONArray()
            for (i in 0 until calls.length()) {
                val c = calls.getJSONObject(i)
                val name = c.optString("name")
                val args = c.optJSONObject("args") ?: JSONObject()
                val result = tools.execute(name, args)
                responses.put(
                    JSONObject()
                        .put("id", c.optString("id"))
                        .put("name", name)
                        .put("response", JSONObject().put("ok", result.ok).put("result", result.message)),
                )
            }
            socket?.send(
                JSONObject()
                    .put("toolResponse", JSONObject().put("functionResponses", responses))
                    .toString(),
            )
        }, "leo-tools")
        t.isDaemon = true
        t.start()
    }

    // ── Audio ────────────────────────────────────────────────────────────────

    private fun startAudio() {
        try {
            val spk = Speaker { level -> post { ui.level = level } }
            spk.speed = prefs.speed
            spk.volume = prefs.volume
            spk.start()
            speaker = spk
            gate.reset()
            val m = MicCapture(
                onFrame = { buf, n -> sendAudio(buf, n) },
                onLevel = { level -> if (speaker?.isSpeaking() != true) post { ui.level = level } },
            )
            m.start()
            mic = m
            post { ui.phase = Phase.LISTENING }
            startWatcher()
        } catch (e: Exception) {
            fail("The microphone or speaker could not start: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun sendAudio(buf: ByteArray, n: Int) {
        // Nothing to send to while the connection is down or being rejoined.
        if (!setupDone) return
        // Half-duplex: don't feed Leo her own voice back through the mic, unless a headset is
        // on (then there is no echo and the user may interrupt her).
        if (speaker?.isSpeaking() == true && !headsetConnected()) return
        if (prefs.voiceGate) {
            gate.feed(buf, n, android.os.SystemClock.elapsedRealtime())
        } else {
            sendFrame(buf, n)
        }
    }

    private fun sendFrame(buf: ByteArray, n: Int) {
        val b64 = Base64.encodeToString(buf, 0, n, Base64.NO_WRAP)
        val msg = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "audio",
                JSONObject().put("data", b64).put("mimeType", "audio/pcm;rate=16000"),
            ),
        )
        socket?.send(msg.toString())
    }

    /** True when wired, Bluetooth or USB headphones are the output. Looked up at most every 2 s. */
    private fun headsetConnected(): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - headsetCheckedAt < 2000) return headsetOn
        headsetCheckedAt = now
        headsetOn = try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { isHeadset(it.type) }
        } catch (_: Exception) {
            false
        }
        return headsetOn
    }

    private fun isHeadset(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        -> true
        else -> Build.VERSION.SDK_INT >= 31 && type == AudioDeviceInfo.TYPE_BLE_HEADSET
    }

    /** Returns the orb to "listening" once Leo has finished talking. */
    private fun startWatcher() {
        val tick = object : Runnable {
            override fun run() {
                if (!active) return
                if (ui.phase == Phase.SPEAKING && speaker?.isSpeaking() != true) {
                    ui.phase = Phase.LISTENING
                    ui.level = 0f
                }
                // Nobody (neither side) has spoken for the chosen time: hang up to save battery and quota.
                val idleMs = prefs.callIdleMin * 60_000L
                if (idleMs > 0 && ui.phase == Phase.LISTENING &&
                    android.os.SystemClock.elapsedRealtime() - lastActivity > idleMs
                ) {
                    stop()
                    return
                }
                main.postDelayed(this, 150)
            }
        }
        main.postDelayed(tick, 150)
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-3.1-flash-live-preview"

        private const val TAG = "LeoLive"
        private const val MAX_REJOIN = 6
        private const val REJOIN_STEP_MS = 1500L

        /** Tried after whatever the model list returns, in case the list can't be fetched. */
        private val FALLBACK_MODELS = listOf(
            DEFAULT_MODEL,
            "gemini-2.5-flash-native-audio-preview-12-2025",
        )

        // e.g.  Unknown name "foo" at 'setup': Cannot find field.   /   at 'setup.generation_config'
        private val UNKNOWN_FIELD = Regex("Unknown name \"([^\"]+)\" at '([^']*)'")
    }
}
