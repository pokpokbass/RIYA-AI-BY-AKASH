package com.shery.leo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * App language. The screens are written in English; [t] looks the text up in the chosen language's
 * table and falls back to English. A table is made once with the user's own Groq/Gemini key
 * ([translate]) and kept on the phone, so every language works and none is bundled in the APK.
 */
object I18n {
    class Lang(val code: String, val native: String, val english: String, val rtl: Boolean = false)

    val languages = listOf(
        Lang("en", "English", "English"),
        Lang("ur", "اردو", "Urdu", rtl = true),
        Lang("ur-Latn", "Roman Urdu", "Roman Urdu (Urdu in English letters)"),
        Lang("hi", "हिन्दी", "Hindi"),
        Lang("ar", "العربية", "Arabic", rtl = true),
        Lang("fa", "فارسی", "Persian", rtl = true),
        Lang("ps", "پښتو", "Pashto", rtl = true),
        Lang("bn", "বাংলা", "Bengali"),
        Lang("pa", "ਪੰਜਾਬੀ", "Punjabi"),
        Lang("ta", "தமிழ்", "Tamil"),
        Lang("te", "తెలుగు", "Telugu"),
        Lang("mr", "मराठी", "Marathi"),
        Lang("gu", "ગુજરાતી", "Gujarati"),
        Lang("tr", "Türkçe", "Turkish"),
        Lang("id", "Bahasa Indonesia", "Indonesian"),
        Lang("ms", "Bahasa Melayu", "Malay"),
        Lang("es", "Español", "Spanish"),
        Lang("fr", "Français", "French"),
        Lang("de", "Deutsch", "German"),
        Lang("pt", "Português", "Portuguese"),
        Lang("it", "Italiano", "Italian"),
        Lang("nl", "Nederlands", "Dutch"),
        Lang("pl", "Polski", "Polish"),
        Lang("ru", "Русский", "Russian"),
        Lang("zh", "中文", "Chinese (Simplified)"),
        Lang("ja", "日本語", "Japanese"),
        Lang("ko", "한국어", "Korean"),
        Lang("th", "ไทย", "Thai"),
        Lang("vi", "Tiếng Việt", "Vietnamese"),
        Lang("sw", "Kiswahili", "Swahili"),
    )

    @Volatile var code = "en"
        private set
    @Volatile private var table: Map<String, String> = emptyMap()

    fun langOf(code: String): Lang = languages.firstOrNull { it.code == code } ?: languages[0]

    fun isRtl(): Boolean = langOf(code).rtl

    /** The text in the chosen language, or the English text itself when there is no translation. */
    fun t(en: String): String = if (code == "en") en else table[en] ?: en

    /** Switches to [lang]; the table must already exist (see [isReady]). */
    fun use(context: Context, lang: String) {
        code = langOf(lang).code
        table = if (code == "en") emptyMap() else readTable(context, code)
    }

    fun isReady(context: Context, lang: String): Boolean = lang == "en" || fileFor(context, lang).exists()

    private fun fileFor(context: Context, lang: String) = File(File(context.filesDir, "i18n"), "$lang.json")

    private fun readTable(context: Context, lang: String): Map<String, String> = try {
        val json = JSONObject(fileFor(context, lang).readText())
        json.keys().asSequence().associateWith { json.getString(it) }
    } catch (_: Exception) {
        emptyMap()
    }

    /**
     * Translates every screen text into [lang] with the user's chat engine and saves the table.
     * Blocking: call from a background thread. [progress] gets 0..1. Throws on failure; a partly
     * translated table is never saved.
     */
    fun translate(context: Context, engine: ChatEngine, lang: String, progress: (Float) -> Unit) {
        val target = langOf(lang)
        val all = UiStrings.ALL
        val result = JSONObject()
        val batches = all.chunked(BATCH)
        batches.forEachIndexed { index, batch ->
            val answer = translateBatch(engine, target, batch)
            for (i in batch.indices) result.put(batch[i], answer.getOrNull(i)?.takeIf { it.isNotBlank() } ?: batch[i])
            progress((index + 1f) / batches.size)
        }
        val file = fileFor(context, lang)
        file.parentFile?.mkdirs()
        file.writeText(result.toString())
    }

    private fun translateBatch(engine: ChatEngine, target: Lang, batch: List<String>): List<String> {
        val system = "You translate the text of a phone app from English into ${target.english}. " +
            "Reply with ONLY a JSON array of strings: the same number of items, in the same order, nothing else. " +
            "Keep brand and product names (RIYA, Gemini, Groq, WhatsApp, Android, Google) unchanged. " +
            "Keep numbers, punctuation and symbols. Keep the tone short and friendly, like a menu or button label."
        val input = JSONArray(batch).toString()
        var lastError: Exception? = null
        repeat(2) {
            try {
                val raw = engine.reply(listOf(ChatMsg(true, input)), system, useTools = false, maxTokens = 6000)
                val start = raw.indexOf('[')
                val end = raw.lastIndexOf(']')
                if (start < 0 || end <= start) throw IllegalStateException("The translation was not in the expected form.")
                val arr = JSONArray(raw.substring(start, end + 1))
                if (arr.length() != batch.size) throw IllegalStateException("The translation came back incomplete.")
                return (0 until arr.length()).map { arr.optString(it) }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw java.io.IOException(lastError?.message ?: "Translation failed.")
    }

    private const val BATCH = 40
}
