package com.fonte.platform

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fonte.data.NextSet
import com.fonte.data.Repo
import com.fonte.data.nowMillis
import com.fonte.i18n.S
import com.fonte.rest.RestAlarmReceiver

/**
 * Compte à rebours de récupération, visible hors de l'app.
 *
 * Il ne tourne pas dans un service : une notification « chronomètre » du système
 * décompte toute seule dans le volet, et une alarme réveille l'app à l'échéance pour
 * sonner. L'app peut donc être fermée, l'écran éteint, la récup finit quand même.
 *
 * Les deux notifications disent la série qui vient, visibles écran verrouillé, avec
 * « Série faite » pour l'enregistrer telle que prévue sans déverrouiller : la récup
 * suivante repart aussitôt.
 */
actual object RestTimer {

    private val context: Context get() = AppContext.context

    private const val CHANNEL_RUNNING = "rest_running"
    private const val CHANNEL_DONE = "rest_done"
    private const val NOTIFICATION_ID = 1
    /**
     * La fin de récup a son propre identifiant : posée à la place du compte à rebours
     * (même identifiant, « alerter une fois »), Android la prenait pour une mise à jour
     * et ne sonnait ni ne vibrait.
     */
    private const val DONE_ID = 4
    private const val REQUEST_ALARM = 1
    private const val REQUEST_SKIP = 2
    private const val REQUEST_OPEN = 3
    private const val REQUEST_LOG = 4

    const val ACTION_DONE = "com.fonte.rest.DONE"
    const val ACTION_SKIP = "com.fonte.rest.SKIP"
    const val ACTION_LOG = "com.fonte.rest.LOG"
    const val EXTRA_LABEL = "label"
    const val EXTRA_PAUSE = "pause_media"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_RUNNING, "Récupération en cours", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Compte à rebours entre deux séries"
                setShowBadge(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, "Fin de récupération", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Sonne quand il est temps de reprendre"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
        )
    }

    /** Vrai si l'app peut afficher des notifications (permission Android 13+ comprise). */
    actual fun canNotify(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * Programme la fin de récup à [endAt] (epoch ms) ; remplace un compte à rebours en
     * cours. Une récup qui commence, c'est une série finie : le podcast reprend.
     */
    actual fun schedule(endAt: Long, label: String, pauseMedia: Boolean) {
        MediaPause.release()
        ensureChannels(context)
        NotificationManagerCompat.from(context).cancel(DONE_ID)
        postRunning(context, endAt, label, pauseMedia)

        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = alarmIntent(context, label, pauseMedia)
        // Sans droit aux alarmes exactes (Android 14+ par défaut), l'alarme peut glisser
        // de quelques minutes en veille profonde ; l'app au premier plan sonne de toute
        // façon à l'heure juste depuis l'écran de séance.
        if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms()) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, intent)
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, intent)
        }
    }

    /** Abandonne le compte à rebours : plus d'alarme, plus de notification. */
    actual fun cancel() {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, "", false))
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        NotificationManagerCompat.from(context).cancel(DONE_ID)
    }

    /**
     * La récup est finie : on met le podcast en pause s'il le faut, et on sonne.
     * Idempotent, une seconde fin ne re-sonne pas.
     */
    actual fun finish(label: String, pauseMedia: Boolean) {
        // La pause du podcast, suivie du signal dans les écouteurs s'il jouait : trois
        // bips au lieu de deux quand la série qui vient est la dernière de l'exercice.
        val next = nextSet()
        if (pauseMedia) MediaPause.hold(Chime.announcing(next))
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, label, pauseMedia))
        if (!canNotify()) return
        ensureChannels(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(com.fonte.shared.R.drawable.ic_dumbbell)
            .setContentTitle(if (next?.isLast == true) S.t("recup_terminee_derniere") else S.t("recup_terminee"))
            .setContentText(
                next?.let { S.f("a_toi_serie", it.label) }
                    ?: if (label.isBlank()) S.t("a_toi_de_jouer") else S.f("a_toi_serie", label)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .apply { if (next?.loggable == true) addAction(0, S.t("serie_faite"), logIntent(context)) }
            .build()
        // Le compte à rebours s'efface : la fin de récup prend sa place, et sonne.
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        post(context, notification, DONE_ID)
    }

    /**
     * « Série faite » depuis la notification : la série prévue est enregistrée, et la
     * récup qui suit repart (le passage à l'autre ligne dans un superset). Une série
     * qui demande un choix (au max, charge inconnue) n'a pas ce bouton.
     */
    fun logFromNotification(): Repo.LoggedSet? {
        val logged = Repo.logNextSet() ?: return null
        val pause = Repo.profile().pauseMedia && logged.next != null
        if (logged.restSeconds > 0) schedule(nowMillis() + logged.restSeconds * 1000L, logged.done.item.exerciseName, pause)
        else cancel()
        return logged
    }

    /** La série qui vient ; jamais d'erreur ici, la notification passe avant. */
    private fun nextSet(): NextSet? = runCatching { Repo.nextSet() }.getOrNull()

    private fun postRunning(context: Context, endAt: Long, label: String, pauseMedia: Boolean) {
        if (!canNotify()) return
        val skip = PendingIntent.getBroadcast(
            context, REQUEST_SKIP,
            Intent(context, RestAlarmReceiver::class.java).setAction(ACTION_SKIP).putExtra(EXTRA_PAUSE, pauseMedia),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val next = nextSet()
        val notification = NotificationCompat.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(com.fonte.shared.R.drawable.ic_dumbbell)
            .setContentTitle(if (label.isBlank()) S.t("recuperation") else S.f("recuperation_de", label))
            .setContentText(next?.let { S.f("ensuite_serie", it.label) } ?: S.t("prochaine_serie_dans"))
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(endAt)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context))
            .addAction(0, S.t("passer"), skip)
            .apply { if (next?.loggable == true) addAction(0, S.t("serie_faite"), logIntent(context)) }
            .build()
        post(context, notification)
    }

    /** Publie la notification si la permission est là ; sinon, silence plutôt qu'un crash. */
    private fun post(context: Context, notification: android.app.Notification, id: Int = NOTIFICATION_ID) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // La permission a pu être retirée entre le contrôle et l'appel.
        }
    }

    private fun logIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST_LOG,
            Intent(context, RestAlarmReceiver::class.java).setAction(ACTION_LOG),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun alarmIntent(context: Context, label: String, pauseMedia: Boolean): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST_ALARM,
            Intent(context, RestAlarmReceiver::class.java)
                .setAction(ACTION_DONE)
                .putExtra(EXTRA_LABEL, label)
                .putExtra(EXTRA_PAUSE, pauseMedia),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun openApp(context: Context): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context, REQUEST_OPEN, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
