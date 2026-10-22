package com.fonte.platform

import android.content.Context

/** Le contexte applicatif, posé au démarrage : les « actual » Android en ont besoin. */
object AppContext {
    lateinit var context: Context

    /** Faux hors de l'app (tests sur la JVM) : rien de ce qui touche Android ne doit alors tourner. */
    val ready: Boolean get() = ::context.isInitialized
    fun init(context: Context) {
        this.context = context.applicationContext
    }
}
