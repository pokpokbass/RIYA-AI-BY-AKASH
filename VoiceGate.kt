package com.shery.leo

/**
 * Local voice-activity gate: audio is passed on only while someone is speaking. Frames from just
 * before the speech started are sent first, so the first syllable is not cut off. Not thread-safe:
 * feed it from one thread (the microphone thread).
 */
class VoiceGate(
    private val send: (ByteArray, Int) -> Unit,
    private val streamEnd: () -> Unit,
) {
    private val preRoll = ArrayDeque<ByteArray>()
    private var open = false
    private var lastVoiceAt = 0L

    fun reset() {
        preRoll.clear()
        open = false
        lastVoiceAt = 0L
    }

    /** Handles one microphone frame; [now] is a millisecond clock that only moves forward. */
    fun feed(buf: ByteArray, n: Int, now: Long) {
        val speech = pcmLevel(buf, n) > LEVEL
        if (speech) lastVoiceAt = now
        if (open) {
            send(buf, n)
            if (!speech && now - lastVoiceAt > HANGOVER_MS) {
                open = false
                streamEnd()
            }
            return
        }
        if (speech) {
            open = true
            for (old in preRoll) send(old, old.size)
            preRoll.clear()
            send(buf, n)
        } else {
            preRoll.addLast(buf.copyOf(n))
            while (preRoll.size > PRE_ROLL_FRAMES) preRoll.removeFirst()
        }
    }

    companion object {
        const val LEVEL = 0.05f
        const val HANGOVER_MS = 1200L
        const val PRE_ROLL_FRAMES = 4 // about 160 ms
    }
}
