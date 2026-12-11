package com.rainsoundsleep.app

import android.app.Application
import com.rainsoundsleep.app.data.Repository
import com.rainsoundsleep.app.playback.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class RainApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var repository: Repository
        private set
    lateinit var controller: PlaybackController
        private set

    override fun onCreate() {
        super.onCreate()
        repository = Repository(this)
        controller = PlaybackController(this, repository, appScope)
    }
}
