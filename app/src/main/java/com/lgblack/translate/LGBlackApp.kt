package com.lgblack.translate

import android.app.Application
import com.lgblack.translate.core.AppLog

class LGBlackApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        AppLog.i("App", "LGBlack Translate ${BuildConfig.VERSION_NAME} started")
    }
}
