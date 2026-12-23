package com.shery.leo

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Clock with seconds, the date, this month, the battery, the network and whether a call is on. */
@Composable
fun DashboardScreen(ui: LeoUi, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val battery = remember(now / 5000) { batteryText(ctx) }
    val network = remember(now / 5000) { networkText(ctx) }
    val callText = if (ui.callSince != 0L) {
        val s = ((android.os.SystemClock.elapsedRealtime() - ui.callSince) / 1000).coerceAtLeast(0)
        "In call %02d:%02d".format(Locale.US, s / 60, s % 60) + (if (LeoRuntime.groq.isActive()) " (Groq voice)" else " (Gemini Live)")
    } else {
        "No call"
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
        ScreenHeader("Dashboard", onBack)
        Text(
            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now)),
            fontSize = 56.sp,
            fontWeight = FontWeight.Light,
            color = Pal.text,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Text(
            SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date(now)),
            style = MaterialTheme.typography.titleMedium,
            color = Pal.textMuted,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            textAlign = TextAlign.Center,
        )
        MonthGrid(now)
        Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoCard("Battery", battery, Modifier.weight(1f))
            InfoCard("Network", network, Modifier.weight(1f))
        }
        InfoCard("Call", callText, Modifier.fillMaxWidth().padding(top = 10.dp))
    }
}

@Composable
private fun InfoCard(title: String, value: String, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier = modifier.clip(shape).background(Pal.surface).padding(14.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = Pal.textMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, color = Pal.text)
    }
}

@Composable
private fun MonthGrid(now: Long) {
    val first = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val today = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_MONTH)
    val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
    val offset = (first.get(Calendar.DAY_OF_WEEK) - first.firstDayOfWeek + 7) % 7
    val names = DateFormatSymbols.getInstance().shortWeekdays
    Text(
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(now)),
        style = MaterialTheme.typography.titleSmall,
        color = Pal.text,
        modifier = Modifier.padding(bottom = 6.dp),
    )
    Row(modifier = Modifier.fillMaxWidth()) {
        for (i in 0 until 7) {
            Text(
                names[(first.firstDayOfWeek - 1 + i) % 7 + 1].take(3),
                style = MaterialTheme.typography.labelSmall,
                color = Pal.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
    val cells = offset + days
    for (row in 0 until (cells + 6) / 7) {
        Row(modifier = Modifier.fillMaxWidth()) {
            for (col in 0 until 7) {
                val day = row * 7 + col - offset + 1
                Box(
                    modifier = Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
                        .clip(CircleShape)
                        .background(if (day == today) Pal.accent else androidx.compose.ui.graphics.Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    if (day in 1..days) {
                        Text(
                            day.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (day == today) Pal.onAccent else Pal.text,
                        )
                    }
                }
            }
        }
    }
}

private fun batteryText(ctx: Context): String {
    val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return "Unknown"
    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    if (level < 0) return "Unknown"
    return (level * 100 / scale).toString() + "%" + (if (charging) ", charging" else "")
}

private fun networkText(ctx: Context): String {
    return try {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "Offline"
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }
    } catch (_: Exception) {
        "Unknown"
    }
}
