package com.shery.leo

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class ContactItem(val name: String, val numbers: List<String>)

private fun loadContacts(ctx: android.content.Context): List<ContactItem> {
    val map = LinkedHashMap<String, MutableList<String>>()
    val cursor = ctx.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        ),
        null,
        null,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC",
    )
    cursor?.use {
        while (it.moveToNext()) {
            val name = it.getString(0)?.trim().orEmpty()
            val number = it.getString(1)?.trim().orEmpty()
            if (name.isEmpty() || number.isEmpty()) continue
            map.getOrPut(name) { ArrayList() }.add(number)
        }
    }
    return map.map { (name, numbers) -> ContactItem(name, numbers.distinct()) }
}

/** Pick the people the secretary answers for. Everyone else is left alone. Groups are never answered. */
@Composable
fun ContactPickerScreen(prefs: Prefs, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val allowed = ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    var contacts by remember { mutableStateOf<List<ContactItem>>(emptyList()) }
    var loading by remember { mutableStateOf(allowed) }
    var query by remember { mutableStateOf("") }
    var selected by remember {
        mutableStateOf(prefs.secretaryContacts.map { it.substringBefore("::") }.toSet())
    }

    LaunchedEffect(Unit) {
        if (allowed) {
            val worker = Thread({
                val list = loadContacts(ctx)
                Handler(Looper.getMainLooper()).post {
                    contacts = list
                    loading = false
                }
            }, "leo-contacts")
            worker.isDaemon = true
            worker.start()
        }
    }

    fun persist(names: Set<String>) {
        selected = names
        prefs.secretaryContacts = contacts.filter { it.name in names }
            .map { it.name + "::" + it.numbers.joinToString(",") }
            .toSet()
    }

    val shown = if (query.isBlank()) contacts else contacts.filter { it.name.contains(query.trim(), ignoreCase = true) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("Secretary contacts", onBack)
        Text(
            "RIYA replies only to the people you tick. Group chats are never answered.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (!allowed) {
            Text(
                "Allow the Contacts permission first (Settings, Permissions and setup).",
                style = MaterialTheme.typography.bodyMedium,
                color = Pal.error,
            )
            return@Column
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search contacts", color = Pal.textMuted) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "${selected.size} selected",
                style = MaterialTheme.typography.bodySmall,
                color = Pal.textMuted,
                modifier = Modifier.weight(1f),
            )
            LeoOutlinedButton(onClick = { persist(selected - shown.map { it.name }.toSet()) }) { Text("Clear") }
        }
        if (loading) Text("Loading contacts...", color = Pal.textMuted, style = MaterialTheme.typography.bodyMedium)
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
            items(shown, key = { it.name }) { c ->
                val checked = c.name in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { persist(if (checked) selected - c.name else selected + c.name) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.bodyLarge, color = Pal.text, maxLines = 1)
                        Text(c.numbers.firstOrNull().orEmpty(), style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
                    }
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { persist(if (checked) selected - c.name else selected + c.name) },
                        colors = CheckboxDefaults.colors(checkedColor = Pal.accent, uncheckedColor = Pal.outline, checkmarkColor = Pal.onAccent),
                    )
                }
            }
        }
    }
}

/** What the secretary has done: each message and call, and what she said back. */
@Composable
fun SecretaryLogScreen(onBack: () -> Unit) {
    val fmt = remember { SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("Secretary log", onBack) {
            if (SecretaryStore.log.isNotEmpty()) {
                LeoOutlinedButton(onClick = { SecretaryStore.clear() }) { Text("Clear") }
            }
        }
        if (SecretaryStore.log.isEmpty()) {
            Text(
                "Nothing yet. When RIYA answers a message or a call for you, it shows up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = Pal.textMuted,
            )
        }
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SecretaryStore.log.toList()) { e ->
                LeoCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            (if (e.kind == "call") "Call" else "WhatsApp") + "  -  " + e.who,
                            style = MaterialTheme.typography.titleMedium,
                            color = Pal.text,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        Text(fmt.format(Date(e.time)), style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
                    }
                    if (e.incoming.isNotBlank()) {
                        Text("They: " + e.incoming, style = MaterialTheme.typography.bodyMedium, color = Pal.textMuted, modifier = Modifier.padding(top = 6.dp))
                    }
                    if (e.reply.isNotBlank()) {
                        Text("RIYA: " + e.reply, style = MaterialTheme.typography.bodyMedium, color = Pal.text, modifier = Modifier.padding(top = 4.dp))
                    }
                    if (e.note.isNotBlank()) {
                        Text(e.note, style = MaterialTheme.typography.bodySmall, color = Pal.accentSoft, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}
