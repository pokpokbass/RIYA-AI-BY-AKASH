package com.shery.leo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Who the secretary answers for, and a log of everything she has handled. */
object SecretaryStore {
    class LogEntry(
        val time: Long,
        /** message | call */
        val kind: String,
        val who: String,
        val incoming: String,
        val reply: String,
        val note: String,
    )

    val log = mutableStateListOf<LogEntry>()

    private var file: File? = null
    private var loaded = false
    private val main = Handler(Looper.getMainLooper())
    private var counter = 2000

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        file = File(context.applicationContext.filesDir, "secretary_log.json")
        try {
            val arr = JSONArray(SecureStore.decryptString(file!!.readText()))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                log.add(
                    LogEntry(
                        o.optLong("time"), o.optString("kind"), o.optString("who"),
                        o.optString("incoming"), o.optString("reply"), o.optString("note"),
                    ),
                )
            }
        } catch (_: Exception) {
            // First run or unreadable file: start with an empty log.
        }
    }

    /** Safe to call from any thread. */
    fun record(entry: LogEntry) {
        // The activity log gets the event, not the private text of the message.
        ActivityLog.add(LogCat.SECRETARY, (if (entry.kind == "call") "Call from " else "WhatsApp from ") + entry.who + ": " + entry.note.ifBlank { "handled" })
        main.post {
            log.add(0, entry)
            while (log.size > 200) log.removeAt(log.size - 1)
            save()
        }
    }

    fun clear() {
        log.clear()
        save()
    }

    private fun save() {
        try {
            val arr = JSONArray()
            for (e in log) {
                arr.put(
                    JSONObject().put("time", e.time).put("kind", e.kind).put("who", e.who)
                        .put("incoming", e.incoming).put("reply", e.reply).put("note", e.note),
                )
            }
            file?.writeText(SecureStore.encryptString(arr.toString()))
        } catch (_: Exception) {
        }
    }

    // ── Who counts as "selected" ─────────────────────────────────────────────

    private fun digits(s: String) = s.filter { it.isDigit() }
    private fun tail(s: String) = digits(s).takeLast(10)

    private fun entries(prefs: Prefs): List<Pair<String, List<String>>> = prefs.secretaryContacts.map { e ->
        val name = e.substringBefore("::")
        val numbers = e.substringAfter("::", "").split(',').map { tail(it) }.filter { it.length >= 7 }
        Pair(name, numbers)
    }

    /** A WhatsApp chat title (a saved name, or a phone number when the contact is not saved). */
    fun isSelectedName(prefs: Prefs, title: String): Boolean {
        val t = title.trim()
        if (t.isEmpty()) return false
        val titleDigits = tail(t)
        val looksLikeNumber = t.count { it.isDigit() } >= 7
        return entries(prefs).any { (name, numbers) ->
            name.equals(t, ignoreCase = true) || (looksLikeNumber && numbers.any { it == titleDigits })
        }
    }

    /** An incoming phone number. */
    fun isSelectedNumber(prefs: Prefs, number: String): Boolean {
        val n = tail(number)
        return n.length >= 7 && entries(prefs).any { (_, numbers) -> numbers.any { it == n } }
    }

    // ── Telling the owner ────────────────────────────────────────────────────

    fun notifyUser(context: Context, title: String, text: String) {
        if (!LeoRuntime.prefs.notifyMe) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel("sigma_secretary", "RIYA secretary", NotificationManager.IMPORTANCE_HIGH),
            )
            @Suppress("DEPRECATION")
            val n = android.app.Notification.Builder(context, "sigma_secretary")
                .setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .build()
            counter += 1
            nm.notify(counter, n)
        } catch (_: Exception) {
        }
    }
}
