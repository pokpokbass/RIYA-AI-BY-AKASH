package com.shery.leo

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

private typealias PickMedia = (Array<String>, (Uri?) -> Unit) -> Unit

/** A grid with [perRow] cells in each row; the last row is padded so the cells keep their size. */
@Composable
private fun <T> Grid(items: List<T>, perRow: Int, cell: @Composable (T) -> Unit) {
    items.chunked(perRow).forEach { row ->
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { Box(modifier = Modifier.weight(1f)) { cell(it) } }
            repeat(perRow - row.size) { Box(modifier = Modifier.weight(1f)) {} }
        }
    }
}

private fun Modifier.pick(selected: Boolean, shape: RoundedCornerShape, onClick: () -> Unit): Modifier =
    this.clip(shape).border(if (selected) 3.dp else 1.dp, if (selected) Pal.accent else Pal.outline, shape).clickable(onClick = onClick)

/** Settings > Wallpaper. Every control here saves at once. */
@Composable
fun WallpaperPage(prefs: Prefs, pickMedia: PickMedia) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var boys by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    val shape = RoundedCornerShape(14.dp)
    val files = remember(version) { WallState.files() }
    fun choose(id: String) {
        WallState.id = id
        prefs.wallpaperId = id
    }

    fun make(subject: String) {
        if (busy || subject.isBlank()) return
        busy = true
        error = null
        scope.launch(Dispatchers.IO) {
            val failure = try {
                val dir = WallState.dir ?: File(ctx.filesDir, "wallpapers")
                val file = ImageGen(prefs, dir).generate(AiArt.wallpaper(subject))
                Handler(Looper.getMainLooper()).post { choose("f:" + file.name) }
                null
            } catch (e: Exception) {
                e.message ?: "The picture could not be made."
            }
            Handler(Looper.getMainLooper()).post {
                busy = false
                error = failure
                version++
            }
        }
    }

    Section("Wallpaper", "The picture behind the whole app. Pick one, add your own, or make one with AI.") {
        Grid(listOf<String?>(null) + PROC_WALLPAPERS.map { it.key }, 3) { key ->
            val id = if (key == null) "none" else "p:$key"
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.fillMaxWidth().aspectRatio(0.56f).background(Pal.surface).pick(WallState.id == id, shape) { choose(id) }) {
                    if (key != null) WallpaperPreview(key, Modifier.matchParentSize())
                }
                Text(
                    if (key == null) "Theme" else PROC_WALLPAPERS.first { it.key == key }.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = Pal.textMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        Label("Darkening")
        Segmented(listOf("0" to "None", "25" to "Light", "45" to "Medium", "65" to "Strong"), nearestDim(WallState.dim).toString()) {
            WallState.dim = it.toInt()
            prefs.wallpaperDim = it.toInt()
        }
    }

    Section("My pictures", "Pictures you added or made with AI.") {
        if (files.isEmpty()) {
            Text("Nothing here yet.", style = MaterialTheme.typography.bodySmall, color = Pal.textMuted)
        }
        Grid(files, 3) { f ->
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(0.56f).pick(WallState.id == "f:" + f.name, shape) { choose("f:" + f.name) }) {
                ImageFromFile(f.path, Modifier.matchParentSize(), maxSide = 400)
            }
        }
        LeoOutlinedButton(
            onClick = {
                pickMedia(arrayOf("image/*")) { uri ->
                    if (uri != null) {
                        scope.launch(Dispatchers.IO) {
                            val failure = try {
                                val dir = (WallState.dir ?: File(ctx.filesDir, "wallpapers")).also { it.mkdirs() }
                                val out = File(dir, "my_${System.currentTimeMillis()}.jpg")
                                ctx.contentResolver.openInputStream(uri)?.use { i -> out.outputStream().use { i.copyTo(it) } }
                                if (decodeSampled(out.path, 200) == null) {
                                    out.delete()
                                    "That is not a picture."
                                } else {
                                    Handler(Looper.getMainLooper()).post { choose("f:" + out.name) }
                                    null
                                }
                            } catch (e: Exception) {
                                e.message ?: "The picture could not be added."
                            }
                            Handler(Looper.getMainLooper()).post {
                                error = failure
                                version++
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Add a picture from my phone") }
        if (WallState.id.startsWith("f:")) {
            LeoOutlinedButton(
                onClick = {
                    File(WallState.dir, WallState.id.removePrefix("f:")).delete()
                    choose("none")
                    version++
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text("Delete the chosen picture") }
        }
    }

    Section("Make one with AI", "Uses your Gemini key. Aesthetic anime wallpapers; pick a style or write your own idea.") {
        Segmented(listOf("g" to "Girls", "b" to "Boys"), if (boys) "b" else "g") { boys = it == "b" }
        (if (boys) AiArt.boys else AiArt.girls).chunked(2).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (title, subject) ->
                    LeoOutlinedButton(onClick = { make(subject) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(title, maxLines = 1) }
                }
                repeat(2 - row.size) { Box(modifier = Modifier.weight(1f)) {} }
            }
        }
        OutlinedTextField(
            value = custom,
            onValueChange = { custom = it },
            label = { Text("Or describe your own") },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            minLines = 2,
        )
        LeoButton(onClick = { make(custom) }, enabled = !busy && custom.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(if (busy) "Making it..." else "Make wallpaper")
        }
        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), color = Pal.accent)
    }
    error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Pal.error, modifier = Modifier.padding(top = 8.dp)) }
}

private fun nearestDim(v: Int): Int = listOf(0, 25, 45, 65).minByOrNull { kotlin.math.abs(it - v) } ?: 45

/** Settings > Character. Every control here saves at once. */
@Composable
fun CharacterPage(prefs: Prefs, tick: Int, pickMedia: PickMedia, onOverlay: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var on by remember { mutableStateOf(prefs.characterOn) }
    var overlay by remember { mutableStateOf(prefs.characterOverlay) }
    var size by remember { mutableStateOf(prefs.characterSize) }
    var selected by remember { mutableStateOf(prefs.characterId) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var boys by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    val overlayOk = remember(tick) { android.provider.Settings.canDrawOverlays(ctx) }
    val characters = remember(version) { CharacterStore.all(prefs) }
    val shape = RoundedCornerShape(14.dp)

    fun makeCharacter(title: String, subject: String) {
        if (busy || subject.isBlank()) return
        busy = true
        error = null
        scope.launch(Dispatchers.IO) {
            val failure = try {
                val dir = CharacterStore.dir(ctx).also { it.mkdirs() }
                val file = ImageGen(prefs, dir).generate(AiArt.character(subject))
                val ch = CharacterStore.addImageFile(ctx, prefs, file, title)
                Handler(Looper.getMainLooper()).post {
                    selected = ch.id
                    prefs.characterId = ch.id
                }
                null
            } catch (e: Exception) {
                e.message ?: "The character could not be made."
            }
            Handler(Looper.getMainLooper()).post {
                busy = false
                error = failure
                version++
            }
        }
    }

    Section(
        "Your picture",
        "The picture at the top of the Home screen, and a small window that follows you over other apps while a call runs. " +
            "Choose one below, add your own, or make one with AI.",
    ) {
        SwitchRow("Show the picture on the Home screen", "At the top of the Home screen. Off: the animated globe is shown instead.", on) {
            on = it
            prefs.characterOn = it
        }
        SwitchRow("Small window over other apps during calls", "A window you can drag. A video plays on a loop in it. Needs \"Display over other apps\".", overlay) {
            overlay = it
            prefs.characterOverlay = it
        }
        if (overlay && !overlayOk) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Display over other apps is off.", style = MaterialTheme.typography.bodySmall, color = Pal.error, modifier = Modifier.weight(1f))
                LeoOutlinedButton(onClick = onOverlay) { Text("Allow") }
            }
        }
        Label("Size over other apps")
        Segmented(listOf("s" to "Small", "m" to "Medium", "l" to "Large"), size) {
            size = it
            prefs.characterSize = it
        }
    }

    Section("Choose a picture", "Tap one to use it.") {
        Grid(characters, 2) { c ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f).background(Pal.surface).pick(selected == c.id, shape) {
                    selected = c.id
                    prefs.characterId = c.id
                }) {
                    if (c.thumbRes != 0) {
                        Image(painterResource(c.thumbRes), null, Modifier.fillMaxWidth().aspectRatio(16f / 10f), contentScale = ContentScale.Crop)
                    } else {
                        ImageFromFile(c.thumbPath, Modifier.fillMaxWidth().aspectRatio(16f / 10f), maxSide = 500)
                    }
                }
                Text(
                    c.name + if (c.isVideo) "  (video)" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = Pal.text,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (!c.builtIn && selected == c.id) {
                    LeoOutlinedButton(onClick = {
                        CharacterStore.remove(prefs, c)
                        selected = prefs.characterId
                        version++
                    }) { Text("Remove") }
                }
            }
        }
    }

    Section("Add my own", "Choose a picture, or a video for the call window (it loops with the sound off; the Home screen shows its first picture). Up to 80 MB.") {
        LeoButton(
            onClick = {
                error = null
                pickMedia(arrayOf("video/*", "image/*")) { uri ->
                    if (uri != null) {
                        busy = true
                        scope.launch(Dispatchers.IO) {
                            val failure = try {
                                val ch = CharacterStore.addFromUri(ctx, prefs, uri)
                                Handler(Looper.getMainLooper()).post {
                                    selected = ch.id
                                    prefs.characterId = ch.id
                                }
                                null
                            } catch (e: Exception) {
                                e.message ?: "The file could not be added."
                            }
                            Handler(Looper.getMainLooper()).post {
                                busy = false
                                error = failure
                                version++
                            }
                        }
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Please wait..." else "Add a video or picture") }
    }

    Section("Make one with AI", "Uses your Gemini key. The picture is still. For a moving window, add a video above.") {
        Segmented(listOf("g" to "Girls", "b" to "Boys"), if (boys) "b" else "g") { boys = it == "b" }
        (if (boys) AiArt.boys else AiArt.girls).chunked(2).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (title, subject) ->
                    LeoOutlinedButton(onClick = { makeCharacter(title, subject) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(title, maxLines = 1) }
                }
                repeat(2 - row.size) { Box(modifier = Modifier.weight(1f)) {} }
            }
        }
        OutlinedTextField(
            value = custom,
            onValueChange = { custom = it },
            label = { Text("Or describe your own") },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            minLines = 2,
        )
        LeoButton(onClick = { makeCharacter("My character", custom) }, enabled = !busy && custom.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(if (busy) "Making it..." else "Make character")
        }
        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), color = Pal.accent)
    }
    error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Pal.error, modifier = Modifier.padding(top = 8.dp)) }
}
