package com.shery.leo

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder

/** Used when the app is built without Vision: the service exists (the manifest names it) but never runs. */
@Suppress("UNUSED_PARAMETER")
class VisionService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopSelf()
        return START_NOT_STICKY
    }

    companion object {
        const val running = false

        fun start(context: Context) {}

        fun stop(context: Context) {}
    }
}
