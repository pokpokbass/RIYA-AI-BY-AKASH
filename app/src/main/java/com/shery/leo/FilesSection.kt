package com.shery.leo

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Settings > Phone control > Files and WhatsApp. Every control here saves at once. */
@Composable
fun FilesSection(prefs: Prefs, tick: Int) {
    val ctx = LocalContext.current
    val ok = remember(tick) { FileTools(ctx).hasAccess() }
    var confirm by remember { mutableStateOf(prefs.confirmFileSend) }
    Section(
        "Files and WhatsApp",
        "RIYA can find a file you name and send it on WhatsApp. She opens WhatsApp's share screen, picks the contact " +
            "by tapping the screen, and sends. WhatsApp updates can change what she sees, so tell her if something looks wrong.",
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("All files access", style = MaterialTheme.typography.titleMedium, color = Pal.text)
                Text(
                    if (ok) "On: RIYA can look for files by name." else "Off: needed to find files on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ok) Pal.success else Pal.textMuted,
                )
            }
            if (!ok) {
                LeoOutlinedButton(onClick = {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + ctx.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        ctx.startActivity(intent)
                    } catch (_: Exception) {
                        ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) { Text("Allow") }
            }
        }
        SwitchRow(
            "Ask before sending a file",
            "RIYA tells you which file goes to whom and waits for your yes before she presses Send.",
            confirm,
        ) {
            confirm = it
            prefs.confirmFileSend = it
        }
        Text(
            "Sending files also needs RIYA's Accessibility service. She never reads password fields.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
        )
    }
}
