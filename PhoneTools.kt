package com.shery.leo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything RIYA can do on the phone. The voice model calls these by name. */
class PhoneTools(context: Context, private val prefs: Prefs) {
    data class Result(val ok: Boolean, val message: String)
    private data class Contact(val name: String, val number: String)

    private val ctx = context.applicationContext
    private val pm: PackageManager = ctx.packageManager

    // Lower-case app label -> package name. Built once in the background so "open X" is instant.
    @Volatile private var apps: Map<String, String>? = null

    fun warmUp() {
        val t = Thread({ appIndex() }, "leo-apps")
        t.isDaemon = true
        t.start()
    }

    data class AppInfo(val label: String, val pkg: String)

    /** Every app with a launcher icon, sorted by name (RIYA itself left out). */
    @Suppress("DEPRECATION")
    fun installedApps(): List<AppInfo> {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    /** The apps RIYA may open: the ones the user picked, or all of them before that choice. */
    private fun allowedIndex(): Map<String, String> {
        val all = appIndex()
        if (!prefs.appsConfigured) return all
        val allowed = prefs.selectedApps
        return all.filterValues { it in allowed }
    }

    /** Names of the allowed apps, for the assistant's instructions. */
    fun allowedAppLabels(): List<String> = allowedIndex().keys
        .map { k -> k.replaceFirstChar { c -> c.uppercase() } }
        .sorted()
        .take(120)

    @Suppress("DEPRECATION")
    private fun appIndex(): Map<String, String> {
        apps?.let { return it }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val map = HashMap<String, String>()
        for (ri in pm.queryIntentActivities(launcher, 0)) {
            map[ri.loadLabel(pm).toString().lowercase(Locale.ROOT)] = ri.activityInfo.packageName
        }
        apps = map
        return map
    }

    /** Runs a tool and writes what happened in the activity log (never the text of the screen or what was typed). */
    fun execute(name: String, args: JSONObject): Result {
        val shownArgs = when (name) {
            "type_text" -> "[typed text not logged]"
            else -> ActivityLog.clean(args.toString())
        }
        ActivityLog.add(LogCat.TOOL, "$name $shownArgs")
        val result = executeInner(name, args)
        val shownResult = when (name) {
            "read_screen" -> "[screen text not logged]"
            else -> ActivityLog.clean(result.message)
        }
        ActivityLog.add(if (result.ok) LogCat.TOOL else LogCat.ERROR, "$name -> " + (if (result.ok) "ok: " else "failed: ") + shownResult)
        return result
    }

    private fun executeInner(name: String, args: JSONObject): Result = try {
        when (name) {
            "open_app" -> openApp(args.optString("name"))
            "research" -> Research(prefs).run(args.optString("question"))
            "remember_fact" -> rememberFact(args.optString("text"))
            "recall" -> recall(args.optString("query"))
            "forget" -> forget(args.optString("query"))
            "find_files" -> findFiles(args.optString("query"))
            "share_file" -> shareFile(args.optString("path"))
            "confirm_send" -> {
                sendPendingSince = 0L
                Result(true, "Confirmed. You may press Send now.")
            }
            "run_in_background" -> runInBackground(args.optString("task"))
            "call_contact" -> call(args.optString("who"))
            "whatsapp_message" -> whatsapp(args.optString("to"), args.optString("text"))
            "youtube_search" -> view("https://www.youtube.com/results?search_query=" + Uri.encode(args.optString("query")), "Opened the YouTube search.")
            "read_screen" -> a11y { svc ->
                val text = svc.readScreen()
                if (text.isBlank()) Result(false, "Nothing readable was found on the screen.")
                else Result(true, text)
            }
            "tap_text" -> a11y { svc ->
                val t = args.optString("text")
                if (looksLikeSend(t) && sendNeedsConfirmation()) {
                    Result(
                        false,
                        "Not yet: tell the user which file goes to whom, wait for a clear yes, then call confirm_send. Then press Send.",
                    )
                } else if (svc.tapText(t)) Result(true, "Tapped \"$t\".")
                else Result(false, "Could not find \"$t\" on the screen, or it cannot be tapped.")
            }
            "type_text" -> a11y { svc ->
                if (svc.typeText(args.optString("text"))) Result(true, "Typed it.")
                else Result(false, "No text box found. Tap a text box first.")
            }
            "press_button" -> a11y { svc ->
                val b = args.optString("button")
                if (svc.pressButton(b)) Result(true, "Pressed $b.") else Result(false, "Could not press $b.")
            }
            "scroll_screen" -> a11y { svc ->
                if (svc.scrollScreen(args.optString("direction"))) Result(true, "Scrolled.")
                else Result(false, "Nothing to scroll here.")
            }
            "youtube_play" -> youtubePlay(args.optString("query"))
            "web_search" -> webSearch(args.optString("query"))
            "undo" -> undo(args.optString("what"))
            "cancel_alarm" -> cancelAlarm(args.optInt("hour", -1), args.optInt("minute", 0), args.optString("label"))
            "cancel_timer" -> cancelTimer()
            "open_alarms" -> openClockList("alarms")
            "maps_navigate" -> mapsNavigate(args.optString("destination"), args.optString("mode"))
            "maps_search" -> mapsSearch(args.optString("query"))
            "set_alarm" -> setAlarm(args.optInt("hour", -1), args.optInt("minute", 0), args.optString("label"))
            "set_timer" -> setTimer(args.optInt("seconds", 0), args.optString("label"))
            "torch" -> torch(args.optBoolean("on", true))
            "set_volume" -> setVolume(args.optInt("percent", 50))
            "get_time" -> Result(true, SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", Locale.getDefault()).format(Date()))
            else -> Result(false, "I cannot do this task: $name")
        }
    } catch (e: Exception) {
        Result(false, "The task failed: ${e.message ?: e.javaClass.simpleName}")
    }

    private inline fun a11y(block: (LeoAccessibilityService) -> Result): Result {
        val svc = LeoAccessibilityService.instance
            ?: return Result(false, "Accessibility is off. Turn it on for RIYA in Android settings.")
        return block(svc)
    }

    private fun launch(intent: Intent) {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun hasPerm(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    // ── Apps ────────────────────────────────────────────────────────────────

    private fun normalizeAppName(raw: String): String {
        val n = raw.trim().lowercase(Locale.ROOT)
        return when (n) {
            "yutub", "utube", "you tube", "youtub" -> "youtube"
            "watsapp", "whatsap", "whats app", "wtsp" -> "whatsapp"
            "insta" -> "instagram"
            "fb" -> "facebook"
            "kamera" -> "camera"
            "setting" -> "settings"
            "browser" -> "chrome"
            "map" -> "maps"
            "dialer" -> "phone"
            else -> n
        }
    }

    private fun openApp(raw: String): Result {
        val want = normalizeAppName(raw)
        if (want.isEmpty()) return Result(false, "Which app should I open?")
        var pkg = findApp(want, allowedIndex())
        if (pkg == null) {
            // The list of installed apps is kept from the first time it was read: read it again before giving up.
            apps = null
            pkg = findApp(want, allowedIndex())
        }
        pkg = pkg
            ?: return Result(
                false,
                if (findApp(want, appIndex()) != null) {
                    "You have not allowed the app \"$raw\". Choose apps in RIYA settings."
                } else {
                    "No app named \"$raw\" was found."
                },
            )
        return launchApp(pkg, raw)
    }

    /** Letters and digits only, lower case: "Instagram Lite" and "instagram-lite" match. */
    private fun squash(s: String) = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    /** The package for a spoken name: exact label, then prefix, containing, package words, then a small typo. */
    private fun findApp(want: String, index: Map<String, String>): String? {
        val w = squash(want)
        if (w.isEmpty()) return null
        val labels = index.entries.map { Triple(squash(it.key), it.value, it.key) }
        labels.firstOrNull { it.first == w }?.let { return it.second }
        labels.firstOrNull { it.first.startsWith(w) }?.let { return it.second }
        if (w.length >= 3) {
            labels.firstOrNull { it.first.contains(w) }?.let { return it.second }
            labels.firstOrNull { it.first.length > 2 && w.contains(it.first) }?.let { return it.second }
            index.values.firstOrNull { pkg -> pkg.split('.').any { squash(it) == w } }?.let { return it }
        }
        if (w.length >= 5) {
            val allowed = if (w.length >= 8) 2 else 1
            labels.filter { editDistance(it.first.take(w.length + 1), w) <= allowed }
                .minByOrNull { editDistance(it.first.take(w.length + 1), w) }?.let { return it.second }
        }
        return null
    }

    private fun editDistance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }

    @Suppress("DEPRECATION")
    private fun launchIntent(pkg: String): Intent? {
        pm.getLaunchIntentForPackage(pkg)?.let { return it }
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        val ri = pm.queryIntentActivities(main, 0).firstOrNull() ?: return null
        return Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(ri.activityInfo.packageName, ri.activityInfo.name)
    }

    /**
     * Opens the app. While RIYA is in the background Android often ignores a plain startActivity, so the
     * Accessibility service (which may start apps) is used when it is on, and the result is checked: the
     * answer only says "opened" when another app really came to the front.
     */
    private fun launchApp(pkg: String, label: String): Result {
        val intent = launchIntent(pkg) ?: return Result(false, "This app cannot be opened.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val svc = LeoAccessibilityService.instance
        val before = svc?.foregroundPackage()
        try {
            if (svc != null) svc.startActivity(intent) else ctx.startActivity(intent)
        } catch (e: Exception) {
            return Result(false, "Android would not open $label: ${e.message ?: e.javaClass.simpleName}")
        }
        if (svc == null || Looper.myLooper() == Looper.getMainLooper()) {
            return Result(true, "Asked Android to open $label.")
        }
        repeat(14) {
            try { Thread.sleep(150) } catch (_: InterruptedException) { return Result(true, "Asked Android to open $label.") }
            val now = svc.foregroundPackage()
            if (now == pkg || (now != null && now != before && now != ctx.packageName && now != "com.android.systemui")) {
                remember("opened $label") { goHome() }
                return Result(true, "Opened $label.")
            }
        }
        return Result(
            false,
            "Android did not bring $label to the front. Turn on \"Display over other apps\" for RIYA in Settings, then try again.",
        )
    }

    // ── Memory ────────────────────────────────────────────────────────────────

    private fun rememberFact(text: String): Result {
        if (text.isBlank()) return Result(false, "What should I remember?")
        MemoryStore.refuses(text)?.let { return Result(false, it) }
        val id = MemoryStore.addFact(text)
        if (id >= 0) remember("saved a fact") { MemoryStore.delete(id); Result(true, "Removed it from memory.") }
        return if (id >= 0) Result(true, "Saved.") else Result(false, "I could not save that.")
    }

    private fun recall(query: String): Result {
        val found = MemoryStore.search(query, 8)
        if (found.isEmpty()) return Result(true, "Nothing about that is saved.")
        val day = java.text.SimpleDateFormat("d MMM yyyy", Locale.US)
        return Result(true, found.joinToString("\n") { "- (" + day.format(java.util.Date(it.time)) + ", " + it.kind + ") " + it.text })
    }

    private fun forget(query: String): Result {
        if (query.isBlank()) return Result(false, "What should I forget?")
        val n = MemoryStore.forget(query)
        return Result(true, if (n == 0) "I had nothing saved about that." else "Forgot $n item" + (if (n == 1) "." else "s."))
    }

    // ── Files and WhatsApp ────────────────────────────────────────────────────

    private val files by lazy { FileTools(ctx) }

    /** Set when a file is waiting in WhatsApp's share screen: pressing Send then needs the user's yes first. */
    @Volatile private var sendPendingSince = 0L

    private fun sendNeedsConfirmation(): Boolean =
        prefs.confirmFileSend && sendPendingSince != 0L && SystemClock.elapsedRealtime() - sendPendingSince < 10 * 60 * 1000L

    private fun looksLikeSend(text: String): Boolean {
        val t = text.trim().lowercase(Locale.ROOT)
        return t == "send" || t.startsWith("send ") || t == "bhejo" || t == "forward"
    }

    private fun findFiles(query: String): Result {
        if (!files.hasAccess()) {
            return Result(false, "RIYA has no access to files yet. Turn on All files access in RIYA settings, under Phone control.")
        }
        if (query.isBlank()) return Result(false, "Which file? Tell me a name or a type like pdf or photo.")
        val found = files.find(query)
        if (found.isEmpty()) return Result(false, "No file matching \"$query\" was found.")
        val now = System.currentTimeMillis()
        val list = found.mapIndexed { i, f ->
            val days = ((now - f.modified) / 86_400_000L).toInt()
            "${i + 1}) ${f.file.name} - ${"%.1f".format(f.file.length() / 1_048_576f)} MB - " +
                (if (days <= 0) "today" else "$days days ago") + " - ${f.file.parentFile?.name ?: ""}\n   path: ${f.file.path}"
        }
        return Result(true, "Found:\n" + list.joinToString("\n"))
    }

    /** Opens WhatsApp's share screen with the file. The contact is then chosen by tapping the screen. */
    private fun shareFile(path: String): Result {
        if (!files.hasAccess()) {
            return Result(false, "RIYA has no access to files yet. Turn on All files access in RIYA settings, under Phone control.")
        }
        val (uri, mime) = files.uriFor(path) ?: return Result(false, "That file cannot be shared (not found, or not in shared storage).")
        val pkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pm.getLaunchIntentForPackage(it) != null }
            ?: return Result(false, "WhatsApp is not installed.")
        val intent = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val svc = LeoAccessibilityService.instance
        try {
            if (svc != null) svc.startActivity(intent) else ctx.startActivity(intent)
        } catch (e: Exception) {
            return Result(false, "WhatsApp would not open: ${e.message ?: e.javaClass.simpleName}")
        }
        sendPendingSince = SystemClock.elapsedRealtime()
        return Result(
            true,
            "WhatsApp's share screen is open with the file. Use read_screen, tap_text and type_text to find and select the " +
                "contact. Before pressing Send, tell the user which file goes to whom and wait for a clear yes, then call confirm_send.",
        )
    }

    private fun runInBackground(task: String): Result {
        if (Thread.currentThread().name == TaskService.WORKER_NAME) {
            return Result(false, "You are already working in the background. Just do the task.")
        }
        if (task.isBlank()) return Result(false, "What is the task?")
        return try {
            TaskService.enqueue(ctx, task)
            Result(true, "Started in the background. A notification will tell the user when it is done.")
        } catch (e: Exception) {
            Result(false, "The background job could not start: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    // ── Contacts, calls, WhatsApp ───────────────────────────────────────────

    private fun findContacts(query: String): List<Contact> {
        if (!hasPerm(Manifest.permission.READ_CONTACTS)) return emptyList()
        val out = ArrayList<Contact>()
        val cursor = ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%$query%"),
            null,
        )
        cursor?.use {
            while (it.moveToNext()) {
                out.add(Contact(it.getString(0) ?: "", it.getString(1) ?: ""))
            }
        }
        return out
    }

    /** A contact for "papa" / "Ali Khan" / "0322...", or an error message to read out. */
    private fun resolve(target: String): Pair<Contact?, String?> {
        val t = target.trim()
        if (t.isEmpty()) return Pair(null, "Who? Tell me a name.")
        if (t.count { it.isDigit() } >= 7) return Pair(Contact(t, t), null)
        if (!hasPerm(Manifest.permission.READ_CONTACTS)) {
            return Pair(null, "No permission to read contacts. Give RIYA the Contacts permission.")
        }
        val found = findContacts(t)
        if (found.isEmpty()) return Pair(null, "No contact named \"$t\" was found.")
        val exact = found.filter { it.name.equals(t, ignoreCase = true) }
        val starts = found.filter { it.name.startsWith(t, ignoreCase = true) }
        val pool = if (exact.isNotEmpty()) exact else if (starts.isNotEmpty()) starts else found
        val names = pool.map { it.name }.distinct()
        if (names.size > 1) {
            return Pair(null, "Kai contacts mile: ${names.take(4).joinToString(", ")}. Kis ko?")
        }
        return Pair(pool.first(), null)
    }

    private fun call(who: String): Result {
        val (contact, error) = resolve(who)
        if (contact == null) return Result(false, error ?: "Contact not found.")
        val uri = Uri.parse("tel:" + Uri.encode(contact.number))
        return if (hasPerm(Manifest.permission.CALL_PHONE)) {
            launch(Intent(Intent.ACTION_CALL, uri))
            Result(true, "${contact.name} ko call laga di.")
        } else {
            launch(Intent(Intent.ACTION_DIAL, uri))
            Result(true, "Opened the dialer with ${contact.name}'s number. Press the call button.")
        }
    }

    private fun whatsappDigits(number: String): String {
        val trimmed = number.trim()
        val digits = trimmed.filter { it.isDigit() }
        return when {
            trimmed.startsWith("+") -> digits
            digits.startsWith("00") -> digits.drop(2)
            digits.startsWith("0") -> prefs.countryCode + digits.drop(1)
            else -> digits
        }
    }

    private fun whatsapp(to: String, text: String): Result {
        val (contact, error) = resolve(to)
        if (contact == null) return Result(false, error ?: "Contact not found.")
        val digits = whatsappDigits(contact.number)
        if (digits.length < 8) return Result(false, "${contact.name}'s number does not look right.")
        var url = "https://wa.me/$digits"
        if (text.isNotBlank()) url += "?text=" + Uri.encode(text)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("com.whatsapp")
        return if (intent.resolveActivity(pm) != null) {
            launch(intent)
            Result(true, "Opened the WhatsApp chat with ${contact.name}, message ready. You need to press Send.")
        } else {
            launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            Result(true, "Opened the WhatsApp chat. You need to press Send.")
        }
    }

    // ── Web, alarms, device ─────────────────────────────────────────────────

    private fun view(url: String, done: String): Result {
        launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        return Result(true, done)
    }

    /** Opens YouTube search, then taps the first video through the accessibility service. */
    private fun youtubePlay(query: String): Result {
        if (query.isBlank()) return Result(false, "What should I play?")
        view("https://www.youtube.com/results?search_query=" + Uri.encode(query), "")
        val service = LeoAccessibilityService.instance
            ?: return Result(
                true,
                "Opened the YouTube search, but turning on Accessibility is needed to play the first video by itself. " +
                    "There is a button for it in the RIYA setup.",
            )
        Thread.sleep(2500) // let the results appear
        val deadline = SystemClock.elapsedRealtime() + 12000
        while (SystemClock.elapsedRealtime() < deadline) {
            if (service.tapFirstYoutubeVideo()) return Result(true, "Playing the first video.")
            Thread.sleep(700)
        }
        return Result(false, "The search opened, but I could not tap the first video. Please pick one yourself.")
    }

    private fun webSearch(query: String): Result {
        if (query.isBlank()) return Result(false, "What should I search for?")
        return view("https://www.google.com/search?q=" + Uri.encode(query), "Opened the Google search.")
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): Result {
        if (hour !in 0..23 || minute !in 0..59) return Result(false, "I did not understand the alarm time.")
        val name = label.ifBlank { "RIYA" }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, name)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        launch(intent)
        remember("alarm at %02d:%02d".format(hour, minute)) { cancelAlarm(hour, minute, name) }
        return Result(true, "Alarm set for %02d:%02d. I can cancel it if you ask.".format(hour, minute))
    }

    private fun setTimer(seconds: Int, label: String): Result {
        if (seconds <= 0) return Result(false, "How long should the timer run?")
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "RIYA" })
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        launch(intent)
        remember("timer for $seconds seconds") { cancelTimer() }
        return Result(true, "Timer set for $seconds seconds. I can cancel it if you ask.")
    }

    private fun torch(on: Boolean): Result {
        val r = torchRaw(on)
        if (r.ok) remember(if (on) "torch on" else "torch off") { torchRaw(!on) }
        return r
    }

    private fun torchRaw(on: Boolean): Result {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return Result(false, "This phone has no torch.")
        cm.setTorchMode(id, on)
        return Result(true, if (on) "Torch is on." else "Torch is off.")
    }

    private fun setVolume(percent: Int): Result {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val before = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max.coerceAtLeast(1)
        val r = setVolumeRaw(percent)
        remember("volume changed from $before%") { setVolumeRaw(before) }
        return r
    }

    private fun setVolumeRaw(percent: Int): Result {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val level = (max * percent.coerceIn(0, 100) / 100)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
        return Result(true, "Volume set to $percent%.")
    }

    // ── Undo and cancel ───────────────────────────────────────────────────────

    private val undoStack = ArrayDeque<Pair<String, () -> Result>>()

    /** Keeps a way to take back what was just done (the last 20 things). Calls, sent messages and files cannot be taken back. */
    private fun remember(what: String, undo: () -> Result) {
        synchronized(undoStack) {
            undoStack.addLast(what to undo)
            while (undoStack.size > 20) undoStack.removeFirst()
        }
    }

    private fun undo(what: String): Result {
        val w = what.trim().lowercase(Locale.ROOT)
        val entry = synchronized(undoStack) {
            if (w == "list") {
                return Result(true, if (undoStack.isEmpty()) "Nothing to undo." else undoStack.reversed().joinToString("\n") { "- " + it.first })
            }
            if (undoStack.isEmpty()) {
                return Result(true, "Nothing I did recently can be undone. A call, a sent message or a sent file cannot be taken back.")
            }
            val i = if (w.isEmpty()) undoStack.lastIndex else undoStack.indexOfLast { w in it.first.lowercase(Locale.ROOT) }
            if (i < 0) return Result(false, "I did not find a recent action about that. Ask for the list to see them.")
            undoStack.removeAt(i)
        }
        return try {
            val r = entry.second()
            Result(r.ok, "Undone: ${entry.first}. ${r.message}")
        } catch (e: Exception) {
            Result(false, "I could not undo ${entry.first}: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Start an activity even when RIYA is in the background: the Accessibility service may do that. */
    private fun begin(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val svc = LeoAccessibilityService.instance
        if (svc != null) svc.startActivity(intent) else ctx.startActivity(intent)
    }

    private fun goHome(): Result {
        val svc = LeoAccessibilityService.instance ?: return Result(false, "Press the home button yourself (Accessibility is off).")
        return if (svc.pressButton("home")) Result(true, "Went to the home screen.") else Result(false, "Could not press home.")
    }

    /** Asks the Clock app to remove an alarm by its time (or label). Android has no way to check the answer. */
    private fun cancelAlarm(hour: Int, minute: Int, label: String): Result {
        val action = if (Build.VERSION.SDK_INT >= 34) "android.intent.action.DELETE_ALARM" else AlarmClock.ACTION_DISMISS_ALARM
        val intent = Intent(action)
        if (hour in 0..23) {
            intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_TIME)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_IS_PM, hour >= 12)
        } else if (label.isNotBlank()) {
            intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_LABEL)
                .putExtra(AlarmClock.EXTRA_MESSAGE, label)
        } else {
            return Result(false, "Which alarm? Tell me its time.")
        }
        return try {
            begin(intent)
            Result(
                true,
                "I asked the Clock app to remove that alarm. Not every Clock app does it: if it is still in the list, " +
                    "call open_alarms and remove it on the screen with tap_text.",
            )
        } catch (e: Exception) {
            Result(false, "The Clock app would not do it (${e.message ?: e.javaClass.simpleName}). Call open_alarms and remove it on the screen.")
        }
    }

    private fun cancelTimer(): Result = try {
        begin(Intent("android.intent.action.DISMISS_TIMER"))
        Result(true, "I asked the Clock app to stop the timer. If it still runs, call open_alarms with the timers list.")
    } catch (e: Exception) {
        openClockList("timers")
    }

    private fun openClockList(which: String): Result = try {
        begin(Intent(if (which == "timers") "android.intent.action.SHOW_TIMERS" else AlarmClock.ACTION_SHOW_ALARMS))
        Result(true, "The $which list of the Clock app is open. Use read_screen and tap_text to change it.")
    } catch (e: Exception) {
        Result(false, "The Clock app could not be opened: ${e.message ?: e.javaClass.simpleName}")
    }

    // ── Maps ──────────────────────────────────────────────────────────────────

    private val mapsPackage = "com.google.android.apps.maps"

    /** Opens [intent] and, when the Accessibility service is on, checks that an app really came to the front. */
    private fun startAndCheck(intent: Intent, expectedPackage: String, label: String): Result {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val svc = LeoAccessibilityService.instance
        val before = svc?.foregroundPackage()
        try {
            if (svc != null) svc.startActivity(intent) else ctx.startActivity(intent)
        } catch (e: Exception) {
            return Result(false, "Android would not open $label: ${e.message ?: e.javaClass.simpleName}")
        }
        if (svc == null || Looper.myLooper() == Looper.getMainLooper()) return Result(true, "Asked Android to open $label.")
        repeat(14) {
            try { Thread.sleep(150) } catch (_: InterruptedException) { return Result(true, "Asked Android to open $label.") }
            val now = svc.foregroundPackage()
            if (now == expectedPackage || (now != null && now != before && now != ctx.packageName && now != "com.android.systemui")) {
                return Result(true, "Opened $label.")
            }
        }
        return Result(false, "Android did not bring $label to the front. Turn on \"Display over other apps\" for RIYA in Settings, then try again.")
    }

    private fun mapsInstalled() = pm.getLaunchIntentForPackage(mapsPackage) != null

    /** Turn-by-turn directions in Google Maps from where the user is now. [mode]: driving, walking, bicycling or transit. */
    private fun mapsNavigate(destination: String, mode: String): Result {
        val dest = destination.trim()
        if (dest.isEmpty()) return Result(false, "Where to?")
        val m = mode.lowercase(Locale.ROOT)
        val letter = when {
            m.startsWith("walk") -> "w"
            m.startsWith("bic") || m.startsWith("bike") -> "b"
            else -> "d"
        }
        val intent = if (m.startsWith("transit") || m.startsWith("bus") || m.startsWith("train")) {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&travelmode=transit&destination=" + Uri.encode(dest)))
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(dest) + "&mode=" + letter))
        }
        if (mapsInstalled()) intent.setPackage(mapsPackage)
        val r = startAndCheck(intent, mapsPackage, "Google Maps")
        if (r.ok) remember("directions to $dest") { goHome() }
        return if (r.ok) Result(true, "Directions to $dest are open in Google Maps. " + (if (letter == "d") "Navigation starts by itself." else "")) else r
    }

    /** Shows a place or a search ("petrol pump near me") on the map. */
    private fun mapsSearch(query: String): Result {
        val q = query.trim()
        if (q.isEmpty()) return Result(false, "What place should I look for?")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q)))
        if (mapsInstalled()) intent.setPackage(mapsPackage)
        val r = startAndCheck(intent, mapsPackage, "Google Maps")
        if (r.ok) remember("map search for $q") { goHome() }
        return if (r.ok) Result(true, "The map shows $q.") else r
    }

    companion object {
        private fun prop(type: String, description: String): JSONObject =
            JSONObject().put("type", type).put("description", description)

        private fun fn(
            name: String,
            description: String,
            props: List<Pair<String, JSONObject>> = emptyList(),
            required: List<String> = emptyList(),
        ): JSONObject {
            val o = JSONObject().put("name", name).put("description", description)
            if (props.isNotEmpty()) {
                val p = JSONObject()
                for ((k, v) in props) p.put(k, v)
                val params = JSONObject().put("type", "OBJECT").put("properties", p)
                if (required.isNotEmpty()) params.put("required", JSONArray(required))
                o.put("parameters", params)
            }
            return o
        }

        /** The tool list handed to the voice model. */
        fun declarations(): JSONArray = JSONArray()
            .put(fn("open_app", "Open an installed app by its name.",
                listOf("name" to prop("STRING", "App name, e.g. YouTube, WhatsApp, Camera, Settings")), listOf("name")))
            .put(fn("call_contact", "Phone a saved contact by name, or a phone number.",
                listOf("who" to prop("STRING", "Contact name or phone number")), listOf("who")))
            .put(fn("whatsapp_message", "Open a WhatsApp chat with a contact and prepare a message. The user presses send.",
                listOf(
                    "to" to prop("STRING", "Contact name or phone number"),
                    "text" to prop("STRING", "Message text to prefill (can be empty)"),
                ), listOf("to")))
            .put(fn("youtube_search", "Open YouTube search results for a query.",
                listOf("query" to prop("STRING", "What to search for")), listOf("query")))
            .put(fn("youtube_play", "Search YouTube and automatically play the first video.",
                listOf("query" to prop("STRING", "What to play, e.g. song name")), listOf("query")))
            .put(fn("web_search", "Search Google for something.",
                listOf("query" to prop("STRING", "What to search for")), listOf("query")))
            .put(fn("set_alarm", "Set an alarm at a clock time (24-hour).",
                listOf(
                    "hour" to prop("INTEGER", "Hour 0-23"),
                    "minute" to prop("INTEGER", "Minute 0-59"),
                    "label" to prop("STRING", "Optional label"),
                ), listOf("hour", "minute")))
            .put(fn("set_timer", "Start a countdown timer.",
                listOf(
                    "seconds" to prop("INTEGER", "Length in seconds"),
                    "label" to prop("STRING", "Optional label"),
                ), listOf("seconds")))
            .put(fn("undo", "Undo the last thing you did (alarm, timer, volume, torch, something you saved, an opened map), or the one that matches the words. what=list lists what can be undone.",
                listOf("what" to prop("STRING", "Words that name the action, or list. Empty = the last one")), emptyList()))
            .put(fn("cancel_alarm", "Cancel (remove) an alarm at a clock time.",
                listOf(
                    "hour" to prop("INTEGER", "Hour 0-23"),
                    "minute" to prop("INTEGER", "Minute 0-59"),
                    "label" to prop("STRING", "Optional label if the time is unknown"),
                ), emptyList()))
            .put(fn("cancel_timer", "Stop the running countdown timer."))
            .put(fn("open_alarms", "Open the Clock app's alarm list, to change or delete an alarm on the screen."))
            .put(fn("maps_navigate", "Start directions in Google Maps from where the user is now.",
                listOf(
                    "destination" to prop("STRING", "A place name or address"),
                    "mode" to prop("STRING", "driving, walking, bicycling or transit (default driving)"),
                ), listOf("destination")))
            .put(fn("maps_search", "Show a place or a search such as petrol pump near me on the map.",
                listOf("query" to prop("STRING", "The place or what to look for")), listOf("query")))
            .put(fn("torch", "Turn the phone torch (flashlight) on or off.",
                listOf("on" to prop("BOOLEAN", "true to turn on, false to turn off")), listOf("on")))
            .put(fn("set_volume", "Set the media volume.",
                listOf("percent" to prop("INTEGER", "Volume 0-100")), listOf("percent")))
            .put(fn("read_screen", "Read all the text currently visible on the phone screen. Use it when the user asks what is on the screen or what something says, then tell them in your own words."))
            .put(fn("tap_text", "Tap a button, link or item on the screen by the text it shows.",
                listOf("text" to prop("STRING", "The visible text of the item")), listOf("text")))
            .put(fn("type_text", "Type text into the text box that is open on the screen.",
                listOf("text" to prop("STRING", "Text to type")), listOf("text")))
            .put(fn("press_button", "Press a system button.",
                listOf("button" to prop("STRING", "One of: back, home, recents, notifications, quick_settings, lock")), listOf("button")))
            .put(fn("scroll_screen", "Scroll the current screen.",
                listOf("direction" to prop("STRING", "down or up")), listOf("direction")))
            .put(fn("research", "Research a serious, critical, technical, medical, legal, financial or safety question, or a recent fact, on the web before answering. Returns an answer with sources.",
                listOf("question" to prop("STRING", "The full question with all details the user gave")), listOf("question")))
            .put(fn("run_in_background", "Do a longer job in the background while the user does something else. A notification reports the result.",
                listOf("task" to prop("STRING", "Everything needed to do the job, with all details")), listOf("task")))
            .put(fn("find_files", "Find files on the phone by name or type (pdf, photo, video...). Returns up to six matches with their paths.",
                listOf("query" to prop("STRING", "Words from the file name and/or its type")), listOf("query")))
            .put(fn("share_file", "Open WhatsApp's share screen with one file, to send it to a contact. The contact is then chosen on screen.",
                listOf("path" to prop("STRING", "The path returned by find_files")), listOf("path")))
            .put(fn("confirm_send", "Call this only after the user clearly said yes to sending the file to that contact."))
            .put(fn("remember_fact", "Save something about the user to remember for next time, when they ask you to remember it. Never save passwords, PINs, codes or card numbers.",
                listOf("text" to prop("STRING", "The fact, as a short plain sentence")), listOf("text")))
            .put(fn("recall", "Search what you saved about the user and notes about what you did together before.",
                listOf("query" to prop("STRING", "Words to look for")), listOf("query")))
            .put(fn("forget", "Forget the saved facts about something, when the user asks.",
                listOf("query" to prop("STRING", "Words that identify the facts to forget")), listOf("query")))
            .put(fn("get_time", "Get the current date and time."))
    }
}
