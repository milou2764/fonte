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
import com.fonte.data.Creatine
import com.fonte.data.Repo
import com.fonte.i18n.S
import com.fonte.reminder.CreatineReceiver
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * Le rappel de créatine sur Android : une alarme à l'heure choisie, le jour même si la
 * prise manque encore, sinon le lendemain. À l'échéance, une notification si elle
 * manque toujours, avec « Prise » pour la cocher sans ouvrir l'app.
 */
actual object CreatineReminder {
    const val ACTION_REMIND = "com.fonte.creatine.REMIND"
    const val ACTION_TAKEN = "com.fonte.creatine.TAKEN"
    private const val CHANNEL = "creatine_reminder"
    private const val NOTIFICATION_ID = 3
    private const val REQUEST_ALARM = 20
    private const val REQUEST_TAKEN = 21
    private const val REQUEST_OPEN = 22
    private const val WINDOW_MS = 10 * 60 * 1000L

    private val context: Context get() = AppContext.context

    actual fun refresh() {
        // Hors de l'app (tests sur la JVM), rien à poser.
        if (!AppContext.ready) return
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = alarmIntent()
        alarms.cancel(pending)
        val profile = Repo.profile()
        val taken = Repo.creatineTaken()
        if (taken || !profile.creatine) NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        if (!profile.creatine) return
        val zone = TimeZone.currentSystemDefault()
        val at = Creatine.nextReminder(Clock.System.now().toLocalDateTime(zone), profile.creatineHour, taken)
            .toInstant(zone).toEpochMilliseconds()
        if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms()) {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, pending)
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    /** L'alarme a sonné : prévenir si la prise manque, puis poser la suivante. */
    fun fire() {
        if (Repo.profile().creatine && !Repo.creatineTaken()) notifyMissing()
        refresh()
    }

    private fun notifyMissing() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, S.t("creatine_canal"), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val taken = PendingIntent.getBroadcast(
            context, REQUEST_TAKEN,
            Intent(context, CreatineReceiver::class.java).setAction(ACTION_TAKEN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, REQUEST_OPEN, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(com.fonte.shared.R.drawable.ic_dumbbell)
            .setContentTitle(S.t("creatine_titre"))
            .setContentText(S.t("creatine_rappel"))
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, S.t("creatine_prise"), taken)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // Permission retirée entre le contrôle et l'appel : on se tait.
        }
    }

    private fun alarmIntent(): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST_ALARM,
            Intent(context, CreatineReceiver::class.java).setAction(ACTION_REMIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
