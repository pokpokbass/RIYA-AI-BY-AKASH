package com.shery.leo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.abs

/**
 * The chosen character over other apps while a call runs: a small window with the video looping (or the picture).
 * Drag it anywhere. It needs "Display over other apps" and shows only when RIYA itself is not on screen.
 */
object CharacterOverlay {
    private var root: FrameLayout? = null
    private var player: VideoPlayer? = null
    private var shownKey = ""

    /** Main thread. */
    fun sync(context: Context, prefs: Prefs, inCall: Boolean, appVisible: Boolean) {
        val app = context.applicationContext
        if (!prefs.characterOverlay || !inCall || appVisible || !Settings.canDrawOverlays(app)) {
            hide(app)
            return
        }
        val ch = CharacterStore.selected(prefs)
        val key = ch.id + prefs.characterSize
        if (root != null && key == shownKey) return
        hide(app)
        show(app, prefs, ch, key)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show(app: Context, prefs: Prefs, ch: Character, key: String) {
        try {
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val density = app.resources.displayMetrics.density
            val widthDp = when (prefs.characterSize) {
                "s" -> 130
                "l" -> 260
                else -> 190
            }
            val w = (widthDp * density).toInt()
            val h = (w / ch.aspect.coerceIn(0.5f, 2.5f)).toInt()
            val frame = FrameLayout(app)
            frame.setBackgroundColor(0xFF000000.toInt())
            frame.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, 16 * density)
                }
            }
            frame.clipToOutline = true
            if (ch.isVideo) {
                val p = VideoPlayer(app, ch.source, muted = true, loop = true)
                player = p
                val tv = TextureView(app)
                tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                        p.start(Surface(st))
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        p.release()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
                frame.addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            } else {
                val iv = ImageView(app)
                iv.scaleType = ImageView.ScaleType.CENTER_CROP
                val o = BitmapFactory.Options().apply { inSampleSize = 2 }
                val shown = if (ch.thumbRes != 0) {
                    BitmapFactory.decodeResource(app.resources, ch.thumbRes, o)
                } else {
                    BitmapFactory.decodeFile(ch.thumbPath.ifBlank { ch.path }, o)
                }
                iv.setImageBitmap(shown)
                frame.addView(iv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            }
            val params = WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            )
            params.gravity = Gravity.TOP or Gravity.START
            params.x = if (prefs.charX >= 0) prefs.charX else (8 * density).toInt()
            params.y = if (prefs.charY >= 0) prefs.charY else (90 * density).toInt()

            var downX = 0f
            var downY = 0f
            var startX = 0
            var startY = 0
            var dragging = false
            frame.setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; dragging = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (dragging || abs(dx) > 8 * density || abs(dy) > 8 * density) {
                            dragging = true
                            params.x = (startX + dx).toInt()
                            params.y = (startY + dy).toInt()
                            try { wm.updateViewLayout(frame, params) } catch (_: Exception) {}
                        }
                    }
                    MotionEvent.ACTION_UP -> if (dragging) {
                        prefs.charX = params.x
                        prefs.charY = params.y
                    }
                }
                true
            }
            wm.addView(frame, params)
            root = frame
            shownKey = key
        } catch (_: Exception) {
            hide(app)
        }
    }

    private fun hide(app: Context) {
        player?.release()
        player = null
        val v = root ?: return
        try {
            (app.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
        } catch (_: Exception) {
        }
        root = null
        shownKey = ""
    }
}
