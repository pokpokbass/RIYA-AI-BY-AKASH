package com.shery.leo

import android.content.Context

/** "Stop everything": ends the call, stops Guard, Vision and background jobs, and pauses the secretary for an hour. */
object EmergencyStop {
    const val PAUSE_MS = 60L * 60 * 1000

    fun run(context: Context) {
        val rt = LeoRuntime
        rt.init(context)
        ActivityLog.add(LogCat.ERROR, "Stop everything was pressed.")
        rt.live.stop()
        rt.groq.stop()
        GuardService.stop(context)
        rt.prefs.guardOn = false
        VisionService.stop(context)
        rt.prefs.visionControl = false
        TaskStore.cancelAll()
        TaskService.stop(context)
        rt.prefs.secretaryPausedUntil = System.currentTimeMillis() + PAUSE_MS
    }
}
