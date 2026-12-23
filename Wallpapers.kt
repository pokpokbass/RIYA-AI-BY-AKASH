package com.shery.leo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/** The wallpaper behind the whole app: nothing, one drawn by the app, or a picture. */
object WallState {
    var id by mutableStateOf("none")
    var dim by mutableIntStateOf(40)
    var dir: File? = null

    fun init(context: Context, prefs: Prefs) {
        dir = File(context.filesDir, "wallpapers")
        id = prefs.wallpaperId
        dim = prefs.wallpaperDim
    }

    fun files(): List<File> = dir?.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
}

class ProcWall(val key: String, val title: String, val animated: Boolean)

val PROC_WALLPAPERS = listOf(
    ProcWall("sakura", "Sakura night", true),
    ProcWall("neon", "Neon city", false),
    ProcWall("aurora", "Aurora", true),
    ProcWall("stars", "Starfield", true),
    ProcWall("pastel", "Pastel clouds", false),
    ProcWall("sunset", "Sunset waves", false),
    ProcWall("moon", "Moon lake", false),
    ProcWall("grid", "Retro grid", true),
    ProcWall("ink", "Ink and gold", false),
    ProcWall("rain", "Midnight rain", true),
    ProcWall("forest", "Misty forest", false),
    ProcWall("lavender", "Lavender dream", false),
    ProcWall("ocean", "Ocean glow", false),
)

@Composable
fun WallpaperLayer() {
    val id = WallState.id
    if (id == "none") return
    Box(modifier = Modifier.fillMaxSize()) {
        when {
            id.startsWith("p:") -> {
                val key = id.removePrefix("p:")
                if (PROC_WALLPAPERS.firstOrNull { it.key == key }?.animated == true) {
                    val clock = rememberClock()
                    Canvas(modifier = Modifier.fillMaxSize()) { drawProcedural(key, clock.floatValue) }
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) { drawProcedural(key, 0f) }
                }
            }
            id.startsWith("f:") -> {
                val file = File(WallState.dir, id.removePrefix("f:"))
                ImageFromFile(file.path, Modifier.fillMaxSize(), maxSide = 1600)
            }
        }
        // Darkened, so the text on top stays easy to read.
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = WallState.dim / 100f)))
    }
}

/** A small still preview of a drawn wallpaper. */
@Composable
fun WallpaperPreview(key: String, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) { drawProcedural(key, 3f) }
}

/** A picture from a file, decoded smaller than the screen so it does not waste memory. */
@Composable
fun ImageFromFile(
    path: String,
    modifier: Modifier = Modifier,
    maxSide: Int = 800,
    alignment: androidx.compose.ui.Alignment = androidx.compose.ui.Alignment.Center,
) {
    val bitmap by produceState<ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) { decodeSampled(path, maxSide)?.asImageBitmap() }
    }
    bitmap?.let { Image(bitmap = it, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop, alignment = alignment) }
}

fun decodeSampled(path: String, maxSide: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}

// ── Drawn wallpapers ────────────────────────────────────────────────────────

private fun frac(x: Float) = x - floor(x)

private fun stops(vararg s: Pair<Float, Long>): Brush = Brush.verticalGradient(*s.map { it.first to Color(it.second) }.toTypedArray())

fun DrawScope.drawProcedural(key: String, t: Float) {
    when (key) {
        "sakura" -> sakura(t)
        "neon" -> neon()
        "aurora" -> aurora(t)
        "stars" -> stars(t)
        "pastel" -> pastel()
        "sunset" -> sunset()
        "moon" -> moon()
        "grid" -> grid(t)
        "ink" -> ink()
        "rain" -> rain(t)
        "forest" -> forest()
        "lavender" -> lavender()
        "ocean" -> ocean()
        else -> drawRect(Color.Black)
    }
}

private fun DrawScope.sakura(t: Float) {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFF140B2E, 0.55f to 0xFF3B1A4D, 1f to 0xFF8A3C6B))
    val c = Offset(w * 0.74f, h * 0.2f)
    val r = w * 0.13f
    drawCircle(Color(0x33FFD6EA), r * 2.4f, c)
    drawCircle(Color(0x55FFD6EA), r * 1.5f, c)
    drawCircle(Color(0xFFFFF1F7), r, c)
    for (i in 0 until 30) {
        val speed = 0.03f + 0.05f * frac(i * 0.618f)
        val y = frac(i * 0.137f + t * speed) * (h + 60f) - 30f
        val x = frac(i * 0.731f) * w + sin(t * 0.8f + i) * w * 0.03f
        val s = w * 0.012f * (0.6f + frac(i * 0.31f))
        drawOval(Color(0xCCFFB7D5), Offset(x, y), Size(s * 1.7f, s))
    }
}

private fun DrawScope.neon() {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFF0B0620, 0.55f to 0xFF2A0B4A, 0.8f to 0xFFB0287A, 1f to 0xFF0B0620))
    val c = Offset(w * 0.5f, h * 0.56f)
    val r = w * 0.2f
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB86B), Color(0xFFFF4F9A)), center = c, radius = r), r, c)
    val n = 14
    val bw = w / n
    for (i in 0 until n) {
        val bh = h * (0.16f + 0.3f * frac(i * 4.326f))
        val x = i * bw
        val top = h - bh
        drawRect(Color(0xFF080314), Offset(x, top), Size(bw * 0.92f, bh))
        val rows = (bh / (h * 0.03f)).toInt() - 1
        for (row in 0 until rows) {
            for (col in 0..2) {
                if (frac((i * 7 + row * 3 + col) * 0.37f) > 0.55f) {
                    val color = if (col == 1) Color(0xCC6BE8FF) else Color(0xCCFFE27A)
                    drawRect(color, Offset(x + bw * (0.14f + col * 0.28f), top + h * 0.02f + row * h * 0.03f), Size(bw * 0.12f, h * 0.012f))
                }
            }
        }
    }
}

private fun DrawScope.aurora(t: Float) {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFF020B1A, 1f to 0xFF06283A))
    val colors = listOf(Color(0xFF3CFFB4), Color(0xFF6B8CFF), Color(0xFFB45CFF))
    for (i in 0 until 3) {
        val base = h * (0.3f + 0.12f * i)
        val band = h * 0.1f
        val path = Path()
        val steps = 24
        fun yAt(k: Int) = base + sin(k / steps.toFloat() * 6f + t * 0.3f + i * 1.7f) * h * 0.05f
        path.moveTo(0f, yAt(0) - band)
        for (k in 1..steps) path.lineTo(w * k / steps, yAt(k) - band)
        for (k in steps downTo 0) path.lineTo(w * k / steps, yAt(k) + band)
        path.close()
        drawPath(path, Brush.verticalGradient(listOf(Color.Transparent, colors[i].copy(alpha = 0.38f), Color.Transparent), startY = base - band * 1.5f, endY = base + band * 1.5f))
    }
}

private fun DrawScope.stars(t: Float) {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFF02030F, 1f to 0xFF0B1040))
    drawCircle(Color(0x223A4DFF), w * 0.5f, Offset(w * 0.3f, h * 0.3f))
    for (i in 0 until 90) {
        val a = 0.25f + 0.75f * (0.5f + 0.5f * sin(t * 1.5f + i * 1.3f))
        drawCircle(Color.White.copy(alpha = a), w * (0.002f + 0.004f * frac(i * 0.37f)), Offset(frac(i * 0.7548f) * w, frac(i * 0.5698f) * h))
    }
}

private fun DrawScope.pastel() {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFFFFD6E8, 0.5f to 0xFFE5D4FF, 1f to 0xFFD0E8FF))
    for (i in 0 until 12) {
        drawCircle(Color.White.copy(alpha = 0.3f), w * (0.12f + 0.12f * frac(i * 0.41f)), Offset(frac(i * 0.618f) * w, frac(i * 0.317f + 0.1f) * h))
    }
}

private fun DrawScope.sunset() {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFFFFB38A, 0.45f to 0xFFFF6F91, 1f to 0xFF5B2A86))
    drawCircle(Color(0xFFFFE6A8), w * 0.17f, Offset(w * 0.5f, h * 0.42f))
    val layers = listOf(0x66B8408FL, 0x888A3A9BL, 0xAA5B2A86L, 0xCC2F1A5CL)
    for (i in layers.indices) {
        val path = Path()
        val base = h * (0.6f + 0.08f * i)
        path.moveTo(0f, h)
        for (k in 0..24) path.lineTo(w * k / 24f, base + sin(k * 0.9f + i * 1.3f) * h * 0.016f)
        path.lineTo(w, h)
        path.close()
        drawPath(path, Color(layers[i]))
    }
}

private fun DrawScope.moon() {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFF050A1F, 0.6f to 0xFF14284A, 1f to 0xFF0A1530))
    for (i in 0 until 40) drawCircle(Color.White.copy(alpha = 0.7f), w * 0.0025f, Offset(frac(i * 0.7548f) * w, frac(i * 0.5698f) * h * 0.5f))
    val c = Offset(w * 0.5f, h * 0.28f)
    drawCircle(Color(0x33CFE3FF), w * 0.26f, c)
    drawCircle(Color(0xFFEAF3FF), w * 0.12f, c)
    val horizon = h * 0.62f
    drawRect(Color(0xFF060E22), Offset(0f, horizon), Size(w, h - horizon))
    for (i in 0 until 14) {
        val y = horizon + i * h * 0.02f
        val half = w * (0.1f - i * 0.004f).coerceAtLeast(0.02f)
        drawRect(Color(0xFFCFE3FF).copy(alpha = 0.35f - i * 0.02f), Offset(c.x - half, y), Size(half * 2, h * 0.006f))
    }
}

private fun DrawScope.grid(t: Float) {
    val w = size.width
    val h = size.height
    val horizon = h * 0.55f
    drawRect(stops(0f to 0xFF0A0221, 0.55f to 0xFF2B0B54, 0.56f to 0xFF14042E, 1f to 0xFF14042E))
    val c = Offset(w * 0.5f, horizon)
    drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFFF2A8A)), startY = horizon - w * 0.22f, endY = horizon), w * 0.22f, c)
    drawRect(Color(0xFF14042E), Offset(0f, horizon), Size(w, h - horizon))
    for (i in -8..8) {
        drawLine(Color(0x9922E6FF), Offset(w * 0.5f, horizon), Offset(w * 0.5f + i * w * 0.35f, h), strokeWidth = 2f)
    }
    for (k in 0 until 10) {
        val f = (k + frac(t * 0.3f)) / 10f
        val y = horizon + (h - horizon) * f * f
        drawLine(Color(0x99FF2AD4), Offset(0f, y), Offset(w, y), strokeWidth = 2f)
    }
}

private fun DrawScope.ink() {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFF0B0B0D, 1f to 0xFF16130E))
    val gold = Color(0xFFD9B35A)
    for (i in 0 until 9) {
        val x = w * (0.1f + i * 0.12f)
        drawLine(gold.copy(alpha = 0.12f + 0.08f * frac(i * 0.7f)), Offset(x, 0f), Offset(x - w * 0.5f, h), strokeWidth = 1.5f + 5f * frac(i * 0.37f))
    }
    drawCircle(gold.copy(alpha = 0.5f), w * 0.22f, Offset(w * 0.3f, h * 0.7f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f))
    drawCircle(gold.copy(alpha = 0.25f), w * 0.3f, Offset(w * 0.3f, h * 0.7f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))
}

private fun DrawScope.rain(t: Float) {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFF0B1320, 1f to 0xFF1B2A3C))
    val len = h * 0.05f
    for (i in 0 until 70) {
        val speed = 0.6f + 0.8f * frac(i * 0.37f)
        val y = frac(i * 0.123f + t * speed * 0.6f) * (h + len) - len
        val x = frac(i * 0.7548f) * w
        drawLine(Color(0x55BFD8FF), Offset(x, y), Offset(x - len * 0.2f, y + len), strokeWidth = 2f)
    }
}

private fun DrawScope.forest() {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFF0A1F1C, 0.6f to 0xFF14392F, 1f to 0xFF2F6B58))
    val shades = listOf(0xFF1B4A3C, 0xFF123A2E, 0xFF0A261E)
    for (layer in 0 until 3) {
        val n = 9 + layer * 3
        val base = h * (0.74f + 0.06f * layer)
        for (i in 0 until n) {
            val tw = w / n * 1.7f
            val th = h * (0.16f + 0.08f * frac(i * 0.61f + layer * 0.3f))
            val cx = w * (i + 0.5f) / n
            val path = Path()
            path.moveTo(cx - tw / 2, base)
            path.lineTo(cx, base - th)
            path.lineTo(cx + tw / 2, base)
            path.close()
            drawPath(path, Color(shades[layer]))
        }
        drawRect(Color.White.copy(alpha = 0.07f), Offset(0f, base - h * 0.06f), Size(w, h * 0.07f))
    }
}

private fun DrawScope.lavender() {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFF3A2D7A, 0.5f to 0xFF7A5AC8, 1f to 0xFFE8A9E8))
    for (i in 0 until 14) {
        val tint = if (i % 2 == 0) Color.White else Color(0xFFFFC6F0)
        drawCircle(tint.copy(alpha = 0.16f), w * (0.05f + 0.1f * frac(i * 0.53f)), Offset(frac(i * 0.7548f) * w, frac(i * 0.5698f + 0.2f) * h))
    }
}

private fun DrawScope.ocean() {
    val w = size.width
    val h = size.height
    drawRect(stops(0f to 0xFF031B3A, 0.5f to 0xFF0A4D7A, 1f to 0xFF29B6C9))
    for (i in 0 until 5) {
        val x = w * (0.1f + i * 0.2f)
        val path = Path()
        path.moveTo(x, 0f)
        path.lineTo(x + w * 0.12f, 0f)
        path.lineTo(x + w * 0.5f, h)
        path.lineTo(x + w * 0.3f, h)
        path.close()
        drawPath(path, Color.White.copy(alpha = 0.06f))
    }
    for (i in 0 until 16) drawCircle(Color.White.copy(alpha = 0.18f), w * 0.01f * (1f + frac(i * 0.7f)), Offset(frac(i * 0.7548f) * w, frac(i * 0.5698f) * h))
}
