package de.amon.trainsammler.app

import android.app.Application

class TrainSammlerApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
        appContainer.startupInitializer.startAsync(appContainer.applicationScope)
    }
}
