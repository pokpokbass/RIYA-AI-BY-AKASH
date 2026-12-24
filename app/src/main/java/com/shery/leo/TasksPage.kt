package com.shery.leo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

/** Settings > Background tasks: start a job by typing it, and read the results of earlier jobs. */
@Composable
fun TasksPage() {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val shape = RoundedCornerShape(14.dp)

    Section(
        "Background tasks",
        "Give RIYA a job and it works on it in the background, with the screen off or the app closed. " +
            "A notification tells you when it is done. Jobs that need the screen only work while the phone is unlocked. " +
            "You can also just ask in a call or chat: \"do this in the background\".",
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("What should RIYA do?") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        LeoButton(
            onClick = {
                val job = text.trim()
                if (job.isEmpty()) return@LeoButton
                try {
                    TaskService.enqueue(ctx, job)
                    text = ""
                    error = null
                } catch (e: Exception) {
                    error = "The job could not start: ${e.message ?: e.javaClass.simpleName}"
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) { Text("Run in the background") }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Pal.error) }
    }

    if (TaskStore.tasks.isNotEmpty()) {
        Section("Jobs") {
            TaskStore.tasks.toList().forEach { t ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(Pal.surface)
                        .border(1.dp, Pal.outline, shape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t.text, style = MaterialTheme.typography.titleSmall, color = Pal.text, modifier = Modifier.weight(1f), maxLines = 2)
                        Text(
                            when (t.state) {
                                TaskState.QUEUED -> "Waiting"
                                TaskState.RUNNING -> "Working..."
                                TaskState.DONE -> "Done"
                                TaskState.FAILED -> "Failed"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = when (t.state) {
                                TaskState.DONE -> Pal.success
                                TaskState.FAILED -> Pal.error
                                else -> Pal.accent
                            },
                        )
                    }
                    Text(
                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(t.time)),
                        style = MaterialTheme.typography.labelSmall,
                        color = Pal.textMuted,
                    )
                    if (t.result.isNotBlank()) Text(t.result, style = MaterialTheme.typography.bodySmall, color = Pal.text)
                    if (t.state == TaskState.DONE || t.state == TaskState.FAILED) {
                        LeoOutlinedButton(onClick = { TaskStore.remove(t.id) }) { Text("Delete") }
                    }
                }
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 6.dp))
            }
            LeoOutlinedButton(onClick = { TaskStore.clearFinished() }, modifier = Modifier.fillMaxWidth()) {
                Text("Clear finished jobs")
            }
        }
    }
}
