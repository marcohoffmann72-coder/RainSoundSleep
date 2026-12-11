package com.rainsoundsleep.app

import android.app.Application
import com.rainsoundsleep.app.data.Repository
import com.rainsoundsleep.app.playback.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class RainApp : Application() {
    /** Keeps the last crash in a small file, shown under Mehr → Diagnose, then lets Android handle it as usual. */
    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                val text = buildString {
                    append(java.time.LocalDateTime.now().withNano(0)).append(" · ").append(android.os.Build.MANUFACTURER)
                        .append(' ').append(android.os.Build.MODEL).append(" · Android ").append(android.os.Build.VERSION.RELEASE)
                        .append(" · Thread ").append(thread.name).append('\n')
                    append(android.util.Log.getStackTraceString(e).take(6000))
                }
                java.io.File(filesDir, CRASH_FILE).writeText(text)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, e)
        }
    }

    fun lastCrash(): String? = runCatching { java.io.File(filesDir, CRASH_FILE).takeIf { it.exists() }?.readText() }.getOrNull()
    fun clearCrash() {
        java.io.File(filesDir, CRASH_FILE).delete()
    }

    companion object {
        private const val CRASH_FILE = "last_crash.txt"
    }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var repository: Repository
        private set
    lateinit var controller: PlaybackController
        private set

    override fun onCreate() {
        super.onCreate()
        installCrashRecorder()
        repository = Repository(this)
        controller = PlaybackController(this, repository, appScope)
        // widgets show favourites, alarms and the bedtime: redraw them when those change
        appScope.launch {
            kotlinx.coroutines.flow.combine(repository.favorites, repository.alarms, repository.settings) { f, a, s ->
                Triple(f.map { it.id + it.name }, a, s.sleepGoalMin)
            }.distinctUntilChanged().collect { com.rainsoundsleep.app.widget.Widgets.refresh(this@RainApp) }
        }
    }
}
