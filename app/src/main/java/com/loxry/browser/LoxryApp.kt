package com.loxry.browser

import android.app.Application
import android.content.ComponentCallbacks2

class LoxryApp : Application() {
    private var _container: AppContainer? = null
    val container: AppContainer get() = _container ?: AppContainer(this).also { _container = it }

    override fun onCreate() {
        super.onCreate()
        // GeckoView runs content processes from this same APK; only the main process hosts the browser.
        if (getProcessName() == packageName) {
            _container = AppContainer(this)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            _container?.tabs?.discardAllBackground()
        }
    }
}
