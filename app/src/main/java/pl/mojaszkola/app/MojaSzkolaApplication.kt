package pl.mojaszkola.app

import android.app.Application

class MojaSzkolaApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(applicationContext)
        // Remove periodic jobs created by older app versions. Background Librus
        // synchronization stays disabled until long-lived sessions are supported.
        LibrusAutoRefreshScheduler.cancel(applicationContext)
    }
}
