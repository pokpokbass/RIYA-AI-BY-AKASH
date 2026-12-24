package com.shery.leo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The activity log: what RIYA is doing, live. Filter by kind, clear it, or save it as a text file. */
@Composable
fun TerminalScreen(onBack: () -> Unit, onExport: (String, String) -> Unit) {
    var filter by remember { mutableStateOf(setOf<LogCat>()) } // empty = everything
    val shown = ActivityLog.lines.toList().filter { filter.isEmpty() || it.cat in filter }
    val state = rememberLazyListState()
    val clock = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    LaunchedEffect(shown.size) {
        if (shown.isNotEmpty()) state.scrollToItem(shown.size - 1)
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("Activity log", onBack)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("All", filter.isEmpty()) { filter = emptySet() }
            LogCat.values().forEach { c ->
                Chip(c.label, c in filter) { filter = if (c in filter) filter - c else filter + c }
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LeoOutlinedButton(onClick = { ActivityLog.clear() }, modifier = Modifier.weight(1f)) { Text("Clear") }
            LeoOutlinedButton(
                onClick = { onExport("leo-activity-log.txt", ActivityLog.asText(filter.ifEmpty { null })) },
                modifier = Modifier.weight(1f),
            ) { Text("Export") }
        }
        if (shown.isEmpty()) {
            Text("Nothing yet. Calls, chats and phone actions show up here.", style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
        }
        LazyColumn(state = state, modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(shown) { line ->
                Text(
                    clock.format(Date(line.time)) + "  " + line.cat.label + "  " + line.text,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = when (line.cat) {
                        LogCat.ERROR -> Pal.error
                        LogCat.TOOL -> Pal.accent
                        LogCat.CALL -> Pal.text
                        else -> Pal.textMuted
                    },
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = if (on) Pal.onAccent else Pal.text,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(if (on) Pal.accent else androidx.compose.ui.graphics.Color.Transparent)
            .border(1.dp, if (on) Pal.accent else Pal.outline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}
