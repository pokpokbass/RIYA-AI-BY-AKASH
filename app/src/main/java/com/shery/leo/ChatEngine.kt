package com.shery.leo

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ChatMsg(val fromUser: Boolean, val text: String)

/**
 * Typed chat. Uses Groq (several keys take turns when one is rate-limited) and falls back to
 * Gemini. The assistant can use the same phone tools as the voice mode.
 */
class ChatEngine(private val prefs: Prefs, private val tools: PhoneTools) {
    private val http = OkHttpClient.Builder()
        .callTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()
    private var cursor = 0

    fun hasKey(): Boolean = prefs.groqKeys().isNotEmpty() || prefs.geminiKey.isNotBlank()

    /** Blocking: call from a background thread. Throws IOException with a message fit to show. */
    fun reply(
        history: List<ChatMsg>,
        system: String,
        useTools: Boolean = true,
        maxTokens: Int? = null,
    ): String {
        val keys = prefs.groqKeys()
        if (keys.isNotEmpty()) {
            return try {
                groq(keys, history, system, useTools, maxTokens).also { UsageStore.addChat("groq") }
            } catch (e: Exception) {
                // Groq did not answer (limit, outage, bad reply): hand over to Gemini.
                ActivityLog.add(LogCat.CHAT, "Groq did not answer (${e.message ?: e.javaClass.simpleName}).")
                if (prefs.geminiKey.isNotBlank()) {
                    ActivityLog.add(LogCat.CHAT, "Using Gemini instead.")
                    gemini(history, system, useTools, maxTokens).also { UsageStore.addChat("gemini") }
                } else {
                    throw if (e is IOException) e else IOException(e.message ?: "No answer from Groq.")
                }
            }
        }
        if (prefs.geminiKey.isNotBlank()) return gemini(history, system, useTools, maxTokens).also { UsageStore.addChat("gemini") }
        throw IOException("Add a Groq or Gemini key in Settings first.")
    }

    // ── Groq (OpenAI-compatible) ─────────────────────────────────────────────

    private fun groq(
        keys: List<String>,
        history: List<ChatMsg>,
        system: String,
        useTools: Boolean,
        maxTokens: Int?,
    ): String {
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        for (m in history) {
            messages.put(JSONObject().put("role", if (m.fromUser) "user" else "assistant").put("content", m.text))
        }
        val toolDefs = if (useTools) openAiTools() else null
        for (round in 0 until 5) {
            val body = JSONObject()
                .put("model", prefs.groqModel)
                .put("messages", messages)
                .put("temperature", 0.7)
            if (maxTokens != null) body.put("max_tokens", maxTokens)
            if (toolDefs != null) body.put("tools", toolDefs).put("tool_choice", "auto")
            val msg = postGroq(keys, body).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val calls = msg.optJSONArray("tool_calls")
            if (calls == null || calls.length() == 0) {
                val answer = stripThinking(msg.optString("content")).trim()
                if (answer.isBlank()) throw IOException("Groq returned an empty answer.")
                return answer
            }
            messages.put(msg)
            for (i in 0 until calls.length()) {
                val call = calls.getJSONObject(i)
                val fn = call.getJSONObject("function")
                val args = try {
                    JSONObject(fn.optString("arguments").ifBlank { "{}" })
                } catch (_: Exception) {
                    JSONObject()
                }
                val result = tools.execute(fn.optString("name"), args)
                messages.put(
                    JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", call.optString("id"))
                        .put("content", result.message),
                )
            }
        }
        throw IOException("Could not get an answer (too many tool calls).")
    }

    private fun postGroq(keys: List<String>, body: JSONObject): JSONObject {
        var lastError = "No answer from Groq."
        var modelFixed = false
        var i = 0
        while (i < keys.size) {
            val index = (cursor + i) % keys.size
            val req = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .header("Authorization", "Bearer ${keys[index]}")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            val (code, text) = http.newCall(req).execute().use { Pair(it.code, it.body?.string() ?: "") }
            if (code in 200..299) {
                cursor = (index + 1) % keys.size // next message uses the next key
                return JSONObject(text)
            }
            lastError = errorText(text, code)
            // The model name was retired or is not available to this key: switch to one that works.
            if (!modelFixed && (code == 400 || code == 404) && lastError.contains("model", ignoreCase = true)) {
                modelFixed = true
                val better = Models.groqChat(keys[index]).firstOrNull { it != body.optString("model") }
                if (better != null) {
                    body.put("model", better)
                    prefs.groqModel = better
                    continue
                }
            }
            // Rate limit or a bad key: try the next key. Anything else is a real error.
            if (code != 429 && code != 401 && code != 403) throw IOException(lastError)
            i++
        }
        throw IOException(lastError)
    }

    /** Some models write their reasoning inside <think> tags; it is not part of the answer. */
    private fun stripThinking(text: String): String = text.replace(Regex("<think>[\\s\\S]*?</think>"), "")

    private fun openAiTools(): JSONArray {
        val out = JSONArray()
        val decls = PhoneTools.declarations()
        for (i in 0 until decls.length()) {
            val d = decls.getJSONObject(i)
            val fn = JSONObject().put("name", d.getString("name")).put("description", d.optString("description"))
            val params = d.optJSONObject("parameters")
            if (params != null) {
                val copy = JSONObject(params.toString())
                lowerTypes(copy)
                fn.put("parameters", copy)
            } else {
                fn.put("parameters", JSONObject().put("type", "object").put("properties", JSONObject()))
            }
            out.put(JSONObject().put("type", "function").put("function", fn))
        }
        return out
    }

    /** Gemini writes schema types in capitals ("STRING"); OpenAI-style APIs want lower case. */
    private fun lowerTypes(node: JSONObject) {
        val keys = ArrayList<String>()
        val it = node.keys()
        while (it.hasNext()) keys.add(it.next())
        for (k in keys) {
            val v = node.opt(k)
            if (k == "type" && v is String) node.put(k, v.lowercase()) else if (v is JSONObject) lowerTypes(v)
        }
    }

    // ── Gemini (fallback) ────────────────────────────────────────────────────

    private fun gemini(history: List<ChatMsg>, system: String, useTools: Boolean, maxTokens: Int?): String {
        val contents = JSONArray()
        for (m in history) {
            contents.put(
                JSONObject()
                    .put("role", if (m.fromUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", m.text))),
            )
        }
        for (round in 0 until 5) {
            val body = JSONObject()
                .put("contents", contents)
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            if (useTools) {
                body.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", PhoneTools.declarations())))
            }
            if (maxTokens != null) body.put("generationConfig", JSONObject().put("maxOutputTokens", maxTokens))
            val (code, text) = geminiPost(body)
            if (code !in 200..299) throw IOException(errorText(text, code))
            val parts = JSONObject(text).optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts")
                ?: throw IOException("Gemini returned an empty answer.")
            val calls = ArrayList<JSONObject>()
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                part.optJSONObject("functionCall")?.let { calls.add(it) }
                if (part.has("text")) sb.append(part.optString("text"))
            }
            if (calls.isEmpty()) return sb.toString().trim()
            contents.put(JSONObject().put("role", "model").put("parts", parts))
            val responses = JSONArray()
            for (c in calls) {
                val name = c.optString("name")
                val result = tools.execute(name, c.optJSONObject("args") ?: JSONObject())
                responses.put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject().put("name", name)
                            .put("response", JSONObject().put("ok", result.ok).put("result", result.message)),
                    ),
                )
            }
            contents.put(JSONObject().put("role", "user").put("parts", responses))
        }
        throw IOException("Could not get an answer (too many tool calls).")
    }

    /**
     * Sends one Gemini request. If the saved model does not work (retired, no quota, overloaded),
     * the models this key can really use are tried in turn and the first one that answers is kept.
     */
    private fun geminiPost(body: JSONObject): Pair<Int, String> {
        fun send(model: String): Pair<Int, String> {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .header("x-goog-api-key", prefs.geminiKey)
                .post(body.toString().toRequestBody(jsonType))
                .build()
            return http.newCall(req).execute().use { Pair(it.code, it.body?.string() ?: "") }
        }
        val first = send(prefs.geminiChatModel)
        if (first.first !in RETRY_WITH_OTHER_MODEL) return first
        var last = first
        for (model in Models.geminiChat(prefs.geminiKey).filter { it != prefs.geminiChatModel }.take(3)) {
            last = send(model)
            if (last.first in 200..299) {
                prefs.geminiChatModel = model
                return last
            }
        }
        return last
    }

    companion object {
        private val RETRY_WITH_OTHER_MODEL = setOf(400, 404, 429, 500, 503)

        fun errorText(body: String, code: Int): String {
            val message = try {
                JSONObject(body).optJSONObject("error")?.optString("message")
            } catch (_: Exception) {
                null
            }
            return "Error $code: " + (message?.takeIf { it.isNotBlank() }?.take(200) ?: "no answer")
        }
    }
}
