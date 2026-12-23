package com.shery.leo

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Settings > Voice: which engine a call uses. Saves at once. */
@Composable
fun VoiceEngineSection(prefs: Prefs) {
    var engine by remember { mutableStateOf(prefs.voiceEngine) }
    Section(
        "Voice engine",
        "Gemini Live is the natural live voice. The Groq engine listens for a sentence, writes it down with Groq Whisper, " +
            "answers with the chat engine and speaks (Gemini speech if you have a Gemini key, otherwise your phone's voice). " +
            "Auto uses Gemini Live and switches to Groq when there is no Gemini key or Live keeps failing.",
    ) {
        Segmented(listOf("auto" to "Auto", "live" to "Gemini Live", "groq" to "Groq"), engine) {
            engine = it
            prefs.voiceEngine = it
        }
    }
}

/** Settings > Advanced: Stop everything. */
@Composable
fun EmergencySection(prefs: Prefs, tick: Int) {
    val ctx = LocalContext.current
    var version by remember { mutableStateOf(0) }
    val paused = remember(tick, version) { prefs.secretaryPaused() }
    Section(
        "Emergency",
        "Ends the call, stops Guard mode, hand control and background jobs, and pauses the secretary for 1 hour.",
    ) {
        LeoButton(
            onClick = {
                EmergencyStop.run(ctx)
                version++
                Toast.makeText(ctx, "Everything is stopped. The secretary is paused for 1 hour.", Toast.LENGTH_LONG).show()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Stop everything") }
        if (paused) {
            val until = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(prefs.secretaryPausedUntil))
            Text("The secretary is paused until $until.", style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
            LeoOutlinedButton(
                onClick = {
                    prefs.secretaryPausedUntil = 0L
                    version++
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Resume the secretary") }
        }
    }
}

/** Settings > Usage: today, the last days, and the daily budgets. Saves at once. */
@Composable
fun UsagePage(prefs: Prefs) {
    var callBudget by remember { mutableStateOf(prefs.budgetCallMin.toString()) }
    var chatBudget by remember { mutableStateOf(prefs.budgetChat.toString()) }
    var imageBudget by remember { mutableStateOf(prefs.budgetImages.toString()) }
    val today = UsageStore.today()

    Section("Today", "Counted on this phone only. RIYA does not know your providers' own limits.") {
        UsageLine("Call minutes", (today.callSec / 60).toString(), prefs.budgetCallMin, today.callSec / 60)
        UsageLine("Chat requests", "${today.chat} (Groq ${today.groq}, Gemini ${today.gemini})", prefs.budgetChat, today.chat)
        UsageLine("Pictures", today.images.toString(), prefs.budgetImages, today.images)
    }
    Section("Daily budgets", "RIYA warns you at 80% and when a budget is used up. 0 means no budget.") {
        Label("Call minutes")
        Segmented(listOf("0" to "Off", "30" to "30", "60" to "60", "120" to "120"), callBudget) {
            callBudget = it
            prefs.budgetCallMin = it.toInt()
        }
        Label("Chat requests")
        Segmented(listOf("0" to "Off", "50" to "50", "200" to "200", "500" to "500"), chatBudget) {
            chatBudget = it
            prefs.budgetChat = it.toInt()
        }
        Label("Pictures")
        Segmented(listOf("0" to "Off", "5" to "5", "20" to "20", "50" to "50"), imageBudget) {
            imageBudget = it
            prefs.budgetImages = it.toInt()
        }
    }
    Section("Last 7 days") {
        UsageStore.lastDays(7).forEach { (date, d) ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(date, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
                Text("${d.callSec / 60} min  -  ${d.chat} chats  -  ${d.images} pictures", style = MaterialTheme.typography.bodySmall, color = Pal.text)
            }
        }
    }
}

@Composable
private fun UsageLine(label: String, value: String, budget: Int, used: Int) {
    val level = UsageStore.level(used, budget)
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Pal.textMuted)
        Text(
            value + if (budget > 0) "  of  $budget" else "",
            style = MaterialTheme.typography.titleMedium,
            color = if (level == 2) Pal.error else Pal.text,
        )
        if (level == 1) Text("Close to today's budget.", style = MaterialTheme.typography.bodySmall, color = Pal.error)
        if (level == 2) Text("Today's budget is used up.", style = MaterialTheme.typography.bodySmall, color = Pal.error)
    }
}
