package com.shery.leo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What RIYA remembers: facts you asked her to keep and short notes about earlier calls and chats. */
@Composable
fun MemoryScreen(onBack: () -> Unit, onExport: (String, String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var newFact by remember { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmAll by remember { mutableStateOf(false) }
    val items = remember(query, version) { if (query.isBlank()) MemoryStore.all() else MemoryStore.search(query, 100) }
    val day = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val shape = RoundedCornerShape(14.dp)

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("Memory", onBack)
        Text(
            "Facts you asked RIYA to remember, and short notes about earlier calls and chats. The text is locked on this phone. " +
                "Say \\"remember that...\\" or \\"forget...\\" to change it.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newFact,
                onValueChange = { newFact = it },
                label = { Text("Add a fact") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            LeoOutlinedButton(onClick = {
                val refused = MemoryStore.refuses(newFact)
                if (newFact.isNotBlank() && refused == null) {
                    MemoryStore.addFact(newFact)
                    newFact = ""
                    version++
                }
                message = refused
            }) { Text("Add") }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Pal.error) }
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LeoOutlinedButton(onClick = { onExport("leo-memory.txt", MemoryStore.exportText()) }, modifier = Modifier.weight(1f)) { Text("Export") }
            LeoOutlinedButton(
                onClick = {
                    if (confirmAll) {
                        MemoryStore.deleteAll()
                        confirmAll = false
                        version++
                    } else {
                        confirmAll = true
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text(if (confirmAll) "Tap again to delete all" else "Delete all") }
        }
        if (items.isEmpty()) {
            Text("Nothing saved yet.", style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.id }) { item ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(shape).background(Pal.surface).padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            (if (item.kind == MemoryStore.SUMMARY) "Note" else "Fact") + "  -  " + day.format(Date(item.time)),
                            style = MaterialTheme.typography.labelSmall,
                            color = Pal.textMuted,
                        )
                        Text(item.text, style = MaterialTheme.typography.bodyMedium, color = Pal.text)
                    }
                    IconButton(onClick = {
                        MemoryStore.delete(item.id)
                        version++
                    }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Pal.textMuted) }
                }
            }
        }
    }
}
