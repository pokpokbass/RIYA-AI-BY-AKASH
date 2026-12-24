package com.shery.leo

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Turns text into speech with a Gemini text-to-speech model: 24 kHz mono PCM, the same as the live voice. */
class GeminiTts(private val prefs: Prefs) {
    private val http = OkHttpClient.Builder().callTimeout(40, TimeUnit.SECONDS).build()
    private val jsonType = "application/json".toMediaType()

    /** The speech, or null when there is no Gemini key or no speech model works. */
    fun synthesize(text: String): ByteArray? {
        val key = prefs.geminiKey
        if (key.isBlank() || text.isBlank()) return null
        val models = cachedModels ?: Models.geminiTts(key).also { cachedModels = it }
        for (model in models.take(2)) {
            try {
                val body = JSONObject()
                    .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))
                    .put(
                        "generationConfig",
                        JSONObject()
                            .put("responseModalities", JSONArray().put("AUDIO"))
                            .put(
                                "speechConfig",
                                JSONObject().put(
                                    "voiceConfig",
                                    JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", prefs.voice)),
                                ),
                            ),
                    )
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                    .header("x-goog-api-key", key)
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                val (code, answer) = http.newCall(req).execute().use { Pair(it.code, it.body?.string() ?: "") }
                if (code !in 200..299) continue
                val parts = JSONObject(answer).optJSONArray("candidates")?.optJSONObject(0)
                    ?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                for (i in 0 until parts.length()) {
                    val data = parts.getJSONObject(i).optJSONObject("inlineData")?.optString("data").orEmpty()
                    if (data.isNotEmpty()) return Base64.decode(data, Base64.DEFAULT)
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    companion object {
        @Volatile private var cachedModels: List<String>? = null
    }
}
