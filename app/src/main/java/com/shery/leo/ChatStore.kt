package com.shery.leo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Chat(val id: Long, val title: String, val messages: List<ChatMsg>, val updated: Long)

/** Saved typed chats. Only touched from the main thread. */
object ChatStore {
    val chats = mutableStateListOf<Chat>()

    /** The open chat, or 0 for a new chat that has no messages yet. */
    var currentId by mutableLongStateOf(0L)

    private var file: File? = null
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        file = File(context.applicationContext.filesDir, "chats.json")
        try {
            val arr = JSONArray(SecureStore.decryptString(file!!.readText()))
            for (i in 0 until arr.length()) {
                val c = arr.getJSONObject(i)
                val msgs = ArrayList<ChatMsg>()
                val ma = c.getJSONArray("messages")
                for (j in 0 until ma.length()) {
                    val m = ma.getJSONObject(j)
                    msgs.add(ChatMsg(m.optBoolean("user"), m.optString("text")))
                }
                chats.add(Chat(c.getLong("id"), c.optString("title"), msgs, c.optLong("updated")))
            }
        } catch (_: Exception) {
            // First run, or an unreadable file: start empty.
        }
    }

    private fun save() {
        try {
            val arr = JSONArray()
            for (c in chats.take(40)) {
                val ma = JSONArray()
                for (m in c.messages.takeLast(120)) ma.put(JSONObject().put("user", m.fromUser).put("text", m.text))
                arr.put(JSONObject().put("id", c.id).put("title", c.title).put("updated", c.updated).put("messages", ma))
            }
            file?.writeText(SecureStore.encryptString(arr.toString()))
        } catch (_: Exception) {
        }
    }

    /** Deletes every chat (Settings > Privacy and data). */
    fun clearAll() {
        chats.clear()
        currentId = 0L
        save()
    }

    fun current(): Chat? = chats.firstOrNull { it.id == currentId }

    fun newChat() {
        currentId = 0L
    }

    /** Adds a message to the open chat, creating the chat on the first message. */
    fun append(msg: ChatMsg) {
        val now = System.currentTimeMillis()
        val existing = current()
        if (existing == null) {
            val title = msg.text.trim().replace('\n', ' ').take(32).ifBlank { "New chat" }
            chats.add(0, Chat(now, title, listOf(msg), now))
            currentId = now
        } else {
            val idx = chats.indexOf(existing)
            chats.removeAt(idx)
            chats.add(0, existing.copy(messages = existing.messages + msg, updated = now))
        }
        save()
    }

    fun delete(id: Long) {
        chats.removeAll { it.id == id }
        if (currentId == id) currentId = 0L
        save()
    }
}
