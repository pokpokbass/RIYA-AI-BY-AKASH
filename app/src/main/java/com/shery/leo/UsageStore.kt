package com.shery.leo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Counts what you use each day (call minutes, chat requests to Groq and Gemini, pictures) and warns when a budget you
 * set is close. It only counts on this phone; it does not know any provider's own limits.
 */
object UsageStore {
    class Day(val callSec: Int, val groq: Int, val gemini: Int, val images: Int) {
        val chat get() = groq + gemini
    }

    private lateinit var app: Context
    private lateinit var prefs: Prefs
    private lateinit var sp: SharedPreferences
    private val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)

    fun attach(context: Context, prefs: Prefs) {
        app = context.applicationContext
        this.prefs = prefs
        sp = app.getSharedPreferences("sigma_usage", Context.MODE_PRIVATE)
    }

    private fun key(day: String, metric: String) = "$day:$metric"
    private fun today() = fmt.format(Calendar.getInstance().time)

    /** Forgets every day's counts. */
    @Synchronized
    fun clear() {
        if (::sp.isInitialized) sp.edit().clear().apply()
    }

    fun addCallSeconds(seconds: Int) = bump("call", seconds.coerceAtLeast(0))
    fun addChat(provider: String) = bump(if (provider == "groq") "groq" else "gemini", 1)
    fun addImage() = bump("img", 1)

    @Synchronized
    private fun bump(metric: String, by: Int) {
        if (!::sp.isInitialized || by == 0) return
        val day = today()
        sp.edit().putInt(key(day, metric), sp.getInt(key(day, metric), 0) + by).apply()
        warnIfClose(day)
    }

    fun day(day: String): Day = Day(
        sp.getInt(key(day, "call"), 0), sp.getInt(key(day, "groq"), 0),
        sp.getInt(key(day, "gemini"), 0), sp.getInt(key(day, "img"), 0),
    )

    fun today(): Day = if (::sp.isInitialized) day(today()) else Day(0, 0, 0, 0)

    /** The last [n] days, newest first, as (yyyy-MM-dd, usage). */
    fun lastDays(n: Int): List<Pair<String, Day>> {
        if (!::sp.isInitialized) return emptyList()
        val cal = Calendar.getInstance()
        val pretty = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return (0 until n).map {
            val d = day(fmt.format(cal.time))
            val label = pretty.format(cal.time)
            cal.add(Calendar.DAY_OF_MONTH, -1)
            label to d
        }
    }

    /** 0 = fine, 1 = at 80% of the budget, 2 = budget reached. */
    fun level(used: Int, budget: Int): Int = when {
        budget <= 0 -> 0
        used >= budget -> 2
        used * 10 >= budget * 8 -> 1
        else -> 0
    }

    private fun warnIfClose(day: String) {
        val d = day(day)
        check(day, "call", d.callSec / 60, prefs.budgetCallMin, "call minutes")
        check(day, "chat", d.chat, prefs.budgetChat, "chat requests")
        check(day, "img", d.images, prefs.budgetImages, "pictures")
    }

    private fun check(day: String, metric: String, used: Int, budget: Int, name: String) {
        val level = level(used, budget)
        val seen = sp.getInt(key(day, "warned_$metric"), 0)
        if (level <= seen) return
        sp.edit().putInt(key(day, "warned_$metric"), level).apply()
        val text = if (level == 2) "Today's budget for $name is used up ($used of $budget)."
        else "Today's budget for $name is nearly used up ($used of $budget)."
        ActivityLog.add(LogCat.ERROR, text)
        try {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("sigma_usage", "RIYA usage", NotificationManager.IMPORTANCE_DEFAULT))
            nm.notify(
                3000 + metric.hashCode().and(0xff),
                android.app.Notification.Builder(app, "sigma_usage")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("RIYA usage")
                    .setContentText(text)
                    .setAutoCancel(true)
                    .build(),
            )
        } catch (_: Exception) {
        }
    }
}
