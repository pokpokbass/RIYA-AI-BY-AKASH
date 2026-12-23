package com.shery.leo

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** Everything the user sets, kept in this app's private storage. */
class Prefs(private val sp: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences("sigma_prefs", Context.MODE_PRIVATE),
    )

    var geminiKey: String
        get() = SecureStore.decryptString(sp.getString("gemini_key", "") ?: "")
        set(v) { sp.edit().putString("gemini_key", SecureStore.encryptString(v.trim())).apply() }

    /** Saved for the next version (Groq-based mode); not used by the live voice yet. */
    var groqKey: String
        get() = SecureStore.decryptString(sp.getString("groq_key", "") ?: "")
        set(v) { sp.edit().putString("groq_key", SecureStore.encryptString(v.trim())).apply() }

    var voice: String
        get() = sp.getString("voice", "Aoede") ?: "Aoede"
        set(v) { sp.edit().putString("voice", v).apply() }

    /** Empty = pick the newest Gemini Live model automatically. */
    var model: String
        get() = sp.getString("model", "") ?: ""
        set(v) { sp.edit().putString("model", v.trim()).apply() }

    /** auto | ur | hi | en */
    var language: String
        get() = sp.getString("language", "auto") ?: "auto"
        set(v) { sp.edit().putString("language", v).apply() }

    /** The character's picture is shown at the top of the Home screen. */
    var characterOn: Boolean
        get() = sp.getBoolean("character_on", true)
        set(v) { sp.edit().putBoolean("character_on", v).apply() }
    /** The character's small window over other apps during a call. */
    var characterOverlay: Boolean
        get() = sp.getBoolean("character_overlay", true)
        set(v) { sp.edit().putBoolean("character_overlay", v).apply() }
    var characterId: String
        get() = sp.getString("character_id", "neon") ?: "neon"
        set(v) { sp.edit().putString("character_id", v).apply() }

    /** "s", "m" or "l": the width of the character over other apps. */
    var characterSize: String
        get() = sp.getString("character_size", "m") ?: "m"
        set(v) { sp.edit().putString("character_size", v).apply() }
    var charX: Int
        get() = sp.getInt("char_x", -1)
        set(v) { sp.edit().putInt("char_x", v).apply() }
    var charY: Int
        get() = sp.getInt("char_y", -1)
        set(v) { sp.edit().putInt("char_y", v).apply() }

    /** The characters the user added (id, name, kind, file, shape), as JSON. */
    var charactersJson: String
        get() = sp.getString("characters_json", "[]") ?: "[]"
        set(v) { sp.edit().putString("characters_json", v).apply() }

    /** "none" (the theme's own background), "p:<name>" (drawn by the app) or "f:<file>" (a picture). */
    var wallpaperId: String
        get() = sp.getString("wallpaper_id", "none") ?: "none"
        set(v) { sp.edit().putString("wallpaper_id", v).apply() }

    /** How much a wallpaper is darkened so the text stays readable (0..80). */
    var wallpaperDim: Int
        get() = sp.getInt("wallpaper_dim", 40)
        set(v) { sp.edit().putInt("wallpaper_dim", v.coerceIn(0, 80)).apply() }

    /** The first-run privacy notice has been read. */
    var privacySeen: Boolean
        get() = sp.getBoolean("privacy_seen", false)
        set(v) { sp.edit().putBoolean("privacy_seen", v).apply() }

    /** Forgets every setting and key: the app is as new again. */
    fun clearAll() {
        sp.edit().clear().apply()
    }

    /** Which voice engine a call uses: "auto", "live" (Gemini Live) or "groq" (Whisper + chat + speech). */
    var voiceEngine: String
        get() = sp.getString("voice_engine", "auto") ?: "auto"
        set(v) { sp.edit().putString("voice_engine", v).apply() }

    /** Daily budgets the user sets (0 = no budget). RIYA warns when one is close; no provider limits are assumed. */
    var budgetCallMin: Int
        get() = sp.getInt("budget_call_min", 0)
        set(v) { sp.edit().putInt("budget_call_min", v.coerceAtLeast(0)).apply() }
    var budgetChat: Int
        get() = sp.getInt("budget_chat", 0)
        set(v) { sp.edit().putInt("budget_chat", v.coerceAtLeast(0)).apply() }
    var budgetImages: Int
        get() = sp.getInt("budget_images", 0)
        set(v) { sp.edit().putInt("budget_images", v.coerceAtLeast(0)).apply() }

    /** The secretary is paused until this time (epoch ms), set by "Stop everything". */
    var secretaryPausedUntil: Long
        get() = sp.getLong("secretary_paused_until", 0L)
        set(v) { sp.edit().putLong("secretary_paused_until", v).apply() }

    fun secretaryPaused(): Boolean = System.currentTimeMillis() < secretaryPausedUntil

    /** RIYA asks for a clear yes before she presses Send on a file for WhatsApp. */
    var confirmFileSend: Boolean
        get() = sp.getBoolean("confirm_file_send", true)
        set(v) { sp.edit().putBoolean("confirm_file_send", v).apply() }

    /** RIYA locks the apps in [lockedApps] (needs the Accessibility service). */
    var lockOtherApps: Boolean
        get() = sp.getBoolean("lock_other_apps", false)
        set(v) { sp.edit().putBoolean("lock_other_apps", v).apply() }

    var lockedApps: Set<String>
        get() = sp.getStringSet("locked_apps", emptySet())?.toSet() ?: emptySet()
        set(v) { sp.edit().putStringSet("locked_apps", HashSet(v)).apply() }

    /** Seconds an unlocked app stays open after you leave it. 0 = lock again every time. */
    var lockOtherGrace: Int
        get() = sp.getInt("lock_other_grace", 30)
        set(v) { sp.edit().putInt("lock_other_grace", v.coerceAtLeast(0)).apply() }

    /** A stranger who cannot unlock is warned out loud and the owner is alerted (the Guard settings). */
    var lockAlert: Boolean
        get() = sp.getBoolean("lock_alert", true)
        set(v) { sp.edit().putBoolean("lock_alert", v).apply() }

    /** A small floating globe over other apps during a call (needs "Display over other apps"). */
    var floatBubble: Boolean
        get() = sp.getBoolean("float_bubble", true)
        set(v) { sp.edit().putBoolean("float_bubble", v).apply() }

    /** Where the floating button was left (pixels from the top left); -1 = not moved yet. */
    var bubbleX: Int
        get() = sp.getInt("bubble_x", -1)
        set(v) { sp.edit().putInt("bubble_x", v).apply() }
    var bubbleY: Int
        get() = sp.getInt("bubble_y", -1)
        set(v) { sp.edit().putInt("bubble_y", v).apply() }

    /** Show a tiny camera picture in the corner of the Vision screen. */
    var visionPreview: Boolean
        get() = sp.getBoolean("vision_preview", true)
        set(v) { sp.edit().putBoolean("vision_preview", v).apply() }

    /** Hand scrolling in other apps is on (the Vision service runs). */
    var visionControl: Boolean
        get() = sp.getBoolean("vision_control", false)
        set(v) { sp.edit().putBoolean("vision_control", v).apply() }

    /** 0.5 (needs a big swipe) .. 1.5 (a small swipe is enough). */
    var swipeSens: Float
        get() = sp.getFloat("swipe_sens", 1f)
        set(v) { sp.edit().putFloat("swipe_sens", v.coerceIn(0.4f, 2f)).apply() }

    /** Language of the app's menus and buttons ("en" or a code from [I18n.languages]). */
    var appLang: String
        get() = sp.getString("app_lang", "en") ?: "en"
        set(v) { sp.edit().putString("app_lang", v).apply() }

    /** Minutes of silence (from both sides) before a call hangs up by itself. 0 = never. */
    var callIdleMin: Int
        get() = sp.getInt("call_idle_min", 15)
        set(v) { sp.edit().putInt("call_idle_min", v.coerceAtLeast(0)).apply() }

    /** Send the microphone to Gemini only while the user is speaking (saves data and quota). */
    var voiceGate: Boolean
        get() = sp.getBoolean("voice_gate", true)
        set(v) { sp.edit().putBoolean("voice_gate", v).apply() }

    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false)
        set(v) { sp.edit().putBoolean("setup_done", v).apply() }

    /** Used to turn a local number like 0322... into an international one for WhatsApp. */
    var countryCode: String
        get() = sp.getString("country_code", "92") ?: "92"
        set(v) { sp.edit().putString("country_code", v.filter { it.isDigit() }).apply() }

    /** What the assistant is called in her own replies. */
    var assistantName: String
        get() = sp.getString("assistant_name", "Leo") ?: "Leo"
        set(v) { sp.edit().putString("assistant_name", v.trim().ifBlank { "Leo" }).apply() }

    /** Id from [PERSONALITIES]. */
    var personality: String
        get() = sp.getString("personality", "normal") ?: "normal"
        set(v) { sp.edit().putString("personality", v).apply() }

    /** short | balanced | detailed */
    var style: String
        get() = sp.getString("style", "balanced") ?: "balanced"
        set(v) { sp.edit().putString("style", v).apply() }

    /** Playback speed of her voice, 0.8 - 2.0. */
    var speed: Float
        get() = sp.getFloat("speed", 1f)
        set(v) { sp.edit().putFloat("speed", v.coerceIn(0.8f, 2f)).apply() }

    /** Voice volume 0 - 1. */
    var volume: Float
        get() = sp.getFloat("volume", 1f)
        set(v) { sp.edit().putFloat("volume", v.coerceIn(0f, 1f)).apply() }

    /** Start listening as soon as the app opens. */
    var autoListen: Boolean
        get() = sp.getBoolean("auto_listen", false)
        set(v) { sp.edit().putBoolean("auto_listen", v).apply() }

    var groqModel: String
        get() = sp.getString("groq_model", "openai/gpt-oss-120b") ?: "openai/gpt-oss-120b"
        set(v) { sp.edit().putString("groq_model", v.trim().ifBlank { "openai/gpt-oss-120b" }).apply() }

    /** Used for typed chat when no Groq key is set. */
    var geminiChatModel: String
        get() = sp.getString("gemini_chat_model", "gemini-2.5-flash") ?: "gemini-2.5-flash"
        set(v) { sp.edit().putString("gemini_chat_model", v.trim().ifBlank { "gemini-2.5-flash" }).apply() }

    var imageModel: String
        get() = sp.getString("image_model", "gemini-2.5-flash-image") ?: "gemini-2.5-flash-image"
        set(v) { sp.edit().putString("image_model", v.trim().ifBlank { "gemini-2.5-flash-image" }).apply() }

    // ── Security: app lock, owner name, Guard mode ───────────────────────────────

    var appLock: Boolean
        get() = sp.getBoolean("app_lock", false)
        set(v) { sp.edit().putBoolean("app_lock", v).apply() }

    /** system (fingerprint, face or phone PIN) | face (RIYA's own check) */
    var lockMethod: String
        get() = sp.getString("lock_method", "system") ?: "system"
        set(v) { sp.edit().putString("lock_method", v).apply() }

    /** Seconds in the background before the lock returns. 0 = every time. */
    var lockTimeout: Int
        get() = sp.getInt("lock_timeout", 30)
        set(v) { sp.edit().putInt("lock_timeout", v).apply() }

    /** Hide RIYA in the recent-apps list and block screenshots. */
    var hideRecents: Boolean
        get() = sp.getBoolean("hide_recents", false)
        set(v) { sp.edit().putBoolean("hide_recents", v).apply() }

    /** The owner's own name, which RIYA says out loud in Guard mode. */
    var ownerName: String
        get() = sp.getString("owner_name", "") ?: ""
        set(v) { sp.edit().putString("owner_name", v.trim()).apply() }

    var guardOn: Boolean
        get() = sp.getBoolean("guard_on", false)
        set(v) { sp.edit().putBoolean("guard_on", v).apply() }

    /** The second number that gets the SMS (and the call) when someone else uses the phone. */
    var guardNumber: String
        get() = sp.getString("guard_number", "") ?: ""
        set(v) { sp.edit().putString("guard_number", v.trim()).apply() }

    var guardCall: Boolean
        get() = sp.getBoolean("guard_call", false)
        set(v) { sp.edit().putBoolean("guard_call", v).apply() }

    var guardSpeak: Boolean
        get() = sp.getBoolean("guard_speak", true)
        set(v) { sp.edit().putBoolean("guard_speak", v).apply() }

    /** 1 (lenient) to 5 (strict). */
    var guardSensitivity: Int
        get() = sp.getInt("guard_sensitivity", 3)
        set(v) { sp.edit().putInt("guard_sensitivity", v.coerceIn(1, 5)).apply() }

    /** An address of your own bot or server that is told about every alert. */
    var webhookUrl: String
        get() = sp.getString("webhook_url", "") ?: ""
        set(v) { sp.edit().putString("webhook_url", v.trim()).apply() }

    var webhookSecret: String
        get() = SecureStore.decryptString(sp.getString("webhook_secret", "") ?: "")
        set(v) { sp.edit().putString("webhook_secret", SecureStore.encryptString(v.trim())).apply() }

    var webhookPhoto: Boolean
        get() = sp.getBoolean("webhook_photo", false)
        set(v) { sp.edit().putBoolean("webhook_photo", v).apply() }

    // ── Secretary: WhatsApp auto-reply and call handling (full edition) ─────────

    var secretaryOn: Boolean
        get() = sp.getBoolean("secretary_on", false)
        set(v) { sp.edit().putBoolean("secretary_on", v).apply() }

    var waReply: Boolean
        get() = sp.getBoolean("wa_reply", true)
        set(v) { sp.edit().putBoolean("wa_reply", v).apply() }

    /** ai | fixed */
    var replyMode: String
        get() = sp.getString("reply_mode", "ai") ?: "ai"
        set(v) { sp.edit().putString("reply_mode", v).apply() }

    /** How the assistant refers to the owner when she speaks for him. */
    var bossName: String
        get() = sp.getString("boss_name", "Boss") ?: "Boss"
        set(v) { sp.edit().putString("boss_name", v.trim().ifBlank { "Boss" }).apply() }

    /** off | reject | answer */
    var callMode: String
        get() = sp.getString("call_mode", "off") ?: "off"
        set(v) { sp.edit().putString("call_mode", v).apply() }

    /** Minutes before the same person gets another automatic reply. */
    var cooldownMin: Int
        get() = sp.getInt("cooldown_min", 30)
        set(v) { sp.edit().putInt("cooldown_min", v.coerceIn(1, 600)).apply() }

    var notifyMe: Boolean
        get() = sp.getBoolean("notify_me", true)
        set(v) { sp.edit().putBoolean("notify_me", v).apply() }

    /** Also handle callers who are not in the contacts. */
    var handleUnknown: Boolean
        get() = sp.getBoolean("handle_unknown", false)
        set(v) { sp.edit().putBoolean("handle_unknown", v).apply() }

    /** Contacts the secretary answers for, as "Name::number1,number2". */
    var secretaryContacts: Set<String>
        get() = sp.getStringSet("secretary_contacts", emptySet())?.toSet() ?: emptySet()
        set(v) { sp.edit().putStringSet("secretary_contacts", HashSet(v)).apply() }

    /** Id from THEMES. */
    var theme: String
        get() = sp.getString("theme", "violet_pro") ?: "violet_pro"
        set(v) { sp.edit().putString("theme", v).apply() }

    /** Id from GlobeStyle. */
    var globe: String
        get() = sp.getString("globe", "classic") ?: "classic"
        set(v) { sp.edit().putString("globe", v).apply() }

    /** Coloured light running around the screen edges. */
    var edgeGlow: Boolean
        get() = sp.getBoolean("edge_glow", true)
        set(v) { sp.edit().putBoolean("edge_glow", v).apply() }

    /** Packages the user allowed RIYA to open. Only used once [appsConfigured] is true. */
    var selectedApps: Set<String>
        get() = sp.getStringSet("selected_apps", emptySet())?.toSet() ?: emptySet()
        set(v) { sp.edit().putStringSet("selected_apps", HashSet(v)).apply() }

    /** False until the user has been through the app list once (then every app is allowed). */
    var appsConfigured: Boolean
        get() = sp.getBoolean("apps_configured", false)
        set(v) { sp.edit().putBoolean("apps_configured", v).apply() }

    /** The Groq field may hold several keys (commas, spaces or new lines); they take turns. */
    fun groqKeys(): List<String> = groqKey.split(',', ' ', '\n', ';').map { it.trim() }.filter { it.length > 8 }

    /** Everything worth backing up (including the API keys). */
    fun toJson(): JSONObject = JSONObject()
        .put("gemini_key", geminiKey)
        .put("groq_key", groqKey)
        .put("voice", voice)
        .put("model", model)
        .put("language", language)
        .put("country_code", countryCode)
        .put("call_idle_min", callIdleMin)
        .put("app_lang", appLang)
        .put("character_on", characterOn)
        .put("character_overlay", characterOverlay)
        .put("character_size", characterSize)
        .put("wallpaper_dim", wallpaperDim)
        .put("voice_engine", voiceEngine)
        .put("budget_call_min", budgetCallMin)
        .put("budget_chat", budgetChat)
        .put("budget_images", budgetImages)
        .put("lock_other_grace", lockOtherGrace)
        .put("lock_alert", lockAlert)
        .put("locked_apps", org.json.JSONArray(lockedApps.toList()))
        .put("float_bubble", floatBubble)
        .put("vision_preview", visionPreview)
        .put("swipe_sens", swipeSens.toDouble())
        .put("voice_gate", voiceGate)
        .put("assistant_name", assistantName)
        .put("personality", personality)
        .put("style", style)
        .put("speed", speed.toDouble())
        .put("volume", volume.toDouble())
        .put("auto_listen", autoListen)
        .put("groq_model", groqModel)
        .put("gemini_chat_model", geminiChatModel)
        .put("image_model", imageModel)
        .put("apps_configured", appsConfigured)
        .put("theme", theme)
        .put("secretary_on", secretaryOn)
        .put("app_lock", appLock)
        .put("lock_method", lockMethod)
        .put("lock_timeout", lockTimeout)
        .put("hide_recents", hideRecents)
        .put("owner_name", ownerName)
        .put("guard_number", guardNumber)
        .put("guard_call", guardCall)
        .put("guard_speak", guardSpeak)
        .put("guard_sensitivity", guardSensitivity)
        .put("webhook_url", webhookUrl)
        .put("webhook_secret", webhookSecret)
        .put("webhook_photo", webhookPhoto)
        .put("wa_reply", waReply)
        .put("reply_mode", replyMode)
        .put("boss_name", bossName)
        .put("call_mode", callMode)
        .put("cooldown_min", cooldownMin)
        .put("notify_me", notifyMe)
        .put("handle_unknown", handleUnknown)
        .put("secretary_contacts", org.json.JSONArray(secretaryContacts.toList()))
        .put("globe", globe)
        .put("edge_glow", edgeGlow)
        .put("selected_apps", org.json.JSONArray(selectedApps.toList()))

    fun fromJson(j: JSONObject) {
        if (j.has("gemini_key")) geminiKey = j.optString("gemini_key")
        if (j.has("groq_key")) groqKey = j.optString("groq_key")
        if (j.has("voice")) voice = j.optString("voice", "Aoede")
        if (j.has("model")) model = j.optString("model")
        if (j.has("language")) language = j.optString("language", "auto")
        if (j.has("country_code")) countryCode = j.optString("country_code", "92")
        if (j.has("vision_preview")) visionPreview = j.optBoolean("vision_preview", true)
        if (j.has("swipe_sens")) swipeSens = j.optDouble("swipe_sens", 1.0).toFloat()
        if (j.has("float_bubble")) floatBubble = j.optBoolean("float_bubble", true)
        if (j.has("lock_other_grace")) lockOtherGrace = j.optInt("lock_other_grace", 30)
        if (j.has("lock_alert")) lockAlert = j.optBoolean("lock_alert", true)
        j.optJSONArray("locked_apps")?.let { a -> lockedApps = (0 until a.length()).map { a.getString(it) }.toSet() }
        if (j.has("voice_engine")) voiceEngine = j.optString("voice_engine", "auto")
        if (j.has("budget_call_min")) budgetCallMin = j.optInt("budget_call_min", 0)
        if (j.has("budget_chat")) budgetChat = j.optInt("budget_chat", 0)
        if (j.has("budget_images")) budgetImages = j.optInt("budget_images", 0)
        if (j.has("character_on")) characterOn = j.optBoolean("character_on", true)
        if (j.has("character_overlay")) characterOverlay = j.optBoolean("character_overlay", true)
        if (j.has("character_size")) characterSize = j.optString("character_size", "m")
        if (j.has("wallpaper_dim")) wallpaperDim = j.optInt("wallpaper_dim", 40)
        if (j.has("app_lang")) appLang = j.optString("app_lang", "en")
        if (j.has("call_idle_min")) callIdleMin = j.optInt("call_idle_min", 15)
        if (j.has("voice_gate")) voiceGate = j.optBoolean("voice_gate", true)
        if (j.has("assistant_name")) assistantName = j.optString("assistant_name")
        if (j.has("personality")) personality = j.optString("personality", "normal")
        if (j.has("style")) style = j.optString("style", "balanced")
        if (j.has("speed")) speed = j.optDouble("speed", 1.0).toFloat()
        if (j.has("volume")) volume = j.optDouble("volume", 1.0).toFloat()
        if (j.has("auto_listen")) autoListen = j.optBoolean("auto_listen", false)
        if (j.has("groq_model")) groqModel = j.optString("groq_model")
        if (j.has("gemini_chat_model")) geminiChatModel = j.optString("gemini_chat_model")
        if (j.has("image_model")) imageModel = j.optString("image_model")
        if (j.has("apps_configured")) appsConfigured = j.optBoolean("apps_configured", false)
        if (j.has("theme")) theme = j.optString("theme", "violet_pro")
        if (j.has("secretary_on")) secretaryOn = j.optBoolean("secretary_on", false)
        if (j.has("app_lock")) appLock = j.optBoolean("app_lock", false)
        if (j.has("lock_method")) lockMethod = j.optString("lock_method", "system")
        if (j.has("lock_timeout")) lockTimeout = j.optInt("lock_timeout", 30)
        if (j.has("hide_recents")) hideRecents = j.optBoolean("hide_recents", false)
        if (j.has("owner_name")) ownerName = j.optString("owner_name")
        if (j.has("guard_number")) guardNumber = j.optString("guard_number")
        if (j.has("guard_call")) guardCall = j.optBoolean("guard_call", false)
        if (j.has("guard_speak")) guardSpeak = j.optBoolean("guard_speak", true)
        if (j.has("guard_sensitivity")) guardSensitivity = j.optInt("guard_sensitivity", 3)
        if (j.has("webhook_url")) webhookUrl = j.optString("webhook_url")
        if (j.has("webhook_secret")) webhookSecret = j.optString("webhook_secret")
        if (j.has("webhook_photo")) webhookPhoto = j.optBoolean("webhook_photo", false)
        if (j.has("wa_reply")) waReply = j.optBoolean("wa_reply", true)
        if (j.has("reply_mode")) replyMode = j.optString("reply_mode", "ai")
        if (j.has("boss_name")) bossName = j.optString("boss_name", "Boss")
        if (j.has("call_mode")) callMode = j.optString("call_mode", "off")
        if (j.has("cooldown_min")) cooldownMin = j.optInt("cooldown_min", 30)
        if (j.has("notify_me")) notifyMe = j.optBoolean("notify_me", true)
        if (j.has("handle_unknown")) handleUnknown = j.optBoolean("handle_unknown", false)
        j.optJSONArray("secretary_contacts")?.let { arr ->
            val set = HashSet<String>()
            for (i in 0 until arr.length()) set.add(arr.optString(i))
            secretaryContacts = set
        }
        if (j.has("globe")) globe = j.optString("globe", "classic")
        if (j.has("edge_glow")) edgeGlow = j.optBoolean("edge_glow", true)
        j.optJSONArray("selected_apps")?.let { arr ->
            val set = HashSet<String>()
            for (i in 0 until arr.length()) set.add(arr.optString(i))
            selectedApps = set
        }
    }
}
