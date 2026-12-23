package com.shery.leo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The active theme's colours. Reading any of these inside a composable updates it when the theme changes. */
object Pal {
    var def: ThemeDef by mutableStateOf(THEMES[0])
        private set

    fun apply(d: ThemeDef) {
        def = d
    }

    val dark: Boolean get() = def.dark
    val bg: Color get() = def.bg
    val bgTop: Color get() = def.bgTop
    val surface: Color get() = def.surface
    val surface2: Color get() = def.surface2
    val outline: Color get() = def.outline
    val text: Color get() = def.text
    val textMuted: Color get() = def.textMuted
    val accent: Color get() = def.accent
    val accentSoft: Color get() = def.accentSoft
    val accent2: Color get() = def.accent2
    val violet: Color get() = def.accent2
    val onAccent: Color get() = def.onAccent
    val listening: Color get() = def.listening
    val thinking: Color get() = def.thinking
    val speaking: Color get() = def.speaking
    val success: Color get() = def.listening
    val error: Color get() = if (def.dark) Color(0xFFF87171) else Color(0xFFDC2626)
}

/** Kept under the old names so existing drawing code keeps working. */
val LeoCyan: Color get() = Pal.accent
val CardBg: Color get() = Pal.surface
val CardBorder: Color get() = Pal.outline

val AccentBrush: Brush
    get() = Brush.horizontalGradient(listOf(Pal.accent, Pal.accent2))

private val LeoTypography = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, letterSpacing = 0.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.5.sp),
)

private val LeoShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun LeoTheme(content: @Composable () -> Unit) {
    val scheme = if (Pal.dark) {
        darkColorScheme(
            primary = Pal.accent,
            onPrimary = Pal.onAccent,
            secondary = Pal.accent2,
            background = Pal.bg,
            onBackground = Pal.text,
            surface = Pal.surface,
            onSurface = Pal.text,
            surfaceVariant = Pal.surface2,
            onSurfaceVariant = Pal.textMuted,
            outline = Pal.outline,
            outlineVariant = Pal.outline,
            error = Pal.error,
            surfaceContainerHigh = Pal.surface,
            surfaceContainerHighest = Pal.surface2,
        )
    } else {
        lightColorScheme(
            primary = Pal.accent,
            onPrimary = Pal.onAccent,
            secondary = Pal.accent2,
            background = Pal.bg,
            onBackground = Pal.text,
            surface = Pal.surface,
            onSurface = Pal.text,
            surfaceVariant = Pal.surface2,
            onSurfaceVariant = Pal.textMuted,
            outline = Pal.outline,
            outlineVariant = Pal.outline,
            error = Pal.error,
            surfaceContainerHigh = Pal.surface,
            surfaceContainerHighest = Pal.surface2,
        )
    }
    MaterialTheme(colorScheme = scheme, typography = LeoTypography, shapes = LeoShapes, content = content)
}

/** Main action: solid accent, rounded, 48 dp tall. */
@Composable
fun LeoButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Pal.accent,
            contentColor = Pal.onAccent,
            disabledContainerColor = Pal.surface2,
            disabledContentColor = Pal.textMuted,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        content = content,
    )
}

/** Secondary action: transparent with a quiet outline. */
@Composable
fun LeoOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 44.dp),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Pal.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Pal.text),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        content = content,
    )
}

/** A round icon on a soft tinted background. */
@Composable
fun IconBadge(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = Pal.accentSoft, size: Int = 40) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.52f).dp))
    }
}

/** A titled group of settings or steps. */
@Composable
fun Section(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Pal.accentSoft)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted, modifier = Modifier.padding(top = 2.dp))
        }
        Column(
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Pal.surface)
                .padding(16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}
