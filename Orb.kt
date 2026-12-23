package com.shery.leo

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class GlobeStyle(val id: String, val title: String) {
    CLASSIC("classic", "Classic"),
    EARTH("earth", "Earth"),
    GALAXY("galaxy", "Galaxy"),
    MESH("mesh", "Neural Mesh"),
    PLASMA("plasma", "Plasma"),
    SATURN("saturn", "Ringed Planet"),
    ATOM("atom", "Atom"),
    RIPPLE("ripple", "Voice Rings"),
}

fun globeOf(id: String): GlobeStyle = GlobeStyle.values().firstOrNull { it.id == id } ?: GlobeStyle.CLASSIC

private const val TWO_PI = (2.0 * PI).toFloat()

/** Evenly spread points on a unit sphere (golden-angle spiral). */
private fun spherePoints(n: Int): Array<FloatArray> = Array(n) { i ->
    val y = 1f - 2f * (i + 0.5f) / n
    val radius = sqrt(1f - y * y)
    val angle = i * 2.3999632f
    floatArrayOf(cos(angle) * radius, y, sin(angle) * radius)
}

// ── Rough continent outlines (latitude, longitude) for the Earth globe ────────

private val CONTINENTS: List<Array<FloatArray>> = listOf(
    // North America
    arrayOf(
        floatArrayOf(70f, -165f), floatArrayOf(72f, -125f), floatArrayOf(70f, -95f), floatArrayOf(62f, -78f),
        floatArrayOf(58f, -62f), floatArrayOf(47f, -53f), floatArrayOf(44f, -66f), floatArrayOf(35f, -75f),
        floatArrayOf(25f, -80f), floatArrayOf(18f, -88f), floatArrayOf(9f, -78f), floatArrayOf(15f, -95f),
        floatArrayOf(20f, -105f), floatArrayOf(32f, -117f), floatArrayOf(40f, -124f), floatArrayOf(48f, -125f),
        floatArrayOf(58f, -135f), floatArrayOf(60f, -150f), floatArrayOf(66f, -165f),
    ),
    // Greenland
    arrayOf(
        floatArrayOf(60f, -45f), floatArrayOf(70f, -22f), floatArrayOf(83f, -30f), floatArrayOf(76f, -70f),
        floatArrayOf(65f, -52f),
    ),
    // South America
    arrayOf(
        floatArrayOf(12f, -72f), floatArrayOf(10f, -62f), floatArrayOf(0f, -50f), floatArrayOf(-8f, -35f),
        floatArrayOf(-23f, -41f), floatArrayOf(-34f, -54f), floatArrayOf(-40f, -62f), floatArrayOf(-52f, -68f),
        floatArrayOf(-55f, -70f), floatArrayOf(-50f, -75f), floatArrayOf(-40f, -73f), floatArrayOf(-20f, -70f),
        floatArrayOf(-5f, -81f), floatArrayOf(5f, -77f),
    ),
    // Africa
    arrayOf(
        floatArrayOf(35f, -6f), floatArrayOf(37f, 10f), floatArrayOf(31f, 32f), floatArrayOf(12f, 43f),
        floatArrayOf(11f, 51f), floatArrayOf(-5f, 40f), floatArrayOf(-15f, 41f), floatArrayOf(-26f, 33f),
        floatArrayOf(-34f, 26f), floatArrayOf(-34f, 18f), floatArrayOf(-18f, 12f), floatArrayOf(-5f, 10f),
        floatArrayOf(4f, 8f), floatArrayOf(5f, -8f), floatArrayOf(15f, -17f), floatArrayOf(28f, -13f),
    ),
    // Europe and Asia
    arrayOf(
        floatArrayOf(36f, -9f), floatArrayOf(44f, -9f), floatArrayOf(48f, -4f), floatArrayOf(51f, 2f),
        floatArrayOf(55f, 8f), floatArrayOf(58f, 5f), floatArrayOf(64f, 10f), floatArrayOf(71f, 25f),
        floatArrayOf(70f, 60f), floatArrayOf(77f, 105f), floatArrayOf(73f, 140f), floatArrayOf(67f, 175f),
        floatArrayOf(60f, 165f), floatArrayOf(52f, 157f), floatArrayOf(46f, 143f), floatArrayOf(39f, 127f),
        floatArrayOf(35f, 129f), floatArrayOf(30f, 122f), floatArrayOf(22f, 114f), floatArrayOf(11f, 109f),
        floatArrayOf(2f, 104f), floatArrayOf(8f, 98f), floatArrayOf(16f, 98f), floatArrayOf(22f, 91f),
        floatArrayOf(16f, 81f), floatArrayOf(8f, 77f), floatArrayOf(21f, 72f), floatArrayOf(25f, 61f),
        floatArrayOf(26f, 56f), floatArrayOf(30f, 48f), floatArrayOf(30f, 35f), floatArrayOf(36f, 36f),
        floatArrayOf(41f, 29f), floatArrayOf(37f, 22f), floatArrayOf(40f, 18f), floatArrayOf(44f, 12f),
        floatArrayOf(44f, 8f), floatArrayOf(38f, 0f),
    ),
    // Australia
    arrayOf(
        floatArrayOf(-11f, 132f), floatArrayOf(-12f, 142f), floatArrayOf(-20f, 149f), floatArrayOf(-28f, 153f),
        floatArrayOf(-38f, 147f), floatArrayOf(-35f, 137f), floatArrayOf(-32f, 125f), floatArrayOf(-35f, 117f),
        floatArrayOf(-22f, 114f), floatArrayOf(-15f, 124f),
    ),
)

private fun insidePolygon(lat: Float, lon: Float, poly: Array<FloatArray>): Boolean {
    var inside = false
    var j = poly.size - 1
    for (i in poly.indices) {
        val yi = poly[i][0]
        val xi = poly[i][1]
        val yj = poly[j][0]
        val xj = poly[j][1]
        if ((yi > lat) != (yj > lat) && lon < (xj - xi) * (lat - yi) / (yj - yi) + xi) inside = !inside
        j = i
    }
    return inside
}

private fun isLand(lat: Float, lon: Float): Boolean {
    if (lat < -68f) return true // Antarctica
    for (poly in CONTINENTS) if (insidePolygon(lat, lon, poly)) return true
    return false
}

/** Sphere points for the Earth with a flag for land. y is up. */
private class EarthGeometry(n: Int) {
    val points = spherePoints(n)
    val land = BooleanArray(n) { i ->
        val p = points[i]
        val lat = Math.toDegrees(Math.asin(p[1].toDouble())).toFloat()
        val lon = Math.toDegrees(Math.atan2(p[2].toDouble(), p[0].toDouble())).toFloat()
        isLand(lat, lon)
    }
}

private class GalaxyGeometry {
    val count = 760
    val radius = FloatArray(count)
    val theta = FloatArray(count)
    val lift = FloatArray(count)
    val size = FloatArray(count)

    init {
        val r = Random(7)
        for (i in 0 until count) {
            val arm = i % 3
            val t = r.nextFloat().pow(0.75f)
            radius[i] = 0.06f + t * 1.0f
            theta[i] = arm * TWO_PI / 3f + radius[i] * 5.4f + (r.nextFloat() - 0.5f) * 0.55f
            lift[i] = (r.nextFloat() - 0.5f) * 0.12f * (1.1f - radius[i])
            size[i] = 0.6f + r.nextFloat() * 1.8f
        }
    }
}

private class MeshGeometry {
    val nodes = spherePoints(72)
    val edges: List<IntArray>

    init {
        val pairs = LinkedHashSet<Long>()
        val list = ArrayList<IntArray>()
        for (i in nodes.indices) {
            val order = nodes.indices.filter { it != i }.sortedBy { j ->
                val a = nodes[i]
                val b = nodes[j]
                (a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2])
            }
            for (k in 0 until 3) {
                val j = order[k]
                val key = minOf(i, j).toLong() * 1000L + maxOf(i, j)
                if (pairs.add(key)) list.add(intArrayOf(i, j))
            }
        }
        edges = list
    }
}

private fun phaseSpeed(phase: Phase): Float = when (phase) {
    Phase.IDLE -> 0.45f
    Phase.CONNECTING -> 0.8f
    Phase.LISTENING -> 0.9f
    Phase.THINKING -> 1.6f
    Phase.SPEAKING -> 1.2f
}

private fun phaseEnergy(phase: Phase): Float = when (phase) {
    Phase.IDLE -> 0.3f
    Phase.CONNECTING -> 0.5f
    Phase.LISTENING -> 0.65f
    Phase.THINKING -> 0.85f
    Phase.SPEAKING -> 1f
}

/** The animated globe. Its colour follows the state (listening, thinking, speaking). */
@Composable
fun Orb(phase: Phase, level: Float, style: GlobeStyle = GlobeStyle.CLASSIC, modifier: Modifier = Modifier) {
    val tint by animateColorAsState(orbTint(phase), tween(450), label = "tint")
    val tint2 by animateColorAsState(Pal.accent2, tween(450), label = "tint2")
    val energy by animateFloatAsState(phaseEnergy(phase), tween(500), label = "energy")
    val speed by animateFloatAsState(phaseSpeed(phase), tween(700), label = "speed")
    val speedNow by rememberUpdatedState(speed)
    val angleState = remember { mutableFloatStateOf(0f) }
    val clockState = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000.0).toFloat().coerceAtMost(0.1f)
                    angleState.floatValue = (angleState.floatValue + dt * 0.4f * speedNow) % TWO_PI
                    clockState.floatValue = (clockState.floatValue + dt) % 1000f
                }
                last = now
            }
        }
    }

    val earthGeo = remember { EarthGeometry(620) }
    val galaxyGeo = remember { GalaxyGeometry() }
    val meshGeo = remember { MeshGeometry() }
    val shell = remember { spherePoints(240) }
    val shellOuter = remember { spherePoints(100) }

    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val lv = level.coerceIn(0f, 1f)
        val base = minOf(size.width, size.height) * 0.30f
        val r = base * (1f + 0.035f * energy + 0.14f * lv)
        val a = angleState.floatValue
        val t = clockState.floatValue

        // Soft glow and thin rings shared by every style.
        drawCircle(
            brush = Brush.radialGradient(
                listOf(tint.copy(alpha = 0.10f + 0.25f * energy), Color.Transparent),
                center = center,
                radius = r * 2.2f,
            ),
            radius = r * 2.2f,
            center = center,
        )
        when (style) {
            GlobeStyle.CLASSIC -> classic(shell, shellOuter, a, r, center, energy, lv, tint, tint2)
            GlobeStyle.EARTH -> earth(earthGeo, a, t, r, center, energy, tint, tint2)
            GlobeStyle.GALAXY -> galaxy(galaxyGeo, a, t, r, center, energy, tint, tint2)
            GlobeStyle.MESH -> mesh(meshGeo, a, t, r, center, energy, lv, tint, tint2)
            GlobeStyle.PLASMA -> plasma(shell, a, t, r, center, energy, lv, tint, tint2)
            GlobeStyle.SATURN -> saturn(shell, a, t, r, center, energy, tint, tint2)
            GlobeStyle.ATOM -> atom(a, t, r, center, energy, lv, tint, tint2)
            GlobeStyle.RIPPLE -> ripple(t, r, center, energy, lv, tint, tint2)
        }
    }
}

private fun DrawScope.core(center: Offset, r: Float, energy: Float, tint: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.40f * energy), tint.copy(alpha = 0.28f * energy), Color.Transparent),
            center = center,
            radius = r * 0.55f,
        ),
        radius = r * 0.55f,
        center = center,
    )
}

/** One dot on a rotating sphere: draws it and returns nothing. */
private fun DrawScope.dot(
    p: FloatArray, ca: Float, sa: Float, ct: Float, st: Float, radius: Float, center: Offset,
    color: Color, alpha: Float, size: Float, jitter: Float = 1f,
) {
    val x1 = p[0] * ca + p[2] * sa
    val z1 = -p[0] * sa + p[2] * ca
    val y2 = p[1] * ct - z1 * st
    val z2 = p[1] * st + z1 * ct
    val persp = 2.6f / (2.6f - z2)
    val depth = (z2 + 1f) / 2f
    drawCircle(
        color = color.copy(alpha = (alpha * (0.15f + 0.85f * depth)).coerceIn(0f, 1f)),
        radius = size * (0.7f + 1.4f * depth) * persp * density,
        center = Offset(center.x + x1 * radius * persp * jitter, center.y + y2 * radius * persp * jitter),
    )
}

// ── 1. Classic: two shells of dots ───────────────────────────────────────────

private fun DrawScope.classic(
    inner: Array<FloatArray>, outer: Array<FloatArray>, a: Float, r: Float, center: Offset,
    energy: Float, lv: Float, tint: Color, tint2: Color,
) {
    drawCircle(tint.copy(alpha = 0.22f), radius = r * 1.42f, center = center, style = Stroke(width = 1.5f))
    drawCircle(tint.copy(alpha = 0.10f + 0.20f * lv), radius = r * 1.62f + 18f * lv, center = center, style = Stroke(width = 1.2f))
    val ca = cos(a); val sa = sin(a)
    val ct = cos(0.35f); val st = sin(0.35f)
    for (i in inner.indices) {
        val jitter = 1f + lv * 0.22f * (((i * 7919) % 13) / 13f)
        dot(inner[i], ca, sa, ct, st, r, center, tint, 0.45f + 0.55f * energy, 1.3f, jitter)
    }
    val ca2 = cos(-a * 0.6f); val sa2 = sin(-a * 0.6f)
    val ct2 = cos(-0.5f); val st2 = sin(-0.5f)
    for (p in outer) dot(p, ca2, sa2, ct2, st2, r * 1.22f, center, tint2, 0.30f + 0.3f * energy, 1.1f)
    core(center, r, energy, tint)
}

// ── 2. Earth: land and sea, tilted axis, an orbiting moon ────────────────────

private fun DrawScope.earth(
    g: EarthGeometry, a: Float, t: Float, r: Float, center: Offset, energy: Float, tint: Color, tint2: Color,
) {
    // Atmosphere
    drawCircle(tint.copy(alpha = 0.14f + 0.12f * energy), radius = r * 1.10f, center = center, style = Stroke(width = 5f * density))
    drawCircle(tint.copy(alpha = 0.30f), radius = r * 1.03f, center = center, style = Stroke(width = 1.5f * density))
    val ca = cos(a); val sa = sin(a)
    val ct = cos(0.41f); val st = sin(0.41f) // 23.5 degree axial tilt
    for (i in g.points.indices) {
        if (g.land[i]) dot(g.points[i], ca, sa, ct, st, r, center, tint, 0.95f, 1.9f)
        else dot(g.points[i], ca, sa, ct, st, r, center, tint2, 0.22f + 0.1f * energy, 1.0f)
    }
    // The moon's orbit: a tilted ring with a small bright body travelling along it.
    val orbit = r * 1.75f
    val tilt = 0.9f
    val ot = cos(tilt); val os = sin(tilt)
    var prev = Offset.Unspecified
    for (k in 0..72) {
        val ang = k / 72f * TWO_PI
        val x = cos(ang) * orbit
        val z = sin(ang) * orbit
        val py = -z * os
        val pos = Offset(center.x + x, center.y + py * 0.55f * ot + 0f)
        if (prev != Offset.Unspecified) drawLine(tint.copy(alpha = 0.18f), prev, pos, strokeWidth = 1f * density)
        prev = pos
    }
    val m = t * 0.9f
    val mx = cos(m) * orbit
    val mz = sin(m) * orbit
    val mpos = Offset(center.x + mx, center.y - mz * os * 0.55f * ot)
    val hidden = mz < 0f && (mpos - center).getDistance() < r * 1.0f
    if (!hidden) {
        drawCircle(Color.White.copy(alpha = 0.9f), radius = r * 0.085f, center = mpos)
        drawCircle(tint.copy(alpha = 0.35f), radius = r * 0.14f, center = mpos)
    }
}

// ── 3. Galaxy: spiral arms around a bright core ──────────────────────────────

private fun DrawScope.galaxy(
    g: GalaxyGeometry, a: Float, t: Float, r: Float, center: Offset, energy: Float, tint: Color, tint2: Color,
) {
    val tiltX = 1.0f
    val ct = cos(tiltX); val st = sin(tiltX)
    for (i in 0 until g.count) {
        val th = g.theta[i] + a * 1.4f
        val rad = g.radius[i]
        val x = cos(th) * rad
        val z = sin(th) * rad
        val y = g.lift[i]
        val y2 = y * ct - z * st
        val z2 = y * st + z * ct
        val persp = 2.6f / (2.6f - z2 * 0.5f)
        val mix = (rad / 1.06f).coerceIn(0f, 1f)
        val color = lerp(Color.White, lerp(tint, tint2, mix), 0.35f + 0.65f * mix)
        drawCircle(
            color = color.copy(alpha = (0.25f + 0.65f * (1f - mix * 0.6f)) * (0.5f + 0.5f * energy)),
            radius = g.size[i] * persp * density,
            center = Offset(center.x + x * r * 1.5f * persp, center.y + y2 * r * 1.5f * persp),
        )
    }
    core(center, r * 0.9f, energy + 0.2f, tint)
}

// ── 4. Neural mesh: nodes joined by lines, signals running along them ────────

private fun DrawScope.mesh(
    g: MeshGeometry, a: Float, t: Float, r: Float, center: Offset, energy: Float, lv: Float, tint: Color, tint2: Color,
) {
    val ca = cos(a); val sa = sin(a)
    val ct = cos(0.4f); val st = sin(0.4f)
    val sx = FloatArray(g.nodes.size)
    val sy = FloatArray(g.nodes.size)
    val sd = FloatArray(g.nodes.size)
    for (i in g.nodes.indices) {
        val p = g.nodes[i]
        val x1 = p[0] * ca + p[2] * sa
        val z1 = -p[0] * sa + p[2] * ca
        val y2 = p[1] * ct - z1 * st
        val z2 = p[1] * st + z1 * ct
        val persp = 2.6f / (2.6f - z2)
        sx[i] = center.x + x1 * r * persp
        sy[i] = center.y + y2 * r * persp
        sd[i] = (z2 + 1f) / 2f
    }
    for (e in g.edges) {
        val d = (sd[e[0]] + sd[e[1]]) / 2f
        drawLine(
            tint.copy(alpha = (0.08f + 0.5f * d) * (0.5f + 0.5f * energy)),
            Offset(sx[e[0]], sy[e[0]]), Offset(sx[e[1]], sy[e[1]]), strokeWidth = (0.8f + 0.8f * d) * density,
        )
    }
    // Signals travelling along some of the lines.
    for (k in 0 until 7) {
        val e = g.edges[((floor(t * 3f).toInt() * 7 + k * 31) % g.edges.size + g.edges.size) % g.edges.size]
        val f = (t * 3f) % 1f
        val x = sx[e[0]] + (sx[e[1]] - sx[e[0]]) * f
        val y = sy[e[0]] + (sy[e[1]] - sy[e[0]]) * f
        drawCircle(Color.White.copy(alpha = 0.85f), radius = 2.2f * density, center = Offset(x, y))
        drawCircle(tint2.copy(alpha = 0.4f), radius = 5f * density, center = Offset(x, y))
    }
    for (i in g.nodes.indices) {
        val pulse = 1f + 0.5f * (0.5f + 0.5f * sin(t * 3f + i)) * (energy + lv)
        drawCircle(
            tint.copy(alpha = 0.35f + 0.65f * sd[i]),
            radius = (1.6f + 2.4f * sd[i]) * pulse * density,
            center = Offset(sx[i], sy[i]),
        )
    }
    core(center, r, energy, tint)
}

// ── 5. Plasma: a glowing core with lightning reaching the surface ────────────

private fun DrawScope.plasma(
    shell: Array<FloatArray>, a: Float, t: Float, r: Float, center: Offset, energy: Float, lv: Float,
    tint: Color, tint2: Color,
) {
    drawCircle(tint.copy(alpha = 0.30f), radius = r * 1.02f, center = center, style = Stroke(width = 2f * density))
    val ca = cos(a * 0.5f); val sa = sin(a * 0.5f)
    for (i in shell.indices step 2) dot(shell[i], ca, sa, 1f, 0f, r, center, tint2, 0.22f, 0.9f)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.55f), tint.copy(alpha = 0.40f), Color.Transparent),
            center = center,
            radius = r * 0.7f,
        ),
        radius = r * 0.7f,
        center = center,
    )
    val bolts = 9
    for (b in 0 until bolts) {
        val phi = b * TWO_PI / bolts + t * 0.35f
        val theta = 0.5f + 2.1f * (0.5f + 0.5f * sin(t * 0.7f + b * 1.9f))
        val dx = sin(theta) * cos(phi)
        val dy = cos(theta)
        val dz = sin(theta) * sin(phi)
        val len = r * (0.88f + 0.12f * sin(t * 4f + b))
        var px = center.x
        var py = center.y
        val steps = 10
        for (k in 1..steps) {
            val f = k / steps.toFloat()
            val jag = sin(t * 9f + b * 3.1f + k * 1.7f) * r * 0.075f * (0.4f + energy + lv)
            val nx = center.x + (dx * len * f + (-dz) * jag) * 1f
            val ny = center.y + (dy * len * f + dx * jag) * 1f
            val alpha = (1f - f * 0.5f) * (0.35f + 0.5f * energy)
            drawLine(tint2.copy(alpha = alpha * 0.30f), Offset(px, py), Offset(nx, ny), strokeWidth = 6f * density, cap = StrokeCap.Round)
            drawLine(Color.White.copy(alpha = alpha), Offset(px, py), Offset(nx, ny), strokeWidth = 1.6f * density, cap = StrokeCap.Round)
            px = nx
            py = ny
        }
        drawCircle(tint.copy(alpha = 0.7f), radius = 3.2f * density, center = Offset(px, py))
    }
}

// ── 6. Ringed planet ─────────────────────────────────────────────────────────

private fun DrawScope.saturn(
    shell: Array<FloatArray>, a: Float, t: Float, r: Float, center: Offset, energy: Float, tint: Color, tint2: Color,
) {
    val tilt = 0.55f
    val ct = cos(tilt); val st = sin(tilt)
    val ca = cos(a * 0.7f); val sa = sin(a * 0.7f)
    val planetR = r * 0.78f
    for (i in shell.indices) {
        val p = shell[i]
        val band = 0.5f + 0.5f * sin(p[1] * 7f)
        val color = lerp(tint, tint2, band)
        dot(p, ca, sa, ct, st, planetR, center, color, 0.55f + 0.4f * energy, 1.8f)
    }
    // Three rings of dots, circling at different speeds. Hidden behind the planet where they pass behind it.
    val radii = floatArrayOf(1.35f, 1.65f, 1.95f)
    val counts = intArrayOf(110, 140, 170)
    for (ring in 0..2) {
        val rr = r * radii[ring]
        val spin = a * (1.1f - ring * 0.25f) * 2f
        for (k in 0 until counts[ring]) {
            val ang = k / counts[ring].toFloat() * TWO_PI + spin
            val x = cos(ang) * rr
            val z = sin(ang) * rr
            val y2 = -z * st
            val z2 = z * ct
            val px = center.x + x
            val py = center.y + y2 * 0.9f
            val behind = z2 < 0f && (Offset(px, py) - center).getDistance() < planetR * 1.02f
            if (behind) continue
            val depth = (z2 / rr + 1f) / 2f
            drawCircle(
                tint2.copy(alpha = (0.25f + 0.65f * depth) * (0.5f + 0.5f * energy)),
                radius = (1.0f + 1.0f * depth) * density,
                center = Offset(px, py),
            )
        }
    }
    core(center, planetR, energy * 0.6f, tint)
}

// ── 7. Atom: three orbits, electrons circling a glowing nucleus ──────────────

private fun DrawScope.atom(
    a: Float, t: Float, r: Float, center: Offset, energy: Float, lv: Float, tint: Color, tint2: Color,
) {
    val spin = cos(a); val spinS = sin(a)
    for (k in 0 until 3) {
        val rotZ = k * (PI.toFloat() / 3f)
        val cz = cos(rotZ); val sz = sin(rotZ)
        val tiltX = 1.15f
        val cx2 = cos(tiltX); val sx2 = sin(tiltX)
        var prev = Offset.Unspecified
        val steps = 72
        for (s in 0..steps) {
            val e = orbitPoint(s / steps.toFloat() * TWO_PI, cz, sz, cx2, sx2, spin, spinS)
            val pos = Offset(center.x + e[0] * r * 1.45f * (2.6f / (2.6f - e[2])), center.y + e[1] * r * 1.45f * (2.6f / (2.6f - e[2])))
            if (prev != Offset.Unspecified) drawLine(tint.copy(alpha = 0.30f + 0.2f * energy), prev, pos, strokeWidth = 1.4f * density)
            prev = pos
        }
        val ang = t * (1.7f + k * 0.35f) * (0.6f + energy) + k * 2.1f
        val e = orbitPoint(ang, cz, sz, cx2, sx2, spin, spinS)
        val persp = 2.6f / (2.6f - e[2])
        val pos = Offset(center.x + e[0] * r * 1.45f * persp, center.y + e[1] * r * 1.45f * persp)
        drawCircle(tint2.copy(alpha = 0.35f), radius = 9f * density * persp, center = pos)
        drawCircle(Color.White.copy(alpha = 0.95f), radius = 3.2f * density * persp, center = pos)
    }
    // Nucleus
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.8f), tint.copy(alpha = 0.55f), Color.Transparent),
            center = center,
            radius = r * (0.32f + 0.12f * lv),
        ),
        radius = r * (0.32f + 0.12f * lv),
        center = center,
    )
    for (i in 0 until 6) {
        val ang = i * 1.05f + t * 0.8f
        val rr = r * 0.09f
        drawCircle(tint2.copy(alpha = 0.9f), radius = r * 0.055f, center = Offset(center.x + cos(ang) * rr, center.y + sin(ang * 1.3f) * rr))
    }
}

/** A point on an ellipse, then turned in 3D. Returns x, y, z (z toward the viewer). */
private fun orbitPoint(ang: Float, cz: Float, sz: Float, cx: Float, sx: Float, cy: Float, sy: Float): FloatArray {
    val x0 = cos(ang)
    val y0 = sin(ang) * 0.42f
    val z0 = 0f
    val x1 = x0 * cz - y0 * sz
    val y1 = x0 * sz + y0 * cz
    val y2 = y1 * cx - z0 * sx
    val z2 = y1 * sx + z0 * cx
    val x3 = x1 * cy + z2 * sy
    val z3 = -x1 * sy + z2 * cy
    return floatArrayOf(x3, y2, z3)
}

// ── 8. Voice rings: bars around a circle and ripples that spread out ─────────

private fun DrawScope.ripple(
    t: Float, r: Float, center: Offset, energy: Float, lv: Float, tint: Color, tint2: Color,
) {
    val bars = 72
    val inner = r * 0.82f
    for (i in 0 until bars) {
        val ang = i / bars.toFloat() * TWO_PI
        val wave = 0.5f + 0.5f * sin(t * 4.5f + i * 0.55f)
        val spike = abs(sin(i * 0.45f + t * 7f))
        val len = r * (0.06f + 0.22f * energy * wave + 0.50f * lv * spike)
        val c = cos(ang); val s = sin(ang)
        drawLine(
            color = lerp(tint, tint2, i / bars.toFloat()).copy(alpha = 0.55f + 0.45f * wave),
            start = Offset(center.x + c * inner, center.y + s * inner),
            end = Offset(center.x + c * (inner + len), center.y + s * (inner + len)),
            strokeWidth = 3.2f * density,
            cap = StrokeCap.Round,
        )
    }
    for (k in 0 until 3) {
        val phase = (t * 0.45f + k / 3f) % 1f
        drawCircle(
            tint.copy(alpha = (1f - phase) * 0.35f * (0.4f + energy)),
            radius = r * (0.78f + 0.9f * phase),
            center = center,
            style = Stroke(width = 2f * density),
        )
    }
    drawCircle(
        brush = Brush.radialGradient(
            listOf(tint.copy(alpha = 0.55f), tint.copy(alpha = 0.10f), Color.Transparent),
            center = center,
            radius = r * (0.72f + 0.12f * lv),
        ),
        radius = r * (0.72f + 0.12f * lv),
        center = center,
    )
}
