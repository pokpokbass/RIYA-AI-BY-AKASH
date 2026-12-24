package com.shery.leo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** A character that is shown during calls. Built-in ones use a video or picture inside the app; yours are files. */
class Character(
    val id: String,
    val name: String,
    val isVideo: Boolean,
    val rawRes: Int,
    val path: String,
    val aspect: Float,
    val thumbRes: Int,
    val thumbPath: String,
    /** Where a wide picture is cut for a tall space: -1 = keep the left, 0 = the middle, 1 = the right. */
    val focusX: Float = 0f,
) {
    val builtIn: Boolean get() = rawRes != 0 || thumbRes != 0
    val source: VideoSource get() = VideoSource(rawRes, path)
}

object CharacterStore {
    private val builtIns = listOf(
        Character("neon", "Neon girl", false, 0, "", 16f / 9f, R.drawable.hero_neon, "", 0f),
        Character("profile", "Profile girl", false, 0, "", 16f / 9f, R.drawable.hero_profile, "", -0.3f),
    )

    private const val MAX_BYTES = 80L * 1024 * 1024

    fun dir(context: Context): File = File(context.filesDir, "characters")

    fun custom(prefs: Prefs): List<Character> = try {
        val arr = JSONArray(prefs.charactersJson)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Character(
                o.getString("id"), o.getString("name"), o.getBoolean("video"), 0, o.getString("path"),
                o.optDouble("aspect", 1.0).toFloat(), 0, o.optString("thumb", ""),
            )
        }.filter { File(it.path).exists() }
    } catch (_: Exception) {
        emptyList()
    }

    fun all(prefs: Prefs): List<Character> = builtIns + custom(prefs)

    fun selected(prefs: Prefs): Character = all(prefs).firstOrNull { it.id == prefs.characterId } ?: builtIns[0]

    private fun save(prefs: Prefs, list: List<Character>) {
        val arr = JSONArray()
        for (c in list) {
            arr.put(
                JSONObject().put("id", c.id).put("name", c.name).put("video", c.isVideo).put("path", c.path)
                    .put("aspect", c.aspect.toDouble()).put("thumb", c.thumbPath),
            )
        }
        prefs.charactersJson = arr.toString()
    }

    /** Copies a video or picture the user chose into the app and adds it. Blocking: call from a background thread. */
    fun addFromUri(context: Context, prefs: Prefs, uri: Uri): Character {
        val mime = context.contentResolver.getType(uri) ?: ""
        val isVideo = mime.startsWith("video/")
        if (!isVideo && !mime.startsWith("image/")) throw IOException("Choose a video or a picture.")
        val id = "c" + System.currentTimeMillis()
        val ext = if (isVideo) "mp4" else if (mime.contains("png")) "png" else "jpg"
        val dir = dir(context).also { it.mkdirs() }
        val file = File(dir, "$id.$ext")
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) {
                        file.delete()
                        throw IOException("That file is too big (the limit is 80 MB).")
                    }
                    out.write(buf, 0, n)
                }
            }
        } ?: throw IOException("The file could not be opened.")
        val name = displayName(context, uri)
        return register(context, prefs, id, name, file, isVideo)
    }

    /** Adds a picture made by the AI as a (still) character. */
    fun addImageFile(context: Context, prefs: Prefs, file: File, name: String): Character =
        register(context, prefs, "c" + System.currentTimeMillis(), name, file, false)

    private fun register(context: Context, prefs: Prefs, id: String, name: String, file: File, isVideo: Boolean): Character {
        var aspect = 1f
        var thumb = file.path
        if (isVideo) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(file.path)
                val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull() ?: 16f
                val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull() ?: 9f
                val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                aspect = if (rot == 90 || rot == 270) h / w else w / h
                val frame: Bitmap? = r.getFrameAtTime(500_000)
                if (frame != null) {
                    val t = File(file.parentFile, "${id}_thumb.jpg")
                    t.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                    thumb = t.path
                }
            } catch (_: Exception) {
                file.delete()
                throw IOException("That video could not be read.")
            } finally {
                try { r.release() } catch (_: Exception) {}
            }
        } else {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, o)
            if (o.outWidth <= 0 || o.outHeight <= 0) {
                file.delete()
                throw IOException("That picture could not be read.")
            }
            aspect = o.outWidth.toFloat() / o.outHeight
        }
        val c = Character(id, name, isVideo, 0, file.path, aspect, 0, thumb)
        save(prefs, custom(prefs) + c)
        return c
    }

    fun remove(prefs: Prefs, c: Character) {
        if (c.builtIn) return
        File(c.path).delete()
        if (c.thumbPath != c.path) File(c.thumbPath).delete()
        save(prefs, custom(prefs).filter { it.id != c.id })
        if (prefs.characterId == c.id) prefs.characterId = "neon"
    }

    private fun displayName(context: Context, uri: Uri): String {
        var name = "My character"
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0)?.substringBeforeLast('.')?.take(24)?.ifBlank { null } ?: name
            }
        } catch (_: Exception) {
        }
        return name
    }
}
