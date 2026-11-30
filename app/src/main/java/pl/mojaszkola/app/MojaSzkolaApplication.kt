package pl.mojaszkola.app

import android.app.Application

class MojaSzkolaApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(filesDir, applicationContext)
    }
}
