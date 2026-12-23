package com.shery.leo

import android.content.Context
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SweepGradient
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.RoundedCorner
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private const val STOPS = 18

/** Light that runs round the screen edge: bright and dim stretches that travel along the border. */
private fun glowColors(tint: Color, tint2: Color, time: Float, strength: Float): List<Color> {
    val list = ArrayList<Color>(STOPS + 1)
    for (i in 0 until STOPS) {
        val wave = (sin(i / STOPS.toFloat() * 2f * PI.toFloat() * 2f - time * 2.4f) + 1f) / 2f
        list.add(lerp(tint2, tint, wave).copy(alpha = (0.10f + 0.90f * wave) * strength))
    }
    list.add(list[0])
    return list
}

private fun glowStrength(phase: Phase): Float = if (phase == Phase.IDLE) 0.55f else 1f

/** The screen's real corner radius where Android reports it (12+), a typical one otherwise. */
@Composable
private fun rememberCornerPx(): Float {
    val view = LocalView.current
    val fallback = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.toPx() }
    return remember(view) {
        if (Build.VERSION.SDK_INT >= 31) {
            view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat() ?: fallback
        } else {
            fallback
        }
    }
}

/** In-app version of the border light. */
@Composable
fun EdgeGlow(phase: Phase, modifier: Modifier = Modifier) {
    val clock = rememberClock()
    val tint by animateColorAsState(orbTint(phase), tween(450), label = "edge")
    val corner = rememberCornerPx()
    Canvas(modifier.fillMaxSize()) {
        val colors = glowColors(tint, Pal.accent2, clock.floatValue, glowStrength(phase))
        val center = Offset(size.width / 2f, size.height / 2f)
        val widths = floatArrayOf(16f * density, 8f * density, 2.6f * density)
        val alphas = floatArrayOf(0.16f, 0.34f, 1f)
        for (k in 0 until 3) {
            val w = widths[k]
            val brush = Brush.sweepGradient(colors.map { it.copy(alpha = it.alpha * alphas[k]) }, center)
            drawRoundRect(
                brush = brush,
                topLeft = Offset(w / 2f, w / 2f),
                size = Size(size.width - w, size.height - w),
                cornerRadius = CornerRadius(corner),
                style = Stroke(width = w),
            )
        }
    }
}

/** The same light drawn over every app while RIYA runs in the background. */
private class GlowView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val density = context.resources.displayMetrics.density

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val phase = LeoRuntime.ui.phase
        val time = SystemClock.uptimeMillis() / 1000f
        val colors = glowColors(orbTint(phase), Pal.accent2, time, glowStrength(phase))
        val cx = w / 2f
        val cy = h / 2f
        val widths = floatArrayOf(14f * density, 7f * density, 2.4f * density)
        val alphas = floatArrayOf(0.16f, 0.34f, 1f)
        val corner = 40f * density
        for (k in 0 until 3) {
            val sw = widths[k]
            val ints = IntArray(colors.size) { i ->
                colors[i].copy(alpha = colors[i].alpha * alphas[k]).toArgb()
            }
            paint.shader = SweepGradient(cx, cy, ints, null)
            paint.strokeWidth = sw
            rect.set(sw / 2f, sw / 2f, w - sw / 2f, h - sw / 2f)
            canvas.drawRoundRect(rect, corner, corner, paint)
        }
        postInvalidateOnAnimation()
    }
}

/** Shows or hides the border light over other apps. Needs "Display over other apps". */
object EdgeGlowOverlay {
    private var view: View? = null

    fun sync(context: Context, wanted: Boolean) {
        val app = context.applicationContext
        if (wanted && Settings.canDrawOverlays(app)) show(app) else hide(app)
    }

    private fun show(app: Context) {
        if (view != null) return
        try {
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val v = GlowView(app)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            )
            wm.addView(v, params)
            view = v
        } catch (_: Exception) {
            view = null
        }
    }

    private fun hide(app: Context) {
        val v = view ?: return
        try {
            (app.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
        } catch (_: Exception) {
        }
        view = null
    }
}
