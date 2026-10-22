package com.fonte

import android.app.Application
import com.fonte.data.Repo
import com.fonte.data.Reminder
import com.fonte.platform.AppContext
import com.fonte.platform.Reminders

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContext.init(this)
        Repo.init()
        // Le rappel de séance se repose à chaque démarrage, redémarrage du téléphone compris.
        Repo.profile().let { Reminders.apply(Reminder.parseDays(it.reminderDays), it.reminderHour) }
    }
}
