package com.fonte

import android.app.Application
import com.fonte.data.Repo

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
    }
}
