package com.shery.leo

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Finds out which chat models the user's keys can really use right now, so a retired or
 * unavailable model name never breaks the app.
 */
object Models {
    private val http = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    /** Groq models in the order RIYA prefers them (all of these can call tools). */
    private val groqPreferred = listOf(
        "openai/gpt-oss-120b",
        "llama-3.3-70b-versatile",
        "qwen/qwen3-32b",
        "openai/gpt-oss-20b",
        "llama-3.1-8b-instant",
    )
    private val groqSkip = listOf("whisper", "tts", "guard", "orpheus", "playai", "embed", "vision", "scout", "maverick", "compound")

    /** Chat models the Groq key can use, best first. Empty if the key is rejected or unreachable. */
    fun groqChat(key: String): List<String> {
        val ids = listIds("https://api.groq.com/openai/v1/models", "Authorization", "Bearer $key", "data", "id")
            .filter { id -> groqSkip.none { id.contains(it) } }
        val ranked = groqPreferred.filter { it in ids }
        return ranked + ids.filter { it !in ranked }.sorted()
    }

    /** The Groq model that searches the web by itself ("compound"), if the key can use one. */
    fun groqSearch(key: String): String? {
        val ids = listIds("https://api.groq.com/openai/v1/models", "Authorization", "Bearer $key", "data", "id")
            .filter { it.contains("compound") }
        return ids.firstOrNull { it == "groq/compound" } ?: ids.firstOrNull { !it.contains("mini") } ?: ids.firstOrNull()
    }

    /** Text-chat Gemini models the key can use, newest "flash" first. */
    fun geminiChat(key: String): List<String> = geminiList(key, ::isTextChat)

    /** Gemini text-to-speech models the key can use, best first. */
    fun geminiTts(key: String): List<String> =
        geminiList(key) { it.startsWith("gemini") && it.contains("tts") }

    private fun geminiList(key: String, accept: (String) -> Boolean): List<String> {
        val names = ArrayList<String>()
        try {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000")
                .header("x-goog-api-key", key)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray("models") ?: return emptyList()
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val name = m.optString("name").removePrefix("models/")
                    val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
                    var ok = false
                    for (j in 0 until methods.length()) if (methods.getString(j) == "generateContent") ok = true
                    if (ok && accept(name)) names.add(name)
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return names.sortedWith(compareByDescending<String> { score(it) }.thenBy { it })
    }

    private fun isTextChat(name: String): Boolean {
        if (!name.startsWith("gemini")) return false
        return listOf("image", "live", "tts", "audio", "embedding", "robotics", "computer-use", "thinking").none { name.contains(it) }
    }

    /** Higher is better: newer version, "flash" over "pro" (faster, bigger free quota), stable over preview. */
    private fun score(name: String): Double {
        val version = Regex("""gemini-(\d+(?:\.\d+)?)""").find(name)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        var s = version * 10
        if (name.contains("flash")) s += 5
        if (name.contains("lite")) s -= 2
        if (name.contains("preview") || name.contains("exp")) s -= 1
        return s
    }

    private fun listIds(url: String, header: String, value: String, arrayKey: String, idKey: String): List<String> {
        return try {
            val req = Request.Builder().url(url).header(header, value).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray(arrayKey) ?: return emptyList()
                (0 until arr.length()).map { arr.getJSONObject(it).optString(idKey) }.filter { it.isNotBlank() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
