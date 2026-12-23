package com.shery.leo

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Checks the API keys step by step: is the key accepted, does a chat model answer, and (for
 * Gemini) does a live voice connection open. Blocking: call from a background thread.
 */
class KeyCheck(private val prefs: Prefs) {
    class Step(val label: String, val ok: Boolean, val detail: String)

    private val http = OkHttpClient.Builder()
        .callTimeout(25, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()

    fun run(geminiKey: String, groqKeys: List<String>, report: (Step) -> Unit) {
        if (geminiKey.isNotBlank()) checkGemini(geminiKey.trim(), report)
        groqKeys.forEachIndexed { i, key -> checkGroq(key.trim(), if (groqKeys.size > 1) " ${i + 1}" else "", report) }
        if (geminiKey.isBlank() && groqKeys.isEmpty()) report(Step("Keys", false, "No key entered yet."))
    }

    // ── Gemini ───────────────────────────────────────────────────────────────

    private fun checkGemini(key: String, report: (Step) -> Unit) {
        val models = Models.geminiChat(key)
        if (models.isEmpty()) {
            report(Step("Gemini key", false, explain(geminiGet(key, "models?pageSize=1"))))
            return
        }
        report(Step("Gemini key", true, "The key is valid."))

        var working: String? = null
        var lastDetail = ""
        for (model in models.take(4)) {
            val r = geminiPing(key, model)
            if (r.first in 200..299) {
                working = model
                break
            }
            lastDetail = ChatEngine.errorText(r.second, r.first)
        }
        if (working != null) {
            prefs.geminiChatModel = working
            report(Step("Gemini chat", true, "Model $working answers."))
        } else {
            report(Step("Gemini chat", false, lastDetail))
        }

        val live = liveCheck(key)
        report(Step("Gemini live voice", live.first, live.second))
    }

    private fun geminiGet(key: String, path: String): Pair<Int, String> = try {
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/$path")
            .header("x-goog-api-key", key)
            .build()
        http.newCall(req).execute().use { Pair(it.code, it.body?.string() ?: "") }
    } catch (e: Exception) {
        Pair(-1, e.message ?: "")
    }

    private fun geminiPing(key: String, model: String): Pair<Int, String> = try {
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Hi")))))
            .put("generationConfig", JSONObject().put("maxOutputTokens", 8))
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody(jsonType))
            .build()
        http.newCall(req).execute().use { Pair(it.code, it.body?.string() ?: "") }
    } catch (e: Exception) {
        Pair(-1, e.message ?: "")
    }

    /** Opens the live voice socket, sends a bare setup and waits for the server's "setupComplete". */
    private fun liveCheck(key: String): Pair<Boolean, String> {
        val model = liveModel(key) ?: return Pair(false, "No live voice model is available for this key.")
        val done = CountDownLatch(1)
        var result: Pair<Boolean, String> = Pair(false, "No answer from the server.")
        val request = Request.Builder()
            .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$key")
            .build()
        val socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val setup = JSONObject().put(
                    "setup",
                    JSONObject()
                        .put("model", "models/$model")
                        .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO"))),
                )
                webSocket.send(setup.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("setupComplete")) {
                    result = Pair(true, "Connected successfully ($model).")
                    done.countDown()
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                onMessage(webSocket, bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (result.first.not()) result = Pair(false, reason.ifBlank { "The server closed the connection ($code)." }.take(200))
                done.countDown()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                result = Pair(false, t.message?.take(200) ?: "Could not connect.")
                done.countDown()
            }
        })
        done.await(12, TimeUnit.SECONDS)
        try { socket.close(1000, null) } catch (_: Exception) {}
        return result
    }

    private fun liveModel(key: String): String? {
        val r = geminiGet(key, "models?pageSize=1000")
        if (r.first !in 200..299) return null
        val arr = try { JSONObject(r.second).optJSONArray("models") } catch (_: Exception) { null } ?: return null
        val names = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val m = arr.getJSONObject(i)
            val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
            for (j in 0 until methods.length()) {
                if (methods.getString(j) == "bidiGenerateContent") names.add(m.optString("name").removePrefix("models/"))
            }
        }
        return names.firstOrNull { it.contains("native-audio") }
            ?: names.firstOrNull { it.contains("live") }
            ?: names.firstOrNull()
    }

    // ── Groq ─────────────────────────────────────────────────────────────────

    private fun checkGroq(key: String, suffix: String, report: (Step) -> Unit) {
        val label = "Groq key$suffix"
        val models = Models.groqChat(key)
        if (models.isEmpty()) {
            report(Step(label, false, "The key was rejected or Groq could not be reached."))
            return
        }
        report(Step(label, true, "The key is valid."))
        var lastDetail = ""
        for (model in models.take(4)) {
            val body = JSONObject()
                .put("model", model)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Hi")))
                .put("max_tokens", 8)
            val r = try {
                val req = Request.Builder()
                    .url("https://api.groq.com/openai/v1/chat/completions")
                    .header("Authorization", "Bearer $key")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                http.newCall(req).execute().use { Pair(it.code, it.body?.string() ?: "") }
            } catch (e: Exception) {
                Pair(-1, e.message ?: "")
            }
            if (r.first in 200..299) {
                prefs.groqModel = model
                report(Step("Groq chat$suffix", true, "Model $model answers."))
                return
            }
            lastDetail = ChatEngine.errorText(r.second, r.first)
        }
        report(Step("Groq chat$suffix", false, lastDetail))
    }

    private fun explain(r: Pair<Int, String>): String = when (r.first) {
        -1 -> "No internet connection, or the server could not be reached."
        400, 401, 403 -> "The key is not valid."
        429 -> "The key is valid but its limit is used up for now."
        else -> ChatEngine.errorText(r.second, r.first)
    }
}
