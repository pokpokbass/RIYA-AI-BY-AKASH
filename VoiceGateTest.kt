package com.shery.leo

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceGateTest {
    private val frameBytes = 1280 // 40 ms of 16 kHz 16-bit mono
    private val silent = ByteArray(frameBytes)
    private val loud = ByteArray(frameBytes).also { b ->
        for (i in 0 until frameBytes step 2) {
            val s = 12000
            b[i] = (s and 0xff).toByte()
            b[i + 1] = (s shr 8).toByte()
        }
    }

    @Test fun nothingIsSentWhileQuiet() {
        var sent = 0
        val gate = VoiceGate({ _, _ -> sent++ }, {})
        var t = 0L
        repeat(30) {
            gate.feed(silent, frameBytes, t)
            t += 40
        }
        assertEquals(0, sent)
    }

    @Test fun speechStartsWithTheFramesJustBeforeIt() {
        var sent = 0
        val gate = VoiceGate({ _, _ -> sent++ }, {})
        var t = 0L
        repeat(10) {
            gate.feed(silent, frameBytes, t)
            t += 40
        }
        gate.feed(loud, frameBytes, t)
        assertEquals(VoiceGate.PRE_ROLL_FRAMES + 1, sent)
    }

    @Test fun streamEndIsSentOnceAfterTheHangover() {
        var ends = 0
        var sent = 0
        val gate = VoiceGate({ _, _ -> sent++ }, { ends++ })
        var t = 0L
        gate.feed(loud, frameBytes, t)
        repeat(60) { // 2.4 s of quiet
            t += 40
            gate.feed(silent, frameBytes, t)
        }
        assertEquals(1, ends)
        val sentAtEnd = sent
        repeat(10) {
            t += 40
            gate.feed(silent, frameBytes, t)
        }
        assertEquals(sentAtEnd, sent) // nothing more until speech returns
        assertEquals(1, ends)
    }
}
