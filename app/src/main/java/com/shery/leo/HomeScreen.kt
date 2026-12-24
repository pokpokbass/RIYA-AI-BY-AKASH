package com.shery.leo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun RoundIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(15.dp)
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(shape)
            .background(Pal.surface.copy(alpha = 0.78f))
            .border(1.dp, Pal.outline, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Pal.text, modifier = Modifier.size(22.dp))
    }
}

/** A feature on the Home screen: an icon, a name and one line about it. */
@Composable
private fun FeatureCard(icon: ImageVector, title: String, hint: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .width(104.dp)
            .height(104.dp)
            .clip(shape)
            .background(Pal.surface.copy(alpha = 0.92f))
            .border(1.dp, Pal.outline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        IconBadge(icon)
        Text(title, style = MaterialTheme.typography.labelLarge, color = Pal.text, maxLines = 1)
        Text(hint, style = MaterialTheme.typography.labelSmall, color = Pal.textMuted, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 12.sp)
    }
}

/** The dotted line under the call button; the three taller marks follow the voice during a call. */
@Composable
private fun Waveform(ui: LeoUi, modifier: Modifier = Modifier) {
    val color = Pal.accentSoft
    Canvas(modifier = modifier.height(20.dp)) {
        val dots = 31
        val gap = size.width / (dots - 1)
        val mid = size.height / 2f
        val boost = 0.6f + ui.level.coerceIn(0f, 1f)
        for (i in 0 until dots) {
            val tall = i == 5 || i == 15 || i == 25
            if (tall) {
                val half = size.height / 2f * (if (ui.callSince != 0L) boost.coerceAtMost(1f) else 1f)
                drawLine(color, Offset(i * gap, mid - half), Offset(i * gap, mid + half), strokeWidth = 3.dp.toPx())
            } else {
                drawCircle(color.copy(alpha = 0.55f), 1.6.dp.toPx(), Offset(i * gap, mid))
            }
        }
    }
}

/**
 * The Home screen: the chosen picture across the top, the call button, a box to type in, and the features.
 * With the picture switched off the animated globe takes its place.
 */
@Composable
fun HomeScreen(
    ui: LeoUi,
    name: String,
    onOrb: () -> Unit,
    onAsk: (String) -> Unit,
    onOpen: (Screen) -> Unit,
    onMic: () -> Unit,
) {
    val prefs = LeoRuntime.prefs
    var text by remember { mutableStateOf("") }
    val character = remember { if (prefs.characterOn) CharacterStore.selected(prefs) else null }
    val inCall = ui.callSince != 0L
    // Changes once per second, so the call timer redraws once per second and not on every frame.
    val clock = rememberClock()
    val secondTick by remember { derivedStateOf { clock.floatValue.toInt() } }
    val callText = remember(secondTick, ui.callSince) {
        if (ui.callSince == 0L) {
            null
        } else {
            val s = ((android.os.SystemClock.elapsedRealtime() - ui.callSince) / 1000).coerceAtLeast(0)
            "In call " + String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60)
        }
    }
    val tint = if (inCall) orbTint(ui.phase) else Pal.accent
    val title = AppInfo.APP_NAME.substringBefore(" BY ")
    val tagline = if (AppInfo.APP_NAME.contains(" BY ")) "BY " + AppInfo.APP_NAME.substringAfter(" BY ") else ""

    Box(modifier = Modifier.fillMaxSize()) {
        if (character != null) {
            val heroHeight = Modifier.fillMaxWidth().fillMaxHeight(0.62f).align(Alignment.TopCenter)
            HeroImage(character, heroHeight)
            // Soft edges: dark at the top for the title, fading into the background at the bottom.
            Box(
                modifier = heroHeight.background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.38f),
                        0.22f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1f to Pal.bg,
                    ),
                ),
            )
            Text(
                "Hi,\nI'm $name \u2665",
                fontFamily = FontFamily.Cursive,
                fontSize = 27.sp,
                lineHeight = 30.sp,
                color = Color.White.copy(alpha = 0.95f),
                modifier = Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = 150.dp).rotate(-8f),
            )
            Text(
                "Always\nhere\nfor you \u2665",
                fontFamily = FontFamily.Cursive,
                fontSize = 24.sp,
                lineHeight = 27.sp,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 22.dp, top = 112.dp).rotate(7f),
            )
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header
            Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(Icons.Rounded.Menu, "Contact support") { onOpen(Screen.SUPPORT) }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        title,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 9.sp,
                        color = Pal.text,
                    )
                    if (tagline.isNotEmpty()) {
                        Text(tagline, style = MaterialTheme.typography.labelSmall, letterSpacing = 5.sp, color = Pal.textMuted)
                    }
                }
                RoundIconButton(Icons.Rounded.Settings, "Settings") { onOpen(Screen.SETTINGS) }
            }

            if (character == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOrb),
                    contentAlignment = Alignment.Center,
                ) {
                    Orb(phase = ui.phase, level = ui.level, style = UiState.globe, modifier = Modifier.fillMaxSize())
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            // The call button: a mic ring; during a call the animated globe inside it shows what is happening.
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .drawBehind {
                        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.38f), Color.Transparent), radius = size.minDimension * 0.82f))
                        drawCircle(
                            Brush.sweepGradient(listOf(tint, Pal.accent2, Pal.accentSoft, tint)),
                            radius = size.minDimension / 2f - 4.dp.toPx(),
                            style = Stroke(width = 6.dp.toPx()),
                        )
                    }
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(Pal.bg.copy(alpha = 0.9f))
                    .clickable { if (inCall) onOrb() else onMic() },
                contentAlignment = Alignment.Center,
            ) {
                if (inCall && character != null) {
                    Orb(phase = ui.phase, level = ui.level, style = UiState.globe, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Rounded.Mic, contentDescription = "Start a call", tint = Pal.accentSoft, modifier = Modifier.size(44.dp))
                }
            }
            Text(
                callText ?: if (ui.phase == Phase.IDLE) "Tap to Talk" else phaseLabel(ui.phase),
                fontSize = 21.sp,
                fontWeight = FontWeight.Medium,
                color = Pal.text,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (callText != null) {
                Text(phaseLabel(ui.phase), style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
            }
            Waveform(ui, Modifier.fillMaxWidth(0.62f).padding(top = 6.dp))
            ui.status?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            }

            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ui.error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Pal.error, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                ui.lines.takeLast(2).forEach { line ->
                    Text(
                        (if (line.fromUser) "You: " else "$name: ") + line.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (line.fromUser) Pal.textMuted else Pal.text,
                        maxLines = 2,
                    )
                }
            }

            // Ask box
            val askShape = RoundedCornerShape(28.dp)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Ask me anything...", color = Pal.textMuted) },
                leadingIcon = {
                    Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(Pal.surface2), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Pal.accentSoft, modifier = Modifier.size(18.dp))
                    }
                },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val t = text.trim()
                            if (t.isNotEmpty()) {
                                text = ""
                                onAsk(t)
                            }
                        },
                        modifier = Modifier.padding(end = 6.dp).size(42.dp).clip(RoundedCornerShape(14.dp)).background(AccentBrush),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = Color.White)
                    }
                },
                singleLine = true,
                shape = askShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Pal.surface,
                    unfocusedContainerColor = Pal.surface,
                    focusedBorderColor = Pal.accent,
                    unfocusedBorderColor = Pal.outline,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            // Features: slide sideways to see them all.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FeatureCard(Icons.Rounded.Chat, "Chat", "Instant answers") { onOpen(Screen.CHAT) }
                FeatureCard(Icons.Rounded.Image, "Create Image", "Words into pictures") { onOpen(Screen.IMAGE) }
                FeatureCard(Icons.Rounded.Edit, "Write", "Notes, code, content") { onOpen(Screen.WRITE) }
                FeatureCard(Icons.Rounded.Language, "Website", "Build a page") { onOpen(Screen.WEBSITE) }
                if (HandTracker.supported) FeatureCard(Icons.Rounded.PanTool, "Vision", "Use your hand") { onOpen(Screen.VISION) }
                FeatureCard(Icons.Rounded.Dashboard, "Dashboard", "Time and status") { onOpen(Screen.DASHBOARD) }
                FeatureCard(Icons.Rounded.Terminal, "Activity", "What I am doing") { onOpen(Screen.TERMINAL) }
                FeatureCard(Icons.Rounded.Psychology, "Memory", "What I remember") { onOpen(Screen.MEMORY) }
            }
        }
    }
}
