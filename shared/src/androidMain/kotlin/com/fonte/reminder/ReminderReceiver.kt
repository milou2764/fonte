package com.fonte.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fonte.platform.Reminders

/** Reçoit l'alarme du rappel de séance. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Reminders.ACTION_REMIND) Reminders.fire()
    }
}

/**
 * Au redémarrage du téléphone, les alarmes sont perdues. Recevoir ce signal suffit :
 * il démarre l'app, dont le démarrage repose le rappel.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}
