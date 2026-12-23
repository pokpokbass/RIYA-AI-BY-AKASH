package com.shery.leo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.ContextCompat

/**
 * Runs the jobs from [TaskStore] one after another, with the screen off or the app closed: the assistant
 * uses its tools until the job is done, then a notification carries the result.
 */
class TaskService : Service() {
    private val lock = Any()
    private val main = Handler(Looper.getMainLooper())
    private var worker: Thread? = null
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        LeoRuntime.init(this)
        lastStartId = startId
        if (!goForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        synchronized(lock) {
            if (worker == null) {
                worker = Thread({ drain() }, WORKER_NAME).apply {
                    isDaemon = true
                    start()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun drain() {
        while (true) {
            val task = synchronized(lock) {
                TaskStore.nextQueued().also { if (it == null) worker = null }
            } ?: break
            run(task)
        }
        main.post {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(lastStartId)
        }
    }

    private fun run(task: BgTask) {
        TaskStore.update(task.id, TaskState.RUNNING)
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "leo:task").apply { setReferenceCounted(false) }
        try {
            wake.acquire(10 * 60 * 1000L)
            val rt = LeoRuntime
            val system = personaPrompt(rt.prefs, spoken = false) + CHAT_TOOL_HINT + SCREEN_TOOL_HINT + RESEARCH_HINT + FILE_HINT + SMART_HINT +
                BACKGROUND_NOTE + MemoryStore.promptBlock(task.text) + appsHint(rt.tools.allowedAppLabels())
            val answer = ChatEngine(rt.prefs, rt.tools)
                .reply(listOf(ChatMsg(true, task.text)), system, useTools = true, maxTokens = 1500)
            TaskStore.update(task.id, TaskState.DONE, answer)
            notifyDone(task, answer, ok = true)
        } catch (e: Exception) {
            val message = e.message ?: "The job failed."
            TaskStore.update(task.id, TaskState.FAILED, message)
            notifyDone(task, message, ok = false)
        } finally {
            try { if (wake.isHeld) wake.release() } catch (_: Exception) {}
        }
    }

    private fun channel(): NotificationManager {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL_WORK, "RIYA working", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_DONE, "RIYA results", NotificationManager.IMPORTANCE_DEFAULT))
        return nm
    }

    private fun open(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun goForeground(): Boolean {
        channel()
        val n = Notification.Builder(this, CHANNEL_WORK)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("RIYA is working in the background")
            .setContentText("You will get a notification when it is done.")
            .setContentIntent(open())
            .setOngoing(true)
            .build()
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_WORK, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIF_WORK, n)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun notifyDone(task: BgTask, text: String, ok: Boolean) {
        val n = Notification.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle(if (ok) "RIYA finished a job" else "RIYA could not finish a job")
            .setContentText(task.text.take(80))
            .setStyle(Notification.BigTextStyle().bigText(text.take(1500)))
            .setContentIntent(open())
            .setAutoCancel(true)
            .build()
        try {
            channel().notify((task.id % 100000).toInt() + 2000, n)
        } catch (_: Exception) {
        }
    }

    companion object {
        const val WORKER_NAME = "leo-task"
        private const val CHANNEL_WORK = "sigma_task_work"
        private const val CHANNEL_DONE = "sigma_task_done"
        private const val NOTIF_WORK = 1004
        private const val BACKGROUND_NOTE =
            " You are working in the background for the user, who is not looking at the screen. Do the whole job " +
                "with your tools, then reply with a short result for a notification (three sentences at most). " +
                "If something needs the screen, a permission or the user's decision, say exactly what is missing."

        fun stop(context: Context) {
            context.stopService(Intent(context, TaskService::class.java))
        }

        /** Queues a job and starts the service. Throws if Android refuses to start it. */
        fun enqueue(context: Context, text: String) {
            TaskStore.add(text)
            ContextCompat.startForegroundService(context, Intent(context, TaskService::class.java))
        }
    }
}
