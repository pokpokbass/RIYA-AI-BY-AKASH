package com.shery.leo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The Settings menu: one page per topic. [needsSave] pages show their own Save button. */
enum class SettingsPage(val title: String, val blurb: String, val icon: ImageVector, val needsSave: Boolean) {
    LOOK("Look", "Theme, globe and screen edge light", Icons.Rounded.Palette, false),
    WALLPAPER("Wallpaper", "The picture behind the app: drawn, your own, or made with AI", Icons.Rounded.Wallpaper, false),
    CHARACTER("Character", "The anime character shown during calls", Icons.Rounded.Face, false),
    VOICE("Voice", "Voice, speed, volume and calls on open", Icons.Rounded.RecordVoiceOver, true),
    KEYS("API keys", "Gemini and Groq keys, with a connection check", Icons.Rounded.Key, true),
    USAGE("Usage", "What you use each day, and your daily budgets", Icons.Rounded.BarChart, false),
    ASSISTANT("Assistant", "Name, personality and reply length", Icons.Rounded.Person, true),
    LANGUAGE("App language", "The language of menus and buttons", Icons.Rounded.Language, false),
    CALL("Call mode", "Hang up after silence, data saving, battery", Icons.Rounded.Call, false),
    PHONE("Phone control", "Apps RIYA may open, permissions and setup", Icons.Rounded.PhoneAndroid, false),
    TASKS("Background tasks", "Jobs RIYA does while you do something else", Icons.Rounded.Checklist, false),
    VISION("Vision", "Hand tracking globe and scrolling with your hand", Icons.Rounded.PanTool, false),
    SECRETARY("Secretary", "Answers WhatsApp messages and calls for you", Icons.Rounded.SupportAgent, false),
    SECURITY("Security", "App lock and Guard mode", Icons.Rounded.Shield, false),
    ADVANCED("Advanced", "Country code and model names", Icons.Rounded.Tune, true),
    BACKUP("Backup", "Save or restore your settings", Icons.Rounded.Backup, false),
    PRIVACY("Privacy and data", "What is kept, where it can go, and delete it", Icons.Rounded.PrivacyTip, false),
    ABOUT("About", "Version, developer and help", Icons.Rounded.Info, false),
}

@Composable
fun SettingsMenu(onPick: (SettingsPage) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingsPage.values()
            .filter { (it != SettingsPage.SECRETARY || BuildConfig.FULL) && (it != SettingsPage.VISION || HandTracker.supported) }
            .forEach { p ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(Pal.surface)
                        .border(1.dp, Pal.outline, shape)
                        .clickable { onPick(p) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    IconBadge(p.icon)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleMedium, color = Pal.text)
                        Text(p.blurb, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Pal.textMuted)
                }
            }
    }
}

/** "Check keys" button and the result of each step (key accepted, model answers, live voice connects). */
@Composable
fun KeyChecker(busy: Boolean, steps: List<KeyCheck.Step>, onCheck: () -> Unit) {
    LeoButton(onClick = onCheck, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(if (busy) "Checking..." else "Check keys")
    }
    if (busy && steps.isEmpty()) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), color = Pal.accent)
    steps.forEach { s ->
        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (s.ok) "✓" else "✗", color = if (s.ok) Pal.success else Pal.error, style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.weight(1f)) {
                Text(s.label, style = MaterialTheme.typography.labelLarge, color = Pal.text)
                Text(s.detail, style = MaterialTheme.typography.bodySmall, color = if (s.ok) Pal.success else Pal.error)
            }
        }
    }
    if (!busy && steps.isNotEmpty() && steps.all { it.ok }) {
        Text(
            "Everything works: connected successfully.",
            style = MaterialTheme.typography.titleSmall,
            color = Pal.success,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** Pick the app language. A language that is not on the phone yet is translated first with the user's own key. */
@Composable
fun LanguagePage(prefs: Prefs, tools: PhoneTools, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { ChatEngine(prefs, tools) }
    var busyCode by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    val shape = RoundedCornerShape(14.dp)

    fun pick(code: String) {
        error = null
        if (I18n.isReady(ctx, code)) {
            prefs.appLang = code
            onChanged()
            return
        }
        if (!engine.hasKey()) {
            error = "Add a Groq or Gemini key first: RIYA uses it to translate the app once."
            return
        }
        busyCode = code
        progress = 0f
        scope.launch(Dispatchers.IO) {
            val failure = try {
                I18n.translate(ctx, engine, code) { p -> Handler(Looper.getMainLooper()).post { progress = p } }
                null
            } catch (e: Exception) {
                e.message ?: "The translation failed."
            }
            Handler(Looper.getMainLooper()).post {
                busyCode = null
                if (failure == null) {
                    prefs.appLang = code
                    onChanged()
                } else {
                    error = failure
                }
            }
        }
    }

    Section(
        "App language",
        "Pick the language of menus and buttons. A new language is translated once with your own Groq or Gemini key " +
            "(about a minute) and then works without internet. RIYA's replies still follow the language you speak.",
    ) {
        I18n.languages.forEach { l ->
            val selected = prefs.appLang == l.code
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(if (selected) Pal.accent.copy(alpha = 0.16f) else Pal.surface)
                    .border(1.dp, if (selected) Pal.accent else Pal.outline, shape)
                    .clickable(enabled = busyCode == null) { pick(l.code) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(l.native, style = MaterialTheme.typography.titleMedium, color = Pal.text)
                    if (l.english != l.native) Text(l.english, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
                }
                when {
                    busyCode == l.code -> Text("Translating...", style = MaterialTheme.typography.labelMedium, color = Pal.accent)
                    selected -> Text("✓", style = MaterialTheme.typography.titleMedium, color = Pal.accent)
                    I18n.isReady(ctx, l.code) -> Text("On this phone", style = MaterialTheme.typography.labelSmall, color = Pal.textMuted)
                }
            }
            Box(modifier = Modifier.padding(top = 6.dp))
        }
        if (busyCode != null) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Pal.accent)
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Pal.error, modifier = Modifier.padding(top = 8.dp)) }
    }
}
