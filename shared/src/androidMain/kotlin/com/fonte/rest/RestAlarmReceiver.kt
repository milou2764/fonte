package com.fonte.rest

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fonte.platform.RestTimer

/** Reçoit l'alarme de fin de récup, et le « Passer » de la notification. */
class RestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            RestTimer.ACTION_DONE ->
                RestTimer.finish(intent.getStringExtra(RestTimer.EXTRA_LABEL) ?: "")
            RestTimer.ACTION_SKIP -> RestTimer.cancel()
        }
    }
}
