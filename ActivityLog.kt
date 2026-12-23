package com.shery.leo

import androidx.compose.runtime.mutableStateListOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogCat(val label: String) {
    CALL("Call"), TOOL("Tools"), CHAT("Chat"), SECRETARY("Secretary"), GUARD("Guard"), MEMORY("Memory"), ERROR("Errors"),
}

class LogLine(val time: Long, val cat: LogCat, val text: String)

/**
 * A live record of what RIYA does: transcripts, tool calls and their results, connection events, errors, secretary and
 * Guard events. It stays in memory (the newest 500 lines) and is gone when the app is closed. Keys, passwords and the text
 * of the screen are never put in it.
 */
object ActivityLog {
    const val MAX_LINES = 500
    val lines = mutableStateListOf<LogLine>()
    private var lastSpeaker: Boolean? = null

    private val KEY_LIKE = Regex("(AIza[0-9A-Za-z_\\-]{20,}|gsk_[0-9A-Za-z]{20,}|Bearer\\s+[0-9A-Za-z._\\-]{20,})")

    /** Safe for text that came from anywhere: secrets are cut out and the line is kept short. */
    fun clean(text: String): String = text.replace(KEY_LIKE, "[key removed]").replace('\n', ' ').take(400)

    @Synchronized
    fun add(cat: LogCat, text: String) {
        lastSpeaker = null
        push(LogLine(System.currentTimeMillis(), cat, clean(text)))
    }

    /** What was said in a call. Pieces from the same speaker are joined into one line. */
    @Synchronized
    fun transcript(fromUser: Boolean, fragment: String) {
        val tag = if (fromUser) "You: " else "RIYA: "
        val last = lines.lastOrNull()
        if (lastSpeaker == fromUser && last != null && last.cat == LogCat.CALL && last.text.startsWith(tag)) {
            lines[lines.size - 1] = LogLine(last.time, LogCat.CALL, clean(last.text + fragment))
        } else {
            push(LogLine(System.currentTimeMillis(), LogCat.CALL, clean(tag + fragment.trimStart())))
        }
        lastSpeaker = fromUser
    }

    private fun push(line: LogLine) {
        lines.add(line)
        while (lines.size > MAX_LINES) lines.removeAt(0)
    }

    @Synchronized
    fun clear() {
        lines.clear()
        lastSpeaker = null
    }

    /** The log as plain text, oldest first; [only] limits it to some kinds (null = all). */
    fun asText(only: Set<LogCat>? = null): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return lines.toList().filter { only == null || it.cat in only }
            .joinToString("\n") { fmt.format(Date(it.time)) + "  [" + it.cat.label + "]  " + it.text }
    }
}
