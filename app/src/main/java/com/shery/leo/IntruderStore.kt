package com.shery.leo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/** Pictures and notes about people who used the phone while Guard mode was on. All locked with the secure key. */
object IntruderStore {
    class Entry(val time: Long, val file: String, val note: String)

    val entries = mutableStateListOf<Entry>()

    private var dir: File? = null
    private var index: File? = null
    private var loaded = false
    private val main = Handler(Looper.getMainLooper())

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val root = context.applicationContext.filesDir
        dir = File(root, "intruders").also { it.mkdirs() }
        index = File(root, "intruders.json")
        try {
            val arr = JSONArray(SecureStore.decryptString(index!!.readText()))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                entries.add(Entry(o.optLong("time"), o.optString("file"), o.optString("note")))
            }
        } catch (_: Exception) {
        }
    }

    /** Saves a picture (locked) and returns its file name, or "" when there is none. */
    fun savePhoto(photo: Bitmap?): String {
        if (photo == null) return ""
        return try {
            val out = ByteArrayOutputStream()
            photo.compress(Bitmap.CompressFormat.JPEG, 85, out)
            val bytes = out.toByteArray()
            val name = "i_" + System.currentTimeMillis() + ".bin"
            File(dir!!, name).writeBytes(SecureStore.encryptBytes(bytes) ?: bytes)
            name
        } catch (_: Exception) {
            ""
        }
    }

    fun loadPhoto(name: String): Bitmap? {
        if (name.isEmpty()) return null
        return try {
            val raw = File(dir!!, name).readBytes()
            val bytes = SecureStore.decryptBytes(raw) ?: raw
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    /** Safe from any thread. */
    fun record(entry: Entry) {
        main.post {
            entries.add(0, entry)
            while (entries.size > 60) {
                val old = entries.removeAt(entries.size - 1)
                if (old.file.isNotEmpty()) try { File(dir!!, old.file).delete() } catch (_: Exception) {}
            }
            save()
        }
    }

    fun clear() {
        for (e in entries) if (e.file.isNotEmpty()) try { File(dir!!, e.file).delete() } catch (_: Exception) {}
        entries.clear()
        save()
    }

    private fun save() {
        try {
            val arr = JSONArray()
            for (e in entries) arr.put(JSONObject().put("time", e.time).put("file", e.file).put("note", e.note))
            index?.writeText(SecureStore.encryptString(arr.toString()))
        } catch (_: Exception) {
        }
    }
}
