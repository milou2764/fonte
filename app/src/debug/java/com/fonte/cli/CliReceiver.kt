package com.fonte.cli

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fonte.data.CliReport
import com.fonte.data.Repo
import com.fonte.data.nowMillis
import com.fonte.platform.MediaPause
import com.fonte.platform.RestTimer
import java.io.File

/**
 * Le point d'entrée de `tools/fonte`, dans la build debug seulement : le shell adb
 * demande un rapport ou une action, la réponse est écrite dans files/cli.txt, que
 * l'outil lit aussitôt avec run-as. La permission DUMP le réserve au shell : aucune
 * autre app ne peut le déclencher.
 *
 * Les rapports ([CliReport]) ne font que lire. Les actions qui touchent aux séries
 * ([WRITES]) ne s'exécutent qu'avec l'extra « write », que l'outil n'envoie qu'avec
 * --ecrire : elles remplacent les appuis sur l'écran pour tester l'app.
 */
class CliReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = intent.getStringExtra(EXTRA_COMMAND) ?: "resume"
        val arg = intent.getStringExtra(EXTRA_ARG)
        val write = intent.getBooleanExtra(EXTRA_WRITE, false)
        val text = runCatching {
            when {
                command in WRITES && !write -> "« $command » modifie les séries : relance avec --ecrire.\n"
                command == "audio" -> audio(context)
                command == "notifications" -> notifications(context)
                command == "fin-recup" -> finishRest()
                command == "son-test" -> testSound(arg?.toIntOrNull() ?: 30)
                command == "serie" -> logSet()
                command == "recup" -> restIn(arg?.toIntOrNull())
                command == "annuler-serie" -> undoSet()
                else -> CliReport.run(command, arg)
            }
        }.getOrElse { "Erreur : ${it.stackTraceToString()}" }
        File(context.filesDir, OUTPUT).writeText(text)
        // L'outil vérifie cette réponse : sans elle, c'est que l'app installée n'a pas ce récepteur.
        resultData = DONE
    }

    /** Le son : un média joue-t-il, Fonte tient-il le son, le podcast est-il en pause. */
    private fun audio(context: Context): String {
        val manager = context.getSystemService(android.media.AudioManager::class.java)
        return buildString {
            appendLine("Son média en cours : ${yes(MediaPause.somethingPlaying())}")
            appendLine("Fonte tient le son (podcast en pause) : ${yes(MediaPause.holding)}")
            appendLine("Volume média : ${manager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)}/${manager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)}")
            appendLine("Pause du podcast en fin de récup (réglage) : ${yes(Repo.profile().pauseMedia)}")
        }
    }

    /** Les notifications de Fonte affichées : identifiant, canal, texte, boutons. */
    private fun notifications(context: Context): String {
        val shown = context.getSystemService(NotificationManager::class.java).activeNotifications
        if (shown.isEmpty()) return "Aucune notification Fonte affichée.\n"
        return buildString {
            shown.forEach { n ->
                val extras = n.notification.extras
                appendLine("#${n.id} [${n.notification.channelId}] ${extras.getCharSequence("android.title") ?: ""}")
                extras.getCharSequence("android.text")?.let { appendLine("   $it") }
                n.notification.actions?.takeIf { it.isNotEmpty() }?.let { actions ->
                    appendLine("   boutons : " + actions.joinToString(", ") { it.title })
                }
            }
        }
    }

    /** La fin de récup, comme à l'échéance : pause du podcast, signal, notification. */
    private fun finishRest(): String {
        val sessionId = Repo.sessionFor()
        val last = sessionId?.let { Repo.sessionSets(it).lastOrNull() }
        RestTimer.finish(last?.exerciseName ?: "", Repo.profile().pauseMedia)
        return "Fin de récup déclenchée" + (last?.let { " (après ${it.exerciseName})" } ?: "") +
            ". Vérifie avec : fonte audio, fonte notifications.\n"
    }

    /**
     * Un son discret sur le canal média pendant [seconds] secondes, à la place d'un
     * podcast : de quoi tester la pause et le signal de fin de récup sans lecteur.
     */
    private fun testSound(seconds: Int): String {
        val duration = seconds.coerceIn(1, 300) * 1000
        val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 15)
        tone.startTone(android.media.ToneGenerator.TONE_DTMF_1, duration)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, duration + 500L)
        return "Son de test pendant ${duration / 1000} s (comme un podcast). Puis : fonte fin-recup\n"
    }

    /** « Série faite » de la notification : la série prévue, enregistrée telle quelle. */
    private fun logSet(): String {
        val logged = RestTimer.logFromNotification()
            ?: return "Rien d'enregistré : pas de séance ouverte, tout est fait, ou la série demande un choix (au max, charge inconnue).\n"
        return "Enregistré : ${logged.done.label}\nRécup : ${logged.restSeconds} s\n" +
            (logged.next?.let { "Ensuite : ${it.label}\n" } ?: "C'était la dernière série prévue.\n")
    }

    /** La récup en cours finira dans [seconds] secondes : l'alarme réelle sonnera alors. */
    private fun restIn(seconds: Int?): String {
        if (seconds == null || seconds < 0) return "Donne une durée : fonte --ecrire recup 10\n"
        val sessionId = Repo.sessionFor() ?: return "Pas de séance ouverte aujourd'hui.\n"
        val last = Repo.sessionSets(sessionId).lastOrNull() ?: return "Aucune série aujourd'hui.\n"
        val elapsed = ((nowMillis() - last.performedAt) / 1000).toInt()
        Repo.setRest(last.id, elapsed + seconds)
        val endAt = last.performedAt + (elapsed + seconds) * 1000L
        RestTimer.schedule(endAt, last.exerciseName, Repo.profile().pauseMedia)
        return "La récup après ${last.exerciseName} finit dans $seconds s.\n"
    }

    /** Retire la dernière série du jour (pour défaire un essai). */
    private fun undoSet(): String {
        val sessionId = Repo.sessionFor() ?: return "Pas de séance ouverte aujourd'hui.\n"
        val last = Repo.sessionSets(sessionId).lastOrNull() ?: return "Aucune série aujourd'hui.\n"
        Repo.deleteSet(last.id)
        RestTimer.cancel()
        return "Série retirée : ${last.exerciseName} ${com.fonte.data.fmtLoad(last.weight)} × ${last.reps}\n"
    }

    private fun yes(value: Boolean) = if (value) "oui" else "non"

    companion object {
        const val EXTRA_COMMAND = "cmd"
        const val EXTRA_ARG = "arg"
        const val EXTRA_WRITE = "write"
        const val OUTPUT = "cli.txt"
        const val DONE = "fonte-cli-ok"

        /** Les actions qui écrivent dans la base : jamais sans --ecrire. */
        val WRITES = setOf("serie", "recup", "annuler-serie")
    }
}
