package com.fonte

import android.app.Application
import com.fonte.data.Repo
import com.fonte.platform.AppContext

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContext.init(this)
        Repo.init()
    }
}
