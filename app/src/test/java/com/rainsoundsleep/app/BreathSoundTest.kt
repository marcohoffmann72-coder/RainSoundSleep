package com.rainsoundsleep.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rainsoundsleep.app.data.Presets
import com.rainsoundsleep.app.playback.BreathPattern
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import android.os.Looper

/** The breathing exercise must replace a playing rain mix with the chosen breathing sound. */
@RunWith(AndroidJUnit4::class)
@org.robolectric.annotation.Config(sdk = [34])
class BreathSoundTest {
    @Test
    fun breathingReplacesTheRain() {
        val app = ApplicationProvider.getApplicationContext<RainApp>()
        val c = app.controller
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(500)
        shadowOf(Looper.getMainLooper()).idle()
        c.play(Presets.all.first())
        shadowOf(Looper.getMainLooper()).idle()
        val m = c.engine.mixer
        println("before: rain_roof=${m.volumeOf("rain_roof")} pad=${m.volumeOf("synth_pad")} breathSound=${c.settings.breathSound}")
        c.startBreathing(BreathPattern.all[1], 5)
        shadowOf(Looper.getMainLooper()).idle()
        println("after: rain_roof=${m.volumeOf("rain_roof")} rain_soft=${m.volumeOf("rain_soft")} pad=${m.volumeOf("synth_pad")} mix=${c.state.value.mix.name}")
        assertEquals(0f, m.volumeOf("rain_roof"), 0.0001f)
        assertEquals(0.7f, m.volumeOf("synth_pad"), 0.0001f)
        // afterwards the listener's own rain comes back
        c.stopBreathing()
        shadowOf(Looper.getMainLooper()).idle()
        println("restored: mix=${c.state.value.mix.name} spring=${m.volumeOf("rain_spring")} pad=${m.volumeOf("synth_pad")}")
        assertEquals(Presets.all.first().name, c.state.value.mix.name)
        assertEquals(0f, m.volumeOf("synth_pad"), 0.0001f)
        c.stopAll()
    }
}
