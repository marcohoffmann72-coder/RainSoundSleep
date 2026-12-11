package com.rainsoundsleep.app

import android.content.Intent
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.rainsoundsleep.app.data.Presets
import com.rainsoundsleep.app.playback.BreathPattern
import com.rainsoundsleep.app.ui.MainScreen
import com.rainsoundsleep.app.ui.MainViewModel
import com.rainsoundsleep.app.ui.RainTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        // hardware volume keys control the media volume even when nothing plays yet
        volumeControlStream = AudioManager.STREAM_MUSIC

        // the sleep timer has run out: close the app completely
        lifecycleScope.launch {
            (application as RainApp).controller.finishRequests.collect {
                finishAndRemoveTask()
            }
        }

        setContent {
            RainTheme { MainScreen(vm) }
        }
        if (savedInstanceState == null) handleShortcut(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcut(intent)
    }

    /** Launcher shortcuts (long press on the app icon). */
    private fun handleShortcut(intent: Intent?) {
        val c = (application as RainApp).controller
        val which = intent?.getStringExtra("shortcut") ?: return
        intent.removeExtra("shortcut")
        lifecycleScope.launch {
            c.awaitReady() // settings and last mix loaded first
            when (which) {
                "storm" -> c.play(Presets.all.first { it.id == "preset_gewitternacht" })
                "deep" -> c.play(Presets.all.first { it.id == "preset_tiefschlaf" })
                "breath" -> c.startBreathing(BreathPattern.all[1], 5)
            }
        }
    }
}
