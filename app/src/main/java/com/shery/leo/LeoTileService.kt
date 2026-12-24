package com.shery.leo

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** The "Call RIYA" tile in the quick settings: starts a call, or hangs up when one is running. */
class LeoTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        LeoRuntime.init(this)
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        tile.label = "Call RIYA"
        tile.state = if (LeoRuntime.callActive() || LeoRuntime.serviceRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.icon = android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_tile_call)
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        LeoRuntime.init(this)
        val running = LeoRuntime.callActive() || LeoRuntime.serviceRunning
        when {
            running -> LeoService.send(this, LeoService.ACTION_SESSION_STOP)
            // Setup not done or no microphone permission yet: open the app, where it can be given.
            !LeoRuntime.prefs.setupDone || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
                openApp()
            else -> LeoService.send(this, LeoService.ACTION_SESSION_START)
        }
        refresh()
    }

    @Suppress("DEPRECATION")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
