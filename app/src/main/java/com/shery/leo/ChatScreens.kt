package com.shery.leo

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("RIYA", text))
}

private fun shareText(ctx: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Typed chat with the assistant. `pending` is a message sent from the Home text box. */
@Composable
fun ChatScreen(
    engine: ChatEngine,
    prefs: Prefs,
    pending: String?,
    onPendingUsed: () -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val chat = ChatStore.current()
    val messages = chat?.messages ?: emptyList()
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || busy) return
        error = null
        ChatStore.append(ChatMsg(true, text))
        input = ""
        busy = true
        val id = ChatStore.currentId
        val history = ChatStore.current()?.messages ?: emptyList()
        val tools = LeoRuntime.tools
        val system = personaPrompt(prefs, spoken = false) + CHAT_TOOL_HINT + SCREEN_TOOL_HINT + RESEARCH_HINT + FILE_HINT + SMART_HINT +
            MemoryStore.promptBlock(text) + appsHint(tools.allowedAppLabels())
        val worker = Thread({
            var reply: String? = null
            var failure: String? = null
            try {
                // Plain phone commands run right here: instant, and they work without internet.
                val quick = OfflineCommands.tryRun(text, tools)
                if (quick != null) {
                    reply = quick
                } else if (!engine.hasKey()) {
                    failure = "Add a Groq or Gemini key in Settings first."
                } else {
                    reply = engine.reply(history, system)
                }
            } catch (e: Exception) {
                failure = e.message ?: "Something went wrong."
            }
            val r = reply
            val f = failure
            Handler(Looper.getMainLooper()).post {
                if (r != null && ChatStore.currentId == id) ChatStore.append(ChatMsg(false, r.ifBlank { "..." }))
                if (f != null) error = f
                busy = false
            }
        }, "leo-chat")
        worker.isDaemon = true
        worker.start()
    }

    LaunchedEffect(pending) {
        if (pending != null) {
            send(pending)
            onPendingUsed()
        }
    }

    val total = messages.size + if (busy) 1 else 0
    LaunchedEffect(total) {
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        ScreenHeader(chat?.title ?: "Nayi chat", onBack) {
            TextButton(onClick = {
                // Keep a short note of the chat that ends here.
                ChatStore.current()?.messages?.takeIf { it.size >= 4 }?.let { Summarizer.summarize("Chat", Summarizer.ofChat(it)) }
                ChatStore.newChat()
            }) { Text("+ New") }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (messages.isEmpty() && !busy) {
                item {
                    Text(
                        "Ask me anything. I can also do things on your phone, like \"Open YouTube\" or \"Call Dad\".",
                        color = Pal.textMuted,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
            items(messages) { m ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (m.fromUser) Alignment.End else Alignment.Start,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (m.fromUser) Pal.accent.copy(alpha = 0.22f) else Pal.surface)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(m.text, color = Pal.text, fontSize = 15.sp)
                    }
                    if (!m.fromUser) {
                        IconButton(onClick = { copyText(ctx, m.text) }) { Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = Pal.textMuted, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
            if (busy) {
                item { Text("Thinking...", color = Pal.textMuted, fontSize = 13.sp) }
            }
        }
        error?.let {
            Text(it, color = Pal.error, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Type a message...") },
                shape = RoundedCornerShape(26.dp),
                maxLines = 4,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { send(input) },
                enabled = !busy,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(if (busy) Pal.surface2 else Pal.accent),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = Color.White)
            }
        }
    }
}

/** Saved chats. Tap to continue one. */
@Composable
fun HistoryScreen(onOpen: () -> Unit, onBack: () -> Unit) {
    val fmt = remember { SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        ScreenHeader("History", onBack)
        if (ChatStore.chats.isEmpty()) {
            Text("No saved chats yet.", color = Pal.textMuted, fontSize = 14.sp)
        }
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ChatStore.chats.toList()) { c ->
                LeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        ChatStore.currentId = c.id
                        onOpen()
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(c.title, color = Pal.text, fontSize = 15.sp, maxLines = 1)
                            Text(
                                fmt.format(Date(c.updated)) + "  -  " + c.messages.size + " messages",
                                color = Pal.textMuted,
                                fontSize = 12.sp,
                            )
                        }
                        IconButton(onClick = { ChatStore.delete(c.id) }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Pal.textMuted) }
                    }
                }
            }
        }
    }
}

private val WRITE_KINDS = listOf(
    "Note" to "a short, tidy note",
    "Email" to "a polite, clear email with a subject line",
    "Code" to "working code with a one-line explanation",
    "Story" to "a short, engaging story",
    "Post" to "a catchy social media post",
    "Reply" to "a good reply message",
)

/** One-shot writing helper: notes, emails, code, stories, posts. */
@Composable
fun WriteScreen(engine: ChatEngine, prefs: Prefs, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var kind by remember { mutableStateOf(WRITE_KINDS[0].first) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun generate() {
        val request = input.trim()
        if (request.isEmpty() || busy) return
        if (!engine.hasKey()) {
            error = "Add a Groq or Gemini key in Settings first."
            return
        }
        error = null
        busy = true
        val what = WRITE_KINDS.first { it.first == kind }.second
        val system = "You are a writing assistant. Write $what for the user's request. " +
            "Reply with the finished text only, no preamble. Use the language the user wrote in."
        val worker = Thread({
            var out: String? = null
            var failure: String? = null
            try {
                out = engine.reply(listOf(ChatMsg(true, request)), system, useTools = false, maxTokens = 2000)
            } catch (e: Exception) {
                failure = e.message ?: "Something went wrong."
            }
            val o = out
            val f = failure
            Handler(Looper.getMainLooper()).post {
                if (o != null) result = o
                if (f != null) error = f
                busy = false
            }
        }, "leo-write")
        worker.isDaemon = true
        worker.start()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ScreenHeader("Write", onBack)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WRITE_KINDS.forEach { (label, _) ->
                if (kind == label) LeoButton(onClick = { kind = label }) { Text(label) }
                else LeoOutlinedButton(onClick = { kind = label }) { Text(label) }
            }
        }
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("What should I write?") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        LeoButton(onClick = { generate() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Writing..." else "Write")
        }
        error?.let { Text(it, color = Pal.error, fontSize = 13.sp) }
        if (result.isNotEmpty()) {
            LeoCard(modifier = Modifier.fillMaxWidth()) {
                Text(result, color = Pal.text, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    LeoOutlinedButton(onClick = { copyText(ctx, result) }) { Text("Copy") }
                    LeoOutlinedButton(onClick = { shareText(ctx, result) }) { Text("Share") }
                }
            }
        }
    }
}
