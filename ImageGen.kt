package com.shery.leo

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Makes pictures with the user's Gemini key and saves them in the app's private folder. */
class ImageGen(private val prefs: Prefs, private val dir: File) {
    private val http = OkHttpClient.Builder()
        .callTimeout(150, TimeUnit.SECONDS)
        .readTimeout(150, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()

    /** Blocking. Returns the saved image file, or throws IOException with a message to show. */
    fun generate(prompt: String): File {
        if (prefs.geminiKey.isBlank()) throw IOException("Add your Gemini API key in Settings first (images use Gemini).")
        var model = prefs.imageModel
        var attempt = request(model, prompt)
        if (attempt.code == 404 || attempt.code == 400) {
            // The model name may have changed: look for one that makes images.
            val found = findImageModel()
            if (found != null && found != model) {
                model = found
                attempt = request(model, prompt)
            }
        }
        if (attempt.code !in 200..299) throw IOException(ChatEngine.errorText(attempt.body, attempt.code))
        val parts = JSONObject(attempt.body).optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IOException("No picture was made. Try a different description.")
        var note = ""
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            val data = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
            if (data != null && data.optString("data").isNotEmpty()) {
                val mime = data.optString("mimeType", data.optString("mime_type", "image/png"))
                val ext = if (mime.contains("jpeg")) "jpg" else "png"
                dir.mkdirs()
                val out = File(dir, "img_${System.currentTimeMillis()}.$ext")
                out.writeBytes(Base64.decode(data.optString("data"), Base64.DEFAULT))
                if (model != prefs.imageModel) prefs.imageModel = model
                UsageStore.addImage()
                ActivityLog.add(LogCat.CHAT, "A picture was made.")
                return out
            }
            if (part.has("text")) note += part.optString("text")
        }
        throw IOException(if (note.isNotBlank()) note.take(200) else "No picture was made.")
    }

    private class Attempt(val code: Int, val body: String)

    private fun request(model: String, prompt: String): Attempt {
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE")))
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", prefs.geminiKey)
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return http.newCall(req).execute().use { Attempt(it.code, it.body?.string() ?: "") }
    }

    private fun findImageModel(): String? {
        return try {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000")
                .header("x-goog-api-key", prefs.geminiKey)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray("models") ?: return null
                val names = ArrayList<String>()
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val name = m.optString("name").removePrefix("models/")
                    val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
                    var ok = false
                    for (j in 0 until methods.length()) if (methods.getString(j) == "generateContent") ok = true
                    if (ok && name.contains("image") && !name.contains("imagen")) names.add(name)
                }
                names.sorted().lastOrNull()
            }
        } catch (_: Exception) {
            null
        }
    }
}
