package com.shery.leo

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val WEBSITE_SYSTEM =
    "You are a senior front-end designer. Output ONE complete, self-contained HTML file with inline " +
        "CSS and JavaScript. It must look modern and beautiful, be responsive and mobile-first, have " +
        "real, fitting copy in the language the user wrote in, sections that suit the topic, and " +
        "smooth animations. Use only CSS gradients and inline SVG for visuals (no external images); " +
        "a Google Fonts link is allowed. Reply with ONLY the HTML, starting with <!DOCTYPE html>. " +
        "No explanations and no code fences."

/** Cuts away anything around the HTML (a code fence, a sentence before or after it). */
private fun cleanHtml(raw: String): String {
    var t = raw.trim()
    val start = Regex("<!doctype html|<html", RegexOption.IGNORE_CASE).find(t)?.range?.first
    if (start != null && start > 0) t = t.substring(start)
    val end = t.lastIndexOf("</html>", ignoreCase = true)
    if (end >= 0) t = t.substring(0, end + "</html>".length)
    return t.trim()
}

/** Describe a website, get a finished page, preview it, save it. */
@Composable
fun WebsiteScreen(
    engine: ChatEngine,
    onSave: (String) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val dir = remember { File(ctx.filesDir, "websites") }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var html by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val fmt = remember { SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()) }

    fun generate() {
        val request = input.trim()
        if (request.isEmpty() || busy) return
        if (!engine.hasKey()) {
            error = "Add a Groq or Gemini key in Settings first."
            return
        }
        error = null
        busy = true
        val worker = Thread({
            var page: String? = null
            var failure: String? = null
            try {
                val raw = engine.reply(
                    listOf(ChatMsg(true, "Build this website: $request")),
                    WEBSITE_SYSTEM,
                    useTools = false,
                    maxTokens = 8000,
                )
                val cleaned = cleanHtml(raw)
                if (!cleaned.contains("<html", ignoreCase = true)) {
                    failure = "The website could not be made. Try again with a bit more detail."
                } else {
                    dir.mkdirs()
                    File(dir, "site_${System.currentTimeMillis()}.html").writeText(cleaned)
                    page = cleaned
                }
            } catch (e: Exception) {
                failure = e.message ?: "Something went wrong."
            }
            val p = page
            val f = failure
            Handler(Looper.getMainLooper()).post {
                if (p != null) {
                    html = p
                    refresh++
                }
                if (f != null) error = f
                busy = false
            }
        }, "leo-site")
        worker.isDaemon = true
        worker.start()
    }

    val previous = remember(refresh) {
        (dir.listFiles() ?: emptyArray()).sortedByDescending { it.lastModified() }.take(6)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ScreenHeader("Make website", onBack)
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("Kaisi website? (jaise: ek cafe ki website)") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        LeoButton(onClick = { generate() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Making it... (can take a minute)" else "Make website")
        }
        error?.let { Text(it, color = Pal.error, fontSize = 13.sp) }

        if (html.isNotEmpty()) {
            LeoCard(modifier = Modifier.fillMaxWidth()) {
                AndroidView(
                    factory = { c ->
                        WebView(c).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = WebViewClient()
                        }
                    },
                    update = { view ->
                        if (view.tag != html) {
                            view.tag = html
                            view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(420.dp),
                )
                LeoOutlinedButton(onClick = { onSave(html) }, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Save HTML file")
                }
            }
        }

        if (previous.isNotEmpty()) {
            Text("Pichli websites", color = Pal.textMuted, fontSize = 13.sp)
            previous.forEach { f ->
                LeoOutlinedButton(
                    onClick = {
                        html = try { f.readText() } catch (_: Exception) { "" }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(fmt.format(Date(f.lastModified()))) }
            }
        }
    }
}

private val IMAGE_STYLES = listOf("Sketch", "Realistic", "Anime", "3D render", "Watercolor", "Logo")

/** Describe a picture, pick a style, get an image. Needs a Gemini key. */
@Composable
fun ImageScreen(
    generator: ImageGen,
    onSave: (File) -> Unit,
    onBack: () -> Unit,
) {
    var style by remember { mutableStateOf(IMAGE_STYLES[0]) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var file by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun generate() {
        val request = input.trim()
        if (request.isEmpty() || busy) return
        error = null
        busy = true
        val prompt = "$style style: $request"
        val worker = Thread({
            var made: File? = null
            var failure: String? = null
            try {
                made = generator.generate(prompt)
            } catch (e: Exception) {
                failure = e.message ?: "Something went wrong."
            }
            val m = made
            val f = failure
            Handler(Looper.getMainLooper()).post {
                if (m != null) file = m
                if (f != null) error = f
                busy = false
            }
        }, "leo-image")
        worker.isDaemon = true
        worker.start()
    }

    val current = file
    val bitmap = remember(current) {
        if (current == null) null else BitmapFactory.decodeFile(current.path)?.asImageBitmap()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ScreenHeader("Make picture", onBack)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IMAGE_STYLES.forEach { label ->
                if (style == label) LeoButton(onClick = { style = label }) { Text(label) }
                else LeoOutlinedButton(onClick = { style = label }) { Text(label) }
            }
        }
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("What should I make?") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        LeoButton(onClick = { generate() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Making it..." else "Make picture")
        }
        error?.let { Text(it, color = Pal.error, fontSize = 13.sp) }
        if (bitmap != null && current != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth(),
            )
            LeoOutlinedButton(onClick = { onSave(current) }) { Text("Save") }
        }
    }
}
