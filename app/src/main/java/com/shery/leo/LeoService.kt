package com.shery.leo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat

/**
 * Hosts the call with RIYA. It keeps running with the screen off or the app closed, until the
 * user hangs up (notification button or the mic button) or the call ends. Android requires the
 * notification while the microphone is in use.
 */
class LeoService : Service() {
    private var cpuLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        LeoRuntime.init(this)
        LeoRuntime.serviceRunning = true
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "RIYA call", NotificationManager.IMPORTANCE_LOW),
        )
        LeoRuntime.live.onEnded = { shutdown() }
        LeoRuntime.groq.onEnded = { shutdown() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val rt = LeoRuntime
        // A foreground service must call startForeground quickly, whatever the command is.
        if (!goForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        LeoRuntime.syncGlow()
        when (intent?.action) {
            ACTION_SESSION_START -> {
                val groqVoice = rt.useGroqVoice()
                when {
                    groqVoice && rt.prefs.groqKeys().isEmpty() -> {
                        rt.ui.error = "Add a Groq key in Settings first (the Groq voice engine needs it)."
                        shutdown()
                    }
                    !groqVoice && rt.prefs.geminiKey.isBlank() -> {
                        rt.ui.error = "Add your Gemini API key in Settings first."
                        shutdown()
                    }
                    else -> {
                        acquireLocks()
                        if (groqVoice) rt.groq.start() else rt.live.start()
                    }
                }
            }
            ACTION_SESSION_STOP -> when {
                rt.live.isActive() -> rt.live.stop()
                rt.groq.isActive() -> rt.groq.stop()
                else -> shutdown()
            }
            ACTION_STOP_ALL -> {
                EmergencyStop.run(this)
                shutdown()
            }
            else -> if (!rt.callActive()) shutdown()
        }
        return START_NOT_STICKY
    }

    private fun shutdown() {
        releaseLocks()
        LeoRuntime.serviceRunning = false
        LeoRuntime.syncGlow()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Keeps the CPU and Wi-Fi awake for the whole call, so it survives screen-off. */
    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        try {
            if (cpuLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                cpuLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "leo:call").apply {
                    setReferenceCounted(false)
                }
            }
            cpuLock?.acquire(LOCK_TIMEOUT_MS)
        } catch (_: Exception) {
        }
        try {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "leo:call").apply {
                    setReferenceCounted(false)
                }
            }
            wifiLock?.acquire()
        } catch (_: Exception) {
        }
    }

    private fun releaseLocks() {
        try { if (cpuLock?.isHeld == true) cpuLock?.release() } catch (_: Exception) {}
        try { if (wifiLock?.isHeld == true) wifiLock?.release() } catch (_: Exception) {}
    }

    @Suppress("DEPRECATION")
    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopAll = PendingIntent.getService(
            this, 2, Intent(this, LeoService::class.java).setAction(ACTION_STOP_ALL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val hangUp = PendingIntent.getService(
            this, 1, Intent(this, LeoService::class.java).setAction(ACTION_SESSION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Call with RIYA")
            .setContentText("In call")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Hang up", hangUp)
            .addAction(android.R.drawable.ic_delete, "Stop everything", stopAll)
            .build()
    }

    private fun goForeground(): Boolean = try {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notification())
        }
        true
    } catch (e: Exception) {
        LeoRuntime.ui.error = "The call service could not start: ${e.message ?: e.javaClass.simpleName}"
        false
    }

    override fun onDestroy() {
        LeoRuntime.serviceRunning = false
        LeoRuntime.syncGlow()
        LeoRuntime.live.onEnded = null
        LeoRuntime.groq.onEnded = null
        LeoRuntime.live.stop()
        LeoRuntime.groq.stop()
        releaseLocks()
        super.onDestroy()
    }

    companion object {
        const val ACTION_SESSION_START = "com.shery.leo.SESSION_START"
        const val ACTION_SESSION_STOP = "com.shery.leo.SESSION_STOP"
        const val ACTION_STOP_ALL = "com.shery.leo.STOP_ALL"
        private const val CHANNEL = "sigma_call"
        private const val NOTIF_ID = 1001
        private const val LOCK_TIMEOUT_MS = 3 * 60 * 60 * 1000L

        fun send(context: Context, action: String) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, LeoService::class.java).setAction(action),
            )
        }
    }
}
