package com.shery.leo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

enum class Screen { HOME, CHAT, HISTORY, WRITE, WEBSITE, IMAGE, VISION, DASHBOARD, TERMINAL, MEMORY, SUPPORT, SETTINGS, APPS, LOCK_APPS, CONTACTS, SECRETARY_LOG, INTRUDERS }

fun phaseLabel(phase: Phase): String = when (phase) {
    Phase.IDLE -> "Tap the mic to start a call"
    Phase.CONNECTING -> "Connecting..."
    Phase.LISTENING -> "Listening..."
    Phase.THINKING -> "Thinking..."
    Phase.SPEAKING -> "Speaking..."
}

fun phaseColor(phase: Phase): Color = when (phase) {
    Phase.IDLE -> Pal.textMuted
    Phase.CONNECTING -> Pal.accentSoft
    Phase.LISTENING -> Pal.listening
    Phase.THINKING -> Pal.thinking
    Phase.SPEAKING -> Pal.speaking
}

/** The colour of the globe and the screen-edge light for a state: green listens, amber thinks, blue speaks (per theme). */
fun orbTint(phase: Phase): Color = when (phase) {
    Phase.IDLE, Phase.CONNECTING -> Pal.accent
    Phase.LISTENING -> Pal.listening
    Phase.THINKING -> Pal.thinking
    Phase.SPEAKING -> Pal.speaking
}

@Composable
fun LeoCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Pal.surface)
            .border(1.dp, Pal.outline, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        content = content,
    )
}

/** Screen title with a back arrow. */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Pal.text)
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = Pal.text,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val tint = if (selected) Pal.accent else Pal.textMuted
    Column(
        modifier = modifier
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Home, Chat, [call button], History, Settings. [micActive] means a call is on. */
@Composable
fun BottomBar(
    current: Screen,
    micActive: Boolean,
    phase: Phase,
    level: Float,
    globe: GlobeStyle,
    onNav: (Screen) -> Unit,
    onMic: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(shape)
            .background(Pal.surface)
            .border(1.dp, Pal.outline, shape)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavItem(Icons.Rounded.Home, "Home", current == Screen.HOME, { onNav(Screen.HOME) }, Modifier.weight(1f))
        NavItem(Icons.Rounded.Chat, "Chat", current == Screen.CHAT, { onNav(Screen.CHAT) }, Modifier.weight(1f))
        // Idle: a call button. In a call: the same globe as on Home, small, with a hang-up badge.
        Box(
            modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .size(60.dp)
                .clip(CircleShape)
                .background(if (micActive) SolidColor(Pal.surface) else AccentBrush)
                .then(if (micActive) Modifier.border(2.dp, Pal.error, CircleShape) else Modifier)
                .clickable(onClick = onMic),
            contentAlignment = Alignment.Center,
        ) {
            if (micActive) {
                Orb(phase = phase, level = level, style = globe, modifier = Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Pal.error),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = "Hang up", tint = Color.White, modifier = Modifier.size(14.dp))
                }
            } else {
                Icon(Icons.Rounded.Call, contentDescription = "Start a call", tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }
        NavItem(Icons.Rounded.History, "History", current == Screen.HISTORY, { onNav(Screen.HISTORY) }, Modifier.weight(1f))
        NavItem(Icons.Rounded.Settings, "Settings", current == Screen.SETTINGS, { onNav(Screen.SETTINGS) }, Modifier.weight(1f))
    }
}
