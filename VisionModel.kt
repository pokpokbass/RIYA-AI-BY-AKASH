package com.shery.leo

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The hand tracking model is not part of the APK: it is downloaded once, when the user asks for it. */
object VisionModel {
    private const val URL =
        "https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task"
    private const val MIN_BYTES = 1_000_000L

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun file(context: Context): File = File(File(context.filesDir, "vision"), "hand_landmarker.task")

    fun isInstalled(context: Context): Boolean = file(context).length() > MIN_BYTES

    fun sizeMb(context: Context): Float = file(context).length() / 1_048_576f

    fun remove(context: Context) {
        file(context).delete()
    }

    /** Downloads the model; [progress] gets 0..1. Blocking: call from a background thread. */
    fun download(context: Context, progress: (Float) -> Unit) {
        val target = file(context)
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, target.name + ".part")
        try {
            http.newCall(Request.Builder().url(URL).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("The download failed (error ${resp.code}).")
                val body = resp.body ?: throw IOException("The download was empty.")
                val total = body.contentLength()
                var done = 0L
                body.byteStream().use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) progress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (part.length() < MIN_BYTES) throw IOException("The downloaded file is too small.")
            target.delete()
            if (!part.renameTo(target)) throw IOException("The model could not be saved.")
            progress(1f)
        } finally {
            part.delete()
        }
    }
}
