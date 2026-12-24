package com.shery.leo

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Sees WhatsApp message notifications and, for the people the owner chose, answers through the
 * notification's own "Reply" button. Group chats are skipped.
 */
class LeoNotificationListener : NotificationListenerService() {

    override fun onCreate() {
        super.onCreate()
        LeoRuntime.init(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        val prefs = LeoRuntime.prefs
        if (!prefs.secretaryOn || prefs.secretaryPaused() || !prefs.waReply) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = n.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        if (title.isEmpty() || title == "WhatsApp") return

        // Groups: never answered.
        if (extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)) return
        if (extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) != null) return
        if (Regex("""\(\d+ messages?\)""").containsMatchIn(title)) return

        val text = latestMessage(extras) ?: return
        if (text.isBlank() || text.contains("new messages", ignoreCase = true) && text.contains("chats", ignoreCase = true)) return

        val action = replyAction(n) ?: return
        val worker = Thread({
            SecretaryEngine.onWhatsApp(applicationContext, title, text) { reply -> sendReply(action, reply) }
        }, "leo-secretary")
        worker.isDaemon = true
        worker.start()
    }

    /** The newest message of the chat. */
    @Suppress("DEPRECATION")
    private fun latestMessage(extras: Bundle): String? {
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (messages != null && messages.isNotEmpty()) {
            val last = messages.last() as? Bundle
            val t = last?.getCharSequence("text")?.toString()?.trim()
            if (!t.isNullOrEmpty()) return t
        }
        return extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
    }

    private fun replyAction(n: Notification): Notification.Action? =
        n.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }

    private fun sendReply(action: Notification.Action, text: String): Boolean = try {
        val inputs = action.remoteInputs ?: return false
        val data = Bundle()
        for (input in inputs) data.putCharSequence(input.resultKey, text)
        val intent = Intent()
        RemoteInput.addResultsToIntent(inputs, intent, data)
        action.actionIntent.send(this, 0, intent)
        true
    } catch (_: Exception) {
        false
    }
}
