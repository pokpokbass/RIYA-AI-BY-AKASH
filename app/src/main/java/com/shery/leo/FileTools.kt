package com.shery.leo

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/** Finds files on the phone by name and turns one of them into a shareable link. Needs "All files access". */
class FileTools(private val context: Context) {
    class Found(val file: File, val modified: Long)

    fun hasAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    private fun root(): File = Environment.getExternalStorageDirectory()

    /** Up to six best matches for the words in [query] (a name, a type such as "pdf" or "photo", or both). */
    fun find(query: String): List<Found> {
        val words = query.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }
        val types = HashSet<String>()
        val names = ArrayList<String>()
        for (w in words) {
            val ext = TYPE_WORDS[w]
            if (ext != null) types.addAll(ext) else if (w !in FILLER) names.add(w)
        }
        if (names.isEmpty() && types.isEmpty()) return emptyList()

        val started = SystemClock.elapsedRealtime()
        val week = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
        val hits = ArrayList<Pair<Int, Found>>()
        val queue = ArrayDeque<Pair<File, Int>>()
        queue.add(root() to 0)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_FILES && SystemClock.elapsedRealtime() - started < MAX_MS) {
            val (dir, depth) = queue.removeFirst()
            val children = dir.listFiles() ?: continue
            for (f in children) {
                visited++
                val name = f.name
                if (f.isDirectory) {
                    if (depth >= MAX_DEPTH || name.startsWith(".") || name.equals("cache", true)) continue
                    // Android/data and Android/obb are closed; Android/media holds WhatsApp's files.
                    if (dir == root() && name == "Android") {
                        File(f, "media").takeIf { it.isDirectory }?.let { queue.add(it to depth + 2) }
                        continue
                    }
                    queue.add(f to depth + 1)
                } else if (f.length() in 1..MAX_BYTES) {
                    val lower = name.lowercase(Locale.ROOT)
                    val ext = lower.substringAfterLast('.', "")
                    if (types.isNotEmpty() && ext !in types) continue
                    var score = 0
                    if (names.isNotEmpty()) {
                        val matched = names.count { lower.contains(it) }
                        if (matched == 0) continue
                        score = matched * 3
                    } else {
                        score = 1
                    }
                    if (f.lastModified() > week) score += 1
                    hits.add(score to Found(f, f.lastModified()))
                }
            }
        }
        return hits.sortedWith(compareByDescending<Pair<Int, Found>> { it.first }.thenByDescending { it.second.modified })
            .take(6).map { it.second }
    }

    /** A content link for one file under the shared storage, or null if the path is not allowed. */
    fun uriFor(path: String): Pair<Uri, String>? {
        val file = try { File(path).canonicalFile } catch (_: Exception) { return null }
        val base = try { root().canonicalFile } catch (_: Exception) { return null }
        if (!file.isFile || !file.canRead() || !file.path.startsWith(base.path + "/")) return null
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val mime = java.net.URLConnection.guessContentTypeFromName(file.name) ?: "*/*"
        return uri to mime
    }

    companion object {
        private const val MAX_FILES = 60_000
        private const val MAX_MS = 3_000L
        private const val MAX_DEPTH = 6
        private const val MAX_BYTES = 2_000_000_000L
        private val FILLER = setOf("file", "files", "the", "my", "ka", "ki", "ko", "send", "bhejo", "whatsapp", "and", "of", "a", "an", "to", "me")
        private val TYPE_WORDS: Map<String, Set<String>> = mapOf(
            "pdf" to setOf("pdf"),
            "photo" to setOf("jpg", "jpeg", "png", "webp", "heic"),
            "picture" to setOf("jpg", "jpeg", "png", "webp", "heic"),
            "image" to setOf("jpg", "jpeg", "png", "webp", "heic"),
            "tasveer" to setOf("jpg", "jpeg", "png", "webp", "heic"),
            "video" to setOf("mp4", "mkv", "3gp", "mov", "webm"),
            "audio" to setOf("mp3", "m4a", "wav", "ogg", "aac", "opus"),
            "song" to setOf("mp3", "m4a", "wav", "ogg", "aac"),
            "document" to setOf("doc", "docx", "pdf", "txt", "odt"),
            "word" to setOf("doc", "docx"),
            "excel" to setOf("xls", "xlsx", "csv"),
            "sheet" to setOf("xls", "xlsx", "csv"),
            "zip" to setOf("zip", "rar", "7z"),
            "apk" to setOf("apk"),
        )
    }
}
