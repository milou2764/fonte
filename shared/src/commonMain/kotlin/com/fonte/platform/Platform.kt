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
expect object RestTimer {
    fun canNotify(): Boolean
    fun schedule(endAt: Long, label: String)
    fun cancel()
    fun finish(label: String)
}

/**
 * Demande de permission de notification. Retourne une fonction à appeler pour
 * lancer la demande ; sur une plateforme sans permission, elle ne fait rien.
 */
@Composable
expect fun rememberNotificationPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit
