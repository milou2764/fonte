package com.fonte

import android.app.Application
import com.fonte.data.Repo
import com.fonte.data.Reminder
import com.fonte.platform.AppContext
import com.fonte.platform.CreatineReminder
import com.fonte.platform.Reminders
import com.fonte.platform.refreshWidgets

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContext.init(this)
        Repo.init()
        // Le rappel de séance se repose à chaque démarrage, redémarrage du téléphone compris.
        Repo.profile().let { Reminders.apply(Reminder.parseDays(it.reminderDays), it.reminderHour) }
        // Le rappel de créatine aussi : du jour s'il manque, sinon du lendemain.
        CreatineReminder.refresh()
        // Le widget suit le jour qui commence : séance du jour et avancement à jour dès l'ouverture.
        refreshWidgets()
    }
}
