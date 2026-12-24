package com.shery.leo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

/** Hears that the phone is ringing and hands the caller's number to the secretary. */
class CallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        if (intent.getStringExtra(TelephonyManager.EXTRA_STATE) != TelephonyManager.EXTRA_STATE_RINGING) return
        @Suppress("DEPRECATION")
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        if (number.isNullOrBlank()) return // Android sends a second broadcast that carries the number
        val pending = goAsync()
        val app = context.applicationContext
        val worker = Thread({
            try {
                SecretaryEngine.onIncomingCall(app, number) { pending.finish() }
            } catch (_: Exception) {
                pending.finish()
            }
        }, "leo-call")
        worker.isDaemon = true
        worker.start()
    }
}
