package com.fonte.platform

import androidx.compose.runtime.Composable
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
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
import platform.UserNotifications.UNAuthorizationOptionAlert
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

    actual fun schedule(endAt: Long, label: String) {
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

    actual fun finish(label: String) {
        // L'alerte programmée sonne déjà à l'heure ; rien à ajouter au premier plan.
        cancel()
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
