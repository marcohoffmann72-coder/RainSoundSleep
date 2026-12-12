package com.rainsoundsleep.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rainsoundsleep.app.audio.Mixer
import com.rainsoundsleep.app.playback.PlayerState
import com.rainsoundsleep.app.ui.BreathingScreen
import com.rainsoundsleep.app.ui.MainScreen
import com.rainsoundsleep.app.ui.MainViewModel
import com.rainsoundsleep.app.ui.RainTheme
import com.rainsoundsleep.app.ui.auroraBackground
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Not a test in the usual sense: renders the main screens into PNGs (build/shots), so the design can
 * be looked at without a phone. CI attaches them to the release as screens.zip.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val out = File("build/shots").apply { mkdirs() }
    private val log = StringBuilder()

    private fun shot(name: String) {
        try {
            rule.mainClock.advanceTimeBy(1200)
            capture(File(out, "$name.png"))
            log.append("ok   $name\n")
        } catch (e: Throwable) {
            log.append("FAIL $name: ${e.javaClass.simpleName}: ${e.message?.take(300)}\n")
        }
    }

    /** Draws the window into a bitmap (Robolectric native graphics renders Compose in software). */
    private fun capture(file: File) {
        rule.waitForIdle()
        val bmp = try {
            rule.onRoot().captureToImage().asAndroidBitmap()
        } catch (e: Throwable) {
            val v = rule.activity.window.decorView
            Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        }
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun step(name: String, action: () -> Unit) {
        try {
            action()
        } catch (e: Throwable) {
            log.append("FAIL $name (action): ${e.javaClass.simpleName}: ${e.message?.take(300)}\n")
            return
        }
        shot(name)
    }

    private fun tab(label: String) = rule.onAllNodesWithText(label, useUnmergedTree = true).onLast().performClick()

    private fun content(block: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { RainTheme { Box(Modifier.fillMaxSize().auroraBackground()) { block() } } }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
    fun phone() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext<RainApp>())
        content { MainScreen(vm) }
        shot("01_start")
        step("02_mixer") { tab("Mixer") }
        step("03_wecker") { tab("Wecker") }
        step("04_ruhe") { tab("Ruhe") }
        step("05_mehr") { tab("Mehr") }
        step("06_start_again") { tab("Start") }
        step("07_tagebuch") { vm.requestedTab.value = "diary" }
        File(out, "log_phone.txt").writeText(log.toString())
    }

    /** The same screens on a very tall display: shows the whole scrolling content at once. */
    @Test
    @Config(sdk = [34], qualifiers = "w393dp-h2400dp-xxhdpi")
    fun tall() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext<RainApp>())
        content { MainScreen(vm) }
        shot("11_start_lang")
        step("12_mixer_lang") { tab("Mixer") }
        step("13_wecker_lang") { tab("Wecker") }
        step("14_ruhe_lang") { tab("Ruhe") }
        step("15_mehr_lang") { tab("Mehr") }
        File(out, "log_tall.txt").writeText(log.toString())
    }

    @Test
    @Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
    fun breathing() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext<RainApp>())
        val mixer = vm.controller.engine.mixer
        val pattern = floatArrayOf(4f, 0f, 6f, 0f)
        fun at(sec: Double) {
            mixer.breathStamp = Mixer.BreathStamp(sec, System.nanoTime(), pattern, false)
        }
        at(0.2)
        val state = PlayerState(isPlaying = true, breathing = true, breathRemainingMs = 240_000, breathTotalMs = 300_000, breathPatternName = "Ruhig")
        content { BreathingScreen(state, false, vm) }
        for ((name, sec) in listOf("21_atem_ein" to 2.0, "22_atem_voll" to 3.9, "23_atem_aus" to 6.5, "24_atem_leer" to 9.6)) {
            step(name) {
                at(sec)
                rule.mainClock.advanceTimeBy(2500)
            }
        }
        File(out, "log_breath.txt").writeText(log.toString())
    }
}
