package com.shery.leo

import android.content.Context
import android.os.Build

/** The facts shown in Settings > About. Change them here. */
object AppInfo {
    const val APP_NAME = "RIYA AI BY AKASH"
    const val DEVELOPER_NAME = "SHERY"
    const val OWNER_NAME = "SHERY"

    // Contact and support
    const val WHATSAPP_CHANNEL_URL = "https://whatsapp.com/channel/0029VbDDDhv2phHJ93j5NE3e"
    const val WHATSAPP_NUMBER = "923220966956" // international format, no plus sign
    const val SUPPORT_EMAIL = "sheryoiix@gmail.com"
    const val INSTAGRAM_USER = "thew_sh3rry"

    /** A link to the setup video (for example on YouTube). Leave it empty and the row is hidden. */
    const val SETUP_VIDEO_URL = ""

    /** A link to the privacy policy on a web page (the Play Store asks for one). Empty: only the text inside the app. */
    const val PRIVACY_POLICY_URL = ""

    fun versionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }

    @Suppress("DEPRECATION")
    fun versionCode(context: Context): Long = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    } catch (_: Exception) {
        0L
    }

    fun edition(): String = if (BuildConfig.FULL) "Full" else "Lite"

    /** What a tester can send to the developer: the build and the phone model. No name, no ID, no data of yours. */
    fun diagnostics(context: Context, prefs: Prefs): String = listOf(
        "RIYA " + versionName(context) + " (" + versionCode(context) + ")",
        "Edition: " + edition() + (if (HandTracker.supported) ", with hand tracking" else ", without hand tracking"),
        "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")",
        "Phone: " + Build.MANUFACTURER + " " + Build.MODEL,
        "Processor: " + (Build.SUPPORTED_ABIS.firstOrNull() ?: "?"),
        "Voice engine: " + prefs.voiceEngine,
        "App language: " + prefs.appLang,
    ).joinToString("\n")
}
