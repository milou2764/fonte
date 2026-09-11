package com.fonte

import androidx.compose.ui.window.ComposeUIViewController
import com.fonte.data.Repo
import com.fonte.ui.FonteApp
import platform.UIKit.UIViewController

/** Le point d'entrée que Swift appelle : toute l'interface est Compose. */
fun MainViewController(): UIViewController {
    Repo.init()
    return ComposeUIViewController { FonteApp() }
}
