package com.shery.leo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** What RIYA says and does when someone other than the owner is using the phone. */
object GuardEngine {
    private fun ownerName(prefs: Prefs) = prefs.ownerName.ifBlank { prefs.bossName }

    private fun warningHindi(prefs: Prefs): String {
        val n = ownerName(prefs)
        val f = isFemaleVoice(prefs)
        return "आप $n नहीं हैं। कृपया फ़ोन $n को दीजिए, वरना मैं आपकी तस्वीर ले " + (if (f) "लूँगी" else "लूँगा") +
            " और $n को कॉल या मैसेज कर " + (if (f) "दूँगी।" else "दूँगा।")
    }

    private fun warningEnglish(prefs: Prefs): String {
        val n = ownerName(prefs)
        return "You are not $n. Please hand the phone to $n, otherwise I will take your picture and call or message $n."
    }

    private fun doneHindi() = "मैंने आपकी तस्वीर ले ली है और संदेश भेज दिया है।"
    private fun doneEnglish() = "I have taken your picture and sent the message."

    /** Say the warning (also used by the Test button). Call from a thread. */
    fun speakWarning(context: Context, prefs: Prefs) {
        OfflineVoice.speak(context, warningHindi(prefs), warningEnglish(prefs), loud = true)
    }

    /** A stranger was seen: warn them out loud and give the owner a few seconds to return. */
    fun warn(context: Context) {
        ActivityLog.add(LogCat.GUARD, "Warning spoken to the person using the phone.")
        val prefs = LeoRuntime.prefs
        val worker = Thread({
            if (prefs.guardSpeak) speakWarning(context, prefs)
        }, "leo-guard-warn")
        worker.isDaemon = true
        worker.start()
    }

    fun ownerBack() {
        IntruderStore.record(IntruderStore.Entry(System.currentTimeMillis(), "", "The owner came back; no alert was sent."))
    }

    /** The stranger stayed: keep the picture, message the owner's other number, call, tell the bot. */
    fun alert(context: Context, photo: Bitmap?) {
        ActivityLog.add(LogCat.GUARD, "Intruder alert" + (if (photo != null) " with a picture." else "."))
        val app = context.applicationContext
        val prefs = LeoRuntime.prefs
        val worker = Thread({
            val whenText = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date())
            val file = IntruderStore.savePhoto(photo)
            val done = ArrayList<String>()
            if (file.isNotEmpty()) done.add("Picture saved.")

            val number = prefs.guardNumber
            if (number.isNotBlank()) {
                val text = "RIYA alert: $whenText ko koi aur aap ka phone istemal kar raha hai. " +
                    "Tasveer RIYA ke Intruder log mein save hai."
                done.add(if (sendSms(app, number, text)) "SMS sent." else "SMS not sent (permission missing).")
                if (prefs.guardCall) done.add(if (placeCall(app, number)) "Call started." else "Call could not start.")
            }
            if (prefs.webhookUrl.isNotBlank()) {
                done.add(if (postWebhook(prefs, whenText, photo)) "Bot notified." else "Bot could not be reached.")
            }
            IntruderStore.record(
                IntruderStore.Entry(System.currentTimeMillis(), file, "Someone else used the phone. " + done.joinToString(" ")),
            )
            if (prefs.guardSpeak) OfflineVoice.speak(app, doneHindi(), doneEnglish(), loud = true)
        }, "leo-guard-alert")
        worker.isDaemon = true
        worker.start()
    }

    @Suppress("DEPRECATION")
    private fun smsManager(context: Context): SmsManager =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java) else SmsManager.getDefault()

    private fun sendSms(context: Context, number: String, text: String): Boolean {
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return false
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

    /** Starting a call from the background needs "Display over other apps". */
    private fun placeCall(context: Context, number: String): Boolean {
        if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) return false
        return try {
            context.startActivity(
                Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Tells your own bot or server: POST with a JSON body and your secret in the X-Sigma-Secret header. */
    private fun postWebhook(prefs: Prefs, whenText: String, photo: Bitmap?): Boolean {
        return try {
            val body = JSONObject()
                .put("event", "intruder")
                .put("time", whenText)
                .put("owner", ownerName(prefs))
                .put("device", Build.MODEL ?: "phone")
            if (prefs.webhookPhoto && photo != null) {
                val out = ByteArrayOutputStream()
                photo.compress(Bitmap.CompressFormat.JPEG, 70, out)
                body.put("photo_base64", Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
            }
            val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
            val req = Request.Builder()
                .url(prefs.webhookUrl)
                .header("X-Sigma-Secret", prefs.webhookSecret)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }
}
