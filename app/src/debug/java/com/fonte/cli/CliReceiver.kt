package com.fonte.cli

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fonte.data.CliReport
import java.io.File

/**
 * Le point d'entrée de `tools/fonte`, dans la build debug seulement : le shell adb
 * demande un rapport ([CliReport]), il est écrit dans files/cli.txt, que l'outil lit
 * aussitôt avec run-as. La permission DUMP le réserve au shell : aucune autre app ne
 * peut le déclencher. Le rapport ne fait que lire la base.
 */
class CliReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = intent.getStringExtra(EXTRA_COMMAND) ?: "resume"
        val text = runCatching { CliReport.run(command, intent.getStringExtra(EXTRA_ARG)) }
            .getOrElse { "Erreur : ${it.stackTraceToString()}" }
        File(context.filesDir, OUTPUT).writeText(text)
        // L'outil vérifie cette réponse : sans elle, c'est que l'app installée n'a pas ce récepteur.
        resultData = DONE
    }

    companion object {
        const val EXTRA_COMMAND = "cmd"
        const val EXTRA_ARG = "arg"
        const val OUTPUT = "cli.txt"
        const val DONE = "fonte-cli-ok"
    }
}
