package com.fonte.rest

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Reçoit l'alarme de fin de récup, et le « Passer » de la notification. */
class RestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            RestTimer.ACTION_DONE ->
                RestTimer.finish(context, intent.getStringExtra(RestTimer.EXTRA_LABEL) ?: "")
            RestTimer.ACTION_SKIP -> RestTimer.cancel(context)
        }
    }
}
