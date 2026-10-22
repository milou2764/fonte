package com.fonte.platform

import androidx.compose.runtime.Composable
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSLocale
import platform.Foundation.NSLock
import platform.Foundation.preferredLanguages
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController
import platform.Foundation.NSDateComponents
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time
import kotlin.time.Clock

actual class Lock actual constructor() {
    private val lock = NSLock()
    actual fun <T> withLock(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }
}

actual fun databasePath(name: String): String {
    val documents = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String
    return "$documents/$name"
}

internal fun topViewController(): UIViewController? {
    var top = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

actual fun shareText(subject: String, text: String) {
    val controller = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
    topViewController()?.presentViewController(controller, animated = true, completion = null)
}

actual fun openUrl(url: String) {
    val nsUrl = platform.Foundation.NSURL.URLWithString(url) ?: return
    UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
}

actual fun copyToClipboard(label: String, text: String) {
    UIPasteboard.generalPasteboard.string = text
}

@OptIn(ExperimentalForeignApi::class)
actual fun toast(text: String) {
    val alert = UIAlertController.alertControllerWithTitle(null, text, UIAlertControllerStyleAlert)
    val presenter = topViewController() ?: return
    presenter.presentViewController(alert, animated = true, completion = null)
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, 1_500_000_000L), dispatch_get_main_queue()) {
        alert.dismissViewControllerAnimated(true, completion = null)
    }
}


private val client: HttpClient by lazy { HttpClient(Darwin) }
actual fun httpClient(): HttpClient = client

actual object RestTimer {
    private const val ID = "fonte.rest"

    actual fun canNotify(): Boolean = true

    actual fun schedule(endAt: Long, label: String, pauseMedia: Boolean) {
        // Une récup qui commence, c'est une série finie : le son peut reprendre.
        MediaPause.release()
        val seconds = (endAt - Clock.System.now().toEpochMilliseconds()) / 1000.0
        if (seconds <= 0) return
        val content = UNMutableNotificationContent().apply {
            setTitle("Récup terminée")
            setBody(if (label.isBlank()) "À toi de jouer." else "À toi : $label")
            setSound(UNNotificationSound.defaultSound)
        }
        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds, repeats = false)
        val request = UNNotificationRequest.requestWithIdentifier(ID, content, trigger)
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.removePendingNotificationRequestsWithIdentifiers(listOf(ID))
        center.addNotificationRequest(request, withCompletionHandler = null)
    }

    actual fun cancel() {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.removePendingNotificationRequestsWithIdentifiers(listOf(ID))
        center.removeDeliveredNotificationsWithIdentifiers(listOf(ID))
    }

    actual fun finish(label: String, pauseMedia: Boolean) {
        // L'alerte programmée sonne déjà à l'heure ; au premier plan, on coupe le son
        // des autres apps. En arrière-plan, iOS ne laisse pas l'app le faire.
        if (pauseMedia) MediaPause.hold()
        cancel()
    }
}

/**
 * Pause des autres apps audio sur iOS : une session audio non mixable, activée,
 * interrompt le podcast ; désactivée en prévenant les autres, elle le laisse reprendre.
 */
@OptIn(ExperimentalForeignApi::class)
actual object MediaPause {
    private var holding = false

    actual fun hold() {
        if (holding) return
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayback, error = null)
        holding = session.setActive(true, error = null)
    }

    actual fun release() {
        if (!holding) return
        AVAudioSession.sharedInstance().setActive(
            false, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null
        )
        holding = false
    }
}

@Composable
actual fun rememberNotificationPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit = {
    UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
        UNAuthorizationOptionAlert or UNAuthorizationOptionSound
    ) { granted, _ -> onResult(granted) }
}

actual fun systemLanguage(): String =
    (NSLocale.preferredLanguages.firstOrNull() as? String) ?: "fr"

actual val supportsDynamicColors: Boolean get() = false

@androidx.compose.runtime.Composable
actual fun dynamicColorScheme(dark: Boolean): androidx.compose.material3.ColorScheme? = null

@androidx.compose.runtime.Composable
actual fun applySystemBars(dark: Boolean) {
    // La barre d'état iOS suit la couleur de fond de la vue Compose ; rien à forcer.
}

/**
 * Le rappel de séance sur iOS : une notification répétée chaque semaine pour chaque
 * jour choisi. iOS ne laisse pas l'app vérifier au moment voulu si la séance est faite.
 */
actual object Reminders {
    private fun id(day: Int) = "fonte.reminder.$day"

    actual fun apply(days: Set<Int>, hour: Int) {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.removePendingNotificationRequestsWithIdentifiers((1..7).map(::id))
        for (day in days) {
            val content = UNMutableNotificationContent().apply {
                setTitle(com.fonte.i18n.S.t("rappel_titre"))
                setBody(com.fonte.i18n.S.t("rappel_texte"))
                setSound(UNNotificationSound.defaultSound)
            }
            val components = NSDateComponents().apply {
                // Calendrier d'Apple : 1 = dimanche ; chez nous, 1 = lundi.
                setWeekday((day % 7 + 1).toLong())
                setHour(hour.toLong())
                setMinute(0)
            }
            val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(components, repeats = true)
            center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id(day), content, trigger), withCompletionHandler = null)
        }
    }
}

/** Pas de widget sur iOS pour l'instant. */
actual fun refreshWidgets() = Unit
