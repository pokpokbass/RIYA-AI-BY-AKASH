package com.shery.leo

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telecom.TelecomManager
import android.telephony.SmsManager
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The secretary: answers WhatsApp messages and phone calls for the people the owner chose.
 * She always says she is the assistant, never that she is the owner.
 */
object SecretaryEngine {
    private val lastReplyAt = HashMap<String, Long>()
    private val lastText = HashMap<String, String>()
    private val lastOwnReply = HashMap<String, String>()
    private val history = HashMap<String, ArrayList<ChatMsg>>()
    private val lastCallByNumber = HashMap<String, Long>()

    // ── Messages ─────────────────────────────────────────────────────────────

    /**
     * A new WhatsApp message from a one-to-one chat. [send] puts a reply into the chat (through the
     * notification's reply button) and says whether it worked. Call from a background thread.
     */
    fun onWhatsApp(context: Context, sender: String, text: String, send: (String) -> Boolean) {
        LeoRuntime.init(context)
        val prefs = LeoRuntime.prefs
        if (!prefs.secretaryOn || prefs.secretaryPaused() || !prefs.waReply) return
        if (!SecretaryStore.isSelectedName(prefs, sender)) return

        val snapshot: List<ChatMsg>
        synchronized(this) {
            // The same notification can arrive twice, and our own reply can come back as a notification.
            if (lastText[sender] == text || lastOwnReply[sender] == text) return
            lastText[sender] = text
            val hist = history.getOrPut(sender) { ArrayList() }
            hist.add(ChatMsg(true, text))
            while (hist.size > 8) hist.removeAt(0)
            val now = System.currentTimeMillis()
            if (now - (lastReplyAt[sender] ?: 0L) < prefs.cooldownMin * 60_000L) return
            lastReplyAt[sender] = now // reserve the slot so two threads never both reply
            snapshot = ArrayList(hist)
        }

        val reply = makeReply(prefs, sender, snapshot)
        val ok = send(reply)
        if (ok) {
            synchronized(this) {
                lastOwnReply[sender] = reply
                history.getOrPut(sender) { ArrayList() }.add(ChatMsg(false, reply))
            }
        } else {
            synchronized(this) { lastReplyAt.remove(sender) }
        }
        SecretaryStore.record(
            SecretaryStore.LogEntry(
                System.currentTimeMillis(), "message", sender, text, if (ok) reply else "",
                if (ok) "Replied automatically." else "Could not send the reply (WhatsApp gave no reply button).",
            ),
        )
        SecretaryStore.notifyUser(
            context,
            if (ok) "RIYA replied to $sender" else "RIYA could not reply to $sender",
            "They wrote: $text" + if (ok) "\nShe said: $reply" else "",
        )
    }

    private fun suffixFor(prefs: Prefs) = if (isFemaleVoice(prefs)) "dungi" else "dunga"

    private fun fixedMessage(prefs: Prefs): String =
        "Main ${prefs.assistantName} hoon, ${prefs.bossName} ki assistant. " +
            "${prefs.bossName} abhi busy hain, main aap ka message unhein bata d${suffixFor(prefs).substring(1)}."

    private fun systemPrompt(prefs: Prefs, sender: String): String {
        val boss = prefs.bossName
        val me = prefs.assistantName
        val woman = if (isFemaleVoice(prefs)) "woman" else "man"
        return "You are $me, the personal AI assistant of $boss. $boss is busy right now and you are replying " +
            "on $boss's behalf to a WhatsApp message from $sender. " +
            "Make it clear you are $boss's assistant (an AI), not $boss. Reply in the same language and script " +
            "as the message (Urdu, Hindi, English or Roman Urdu), in one to three short, friendly sentences. " +
            "Say that $boss will see the message and get back later. Never agree to meetings, money, favours or " +
            "promises, and never share personal details, locations, passwords or codes. If the message sounds " +
            "like an emergency, tell them to call $boss directly or the local emergency number. " +
            "You speak as a $woman. Reply with the message text only."
    }

    private fun makeReply(prefs: Prefs, sender: String, hist: List<ChatMsg>): String {
        val fixed = fixedMessage(prefs)
        if (prefs.replyMode != "ai") return fixed
        val engine = ChatEngine(prefs, LeoRuntime.tools)
        if (!engine.hasKey()) return fixed
        return try {
            engine.reply(hist, systemPrompt(prefs, sender), useTools = false, maxTokens = 220)
                .trim().ifBlank { fixed }
        } catch (_: Exception) {
            fixed
        }
    }

    // ── Calls ────────────────────────────────────────────────────────────────

    /**
     * A phone is ringing. [finishBroadcast] releases the broadcast; it is called as soon as the
     * quick decisions are made so the system is not kept waiting.
     */
    fun onIncomingCall(context: Context, rawNumber: String?, finishBroadcast: () -> Unit) {
        LeoRuntime.init(context)
        val prefs = LeoRuntime.prefs
        val number = rawNumber?.trim().orEmpty()
        if (!prefs.secretaryOn || prefs.secretaryPaused() || prefs.callMode == "off" || number.isEmpty()) {
            finishBroadcast()
            return
        }
        val name = contactName(context, number)
        val selected = SecretaryStore.isSelectedNumber(prefs, number) || (prefs.handleUnknown && name == null)
        if (!selected) {
            finishBroadcast()
            return
        }
        synchronized(this) {
            val now = System.currentTimeMillis()
            if (now - (lastCallByNumber[number] ?: 0L) < 30_000L) {
                finishBroadcast()
                return
            }
            lastCallByNumber[number] = now
        }
        val who = name ?: number
        val answer = prefs.callMode == "answer" && LeoRuntime.serviceRunning
        if (answer) {
            // The background service keeps our process alive, so the broadcast can be released now.
            finishBroadcast()
            answerAndSpeak(context, prefs, who, number)
        } else {
            rejectAndText(context, prefs, who, number)
            finishBroadcast()
        }
    }

    private fun granted(context: Context, p: String) =
        context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun contactName(context: Context, number: String): String? {
        if (!granted(context, Manifest.permission.READ_CONTACTS)) return null
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.contentResolver
                .query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission") // permission is checked through granted() just below
    private fun endCall(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 28 || !granted(context, Manifest.permission.ANSWER_PHONE_CALLS)) return false
        return try {
            context.getSystemService(TelecomManager::class.java).endCall()
        } catch (_: Exception) {
            false
        }
    }

    private fun callSms(prefs: Prefs): String =
        "Main ${prefs.assistantName} hoon, ${prefs.bossName} ki assistant. ${prefs.bossName} abhi busy hain, " +
            "main unhein aap ki call ke baare mein bata d${suffixFor(prefs).substring(1)}."

    @Suppress("DEPRECATION")
    private fun smsManager(context: Context): SmsManager =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java) else SmsManager.getDefault()

    @SuppressLint("MissingPermission") // permission is checked through granted() just below
    private fun sendSms(context: Context, number: String, text: String): Boolean {
        if (!granted(context, Manifest.permission.SEND_SMS)) return false
        return try {
            val sms = smsManager(context)
            val parts = sms.divideMessage(text)
            if (parts.size > 1) sms.sendMultipartTextMessage(number, null, parts, null, null)
            else sms.sendTextMessage(number, null, text, null, null)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun rejectAndText(context: Context, prefs: Prefs, who: String, number: String) {
        val declined = endCall(context)
        val text = callSms(prefs)
        val sent = sendSms(context, number, text)
        val note = (if (declined) "Call declined. " else "Could not decline the call. ") +
            (if (sent) "SMS sent." else "SMS not sent (permission missing).")
        SecretaryStore.record(
            SecretaryStore.LogEntry(System.currentTimeMillis(), "call", who, "Incoming call", if (sent) text else "", note),
        )
        SecretaryStore.notifyUser(context, "Call from $who", note)
    }

    @SuppressLint("MissingPermission") // permission is checked through granted() just below
    private fun answerAndSpeak(context: Context, prefs: Prefs, who: String, number: String) {
        var answered = false
        if (Build.VERSION.SDK_INT >= 26 && granted(context, Manifest.permission.ANSWER_PHONE_CALLS)) {
            try {
                context.getSystemService(TelecomManager::class.java).acceptRingingCall()
                answered = true
            } catch (_: Exception) {
            }
        }
        if (!answered) {
            rejectAndText(context, prefs, who, number)
            return
        }
        try {
            Thread.sleep(900)
            val am = context.getSystemService(AudioManager::class.java)
            try { am.mode = AudioManager.MODE_IN_CALL } catch (_: Exception) {}
            try { am.isSpeakerphoneOn = true } catch (_: Exception) {}
            try { am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL), 0) } catch (_: Exception) {}
            speak(context, prefs)
        } catch (_: Exception) {
        }
        val ended = endCall(context)
        val note = "Answered, said the message aloud" + (if (ended) " and hung up." else ".")
        SecretaryStore.record(
            SecretaryStore.LogEntry(System.currentTimeMillis(), "call", who, "Incoming call", "(spoken message)", note),
        )
        SecretaryStore.notifyUser(context, "Call from $who", note)
    }

    private fun speak(context: Context, prefs: Prefs) {
        val ready = CountDownLatch(1)
        val ok = AtomicBoolean(false)
        val done = CountDownLatch(1)
        val tts = TextToSpeech(context) { status ->
            ok.set(status == TextToSpeech.SUCCESS)
            ready.countDown()
        }
        ready.await(4, TimeUnit.SECONDS)
        if (!ok.get()) {
            tts.shutdown()
            return
        }
        val hindi = Locale("hi", "IN")
        val useHindi = tts.isLanguageAvailable(hindi) >= TextToSpeech.LANG_AVAILABLE
        tts.setLanguage(if (useHindi) hindi else Locale.ENGLISH)
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { done.countDown() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { done.countDown() }
        })
        val boss = prefs.bossName
        val female = isFemaleVoice(prefs)
        val phrase = if (useHindi) {
            "नमस्ते। मैं ${prefs.assistantName} हूँ, $boss " + (if (female) "की" else "का") + " असिस्टेंट। " +
                "$boss अभी बिज़ी हैं, कृपया कॉल बंद कर दें। मैं उन्हें बता " + (if (female) "दूँगी।" else "दूँगा।")
        } else {
            "Hello. I am ${prefs.assistantName}, ${boss}'s assistant. $boss is busy right now. " +
                "Please end the call. I will let them know."
        }
        tts.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "leo-call")
        done.await(12, TimeUnit.SECONDS)
        tts.shutdown()
    }
}
