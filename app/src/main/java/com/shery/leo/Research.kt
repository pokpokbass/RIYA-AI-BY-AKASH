package com.shery.leo

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Looks a question up on the web before answering. Groq's "compound" models search the web by themselves;
 * Gemini with Google Search is the second choice. The answer comes back with the sources it used.
 */
class Research(private val prefs: Prefs) {
    private val http = OkHttpClient.Builder()
        .callTimeout(90, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()

    /** Blocking: call from a background thread. */
    fun run(question: String): PhoneTools.Result {
        val q = question.trim()
        if (q.isEmpty()) return PhoneTools.Result(false, "What should I research?")
        var lastError = "Add a Groq or Gemini key in Settings to research."
        for (key in prefs.groqKeys()) {
            try {
                return PhoneTools.Result(true, viaGroq(key, q).also { UsageStore.addChat("groq") })
            } catch (e: Exception) {
                lastError = e.message ?: "The web search failed."
            }
        }
        if (prefs.geminiKey.isNotBlank()) {
            try {
                return PhoneTools.Result(true, viaGemini(q).also { UsageStore.addChat("gemini") })
            } catch (e: Exception) {
                lastError = e.message ?: "The web search failed."
            }
        }
        return PhoneTools.Result(false, lastError)
    }

    private fun viaGroq(key: String, question: String): String {
        val model = Models.groqSearch(key) ?: throw java.io.IOException("This Groq key has no web-search model.")
        val body = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", INSTRUCTIONS))
                    .put(JSONObject().put("role", "user").put("content", question)),
            )
            .put("max_tokens", 1500)
        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .header("Authorization", "Bearer $key")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        val (code, text) = http.newCall(req).execute().use { Pair(it.code, it.body?.string() ?: "") }
        if (code !in 200..299) throw java.io.IOException(ChatEngine.errorText(text, code))
        val message = JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        val answer = message.optString("content").replace(Regex("<think>[\\s\\S]*?</think>"), "").trim()
        if (answer.isBlank()) throw java.io.IOException("The search returned no answer.")
        return answer + sourcesFromGroq(message.optJSONArray("executed_tools"))
    }

    /** The pages Groq read, from its list of executed tools. Best effort: the shape can change. */
    private fun sourcesFromGroq(tools: JSONArray?): String {
        if (tools == null) return ""
        val seen = LinkedHashMap<String, String>()
        for (i in 0 until tools.length()) {
            val results = tools.optJSONObject(i)?.optJSONObject("search_results")?.optJSONArray("results") ?: continue
            for (j in 0 until results.length()) {
                val r = results.optJSONObject(j) ?: continue
                val url = r.optString("url")
                if (url.isNotBlank()) seen.putIfAbsent(url, r.optString("title"))
            }
        }
        return formatSources(seen)
    }

    private fun viaGemini(question: String): String {
        val models = listOf(prefs.geminiChatModel) + Models.geminiChat(prefs.geminiKey).take(2)
        var lastError = "The web search failed."
        for (model in models.distinct()) {
            val body = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", INSTRUCTIONS))))
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", question)))))
                .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .header("x-goog-api-key", prefs.geminiKey)
                .post(body.toString().toRequestBody(jsonType))
                .build()
            val (code, text) = http.newCall(req).execute().use { Pair(it.code, it.body?.string() ?: "") }
            if (code !in 200..299) {
                lastError = ChatEngine.errorText(text, code)
                continue
            }
            val candidate = JSONObject(text).optJSONArray("candidates")?.optJSONObject(0) ?: continue
            val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: continue
            val answer = (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }.trim()
            if (answer.isBlank()) continue
            val seen = LinkedHashMap<String, String>()
            val chunks = candidate.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")
            if (chunks != null) {
                for (i in 0 until chunks.length()) {
                    val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                    val uri = web.optString("uri")
                    if (uri.isNotBlank()) seen.putIfAbsent(uri, web.optString("title"))
                }
            }
            return answer + formatSources(seen)
        }
        throw java.io.IOException(lastError)
    }

    private fun formatSources(seen: Map<String, String>): String {
        if (seen.isEmpty()) return ""
        return "\n\nSources:\n" + seen.entries.take(6).joinToString("\n") { (url, title) ->
            "- " + (title.ifBlank { url }) + " (" + url + ")"
        }
    }

    companion object {
        private const val INSTRUCTIONS =
            "You are a careful research assistant. Search the web before you answer. For serious, critical or technical " +
                "problems, check at least two independent sources and prefer official documentation. Say clearly what is " +
                "uncertain or disputed. Give the answer first, then the key steps or reasons, in short plain sentences. " +
                "Never invent sources. If the question is about health, law, money or safety, add one short line to " +
                "confirm with a qualified professional."
    }
}
