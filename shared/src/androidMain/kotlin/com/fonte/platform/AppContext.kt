package com.fonte.platform

import android.content.Context

/** Le contexte applicatif, posé au démarrage : les « actual » Android en ont besoin. */
object AppContext {
    lateinit var context: Context
    fun init(context: Context) {
        this.context = context.applicationContext
    }
}
