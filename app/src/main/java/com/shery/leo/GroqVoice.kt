package com.shery.leo

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The call when Gemini Live is not used: your voice is cut into sentences with the local voice detector, Groq Whisper turns
 * each into text, the chat engine answers (with the phone tools), and the answer is spoken with Gemini speech if there is a
 * Gemini key, otherwise with the phone's own voice. It runs inside the same call service, so the wake lock, the Hang up
 * button and the silence hang-up work as always. One side talks at a time.
 */
class GroqVoice(
    private val context: Context,
    private val prefs: Prefs,
    private val ui: LeoUi,
    private val tools: PhoneTools,
) {
    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()
    private val tts = GeminiTts(prefs)

    @Volatile private var active = false
    @Volatile private var busy = false
    @Volatile private var lastActivity = 0L
    private var mic: MicCapture? = null
    private var speaker: Speaker? = null
    private var worker: ExecutorService? = null
    private var callStartedAt = 0L
    private val history = ArrayList<ChatMsg>()
    private val transcript = StringBuilder()

    // Voice detector (microphone thread only).
    private val pcm = ByteArrayOutputStream()
    private val preRoll = ArrayDeque<ByteArray>()
    private var inSpeech = false
    private var speechStart = 0L
    private var lastVoiceAt = 0L
    private var voicedFrames = 0

    var onEnded: (() -> Unit)? = null

    fun isActive(): Boolean = active

    private fun post(block: () -> Unit) {
        main.post(block)
    }

    fun start() {
        if (active) return
        if (prefs.groqKeys().isEmpty()) {
            post { ui.error = "Add a Groq key in Settings for the Groq voice engine." }
            return
        }
        active = true
        busy = false
        callStartedAt = SystemClock.elapsedRealtime()
        lastActivity = callStartedAt
        history.clear()
        transcript.setLength(0)
        pcm.reset()
        preRoll.clear()
        inSpeech = false
        voicedFrames = 0
        post {
            ui.error = null
            ui.status = "Groq voice engine"
            ui.phase = Phase.CONNECTING
            ui.callSince = SystemClock.elapsedRealtime()
        }
        ActivityLog.add(LogCat.CALL, "Call started with the Groq voice engine.")
        try {
            val spk = Speaker { level -> post { ui.level = level } }
            spk.start()
            speaker = spk
            worker = Executors.newSingleThreadExecutor()
            val m = MicCapture({ buf, n -> onFrame(buf, n) }, { level -> if (!busy) post { ui.level = level } })
            m.start()
            mic = m
        } catch (e: Exception) {
            fail("The microphone or speaker could not start: ${e.message ?: e.javaClass.simpleName}")
            return
        }
        post { ui.phase = Phase.LISTENING }
        startWatcher()
    }

    fun stop() {
        if (!active) return
        active = false
        try { mic?.stop() } catch (_: Exception) {}
        mic = null
        try { speaker?.stop() } catch (_: Exception) {}
        speaker = null
        worker?.shutdownNow()
        worker = null
        val seconds = ((SystemClock.elapsedRealtime() - callStartedAt) / 1000).toInt()
        UsageStore.addCallSeconds(seconds)
        ActivityLog.add(LogCat.CALL, "Call ended after ${seconds / 60}:%02d.".format(seconds % 60))
        Summarizer.summarize("Call", transcript.toString())
        post {
            ui.phase = Phase.IDLE
            ui.level = 0f
            ui.status = null
            ui.callSince = 0L
            onEnded?.invoke()
        }
    }

    /** Cut her off mid-sentence (tap on the orb). */
    fun interrupt() {
        speaker?.flush()
    }

    private fun fail(message: String) {
        ActivityLog.add(LogCat.ERROR, message)
        stop()
        post { ui.error = message }
    }

    // ── Listening ────────────────────────────────────────────────────────────

    private fun onFrame(buf: ByteArray, n: Int) {
        if (!active) return
        // One side at a time: nothing is listened to while she thinks or speaks.
        if (busy || speaker?.isSpeaking() == true) {
            inSpeech = false
            pcm.reset()
            return
        }
        val now = SystemClock.elapsedRealtime()
        val speech = pcmLevel(buf, n) > VoiceGate.LEVEL
        if (speech) {
            lastVoiceAt = now
            voicedFrames++
            if (!inSpeech) {
                inSpeech = true
                speechStart = now
                pcm.reset()
                for (old in preRoll) pcm.write(old, 0, old.size)
                preRoll.clear()
            }
        }
        if (inSpeech) {
            pcm.write(buf, 0, n)
            if (now - lastVoiceAt > END_OF_SPEECH_MS || now - speechStart > MAX_SPEECH_MS) endUtterance()
        } else {
            preRoll.addLast(buf.copyOf(n))
            while (preRoll.size > VoiceGate.PRE_ROLL_FRAMES) preRoll.removeFirst()
        }
    }

    private fun endUtterance() {
        inSpeech = false
        val bytes = pcm.toByteArray()
        pcm.reset()
        val voiced = voicedFrames
        voicedFrames = 0
        if (voiced < MIN_VOICED_FRAMES) return // a click or a cough
        busy = true
        post { ui.phase = Phase.THINKING }
        try {
            worker?.execute { handleUtterance(bytes) }
        } catch (_: Exception) {
            busy = false
        }
    }

    // ── Hearing, thinking, speaking ──────────────────────────────────────────

    private fun handleUtterance(pcmBytes: ByteArray) {
        try {
            val heard = transcribe(wav(pcmBytes)).trim()
            if (heard.length < 2 || heard.lowercase() in NOISE) return
            lastActivity = SystemClock.elapsedRealtime()
            addLine(true, heard)
            history.add(ChatMsg(true, heard))
            while (history.size > 12) history.removeAt(0)

            val system = personaPrompt(prefs, spoken = true) +
                " Answer the way you would say it aloud: short and natural, no lists, no markdown, no emoji." +
                CHAT_TOOL_HINT + SCREEN_TOOL_HINT + RESEARCH_HINT + FILE_HINT + SMART_HINT +
                appsHint(tools.allowedAppLabels()) + MemoryStore.promptBlock(heard)
            val answer = ChatEngine(prefs, tools).reply(history, system, useTools = true, maxTokens = 500).trim()
            history.add(ChatMsg(false, answer))
            addLine(false, answer)
            if (active) speak(answer)
        } catch (e: Exception) {
            if (!active) return
            val message = e.message ?: e.javaClass.simpleName
            ActivityLog.add(LogCat.ERROR, "Groq voice: $message")
            post { ui.status = "Problem: " + message.take(80) }
        } finally {
            lastActivity = SystemClock.elapsedRealtime()
            busy = false
            post { if (active) ui.phase = Phase.LISTENING }
        }
    }

    private fun speak(text: String) {
        val plain = text.replace(Regex("[*_#`>~]"), "").replace(Regex("\\s+"), " ").trim()
        if (plain.isEmpty()) return
        val audio = tts.synthesize(plain)
        if (audio != null) {
            post { ui.phase = Phase.SPEAKING }
            speaker?.enqueue(audio)
            // Wait until it has been played, so listening starts after her last word.
            val deadline = SystemClock.elapsedRealtime() + audio.size / 48L + 3000L // 24000 samples/s * 2 bytes = 48 bytes/ms
            while (active && SystemClock.elapsedRealtime() < deadline) {
                try { Thread.sleep(120) } catch (_: InterruptedException) { return }
                if (speaker?.isSpeaking() != true && SystemClock.elapsedRealtime() > deadline - 3000L + 400L) break
            }
        } else {
            post { ui.phase = Phase.SPEAKING }
            OfflineVoice.say(context, plain)
        }
    }

    private fun addLine(fromUser: Boolean, text: String) {
        ActivityLog.transcript(fromUser, text)
        transcript.append(if (fromUser) "User: " else "RIYA: ").append(text).append('\n')
        post {
            ui.lines.add(Line(fromUser, text))
            while (ui.lines.size > 12) ui.lines.removeAt(0)
        }
    }

    /** Groq Whisper: speech to text, language chosen automatically. The keys take turns if one is refused. */
    private fun transcribe(wavBytes: ByteArray): String {
        var lastError = "The speech could not be turned into text."
        for (key in prefs.groqKeys()) {
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("file", "speech.wav", wavBytes.toRequestBody("audio/wav".toMediaType()))
                .addFormDataPart("model", "whisper-large-v3-turbo")
                .addFormDataPart("response_format", "json")
                .addFormDataPart("temperature", "0")
                .build()
            val req = Request.Builder()
                .url("https://api.groq.com/openai/v1/audio/transcriptions")
                .header("Authorization", "Bearer $key")
                .post(body)
                .build()
            val (code, text) = http.newCall(req).execute().use { Pair(it.code, it.body?.string() ?: "") }
            if (code in 200..299) return JSONObject(text).optString("text")
            lastError = ChatEngine.errorText(text, code)
            if (code != 401 && code != 403 && code != 429) break
        }
        throw java.io.IOException(lastError)
    }

    /** A WAV file around 16 kHz mono 16-bit samples. */
    private fun wav(pcmBytes: ByteArray): ByteArray = wavFrom(pcmBytes, 16000)

    // ── Hang up after silence ────────────────────────────────────────────────

    private fun startWatcher() {
        val t = Thread({
            while (active) {
                try { Thread.sleep(5000) } catch (_: InterruptedException) { return@Thread }
                val idle = prefs.callIdleMin * 60_000L
                if (active && idle > 0 && !busy && SystemClock.elapsedRealtime() - lastActivity > idle) {
                    ActivityLog.add(LogCat.CALL, "Hung up after silence.")
                    stop()
                    return@Thread
                }
            }
        }, "leo-groq-watch")
        t.isDaemon = true
        t.start()
    }

    companion object {
        private const val END_OF_SPEECH_MS = 900L
        private const val MAX_SPEECH_MS = 20_000L
        private const val MIN_VOICED_FRAMES = 8 // about 320 ms of speech
        private val NOISE = setOf("you", "thank you.", "thanks for watching!", "thank you for watching.", ".", "bye.")

        /** Wraps raw 16-bit mono samples in a WAV header. */
        fun wavFrom(pcmBytes: ByteArray, sampleRate: Int): ByteArray {
            val out = ByteArrayOutputStream(44 + pcmBytes.size)
            fun int(v: Int) { for (i in 0..3) out.write((v shr (8 * i)) and 0xFF) }
            fun short(v: Int) { for (i in 0..1) out.write((v shr (8 * i)) and 0xFF) }
            out.write("RIFF".toByteArray()); int(36 + pcmBytes.size)
            out.write("WAVEfmt ".toByteArray()); int(16); short(1); short(1)
            int(sampleRate); int(sampleRate * 2); short(2); short(16)
            out.write("data".toByteArray()); int(pcmBytes.size)
            out.write(pcmBytes)
            return out.toByteArray()
        }
    }
}
