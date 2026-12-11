package com.rainsoundsleep.app.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.rainsoundsleep.app.data.Settings
import com.rainsoundsleep.app.playback.PlayerState
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random

/**
 * Almost black screen for the night: dimmed to the minimum, system bars hidden, a faint clock that
 * slowly wanders around (no burn-in). A tap shows the controls for a few seconds.
 */
@Composable
fun SleepScreen(player: PlayerState, settings: Settings, vm: MainViewModel, onExit: () -> Unit, onNightHelp: () -> Unit = {}) {
    val activity = LocalContext.current as Activity
    DisposableEffect(settings.sleepDim) {
        val window = activity.window
        val params = window.attributes
        val before = params.screenBrightness
        if (settings.sleepDim) {
            params.screenBrightness = 0.01f
            window.attributes = params
        }
        val ctrl = WindowCompat.getInsetsController(window, window.decorView)
        ctrl.hide(WindowInsetsCompat.Type.systemBars())
        ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {
            val p = window.attributes
            p.screenBrightness = before.takeIf { it >= 0f } ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = p
            ctrl.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    BackHandler(onBack = onExit)

    var controls by remember { mutableStateOf(true) }
    var touched by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(touched) {
        delay(5000)
        controls = false
    }
    var now by remember { mutableStateOf(LocalTime.now()) }
    var pos by remember { mutableStateOf(0.3f to 0.35f) }
    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            now = LocalTime.now()
            if (n++ % 60 == 0) pos = Random.nextFloat() * 0.5f + 0.1f to Random.nextFloat() * 0.6f + 0.1f
            delay(1000)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                controls = true; touched = System.currentTimeMillis()
            }
    ) {
        // barely visible rain, only while controls are shown
        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut()) {
            RainCanvas(Modifier.fillMaxSize(), playing = player.isPlaying, density = 40, color = Color(0xFF3C5A8A))
        }
        if (settings.sleepClock || controls) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                Column(
                    Modifier.offset(x = maxWidth * pos.first, y = maxHeight * pos.second),
                ) {
                    Text(
                        now.format(DateTimeFormatter.ofPattern("HH:mm")),
                        color = Color(0xFF5A6478).copy(alpha = if (controls) 0.9f else 0.45f),
                        fontSize = 56.sp, fontWeight = FontWeight.Thin,
                    )
                    val t = player.timerRemainingMs
                    Text(
                        when {
                            !player.isPlaying -> "Pausiert"
                            player.wakeAt != null -> "Wecken ${clockOf(player.wakeAt)}"
                            t != null -> "Timer ${formatClock(t)}"
                            else -> player.mix.name
                        },
                        color = Color(0xFF4A5468).copy(alpha = if (controls) 0.9f else 0.4f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 48.dp)) {
                Text(
                    "Bildschirm ausschalten ist auch in Ordnung – der Regen läuft weiter.",
                    color = Color(0xFF6A7488), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
                androidx.compose.material3.TextButton(onClick = onNightHelp) {
                    Text("Wach im Bett? Das hilft", color = Color(0xFF7D8AA6))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    val c = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color(0xFF141C2B), contentColor = Color(0xFF8A9AB8)
                    )
                    FilledTonalIconButton(onClick = { vm.addTime(15); touched = System.currentTimeMillis() }, colors = c, modifier = Modifier.size(60.dp)) {
                        Icon(Icons.Rounded.MoreTime, "+15 Minuten")
                    }
                    FilledTonalIconButton(onClick = { vm.toggle(); touched = System.currentTimeMillis() }, colors = c, modifier = Modifier.size(60.dp)) {
                        Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Pause")
                    }
                    FilledTonalIconButton(onClick = onExit, colors = c, modifier = Modifier.size(60.dp)) {
                        Icon(Icons.Rounded.Close, "Schlafmodus verlassen")
                    }
                }
            }
        }
    }
}
