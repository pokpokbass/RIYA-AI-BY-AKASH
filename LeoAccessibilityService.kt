package com.shery.leo

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Lets RIYA act on the screen when the user asks: read what is written, tap a button by its text,
 * type into a box, scroll, press Back/Home, and tap the first YouTube result. It never records or
 * stores anything; screen text is only read when a request needs it.
 */
class LeoAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        try {
            ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (_: Exception) {
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            AppGuard.onForeground(this, event.packageName?.toString())
        }
    }

    override fun onInterrupt() {}

    /** When the screen goes off, apps locked by RIYA lock again. */
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            AppGuard.screenOff()
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        try { unregisterReceiver(screenOff) } catch (_: Exception) {}
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** The package of the app in front right now, or null. */
    fun foregroundPackage(): String? = rootInActiveWindow?.packageName?.toString()

    /** Taps the first video in YouTube's search results. True if a tap was sent. */
    fun tapFirstYoutubeVideo(): Boolean {
        val root = rootInActiveWindow ?: return false
        if (root.packageName?.toString() != "com.google.android.youtube") return false
        val nodes = ArrayList<AccessibilityNodeInfo>()
        collect(root, nodes, 0)
        val rect = Rect()
        fun top(n: AccessibilityNodeInfo): Int {
            n.getBoundsInScreen(rect)
            return rect.top
        }
        // Video results are described like "<title> - 3 minutes - <channel> ... - play video".
        var candidates = nodes.filter {
            it.contentDescription?.toString()?.contains("play video", ignoreCase = true) == true && top(it) > 250
        }
        if (candidates.isEmpty()) {
            candidates = nodes.filter {
                val d = it.contentDescription?.toString() ?: ""
                d.length >= 30 && !d.contains("short", ignoreCase = true) && it.isClickable && top(it) > 250
            }
        }
        val first = candidates.minByOrNull { top(it) } ?: return false
        return clickUp(first)
    }

    // ── Reading and controlling the screen ───────────────────────────────────

    /** Everything readable on the current screen, top to bottom. Passwords are skipped. */
    fun readScreen(): String {
        val root = rootInActiveWindow ?: return ""
        val lines = LinkedHashSet<String>()
        gather(root, lines, 0)
        if (lines.isEmpty()) return ""
        return ("[" + (root.packageName ?: "app") + "]\n" + lines.joinToString("\n")).take(4000)
    }

    private fun gather(node: AccessibilityNodeInfo, out: MutableSet<String>, depth: Int) {
        if (depth > 60 || out.size > 300) return
        if (!node.isVisibleToUser) return
        if (!node.isPassword) {
            val text = node.text?.toString()?.trim()
            if (!text.isNullOrEmpty()) {
                out.add(text)
            } else {
                val desc = node.contentDescription?.toString()?.trim()
                if (!desc.isNullOrEmpty()) out.add(desc)
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            gather(child, out, depth + 1)
        }
    }

    /** Taps the button, link or item whose text matches. */
    fun tapText(text: String): Boolean {
        if (text.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(text) ?: return false
        for (m in matches) if (clickUp(m)) return true
        return false
    }

    /** Types into the focused text box, or the first one on screen. */
    fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findEditable(root, 0) ?: return false
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findEditable(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > 40) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findEditable(child, depth + 1)?.let { return it }
        }
        return null
    }

    /** back | home | recents | notifications | quick_settings | lock */
    fun pressButton(name: String): Boolean {
        val action = when (name.lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "lock" -> if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_LOCK_SCREEN else return false
            else -> return false
        }
        return performGlobalAction(action)
    }

    /** direction: down (see later content) or up. */
    fun scrollScreen(direction: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findScrollable(root, 0) ?: return false
        val action = if (direction.lowercase() == "up") {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }
        return target.performAction(action)
    }

    private fun findScrollable(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > 40) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findScrollable(child, depth + 1)?.let { return it }
        }
        return null
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>, depth: Int) {
        if (depth > 40) return
        if (!node.contentDescription.isNullOrEmpty()) out.add(node)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collect(child, out, depth + 1)
        }
    }

    /** Clicks the node, or the nearest clickable parent. */
    private fun clickUp(start: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = start
        var steps = 0
        while (cur != null && steps < 7) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            cur = cur.parent
            steps++
        }
        return false
    }

    companion object {
        @Volatile var instance: LeoAccessibilityService? = null
    }
}
