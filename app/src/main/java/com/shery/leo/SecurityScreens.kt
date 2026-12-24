package com.shery.leo

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Pictures and notes from Guard mode. Locked with the phone's secure key, so only RIYA can open them. */
@Composable
fun IntruderLogScreen(onBack: () -> Unit) {
    val fmt = remember { SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("Intruder log", onBack) {
            if (IntruderStore.entries.isNotEmpty()) {
                LeoOutlinedButton(onClick = { IntruderStore.clear() }) { Text("Clear") }
            }
        }
        if (IntruderStore.entries.isEmpty()) {
            Text(
                "Nothing yet. If someone else uses the phone while Guard mode is on, the picture and what RIYA did show up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = Pal.textMuted,
            )
        }
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(IntruderStore.entries.toList()) { e ->
                LeoCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val bmp = remember(e.file) { IntruderStore.loadPhoto(e.file)?.asImageBitmap() }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.width(88.dp).height(110.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fmt.format(Date(e.time)), style = MaterialTheme.typography.titleMedium, color = Pal.text)
                            Text(e.note, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}
