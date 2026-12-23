package com.shery.leo

import android.content.Context
import android.content.Intent
import android.os.SystemClock

/**
 * Locks other apps the user chose. The Accessibility service reports which app came to the front; if it is a
 * locked app that was not just unlocked, RIYA's lock screen is put on top of it. Nothing about which apps you
 * use is saved or sent anywhere. Main thread only.
 */
object AppGuard {
    private val openUntil = HashMap<String, Long>()
    private var current: String? = null
    private var shownAt = 0L

    private fun ignored(context: Context, pkg: String): Boolean =
        pkg == context.packageName || pkg == "android" || pkg == "com.android.systemui" || pkg.contains("inputmethod")

    fun onForeground(context: Context, pkg: String?) {
        if (pkg.isNullOrBlank() || ignored(context, pkg)) return
        LeoRuntime.init(context)
        val prefs = LeoRuntime.prefs
        val now = SystemClock.elapsedRealtime()
        val previous = current
        if (previous != null && previous != pkg && openUntil[previous] == Long.MAX_VALUE) {
            // You left an unlocked app: from now on the grace time runs.
            openUntil[previous] = now + prefs.lockOtherGrace * 1000L
        }
        current = pkg
        if (!prefs.lockOtherApps || pkg !in prefs.lockedApps) return
        if ((openUntil[pkg] ?: 0L) > now) {
            openUntil[pkg] = Long.MAX_VALUE // it stays open while it is in front
            return
        }
        // Never lock an app when there is no way to unlock it.
        if (!AppLock.usable(context, prefs)) return
        if (now - shownAt < 1200) return
        shownAt = now
        try {
            context.startActivity(
                Intent(context, AppLockActivity::class.java)
                    .putExtra(AppLockActivity.EXTRA_PKG, pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        } catch (_: Exception) {
        }
    }

    fun unlocked(pkg: String) {
        openUntil[pkg] = Long.MAX_VALUE
        current = pkg
    }

    /** The screen went off: every app is locked again. */
    fun screenOff() {
        openUntil.clear()
        current = null
    }
}
