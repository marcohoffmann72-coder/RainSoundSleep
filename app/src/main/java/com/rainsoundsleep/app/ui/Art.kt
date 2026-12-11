package com.rainsoundsleep.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.rainsoundsleep.app.R
import com.rainsoundsleep.app.data.Mix
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Painted rain scenes (generated with tools/art), one per mood. */
val artKeys = listOf("rain", "storm", "window", "tent", "fire", "bolt", "home", "moon", "umbrella", "cloud", "sea", "night", "breath")

fun artRes(key: String): Int = when (key) {
    "storm" -> R.drawable.art_storm
    "window" -> R.drawable.art_window
    "tent" -> R.drawable.art_tent
    "fire" -> R.drawable.art_fire
    "bolt" -> R.drawable.art_bolt
    "home" -> R.drawable.art_home
    "moon" -> R.drawable.art_moon
    "umbrella" -> R.drawable.art_umbrella
    "cloud" -> R.drawable.art_cloud
    "sea" -> R.drawable.art_sea
    "night" -> R.drawable.art_night
    "breath", "harbor" -> R.drawable.art_breath
    else -> R.drawable.art_rain
}

/** The picture for a mix: its own icon key, or – for self made mixes – derived from the loudest layer. */
fun artKeyFor(mix: Mix): String {
    if (mix.icon != "rain" || mix.id.startsWith("preset_")) return mix.icon
    val top = mix.volumes.filter { it.value > 0.001f }.maxByOrNull { it.value }?.key
    return when {
        mix.thunderOn && mix.thunderDistance < 0.4f -> "bolt"
        mix.thunderOn -> "storm"
        top == "rain_window" -> "window"
        top == "rain_tent" || top == "rain_forest" -> "tent"
        top == "fireplace" -> "fire"
        top == "rain_rooftop" || top == "rain_roof" -> "home"
        top == "rain_umbrella" -> "umbrella"
        top == "waves" -> "sea"
        top == "crickets" -> "night"
        top == "synth_brown" || top == "synth_pink" -> "moon"
        else -> "rain"
    }
}

/** Full size scene picture with a soft fade into the app background at the bottom. */
@Composable
fun SceneArt(key: String, modifier: Modifier = Modifier, fadeBottom: Boolean = true, dim: Float = 0f) {
    Crossfade(key, modifier, label = "art") { k ->
        Box(Modifier.fillMaxSize()) {
            Image(
                painterResource(artRes(k)), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    if (dim > 0f) drawRect(Color.Black.copy(alpha = dim))
                    if (fadeBottom) drawRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Rain.Night,
                        )
                    )
                },
            )
        }
    }
}

/**
 * White flash over the scene whenever the thunder engine "strikes". The thunder itself follows
 * a moment later, depending on the distance – just like outside.
 */
@Composable
fun LightningOverlay(flashes: Flow<Float>, enabled: Boolean, modifier: Modifier = Modifier) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(flashes, enabled) {
        if (!enabled) return@LaunchedEffect
        flashes.collect { intensity ->
            launch {
                val peak = 0.18f + 0.5f * intensity
                // a real flash flickers: two or three quick pulses
                repeat(1 + Random.nextInt(3)) {
                    alpha.snapTo(peak * (0.6f + Random.nextFloat() * 0.4f))
                    alpha.animateTo(peak * 0.15f, tween(50 + Random.nextInt(60)))
                    delay(20L + Random.nextInt(70))
                }
                alpha.snapTo(peak * 0.7f)
                alpha.animateTo(0f, tween(600 + (400 * intensity).toInt()))
            }
        }
    }
    Box(modifier.fillMaxSize().drawWithContent {
        drawContent()
        if (alpha.value > 0.001f) drawRect(Color(0xFFDDE6FF).copy(alpha = alpha.value))
    }.background(Color.Transparent))
}
