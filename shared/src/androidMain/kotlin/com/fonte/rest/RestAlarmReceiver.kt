package com.fonte.rest

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fonte.platform.MediaPause
import com.fonte.platform.RestTimer

/** Reçoit l'alarme de fin de récup, et le « Passer » et le « Série faite » de la notification. */
class RestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            RestTimer.ACTION_DONE -> RestTimer.finish(
                intent.getStringExtra(RestTimer.EXTRA_LABEL) ?: "",
                intent.getBooleanExtra(RestTimer.EXTRA_PAUSE, false)
            )
            // « Passer » : la série commence tout de suite, le podcast s'arrête.
            RestTimer.ACTION_SKIP -> {
                RestTimer.cancel()
                if (intent.getBooleanExtra(RestTimer.EXTRA_PAUSE, false)) MediaPause.hold()
            }
            RestTimer.ACTION_LOG -> RestTimer.logFromNotification()
        }
    }
}
