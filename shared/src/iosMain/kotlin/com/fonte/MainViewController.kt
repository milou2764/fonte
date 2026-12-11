package com.fonte

import androidx.compose.ui.window.ComposeUIViewController
import com.fonte.data.Repo
import com.fonte.ui.FonteApp
import platform.UIKit.UIViewController

/** Le point d'entrée que Swift appelle : toute l'interface est Compose. */
fun MainViewController(): UIViewController {
    Repo.init()
    // Le rappel de créatine se repose à chaque ouverture : ce soir s'il manque, sinon demain.
    com.fonte.platform.CreatineReminder.refresh()
    return ComposeUIViewController { FonteApp() }
}
