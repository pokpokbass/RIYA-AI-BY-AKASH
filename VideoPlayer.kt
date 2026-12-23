package com.shery.leo

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface

/** A video that is part of the app ([rawRes]) or a file the user added ([path]). */
data class VideoSource(val rawRes: Int = 0, val path: String = "")

/** Plays one video on a surface, on a loop (muted): the call window of a character that is a video. */
class VideoPlayer(
    private val context: Context,
    private val source: VideoSource,
    private val muted: Boolean,
    private val loop: Boolean,
    private val onDone: () -> Unit = {},
) {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null

    fun start(target: Surface) {
        release()
        surface = target
        try {
            val p = MediaPlayer()
            p.setSurface(target)
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build(),
            )
            if (source.rawRes != 0) {
                context.resources.openRawResourceFd(source.rawRes).use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            } else {
                p.setDataSource(source.path)
            }
            p.isLooping = loop
            if (muted) p.setVolume(0f, 0f)
            p.setOnPreparedListener { it.start() }
            p.setOnCompletionListener { if (!loop) onDone() }
            p.setOnErrorListener { _, _, _ ->
                onDone()
                true
            }
            p.prepareAsync()
            player = p
        } catch (_: Exception) {
            release()
            onDone()
        }
    }

    fun release() {
        try { player?.release() } catch (_: Exception) {}
        player = null
        try { surface?.release() } catch (_: Exception) {}
        surface = null
    }
}
