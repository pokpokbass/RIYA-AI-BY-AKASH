package com.shery.leo

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Speaks with the phone's own voice, so it works with no internet. Blocks until done: call from a thread. */
object OfflineVoice {
    /** Speaks [hindi] if the phone has a Hindi voice, otherwise [english]. [loud] raises the volume for the moment. */
    fun speak(context: Context, hindi: String, english: String, loud: Boolean = false) {
        val ready = CountDownLatch(1)
        val ok = AtomicBoolean(false)
        val done = CountDownLatch(1)
        val tts = TextToSpeech(context.applicationContext) { status ->
            ok.set(status == TextToSpeech.SUCCESS)
            ready.countDown()
        }
        ready.await(4, TimeUnit.SECONDS)
        if (!ok.get()) {
            tts.shutdown()
            return
        }
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val oldVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (loud) {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, (max * 0.85f).toInt(), 0) } catch (_: Exception) {}
        }
        val hi = Locale("hi", "IN")
        val useHindi = tts.isLanguageAvailable(hi) >= TextToSpeech.LANG_AVAILABLE
        tts.setLanguage(if (useHindi) hi else Locale.ENGLISH)
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { done.countDown() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { done.countDown() }
        })
        tts.speak(if (useHindi) hindi else english, TextToSpeech.QUEUE_FLUSH, null, "leo-offline")
        done.await(20, TimeUnit.SECONDS)
        tts.shutdown()
        if (loud) {
            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, oldVolume, 0) } catch (_: Exception) {}
        }
    }

    /** Speaks any [text] in the phone's own voice, picking the language from the letters. Blocks until done. */
    fun say(context: Context, text: String) {
        val ready = CountDownLatch(1)
        val ok = AtomicBoolean(false)
        val done = CountDownLatch(1)
        val tts = TextToSpeech(context.applicationContext) { status ->
            ok.set(status == TextToSpeech.SUCCESS)
            ready.countDown()
        }
        ready.await(4, TimeUnit.SECONDS)
        if (!ok.get()) {
            tts.shutdown()
            return
        }
        val wanted = when {
            text.any { it in '\u0900'..'\u097F' } -> Locale("hi", "IN")
            text.any { it in '\u0600'..'\u06FF' } -> Locale("ur", "PK")
            else -> Locale.getDefault()
        }
        tts.setLanguage(if (tts.isLanguageAvailable(wanted) >= TextToSpeech.LANG_AVAILABLE) wanted else Locale.ENGLISH)
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { done.countDown() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { done.countDown() }
        })
        tts.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "leo-say")
        done.await(60, TimeUnit.SECONDS)
        tts.shutdown()
    }
}
