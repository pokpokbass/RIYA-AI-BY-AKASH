package com.shery.leo

/** After a call or chat, asks the chat engine for a short note and keeps it in [MemoryStore]. */
object Summarizer {
    private const val SYSTEM =
        "Summarize this conversation in one to three short sentences, in English: what the user asked or did and the result. " +
            "No greetings, no quotes. Do not include passwords, codes, card or ID numbers."

    /** [kind] is "Call" or "Chat". Runs in the background and does nothing when there is too little to summarize. */
    fun summarize(kind: String, transcript: String) {
        val text = transcript.trim()
        if (text.length < 200) return
        val t = Thread({
            try {
                val rt = LeoRuntime
                val engine = ChatEngine(rt.prefs, rt.tools)
                if (!engine.hasKey()) return@Thread
                val note = engine.reply(listOf(ChatMsg(true, text.takeLast(6000))), SYSTEM, useTools = false, maxTokens = 160).trim()
                if (note.isNotEmpty() && MemoryStore.refuses(note) == null) {
                    MemoryStore.addSummary("$kind: $note")
                    ActivityLog.add(LogCat.MEMORY, "Saved a summary of the $kind.")
                }
            } catch (_: Exception) {
            }
        }, "leo-summary")
        t.isDaemon = true
        t.start()
    }

    fun ofChat(messages: List<ChatMsg>): String =
        messages.joinToString("\n") { (if (it.fromUser) "User: " else "RIYA: ") + it.text }
}
