package com.shery.leo

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.SystemClock
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.sqrt

/** Loudness 0..1 of a block of 16-bit little-endian PCM. */
fun pcmLevel(buf: ByteArray, size: Int): Float {
    val count = size / 2
    if (count == 0) return 0f
    var sum = 0.0
    var i = 0
    while (i + 1 < size) {
        val s = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff)).toShort().toInt()
        sum += (s * s).toDouble()
        i += 2
    }
    val rms = sqrt(sum / count) / 32768.0
    return (rms * 4.0).coerceAtMost(1.0).toFloat()
}

/** Microphone at 16 kHz mono, with echo cancelling and noise suppression where the phone has them. */
class MicCapture(
    private val onFrame: (ByteArray, Int) -> Unit,
    private val onLevel: (Float) -> Unit,
) {
    @Volatile private var running = false

    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            rate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf, rate),
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            throw IllegalStateException("The microphone could not start")
        }
        var aec: AcousticEchoCanceler? = null
        var ns: NoiseSuppressor? = null
        try {
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(rec.audioSessionId)
                aec?.enabled = true
            }
        } catch (_: Exception) {
        }
        try {
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(rec.audioSessionId)
                ns?.enabled = true
            }
        } catch (_: Exception) {
        }
        running = true
        rec.startRecording()
        val t = Thread({
            val buf = ByteArray(rate / 25 * 2) // 40 ms per frame
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n < 0) break
                if (n == 0) continue
                onLevel(pcmLevel(buf, n))
                onFrame(buf, n)
            }
            try { rec.stop() } catch (_: Exception) {}
            try { aec?.release() } catch (_: Exception) {}
            try { ns?.release() } catch (_: Exception) {}
            rec.release()
        }, "leo-mic")
        t.isDaemon = true
        t.start()
    }

    fun stop() {
        running = false
    }
}

/** Plays Gemini's 24 kHz mono voice as it streams in, and can be cut off instantly. */
class Speaker(private val onLevel: (Float) -> Unit) {
    private val rate = 24000
    private var track: AudioTrack? = null
    private val queue = LinkedBlockingQueue<ByteArray>()
    @Volatile private var running = false
    @Volatile private var busyUntil = 0L
    private var thread: Thread? = null

    /** Set before [start]. Speed 1.0 = normal; volume 0..1. */
    var speed = 1f
    var volume = 1f

    fun start() {
        if (running) return
        val minBuf = AudioTrack.getMinBufferSize(
            rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minBuf, rate))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        try { t.setVolume(volume.coerceIn(0f, 1f)) } catch (_: Exception) {}
        if (speed != 1f) {
            try { t.playbackParams = PlaybackParams().setSpeed(speed).setPitch(1f) } catch (_: Exception) {}
        }
        t.play()
        track = t
        running = true
        val th = Thread({
            while (running) {
                val chunk = try {
                    queue.take()
                } catch (_: InterruptedException) {
                    break
                }
                if (chunk.isEmpty()) continue
                onLevel(pcmLevel(chunk, chunk.size))
                try {
                    track?.write(chunk, 0, chunk.size)
                } catch (_: Exception) {
                }
            }
        }, "leo-speaker")
        th.isDaemon = true
        th.start()
        thread = th
    }

    fun enqueue(pcm: ByteArray) {
        val now = SystemClock.elapsedRealtime()
        busyUntil = maxOf(busyUntil, now) + (pcm.size / 2 * 1000L / rate / speed).toLong()
        queue.offer(pcm)
    }

    /** True while queued voice is still playing (plus a short tail so the mic skips the echo). */
    fun isSpeaking(): Boolean = SystemClock.elapsedRealtime() < busyUntil + 350

    fun flush() {
        queue.clear()
        busyUntil = 0L
        try {
            track?.pause()
            track?.flush()
            track?.play()
        } catch (_: Exception) {
        }
    }

    fun stop() {
        running = false
        thread?.interrupt()
        queue.clear()
        try { track?.stop() } catch (_: Exception) {}
        try { track?.release() } catch (_: Exception) {}
        track = null
    }
}
