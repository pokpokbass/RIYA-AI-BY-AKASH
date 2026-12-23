package com.shery.leo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService

/**
 * Hand scrolling in other apps. Started by the user from Settings (while RIYA is on screen), it keeps the
 * front camera open with a visible notification: swipe your hand up and the page scrolls down, and back.
 * It only scrolls; it never taps anything.
 */
class VisionService : LifecycleService() {
    private val main = Handler(Looper.getMainLooper())
    private var tracker: HandTracker? = null

    override fun onCreate() {
        super.onCreate()
        LeoRuntime.init(this)
        if (!VisionModel.isInstalled(this) || !startAsForeground()) {
            stopSelf()
            return
        }
        running = true
        val prefs = LeoRuntime.prefs
        tracker = HandTracker(
            context = this,
            sensitivity = { prefs.swipeSens },
            onState = { VisionHub.state = it },
            onSwipe = { swipe ->
                // A hand moving up scrolls the page down (like pushing the page up with a finger).
                val direction = if (swipe == Swipe.UP) "down" else "up"
                main.post { LeoAccessibilityService.instance?.scrollScreen(direction) }
            },
        ).also { it.start(this, null) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            LeoRuntime.prefs.visionControl = false
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground(): Boolean {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "RIYA Vision", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val off = PendingIntent.getService(
            this, 3, Intent(this, VisionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        @Suppress("DEPRECATION")
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Vision control is on")
            .setContentText("The camera watches your hand to scroll other apps.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Turn off", off)
            .build()
        return try {
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
            } else {
                startForeground(NOTIF_ID, n)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun onDestroy() {
        running = false
        tracker?.stop()
        tracker = null
        VisionHub.reset()
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false
        private const val CHANNEL = "sigma_vision"
        private const val NOTIF_ID = 1003
        private const val ACTION_STOP = "com.shery.leo.VISION_STOP"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, VisionService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VisionService::class.java))
        }
    }
}
