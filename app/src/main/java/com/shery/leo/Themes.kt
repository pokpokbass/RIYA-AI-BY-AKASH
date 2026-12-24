package com.shery.leo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The extra background drawn behind the screens. */
enum class BgEffect { NONE, GLOW, GRID, MATRIX, STARS }

class ThemeDef(
    val id: String,
    val name: String,
    val dark: Boolean,
    /** Allowed in the Play Store "Lite" edition (calm and professional). */
    val lite: Boolean,
    val effect: BgEffect,
    val bg: Color,
    val bgTop: Color,
    val surface: Color,
    val surface2: Color,
    val outline: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val accent2: Color,
    val onAccent: Color,
    val listening: Color,
    val thinking: Color,
    val speaking: Color,
)

private fun c(v: Long) = Color(0xFF000000L or v)

private fun theme(
    id: String, name: String, dark: Boolean, lite: Boolean, effect: BgEffect,
    bg: Long, top: Long, surface: Long, surface2: Long, outline: Long, text: Long, muted: Long,
    accent: Long, soft: Long, accent2: Long, onAccent: Long, listen: Long, think: Long, speak: Long,
) = ThemeDef(
    id, name, dark, lite, effect, c(bg), c(top), c(surface), c(surface2), c(outline), c(text), c(muted),
    c(accent), c(soft), c(accent2), c(onAccent), c(listen), c(think), c(speak),
)

/** 36 themes. Listening, thinking and speaking each get their own colour in every theme. */
val THEMES: List<ThemeDef> = listOf(
    // Professional (also in the Play Store edition)
    theme("violet_pro", "Violet Pro", true, true, BgEffect.GLOW, 0x090717, 0x130B2E, 0x120E26, 0x1B1538, 0x2E2358, 0xF3F0FF, 0x9E97C4, 0x8B5CF6, 0xB79DFF, 0xD946EF, 0xFFFFFF, 0x34D399, 0xFBBF24, 0xA78BFA),
    theme("ocean_pro", "Ocean Pro", true, true, BgEffect.GLOW, 0x06101C, 0x0B1E36, 0x0C1828, 0x13243B, 0x213A5A, 0xEAF3FF, 0x8FA6C4, 0x3B82F6, 0x7FB0FF, 0x06B6D4, 0xFFFFFF, 0x34D399, 0xFBBF24, 0x3B82F6),
    theme("emerald_pro", "Emerald Pro", true, true, BgEffect.GLOW, 0x04120E, 0x0A2219, 0x0A1A15, 0x112A21, 0x1D4033, 0xE8FFF5, 0x8DB8A8, 0x10B981, 0x6EE7B7, 0x14B8A6, 0x03140E, 0x22D3EE, 0xFBBF24, 0x10B981),
    theme("rose_pro", "Rose Pro", true, true, BgEffect.GLOW, 0x14070E, 0x2A0F1C, 0x1C0C15, 0x2A1421, 0x4A2438, 0xFFEEF5, 0xC9A0B4, 0xEC4899, 0xF9A8D4, 0xF97316, 0xFFFFFF, 0x34D399, 0xFCD34D, 0xEC4899),
    theme("pearl_pro", "Pearl Pro", false, true, BgEffect.NONE, 0xF5F3FF, 0xFFFFFF, 0xFFFFFF, 0xEDE9FE, 0xDDD6FE, 0x1E1B4B, 0x6B6890, 0x7C3AED, 0xA78BFA, 0xDB2777, 0xFFFFFF, 0x16A34A, 0xD97706, 0x7C3AED),
    theme("midnight_gold", "Midnight Gold", true, true, BgEffect.GLOW, 0x0A0907, 0x17130A, 0x14110A, 0x1F1A0F, 0x3A3118, 0xFBF6E8, 0xB8AD8E, 0xD4A63A, 0xF0CF7A, 0xF59E0B, 0x1A1204, 0x34D399, 0xFBBF24, 0xD4A63A),
    theme("royal_indigo", "Royal Indigo", true, true, BgEffect.GLOW, 0x070A1F, 0x101A4A, 0x0D1233, 0x161D4D, 0x2A3580, 0xECEFFF, 0x9AA3D8, 0x6366F1, 0xA5B4FC, 0x22D3EE, 0xFFFFFF, 0x34D399, 0xFBBF24, 0x6366F1),
    theme("carbon_red", "Carbon Red", true, true, BgEffect.GLOW, 0x0B0B0D, 0x1A0D10, 0x141416, 0x1E1E22, 0x35252A, 0xF5F5F7, 0xA3A3AD, 0xEF4444, 0xFCA5A5, 0xF97316, 0xFFFFFF, 0x34D399, 0xFBBF24, 0xEF4444),
    theme("cyber_mint", "Cyber Mint", true, true, BgEffect.GLOW, 0x04100F, 0x082B2A, 0x08201F, 0x0E3130, 0x17504D, 0xE6FFFB, 0x86B9B3, 0x2DD4BF, 0x99F6E4, 0x8B5CF6, 0x021412, 0x22D3EE, 0xFBBF24, 0x2DD4BF),
    theme("sunset_coral", "Sunset Coral", true, true, BgEffect.GLOW, 0x160A0C, 0x331418, 0x22100F, 0x331A18, 0x5C2E2A, 0xFFF1EC, 0xD0A59C, 0xFB7185, 0xFDA4AF, 0xFBBF24, 0x1F0709, 0x34D399, 0xFBBF24, 0xFB7185),
    theme("aurora_glass", "Aurora Glass", true, true, BgEffect.GLOW, 0x060B1A, 0x0B2A3A, 0x0A1626, 0x112338, 0x1F4A63, 0xE8FBFF, 0x8FB7C9, 0x38BDF8, 0x7DD3FC, 0xA78BFA, 0x04121C, 0x34D399, 0xFBBF24, 0x38BDF8),
    theme("graphite_pro", "Graphite Pro", true, true, BgEffect.NONE, 0x0E0F12, 0x17181D, 0x16171B, 0x1F2026, 0x30323A, 0xF1F2F4, 0x9A9DA8, 0x94A3B8, 0xCBD5E1, 0x60A5FA, 0x0B0C0F, 0x34D399, 0xFBBF24, 0x94A3B8),
    theme("ice_pro", "Ice Pro", false, true, BgEffect.NONE, 0xF1F6FF, 0xFFFFFF, 0xFFFFFF, 0xE6EFFD, 0xCFDDF5, 0x0F1B33, 0x5E6E8C, 0x2563EB, 0x60A5FA, 0x06B6D4, 0xFFFFFF, 0x16A34A, 0xD97706, 0x2563EB),
    theme("sand_pro", "Sand Pro", false, true, BgEffect.NONE, 0xFAF6EF, 0xFFFFFF, 0xFFFFFF, 0xF2EADB, 0xE3D7BF, 0x2B2418, 0x7A6E58, 0xB45309, 0xD97706, 0xC2410C, 0xFFFFFF, 0x16A34A, 0xD97706, 0xB45309),
    theme("mint_pro", "Mint Pro", false, true, BgEffect.NONE, 0xF0FBF6, 0xFFFFFF, 0xFFFFFF, 0xDDF4E9, 0xBFE6D2, 0x0C2A1F, 0x4F7A66, 0x059669, 0x34D399, 0x0EA5E9, 0xFFFFFF, 0x16A34A, 0xD97706, 0x059669),
    // Calm and professional (also in the Play Store edition)
    theme("midnight", "Midnight Blue", true, true, BgEffect.GLOW, 0x0A0E14, 0x111A2B, 0x121826, 0x182136, 0x263149, 0xE8ECF4, 0x93A0B8, 0x5B8DEF, 0x8CB0FF, 0x8B7CF6, 0x06101F, 0x34D399, 0xF5B942, 0x5B8DEF),
    theme("graphite", "Graphite", true, true, BgEffect.NONE, 0x0D0F12, 0x16191E, 0x15181D, 0x1D2229, 0x2C333D, 0xE6E8EB, 0x8E97A3, 0x2DD4BF, 0x7EE7D8, 0x60A5FA, 0x04201C, 0x34D399, 0xF5B942, 0x2DD4BF),
    theme("snow", "Snow", false, true, BgEffect.NONE, 0xF5F7FB, 0xFFFFFF, 0xFFFFFF, 0xEDF1F8, 0xD5DCE8, 0x111827, 0x5B6577, 0x2563EB, 0x5B8DEF, 0x7C3AED, 0xFFFFFF, 0x16A34A, 0xD97706, 0x2563EB),
    theme("cloud", "Cloud", false, true, BgEffect.NONE, 0xEEF3F8, 0xF8FBFE, 0xFFFFFF, 0xE6EDF5, 0xCFD9E6, 0x0F1B2D, 0x56667C, 0x0284C7, 0x38BDF8, 0x6366F1, 0xFFFFFF, 0x059669, 0xD97706, 0x0284C7),
    theme("sage", "Sage", false, true, BgEffect.NONE, 0xF2F6F3, 0xFBFDFB, 0xFFFFFF, 0xE7EFE9, 0xCBD9CE, 0x142016, 0x55665A, 0x15803D, 0x4ADE80, 0x0F766E, 0xFFFFFF, 0x15803D, 0xB45309, 0x0F766E),
    theme("sand", "Sand", false, true, BgEffect.NONE, 0xFAF7F2, 0xFFFFFF, 0xFFFFFF, 0xF1ECE3, 0xDDD3C3, 0x2A2118, 0x6F6252, 0xB45309, 0xF59E0B, 0x9A3412, 0xFFFFFF, 0x15803D, 0xB45309, 0x9A3412),
    theme("lavender", "Lavender", false, true, BgEffect.NONE, 0xF6F4FB, 0xFFFFFF, 0xFFFFFF, 0xEEEAF8, 0xD9D2EE, 0x1B1530, 0x5E557A, 0x7C3AED, 0xA78BFA, 0xDB2777, 0xFFFFFF, 0x16A34A, 0xD97706, 0x7C3AED),
    // Premium and bold (website / APK edition only)
    theme("dark_red", "Dark Red", true, false, BgEffect.GLOW, 0x0B0506, 0x1A0A0D, 0x170A0D, 0x231016, 0x3A1A22, 0xF5E9EA, 0xB79A9E, 0xE11D48, 0xFB7185, 0xF97316, 0xFFFFFF, 0x34D399, 0xFBBF24, 0xE11D48),
    theme("blood_moon", "Blood Moon", true, false, BgEffect.STARS, 0x070000, 0x160303, 0x120405, 0x1E0809, 0x3B1214, 0xFFE8E8, 0xC18F8F, 0xFF2A2A, 0xFF7A7A, 0x8B0000, 0x1A0000, 0x22D3EE, 0xFFB020, 0xFF2A2A),
    theme("hacker_green", "Hacker Green", true, false, BgEffect.MATRIX, 0x010802, 0x03140A, 0x04120A, 0x071D10, 0x0F3A1E, 0xB7F7C5, 0x5FAE78, 0x22FF66, 0x7CFFA6, 0x00D1B2, 0x00200A, 0x22D3EE, 0xFBBF24, 0x22FF66),
    theme("matrix", "Matrix", true, false, BgEffect.MATRIX, 0x000000, 0x000A03, 0x03110A, 0x06200F, 0x0B3A1B, 0x9CFFB4, 0x4FA06A, 0x00FF41, 0x6BFF8F, 0x00B36B, 0x001A08, 0x38BDF8, 0xFDE047, 0x00FF41),
    theme("cyber_neon", "Cyber Neon", true, false, BgEffect.GRID, 0x07041A, 0x120A33, 0x0E0A26, 0x17103A, 0x2D2060, 0xEAF6FF, 0x9A9CC8, 0x00F0FF, 0x7DF9FF, 0xFF2BD6, 0x00131A, 0x39FF88, 0xFFD60A, 0x00F0FF),
    theme("synthwave", "Synthwave", true, false, BgEffect.GRID, 0x120A24, 0x2A0F45, 0x1A0F33, 0x261548, 0x432A73, 0xFFEAF8, 0xC3A6D9, 0xFF3CAC, 0xFF8AD0, 0x2B86C5, 0x210017, 0x3DFFB5, 0xFFC93C, 0xFF3CAC),
    theme("gold_black", "Gold Black", true, false, BgEffect.GLOW, 0x090705, 0x17120A, 0x130F09, 0x1E170D, 0x3A2E18, 0xF7EBD0, 0xB5A27C, 0xF5C451, 0xFFE08A, 0xB8860B, 0x1F1400, 0x34D399, 0xFB923C, 0xF5C451),
    theme("ice_blue", "Ice Blue", true, false, BgEffect.STARS, 0x040A12, 0x0A1626, 0x0A1422, 0x0F1F33, 0x1C3552, 0xE6F6FF, 0x8FB4CC, 0x7DD3FC, 0xBAE6FD, 0x38BDF8, 0x03121C, 0x34D399, 0xFBBF24, 0x7DD3FC),
    theme("aurora", "Aurora", true, false, BgEffect.GLOW, 0x03100E, 0x08241F, 0x071814, 0x0C2620, 0x164038, 0xE3FFF6, 0x86B8A8, 0x34D399, 0x86EFAC, 0x60A5FA, 0x02150E, 0x22D3EE, 0xFBBF24, 0x34D399),
    theme("sunset", "Sunset", true, false, BgEffect.GLOW, 0x120709, 0x2A0E10, 0x1B0C0E, 0x2A1214, 0x4A2224, 0xFFEFE6, 0xC9A08C, 0xFB923C, 0xFDBA74, 0xF43F5E, 0x240D00, 0x34D399, 0xFDE047, 0xFB923C),
    theme("royal_purple", "Royal Purple", true, false, BgEffect.STARS, 0x0A0613, 0x1A0F33, 0x120B22, 0x1C1236, 0x33215E, 0xF1EAFF, 0xA99BD0, 0xA78BFA, 0xC4B5FD, 0xEC4899, 0x12062B, 0x34D399, 0xFBBF24, 0xA78BFA),
    theme("carbon", "Carbon", true, false, BgEffect.NONE, 0x080808, 0x141414, 0x111111, 0x1A1A1A, 0x2A2A2A, 0xF2F2F2, 0x9A9A9A, 0xE5E7EB, 0xFFFFFF, 0x9CA3AF, 0x111111, 0x86EFAC, 0xFCD34D, 0xE5E7EB),
    theme("rose_gold", "Rose Gold", true, false, BgEffect.GLOW, 0x110A0C, 0x241218, 0x1A0F13, 0x26161C, 0x45262E, 0xFFEEF1, 0xC9A3AB, 0xF4B6C2, 0xFAD1D9, 0xD4A373, 0x2A0E15, 0x86EFAC, 0xFCD34D, 0xF4B6C2),
    theme("toxic", "Toxic", true, false, BgEffect.MATRIX, 0x050802, 0x0C1404, 0x0A1004, 0x121C06, 0x2A3D0C, 0xE4FFB0, 0x93B25A, 0xB6FF00, 0xD9FF70, 0x00FFA3, 0x121A00, 0x22D3EE, 0xFFD60A, 0xB6FF00),
)

/** The themes this edition offers (the Play Store edition only has the calm ones). */
fun availableThemes(): List<ThemeDef> = if (BuildConfig.FULL) THEMES else THEMES.filter { it.lite }

fun themeById(id: String): ThemeDef = availableThemes().firstOrNull { it.id == id } ?: availableThemes()[0]

/** Seconds, ticking every frame. Drives every animation, so none of them stutter when the state changes. */
@Composable
fun rememberClock(): FloatState {
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000.0).toFloat().coerceAtMost(0.1f)
                    clock.floatValue = (clock.floatValue + dt) % 1000f
                }
                last = now
            }
        }
    }
    return clock
}

/** A quiet animated backdrop that matches the theme. Kept faint so text stays easy to read. */
@Composable
fun ThemeBackground(def: ThemeDef, modifier: Modifier = Modifier) {
    when (def.effect) {
        BgEffect.NONE -> Unit
        BgEffect.GLOW -> Canvas(modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    listOf(def.accent.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.12f),
                    radius = size.width * 0.9f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    listOf(def.accent2.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(size.width * 0.95f, size.height * 0.95f),
                    radius = size.width * 0.8f,
                ),
            )
        }
        BgEffect.STARS -> {
            val clock = rememberClock()
            val stars = remember {
                val r = Random(11)
                Array(80) { floatArrayOf(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 1.6f, r.nextFloat() * 6.28f) }
            }
            Canvas(modifier.fillMaxSize()) {
                val t = clock.floatValue
                for (s in stars) {
                    val tw = 0.25f + 0.75f * (0.5f + 0.5f * sin(t * 1.6f + s[3]))
                    drawCircle(
                        color = def.accentSoft.copy(alpha = 0.55f * tw),
                        radius = s[2] * density,
                        center = Offset(s[0] * size.width, s[1] * size.height),
                    )
                }
            }
        }
        BgEffect.GRID -> {
            val clock = rememberClock()
            Canvas(modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val horizon = h * 0.62f
                val color = def.accent2
                // Horizontal lines that rush towards the viewer.
                for (i in 0 until 9) {
                    val k = ((i + clock.floatValue * 0.6f) % 9f) / 9f
                    val y = horizon + (h - horizon) * k * k
                    drawLine(color.copy(alpha = 0.05f + 0.22f * k), Offset(0f, y), Offset(w, y), strokeWidth = 1.2f * density)
                }
                // Vertical lines that fan out from the horizon.
                for (i in -8..8) {
                    val x = w * 0.5f + i * w * 0.16f
                    drawLine(
                        color.copy(alpha = 0.14f),
                        Offset(w * 0.5f + i * w * 0.02f, horizon),
                        Offset(x * 1.0f + i * w * 0.25f, h),
                        strokeWidth = 1f * density,
                    )
                }
                drawLine(def.accent.copy(alpha = 0.35f), Offset(0f, horizon), Offset(w, horizon), strokeWidth = 1.5f * density)
            }
        }
        BgEffect.MATRIX -> {
            val clock = rememberClock()
            val cols = remember {
                val r = Random(5)
                Array(24) { floatArrayOf(r.nextFloat(), 0.12f + r.nextFloat() * 0.3f, r.nextFloat()) }
            }
            Canvas(modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cell = 16f * density
                for (i in cols.indices) {
                    val col = cols[i]
                    val x = (i + 0.5f) / cols.size * w
                    val head = ((clock.floatValue * col[1] + col[2]) % 1.35f - 0.1f) * h
                    for (k in 0 until 14) {
                        val y = head - k * cell
                        if (y < -cell || y > h) continue
                        val a = (1f - k / 14f) * (if (k == 0) 0.55f else 0.22f)
                        drawLine(
                            def.accent.copy(alpha = a),
                            Offset(x, y),
                            Offset(x, y + cell * 0.55f),
                            strokeWidth = 2.2f * density,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
    }
}

/** The professional themes, shown first in Settings > Look. */
val PRO_THEME_IDS = listOf(
    "violet_pro", "ocean_pro", "emerald_pro", "rose_pro", "pearl_pro",
    "midnight_gold", "royal_indigo", "carbon_red", "cyber_mint", "sunset_coral",
    "aurora_glass", "graphite_pro", "ice_pro", "sand_pro", "mint_pro",
)
