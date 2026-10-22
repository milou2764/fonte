package com.fonte.platform

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fonte.data.Reminder
import com.fonte.data.Repo
import com.fonte.i18n.S
import com.fonte.reminder.ReminderReceiver
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * Le rappel de séance sur Android : une alarme au prochain jour choisi, à l'heure
 * choisie. À l'échéance, si aucune série n'a été faite aujourd'hui, une notification
 * annonce la séance du jour ; puis l'alarme suivante est posée. L'app la repose aussi
 * à chaque démarrage (y compris celui qui suit un redémarrage du téléphone).
 */
actual object Reminders {
    const val ACTION_REMIND = "com.fonte.reminder.REMIND"
    private const val CHANNEL = "session_reminder"
    private const val NOTIFICATION_ID = 2
    private const val REQUEST = 10
    private const val WINDOW_MS = 10 * 60 * 1000L

    private val context: Context get() = AppContext.context

    actual fun apply(days: Set<Int>, hour: Int) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = alarmIntent(context)
        alarms.cancel(pending)
        val zone = TimeZone.currentSystemDefault()
        val next = Reminder.next(Clock.System.now().toLocalDateTime(zone), days, hour) ?: return
        val at = next.toInstant(zone).toEpochMilliseconds()
        // À l'heure dite quand le téléphone l'autorise ; sinon dans une fenêtre de dix
        // minutes, plutôt que l'heure de battement qu'Android prend par défaut.
        if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms()) {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, pending)
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    /** L'alarme a sonné : prévenir si la séance du jour n'est pas faite, puis poser la suivante. */
    fun fire() {
        val profile = Repo.profile()
        val done = Repo.sessionFor()?.let { Repo.sessionSets(it).isNotEmpty() } == true
        if (!done) notifySession()
        apply(Reminder.parseDays(profile.reminderDays), profile.reminderHour)
    }

    private fun notifySession() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, S.t("rappel_canal"), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val day = Repo.activeProgram()?.let { Repo.suggestedProgramDay(it) }
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val open = launch?.let {
            PendingIntent.getActivity(context, REQUEST + 1, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(com.fonte.shared.R.drawable.ic_dumbbell)
            .setContentTitle(S.t("rappel_titre"))
            .setContentText(day?.let { "${it.title} · ${it.durationLabel}" } ?: S.t("rappel_texte"))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // Permission retirée entre le contrôle et l'appel : on se tait.
        }
    }

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
