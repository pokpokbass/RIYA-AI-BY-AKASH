package com.shery.leo

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The marks of the places you can reach us, drawn here so no picture files are needed. */
enum class Brand { WHATSAPP, CHANNEL, GMAIL, INSTAGRAM }

@Composable
fun BrandIcon(brand: Brand, size: Dp = 46.dp) {
    val shape = RoundedCornerShape(size * 0.28f)
    Box(modifier = Modifier.size(size).clip(shape), contentAlignment = Alignment.Center) {
        when (brand) {
            Brand.WHATSAPP -> {
                Box(modifier = Modifier.size(size).background(Color(0xFF25D366)))
                Canvas(modifier = Modifier.size(size)) {
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    val r = this.size.minDimension * 0.31f
                    drawCircle(Color.White, r, c, style = Stroke(width = this.size.minDimension * 0.075f))
                    val tail = Path().apply {
                        moveTo(c.x - r * 0.95f, c.y + r * 0.35f)
                        lineTo(c.x - r * 1.25f, c.y + r * 1.25f)
                        lineTo(c.x - r * 0.25f, c.y + r * 0.95f)
                        close()
                    }
                    drawPath(tail, Color.White)
                }
                Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.4f))
            }
            Brand.CHANNEL -> {
                Box(modifier = Modifier.size(size).background(Brush.linearGradient(listOf(Color(0xFF25D366), Color(0xFF128C7E)))))
                Icon(Icons.Rounded.Campaign, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.58f))
            }
            Brand.GMAIL -> {
                Box(modifier = Modifier.size(size).background(Color.White))
                Canvas(modifier = Modifier.size(size)) {
                    val w = this.size.width
                    val h = this.size.height
                    val left = w * 0.2f
                    val right = w * 0.8f
                    val top = h * 0.3f
                    val bottom = h * 0.72f
                    val bar = w * 0.1f
                    drawRect(Color(0xFF4285F4), Offset(left, top), Size(bar, bottom - top))
                    drawRect(Color(0xFF34A853), Offset(right - bar, top), Size(bar, bottom - top))
                    val v = Path().apply {
                        moveTo(left + bar * 0.2f, top + bar * 0.2f)
                        lineTo(w / 2f, h * 0.56f)
                        lineTo(right - bar * 0.2f, top + bar * 0.2f)
                    }
                    drawPath(v, Color(0xFFEA4335), style = Stroke(width = bar * 1.1f, cap = StrokeCap.Round))
                    drawRect(Color(0xFFFBBC05), Offset(left, top), Size(bar, bar * 0.9f))
                }
            }
            Brand.INSTAGRAM -> {
                Box(
                    modifier = Modifier.size(size).background(
                        Brush.linearGradient(
                            listOf(Color(0xFFFEDA75), Color(0xFFFA7E1E), Color(0xFFD62976), Color(0xFF962FBF), Color(0xFF4F5BD5)),
                            start = Offset(0f, Float.POSITIVE_INFINITY),
                            end = Offset(Float.POSITIVE_INFINITY, 0f),
                        ),
                    ),
                )
                Canvas(modifier = Modifier.size(size)) {
                    val w = this.size.width
                    val stroke = w * 0.065f
                    val box = w * 0.54f
                    val topLeft = Offset((w - box) / 2f, (w - box) / 2f)
                    drawRoundRect(Color.White, topLeft, Size(box, box), CornerRadius(box * 0.3f), style = Stroke(width = stroke))
                    drawCircle(Color.White, box * 0.24f, Offset(w / 2f, w / 2f), style = Stroke(width = stroke))
                    drawCircle(Color.White, stroke * 0.8f, Offset(topLeft.x + box * 0.78f, topLeft.y + box * 0.22f))
                }
            }
        }
    }
}

private fun open(context: Context, intent: Intent) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        android.widget.Toast.makeText(context, "No app can open this.", android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun SupportRow(brand: Brand, title: String, detail: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Pal.surface)
            .border(1.dp, Pal.outline, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BrandIcon(brand)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Pal.text)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Pal.textMuted)
    }
}

/** The four ways to reach support. */
@Composable
fun SupportLinks() {
    val ctx = LocalContext.current
    val number = AppInfo.WHATSAPP_NUMBER
    val shown = "+" + number.take(2) + " " + number.substring(2, 5) + " " + number.substring(5)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SupportRow(Brand.CHANNEL, "WhatsApp Channel", "News and updates") {
            open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(AppInfo.WHATSAPP_CHANNEL_URL)))
        }
        SupportRow(Brand.WHATSAPP, "WhatsApp", shown) {
            open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number?text=" + Uri.encode("Hello, I need help with RIYA."))))
        }
        SupportRow(Brand.GMAIL, "Email", AppInfo.SUPPORT_EMAIL) {
            open(
                ctx,
                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                    .putExtra(Intent.EXTRA_EMAIL, arrayOf(AppInfo.SUPPORT_EMAIL))
                    .putExtra(Intent.EXTRA_SUBJECT, AppInfo.APP_NAME + " support"),
            )
        }
        SupportRow(Brand.INSTAGRAM, "Instagram", "@" + AppInfo.INSTAGRAM_USER) {
            open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://instagram.com/" + AppInfo.INSTAGRAM_USER)))
        }
    }
}

/** Contact support: opened from the menu button at the top of the Home screen. */
@Composable
fun SupportScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
        ScreenHeader("Contact support", onBack)
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.logo_leo),
            contentDescription = null,
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).align(Alignment.CenterHorizontally),
        )
        Text(
            "Questions, problems or ideas? Choose how you want to reach us.",
            style = MaterialTheme.typography.bodyMedium,
            color = Pal.textMuted,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        SupportLinks()
        Text(
            AppInfo.APP_NAME + "\nDeveloper: " + AppInfo.DEVELOPER_NAME + "   Owner: " + AppInfo.OWNER_NAME,
            style = MaterialTheme.typography.labelMedium,
            color = Pal.textMuted,
            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
        )
    }
}
