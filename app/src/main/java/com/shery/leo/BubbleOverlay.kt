package com.shery.leo

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** The small globe button drawn over other apps during a call: drag it, tap to hang up or to call again. */
@SuppressLint("ViewConstructor")
private class BubbleView(context: Context, private val onTap: () -> Unit, private val onMoved: (Int, Int) -> Unit) :
    View(context) {
    private val density = context.resources.displayMetrics.density
    private val dots = 90
    private val ux = FloatArray(dots)
    private val uy = FloatArray(dots)
    private val uz = FloatArray(dots)
    private val far = FloatArray(dots * 2)
    private val near = FloatArray(dots * 2)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val badge = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val callIcon = context.getDrawable(android.R.drawable.sym_action_call)
    private var attached = false
    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false
    lateinit var params: WindowManager.LayoutParams

    init {
        val golden = (Math.PI * (3.0 - sqrt(5.0))).toFloat()
        for (i in 0 until dots) {
            val y = 1f - 2f * (i + 0.5f) / dots
            val r = sqrt(1f - y * y)
            ux[i] = cos(golden * i) * r
            uy[i] = y
            uz[i] = sin(golden * i) * r
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
    }

    override fun onDetachedFromWindow() {
        attached = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val inCall = LeoRuntime.ui.callSince != 0L
        val tint = if (inCall) orbTint(LeoRuntime.ui.phase).toArgb() else Pal.accent.toArgb()

        fill.color = (Pal.bg.toArgb() and 0x00FFFFFF) or (0xE6 shl 24)
        canvas.drawCircle(cx, cy, w / 2f - 2f * density, fill)
        ring.color = if (inCall) tint else (tint and 0x00FFFFFF) or (0x99 shl 24)
        ring.strokeWidth = 2.2f * density
        canvas.drawCircle(cx, cy, w / 2f - 2f * density, ring)

        if (inCall) {
            // A little globe that turns, and swells with the voice.
            val t = SystemClock.uptimeMillis() / 1000f
            val r = w * 0.30f * (1f + 0.14f * LeoRuntime.ui.level.coerceIn(0f, 1f))
            val yaw = t * 0.9f
            val cosY = cos(yaw)
            val sinY = sin(yaw)
            var nFar = 0
            var nNear = 0
            for (i in 0 until dots) {
                val x = ux[i] * cosY + uz[i] * sinY
                val z = -ux[i] * sinY + uz[i] * cosY
                if (z < 0) {
                    far[nFar++] = cx + x * r
                    far[nFar++] = cy + uy[i] * r
                } else {
                    near[nNear++] = cx + x * r
                    near[nNear++] = cy + uy[i] * r
                }
            }
            dot.color = (tint and 0x00FFFFFF) or (0x55 shl 24)
            dot.strokeWidth = 1.6f * density
            canvas.drawPoints(far, 0, nFar, dot)
            dot.color = tint
            dot.strokeWidth = 2.6f * density
            canvas.drawPoints(near, 0, nNear, dot)
            // The red hang-up badge.
            val br = w * 0.17f
            val bx = w - br - 1f * density
            val by = h - br - 1f * density
            badge.color = 0xFFE5333D.toInt()
            canvas.drawCircle(bx, by, br, badge)
            glyph.strokeWidth = 2f * density
            canvas.drawLine(bx - br * 0.5f, by, bx + br * 0.5f, by, glyph)
        } else {
            // After hanging up: a call button for a few seconds.
            val a = (w * 0.26f).toInt()
            callIcon?.setBounds((cx - a).toInt(), (cy - a).toInt(), (cx + a).toInt(), (cy + a).toInt())
            callIcon?.draw(canvas)
        }
        if (attached) postInvalidateOnAnimation()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX
                downY = e.rawY
                startX = params.x
                startY = params.y
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downX
                val dy = e.rawY - downY
                if (dragging || abs(dx) > 8 * density || abs(dy) > 8 * density) {
                    dragging = true
                    params.x = (startX + dx).toInt()
                    params.y = (startY + dy).toInt()
                    try {
                        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(this, params)
                    } catch (_: Exception) {
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) onMoved(params.x, params.y) else onTap()
            }
        }
        return true
    }
}

object BubbleOverlay {
    private const val KEEP_AFTER_HANGUP_MS = 20_000L
    private var view: BubbleView? = null
    private val main = Handler(Looper.getMainLooper())
    private var hideLater: Runnable? = null

    /**
     * [inCall]: the call service runs. The button shows while it does and the app is not on screen; after
     * hang-up it stays a few seconds as a "call again" button. Main thread.
     */
    fun sync(context: Context, prefs: Prefs, inCall: Boolean, appVisible: Boolean) {
        val app = context.applicationContext
        if (!prefs.floatBubble || appVisible || !Settings.canDrawOverlays(app)) {
            hide(app)
            return
        }
        if (inCall) {
            cancelHide()
            show(app, prefs)
        } else if (view != null && hideLater == null) {
            val r = Runnable { hide(app) }
            hideLater = r
            main.postDelayed(r, KEEP_AFTER_HANGUP_MS)
        }
    }

    private fun cancelHide() {
        hideLater?.let { main.removeCallbacks(it) }
        hideLater = null
    }

    private fun onTap(app: Context) {
        val running = LeoRuntime.serviceRunning || LeoRuntime.ui.callSince != 0L
        when {
            running -> LeoService.send(app, LeoService.ACTION_SESSION_STOP)
            app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                LeoService.send(app, LeoService.ACTION_SESSION_START)
            else -> app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun show(app: Context, prefs: Prefs) {
        if (view != null) return
        try {
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val density = app.resources.displayMetrics.density
            val size = (64 * density).toInt()
            val v = BubbleView(app, onTap = { onTap(app) }, onMoved = { x, y -> snap(app, prefs, x, y) })
            val params = WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            )
            params.gravity = Gravity.TOP or Gravity.START
            val screen = app.resources.displayMetrics
            params.x = if (prefs.bubbleX >= 0) prefs.bubbleX else screen.widthPixels - size - (8 * density).toInt()
            params.y = if (prefs.bubbleY >= 0) prefs.bubbleY else (screen.heightPixels * 0.35f).toInt()
            v.params = params
            wm.addView(v, params)
            view = v
        } catch (_: Exception) {
            view = null
        }
    }

    /** After a drag, move the button to the nearer side edge and remember where it is. */
    private fun snap(app: Context, prefs: Prefs, x: Int, y: Int) {
        val v = view ?: return
        val screen = app.resources.displayMetrics
        val size = v.params.width
        val margin = (8 * screen.density).toInt()
        v.params.x = if (x + size / 2 < screen.widthPixels / 2) margin else screen.widthPixels - size - margin
        v.params.y = y.coerceIn(0, max(0, screen.heightPixels - size))
        try {
            (app.getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(v, v.params)
        } catch (_: Exception) {
        }
        prefs.bubbleX = v.params.x
        prefs.bubbleY = v.params.y
    }

    private fun hide(app: Context) {
        cancelHide()
        val v = view ?: return
        try {
            (app.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
        } catch (_: Exception) {
        }
        view = null
    }
}
