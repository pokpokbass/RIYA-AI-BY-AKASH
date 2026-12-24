package com.shery.leo

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat

private fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(context, "No app can open this link.", Toast.LENGTH_SHORT).show()
    }
}

private fun has(context: Context, permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

private fun permissionOn(context: Context, name: String): Boolean = when (name) {
    "Microphone" -> has(context, Manifest.permission.RECORD_AUDIO)
    "Camera" -> has(context, Manifest.permission.CAMERA)
    "Contacts" -> has(context, Manifest.permission.READ_CONTACTS)
    "Phone and SMS" -> has(context, Manifest.permission.SEND_SMS) && has(context, Manifest.permission.READ_PHONE_STATE)
    "Notification access" -> NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    "Accessibility" -> LeoAccessibilityService.instance != null
    "Display over other apps" -> Settings.canDrawOverlays(context)
    "All files access" -> FileTools(context).hasAccess()
    "Unrestricted battery" ->
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
    else -> false
}

@Composable
private fun StatusLine(title: String, body: String, status: String?, good: Boolean) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Pal.text, modifier = Modifier.weight(1f))
            if (status != null) {
                Text(status, style = MaterialTheme.typography.labelMedium, color = if (good) Pal.success else Pal.textMuted)
            }
        }
        Text(body, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
    }
}

/** Settings > Privacy and data. */
@Composable
fun PrivacyPage(prefs: Prefs, tick: Int) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var confirmFor by remember { mutableStateOf("") }
    val items = remember(version, tick) { PrivacyData.items(ctx, prefs) }

    Section("The short version", PrivacyText.SUMMARY) {}

    Section("Where information can go", "Only to the services you use, and only when the feature is on.") {
        PrivacyText.flows.forEach { b ->
            val (status, on) = when (b.title) {
                "Gemini (Google)" -> if (prefs.geminiKey.isNotBlank()) "In use" to true else "Off" to false
                "Groq" -> if (prefs.groqKeys().isNotEmpty()) "In use" to true else "Off" to false
                "Hand tracking model download" -> if (VisionModel.isInstalled(ctx)) "Downloaded" to true else "Not downloaded" to false
                "Web addresses you set yourself" -> if (prefs.webhookUrl.isNotBlank()) "In use" to true else "Off" to false
                else -> if (prefs.secretaryOn || prefs.guardNumber.isNotBlank()) "In use" to true else "Off" to false
            }
            StatusLine(b.title, b.body, status, on)
        }
    }

    Section("What is kept on this phone", "Tap Delete twice to remove a part for good.") {
        PrivacyText.stored.forEach { StatusLine(it.title, it.body, null, false) }
        items.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = Pal.text)
                    Text(item.amount() + "  -  " + item.where, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
                }
                LeoOutlinedButton(onClick = {
                    if (confirmFor == item.title) {
                        item.delete()
                        confirmFor = ""
                        version++
                    } else {
                        confirmFor = item.title
                    }
                }) { Text(if (confirmFor == item.title) "Sure?" else "Delete") }
            }
        }
    }

    Section("Never collected") {
        PrivacyText.never.forEach {
            Text("-  $it", style = MaterialTheme.typography.bodySmall, color = Pal.text, modifier = Modifier.padding(vertical = 2.dp))
        }
    }

    Section("Permissions and why", "A tick means it is switched on now. You can change any of them in Android's settings.") {
        PrivacyText.permissions.forEach { p ->
            val on = permissionOn(ctx, p.name)
            StatusLine(p.name, p.why, if (on) "On" else "Off", on)
        }
        LeoOutlinedButton(
            onClick = {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Open Android settings for RIYA") }
    }

    if (AppInfo.PRIVACY_POLICY_URL.isNotBlank()) {
        Section("Privacy policy") {
            LeoOutlinedButton(onClick = { openLink(ctx, AppInfo.PRIVACY_POLICY_URL) }, modifier = Modifier.fillMaxWidth()) {
                Text("Open the privacy policy web page")
            }
        }
    }

    Section("Delete everything", "Deletes all of the above, every setting and your API keys, and starts RIYA as new. A backup file you made is not touched.") {
        LeoButton(
            onClick = {
                if (confirmFor == "all") {
                    PrivacyData.deleteEverything(ctx, prefs)
                    Toast.makeText(ctx, "Everything was deleted.", Toast.LENGTH_LONG).show()
                    (ctx.findFragmentActivity())?.recreate()
                } else {
                    confirmFor = "all"
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (confirmFor == "all") "Tap again to delete everything" else "Delete everything") }
    }
}

/** Settings > About. */
@Composable
fun AboutPage(prefs: Prefs) {
    val ctx = LocalContext.current
    val info = remember { AppInfo.diagnostics(ctx, prefs) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.logo_leo),
            contentDescription = null,
            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)),
        )
        Column {
            Text(AppInfo.APP_NAME, style = MaterialTheme.typography.titleLarge, color = Pal.text)
            Text("Version " + AppInfo.versionName(ctx), style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
        }
    }

    Section(AppInfo.APP_NAME) {
        InfoRow("Version", AppInfo.versionName(ctx) + " (" + AppInfo.versionCode(ctx) + ")")
        InfoRow("Edition", AppInfo.edition())
        InfoRow("Hand tracking", if (HandTracker.supported) "Included" else "Not in this build")
        InfoRow("Developer", AppInfo.DEVELOPER_NAME)
        InfoRow("Owner", AppInfo.OWNER_NAME)
    }

    Section("Contact support", "We are happy to help.") { SupportLinks() }

    if (AppInfo.SETUP_VIDEO_URL.isNotBlank() || AppInfo.PRIVACY_POLICY_URL.isNotBlank()) {
        Section("Help") {
            if (AppInfo.SETUP_VIDEO_URL.isNotBlank()) {
                LeoButton(onClick = { openLink(ctx, AppInfo.SETUP_VIDEO_URL) }, modifier = Modifier.fillMaxWidth()) { Text("Watch the setup video") }
            }
            if (AppInfo.PRIVACY_POLICY_URL.isNotBlank()) {
                LeoOutlinedButton(
                    onClick = { openLink(ctx, AppInfo.PRIVACY_POLICY_URL) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text("Privacy policy") }
            }
        }
    }

    Section("For testers", "This is all that identifies a build. It has no name, no ID and none of your data. Send it with your feedback.") {
        Text(info, style = MaterialTheme.typography.bodySmall, color = Pal.text)
        LeoOutlinedButton(
            onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("RIYA build", info))
                Toast.makeText(ctx, "Copied.", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) { Text("Copy this information") }
    }

    Section("Made with") {
        Text(
            "Kotlin and Jetpack Compose, OkHttp, CameraX, Google ML Kit (face detection)" +
                (if (HandTracker.supported) ", Google MediaPipe (hand tracking)" else "") +
                ". The online AI services (Gemini, Groq) are yours: you connect them with your own keys.",
            style = MaterialTheme.typography.bodySmall,
            color = Pal.textMuted,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Pal.textMuted)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Pal.text)
    }
}

/** Shown once: what RIYA does with your information, in a few lines. */
@Composable
fun PrivacyNotice(onDetails: () -> Unit, onOk: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f)), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(shape)
                .background(Pal.surface)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Your privacy", style = MaterialTheme.typography.titleLarge, color = Pal.text)
            Text(PrivacyText.SUMMARY, style = MaterialTheme.typography.bodyMedium, color = Pal.text)
            PrivacyText.never.take(3).forEach {
                Text("-  $it", style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
            }
            Text(
                "You can see exactly what is kept, where information can go, and delete it all in Settings > Privacy and data.",
                style = MaterialTheme.typography.bodySmall,
                color = Pal.textMuted,
            )
            LeoButton(onClick = onOk, modifier = Modifier.fillMaxWidth()) { Text("OK") }
            LeoOutlinedButton(onClick = onDetails, modifier = Modifier.fillMaxWidth()) { Text("Read the details") }
        }
    }
}
