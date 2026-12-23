package com.shery.leo

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

@Composable
private fun AppRow(app: PhoneTools.AppInfo, checked: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    val icon = remember(app.pkg) {
        try {
            ctx.packageManager.getApplicationIcon(app.pkg).toBitmap(88, 88).asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(36.dp))
        } else {
            Icon(Icons.Rounded.Apps, contentDescription = null, tint = Pal.textMuted, modifier = Modifier.size(36.dp))
        }
        Text(app.label, style = MaterialTheme.typography.bodyLarge, color = Pal.text, modifier = Modifier.weight(1f), maxLines = 1)
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(checkedColor = Pal.accent, uncheckedColor = Pal.outline, checkmarkColor = Pal.onAccent),
        )
    }
}

/**
 * The list of installed apps with checkboxes. [selection] is what is ticked; the caller keeps it
 * and saves it. On first run (nothing chosen yet) every app starts ticked.
 */
@Composable
fun AppPickerContent(
    tools: PhoneTools,
    prefs: Prefs,
    selection: Set<String>,
    onSelection: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    startAllTicked: Boolean = true,
) {
    var apps by remember { mutableStateOf<List<PhoneTools.AppInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val worker = Thread({
            val list = tools.installedApps()
            Handler(Looper.getMainLooper()).post {
                apps = list
                loading = false
                if (startAllTicked && !prefs.appsConfigured && selection.isEmpty()) onSelection(list.map { it.pkg }.toSet())
            }
        }, "leo-app-list")
        worker.isDaemon = true
        worker.start()
    }

    val shown = if (query.isBlank()) apps else apps.filter { it.label.contains(query.trim(), ignoreCase = true) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search apps", color = Pal.textMuted) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "${selection.size} of ${apps.size} selected",
                style = MaterialTheme.typography.bodySmall,
                color = Pal.textMuted,
                modifier = Modifier.weight(1f),
            )
            LeoOutlinedButton(onClick = { onSelection(selection + shown.map { it.pkg }) }) { Text("Select all") }
            LeoOutlinedButton(onClick = { onSelection(selection - shown.map { it.pkg }.toSet()) }) { Text("Clear") }
        }
        if (loading) {
            Text("Loading apps...", style = MaterialTheme.typography.bodyMedium, color = Pal.textMuted)
        }
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
            items(shown, key = { it.pkg }) { app ->
                val checked = app.pkg in selection
                AppRow(app, checked) {
                    onSelection(if (checked) selection - app.pkg else selection + app.pkg)
                }
            }
        }
    }
}

/** Settings page for choosing the apps RIYA may open. */
@Composable
fun AppPickerScreen(tools: PhoneTools, prefs: Prefs, onBack: () -> Unit) {
    var selection by remember { mutableStateOf(if (prefs.appsConfigured) prefs.selectedApps else emptySet()) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("Apps RIYA can open", onBack)
        Text(
            "Tick the apps you want to control by voice or text. These also open without internet.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        AppPickerContent(
            tools = tools,
            prefs = prefs,
            selection = selection,
            onSelection = { selection = it },
            modifier = Modifier.weight(1f),
        )
        LeoButton(
            onClick = {
                prefs.selectedApps = selection
                prefs.appsConfigured = true
                onBack()
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        ) { Text("Save apps") }
    }
}

/** Settings page for choosing the apps RIYA locks. */
@Composable
fun LockAppsScreen(tools: PhoneTools, prefs: Prefs, onBack: () -> Unit) {
    var selection by remember { mutableStateOf(prefs.lockedApps) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("Apps to lock", onBack)
        Text(
            "Tick the apps that need your fingerprint, face or PIN before they open. " +
                "Tick the Settings app too, so nobody can switch RIYA's protection off.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        AppPickerContent(
            tools = tools,
            prefs = prefs,
            selection = selection,
            onSelection = { selection = it },
            modifier = Modifier.weight(1f),
            startAllTicked = false,
        )
        LeoButton(
            onClick = {
                prefs.lockedApps = selection
                onBack()
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        ) { Text("Save") }
    }
}
