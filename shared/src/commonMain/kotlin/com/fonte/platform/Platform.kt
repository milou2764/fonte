package com.fonte.platform

import androidx.compose.runtime.Composable
import io.ktor.client.HttpClient

/** Verrou d'exclusion mutuelle, le temps d'une requête SQL. */
expect class Lock() {
    fun <T> withLock(block: () -> T): T
}

/** Chemin absolu du fichier de base [name], dans le dossier de données de l'app. */
expect fun databasePath(name: String): String

/** Feuille de partage du système. */
expect fun shareText(subject: String, text: String)

/** Ouvre une adresse dans le navigateur ou l'app qui la prend en charge (YouTube…). */
expect fun openUrl(url: String)

expect fun copyToClipboard(label: String, text: String)

/** Message bref et non bloquant. */
expect fun toast(text: String)

/**
 * Lecture d'un code-barres par la caméra. [onError] reçoit un message lisible ;
 * une plateforme sans lecteur le dit là.
 */
expect fun scanBarcode(onResult: (String) -> Unit, onError: (String) -> Unit)

/** Client HTTP de la plateforme (OkHttp sur Android, Darwin sur iOS). */
expect fun httpClient(): HttpClient

/**
 * Compte à rebours de récupération, visible hors de l'app : notification qui
 * décompte, puis alerte à l'échéance même si l'app est fermée.
 */
/**
 * Compte à rebours de récupération. [pauseMedia] : à la fin de la récup, mettre en
 * pause podcasts et musique ([MediaPause.hold]) ; programmer une récup, c'est qu'une
 * série vient d'être faite, et le son reprend ([MediaPause.release]).
 */
expect object RestTimer {
    fun canNotify(): Boolean
    fun schedule(endAt: Long, label: String, pauseMedia: Boolean)
    fun cancel()
    fun finish(label: String, pauseMedia: Boolean)
}

/**
 * Le rappel de séance : [apply] (re)pose le rappel des jours [days] (1 = lundi … 7 =
 * dimanche) à l'heure [hour] ; sans jour, il n'y a plus de rappel.
 */
expect object Reminders {
    fun apply(days: Set<Int>, hour: Int)
}

/** Redessine les widgets d'écran d'accueil après un changement des séries du jour. */
expect fun refreshWidgets()

/** Garde l'écran allumé tant que [on] est vrai et que l'écran qui l'appelle est affiché. */
@Composable
expect fun KeepScreenOn(on: Boolean)

/**
 * Le rappel de créatine : [refresh] (re)pose le rappel d'après le profil et la prise
 * du jour, et retire la notification quand la prise est cochée.
 */
expect object CreatineReminder {
    fun refresh()
}

/**
 * Pause des autres apps audio pendant une série. [hold] prend la main sur le son,
 * comme un appel entrant : le lecteur de podcasts se met en pause. [release] la
 * rend, et il reprend là où il s'était arrêté.
 *
 * [hold] avec un [Chime] : si un podcast jouait, un court signal suit la pause, dans
 * les écouteurs et au volume du podcast. Sans lui, impossible de savoir si le
 * silence vient de Fonte ou d'un blanc dans l'émission.
 */
expect object MediaPause {
    fun hold(chime: Chime? = null)
    fun release()
}

/** Le signal de fin de récup : deux bips pour la série suivante, trois pour la dernière de l'exercice. */
enum class Chime(val beeps: Int) {
    SERIE(2),
    DERNIERE(3);

    companion object {
        /** Le signal qui annonce [next] : la dernière série de l'exercice a le sien. */
        fun announcing(next: com.fonte.data.NextSet?): Chime = if (next?.isLast == true) DERNIERE else SERIE
    }
}

/**
 * Demande de permission de notification. Retourne une fonction à appeler pour
 * lancer la demande ; sur une plateforme sans permission, elle ne fait rien.
 */
@Composable
expect fun rememberNotificationPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit
