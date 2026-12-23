package com.shery.leo

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What RIYA remembers over time. Table memory(id, time, kind, text): "fact" is something the user asked her to remember,
 * "summary" is a short note written after a call or chat. The text is locked with [SecureStore]; time and kind are not.
 */
object MemoryStore {
    class Item(val id: Long, val time: Long, val kind: String, val text: String)

    const val FACT = "fact"
    const val SUMMARY = "summary"

    private class Helper(context: Context) : SQLiteOpenHelper(context, "sigma_memory.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE memory (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, kind TEXT NOT NULL, text TEXT NOT NULL)")
            db.execSQL("CREATE INDEX memory_kind_time ON memory (kind, time)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    }

    private var helper: Helper? = null

    fun init(context: Context) {
        if (helper == null) helper = Helper(context.applicationContext)
    }

    /** Things that must never be kept, even when asked: passwords, card numbers, ID numbers. */
    fun refuses(text: String): String? {
        val lower = text.lowercase(Locale.ROOT)
        if (Regex("(password|passcode|\\bpin\\b|cvv|otp|passphrase)").containsMatchIn(lower)) {
            return "I do not keep passwords, PINs or codes."
        }
        if (Regex("\\d(?:[ -]?\\d){12,18}").containsMatchIn(text)) return "I do not keep card or ID numbers."
        return null
    }

    @Synchronized
    fun add(kind: String, text: String): Long {
        val h = helper ?: return -1
        val clean = text.trim().take(1000)
        if (clean.isEmpty()) return -1
        val v = ContentValues().apply {
            put("time", System.currentTimeMillis())
            put("kind", kind)
            put("text", SecureStore.encryptString(clean))
        }
        return h.writableDatabase.insert("memory", null, v)
    }

    fun addFact(text: String): Long = add(FACT, text)
    fun addSummary(text: String): Long = add(SUMMARY, text)

    /** Newest first. */
    @Synchronized
    fun all(kind: String? = null, limit: Int = 500): List<Item> {
        val h = helper ?: return emptyList()
        val out = ArrayList<Item>()
        val sql = "SELECT id, time, kind, text FROM memory" + (if (kind != null) " WHERE kind = ?" else "") +
            " ORDER BY time DESC LIMIT $limit"
        h.readableDatabase.rawQuery(sql, if (kind != null) arrayOf(kind) else null).use { c ->
            while (c.moveToNext()) {
                val text = SecureStore.decryptString(c.getString(3))
                if (text.isNotEmpty()) out.add(Item(c.getLong(0), c.getLong(1), c.getString(2), text))
            }
        }
        return out
    }

    private fun words(query: String): List<String> =
        query.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }

    /** The items that mention the most words of [query], best first. */
    fun search(query: String, limit: Int = 8, kind: String? = null): List<Item> {
        val w = words(query)
        if (w.isEmpty()) return emptyList()
        return all(kind).map { it to w.count { word -> it.text.lowercase(Locale.ROOT).contains(word) } }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<Item, Int>> { it.second }.thenByDescending { it.first.time })
            .take(limit).map { it.first }
    }

    @Synchronized
    fun delete(id: Long) {
        helper?.writableDatabase?.delete("memory", "id = ?", arrayOf(id.toString()))
    }

    @Synchronized
    fun deleteAll() {
        helper?.writableDatabase?.delete("memory", null, null)
    }

    /** Forgets the facts that mention the words of [query]; returns how many. */
    fun forget(query: String): Int {
        val hits = search(query, limit = 50, kind = FACT)
        hits.forEach { delete(it.id) }
        return hits.size
    }

    /** The 20 most relevant facts (by the words of [query], else the newest) and the latest summaries, for the prompt. */
    fun promptBlock(query: String?): String {
        val facts = all(FACT, 200)
        val chosen = ArrayList<Item>()
        if (!query.isNullOrBlank()) chosen.addAll(search(query, 20, FACT))
        for (f in facts) if (chosen.size < 20 && chosen.none { it.id == f.id }) chosen.add(f)
        val weekAgo = System.currentTimeMillis() - 14L * 24 * 3600 * 1000
        val summaries = all(SUMMARY, 30).filter { it.time >= weekAgo }.take(6)
        if (chosen.isEmpty() && summaries.isEmpty()) return ""
        val day = SimpleDateFormat("d MMM", Locale.US)
        val sb = StringBuilder()
        if (chosen.isNotEmpty()) {
            sb.append("\nWhat you remember about the user (use it when it helps; never read the list out):\n")
            chosen.take(20).forEach { sb.append("- ").append(it.text).append('\n') }
        }
        if (summaries.isNotEmpty()) {
            sb.append("\nWhat you and the user did recently, newest first (use it to answer questions like \"what did we do last week\"):\n")
            summaries.forEach { sb.append("- ").append(day.format(Date(it.time))).append(": ").append(it.text).append('\n') }
        }
        return sb.toString()
    }

    fun exportText(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return all(null, 5000).reversed().joinToString("\n") { fmt.format(Date(it.time)) + "  [" + it.kind + "]  " + it.text }
    }
}
