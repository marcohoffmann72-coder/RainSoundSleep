package com.rainsoundsleep.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cabin
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Fireplace
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Sailing
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.House
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Roofing
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Window
import androidx.compose.material.icons.rounded.Yard
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Tsunami
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.random.Random

fun mixIcon(key: String): ImageVector = when (key) {
    "storm" -> Icons.Rounded.Thunderstorm
    "window" -> Icons.Rounded.Window
    "tent" -> Icons.Rounded.Forest
    "fire" -> Icons.Rounded.Fireplace
    "bolt" -> Icons.Rounded.Bolt
    "home" -> Icons.Rounded.Roofing
    "moon" -> Icons.Rounded.Bedtime
    "umbrella" -> Icons.Rounded.Umbrella
    "cloud" -> Icons.Rounded.Cloud
    "sea" -> Icons.Rounded.Waves
    "night" -> Icons.Rounded.NightsStay
    "breath", "harbor" -> Icons.Rounded.Spa
    else -> Icons.Rounded.WaterDrop
}

val mixIconKeys = listOf("rain", "storm", "window", "tent", "fire", "bolt", "home", "moon", "umbrella", "cloud", "sea", "night", "breath")

fun layerIcon(id: String): ImageVector = when (id) {
    "rain_roof" -> Icons.Rounded.Roofing
    "rain_window" -> Icons.Rounded.Window
    "rain_soft" -> Icons.Rounded.Grain
    "rain_garden" -> Icons.Rounded.Yard
    "rain_heavy" -> Icons.Rounded.Water
    "rain_storm" -> Icons.Rounded.Thunderstorm
    "rain_rooftop" -> Icons.Rounded.House
    "rain_tent" -> Icons.Rounded.Cabin
    "rain_umbrella" -> Icons.Rounded.Umbrella
    "rain_forest" -> Icons.Rounded.Park
    "rain_woods" -> Icons.Rounded.Forest
    "rain_skylight" -> Icons.Rounded.Roofing
    "rain_leaves" -> Icons.Rounded.Eco
    "rain_coast" -> Icons.Rounded.Sailing
    "wind" -> Icons.Rounded.Air
    "fireplace" -> Icons.Rounded.Fireplace
    "stream" -> Icons.Rounded.Waves
    "synth_rain" -> Icons.Rounded.AllInclusive
    "synth_drips" -> Icons.Rounded.Opacity
    "synth_brown" -> Icons.Rounded.GraphicEq
    "synth_pink" -> Icons.Rounded.Equalizer
    "waves" -> Icons.Rounded.Tsunami
    "crickets" -> Icons.Rounded.NightsStay
    "birds" -> Icons.Rounded.Park
    "synth_bowl", "synth_pad" -> Icons.Rounded.Spa
    "synth_ocean" -> Icons.Rounded.Waves
    "rain_spring", "rain_warm" -> Icons.Rounded.WaterDrop
    "rain_near" -> Icons.Rounded.Headphones
    else -> Icons.Rounded.WaterDrop
}

/** Wall clock time "HH:mm" of an epoch time. */
fun clockOf(epochMs: Long): String {
    val t = java.time.Instant.ofEpochMilli(epochMs).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
    return "%02d:%02d".format(t.hour, t.minute)
}

fun formatClock(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private class RainDrop(var x: Float = 0f, var y: Float = 0f, var speed: Float = 0f, var len: Float = 0f, var alpha: Float = 0f) {
    fun reset(anywhere: Boolean) {
        x = Random.nextFloat() * 1.1f
        y = if (anywhere) Random.nextFloat() else -Random.nextFloat() * 0.2f
        val depth = Random.nextFloat()           // 0 far … 1 near
        speed = 0.55f + depth * 0.9f             // screen heights per second
        len = 0.025f + depth * 0.05f
        alpha = 0.08f + depth * 0.32f
    }
}

/** Gentle animated rain – drawn behind the player card and in sleep mode. */
@Composable
fun RainCanvas(modifier: Modifier, playing: Boolean, density: Int = 70, color: Color = Rain.DropSoft) {
    val drops = remember(density) { List(density) { RainDrop().apply { reset(true) } } }
    var tick by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                val speedFactor = if (playing) 1f else 0.15f
                drops.forEach { d ->
                    d.y += d.speed * dt * speedFactor
                    if (d.y > 1.1f) d.reset(false)
                }
                tick = (now % 1_000_000_000L).toFloat()
            }
        }
    }
    Canvas(modifier) {
        if (tick < 0f) return@Canvas // reading tick makes the canvas redraw every frame
        val w = size.width
        val h = size.height
        drops.forEach { d ->
            val x = d.x * w
            val y = d.y * h
            drawLine(
                color = color.copy(alpha = d.alpha * (if (playing) 1f else 0.5f)),
                start = Offset(x, y),
                end = Offset(x - d.len * 0.12f * h, y - d.len * h),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TimerSheet(
    currentRemaining: Long?,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
    onSelectUntil: (Int, Int) -> Unit,
    wakeAt: Long?,
    onWake: (Int, Int) -> Unit,
    onCancelWake: () -> Unit,
) {
    var custom by remember { mutableFloatStateOf(45f) }
    // "bis Uhrzeit": quarter hours from the next one on
    val base = remember {
        val now = java.time.LocalTime.now()
        now.withSecond(0).withNano(0).plusMinutes((15 - now.minute % 15).toLong())
    }
    var until by remember { mutableFloatStateOf(4f) }
    // wake-up time 4:00 … 11:00 in quarter hours, default 6:30
    var wake by remember { mutableFloatStateOf(10f) }
    val wakeTime = java.time.LocalTime.of(4, 0).plusMinutes(wake.roundToInt() * 15L)
    val untilTime = base.plusMinutes(until.roundToInt() * 15L)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Rain.Deep) {
        Column(
            Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(horizontal = 24.dp).padding(bottom = 32.dp)
        ) {
            Text("Schlaf-Timer", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                currentRemaining?.let { "Läuft noch ${formatClock(it)} – danach wird sanft ausgeblendet und die App beendet." }
                    ?: "Wähle, wann der Regen sanft ausblenden und die App sich beenden soll.",
                style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
            )
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 45, 60, 90, 120, 180, 240).forEach { m ->
                    FilterChip(
                        selected = false, onClick = { onSelect(m) },
                        label = { Text(if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60},5 h") },
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Eigene Dauer: ${custom.roundToInt()} min", style = MaterialTheme.typography.titleMedium)
            RainSlider(value = custom, onValueChange = { custom = it }, valueRange = 5f..480f)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onSelect(0) }) { Text("Timer aus") }
                TextButton(onClick = { onSelect(custom.roundToInt()) }) { Text("${custom.roundToInt()} min starten") }
            }
            Spacer(Modifier.height(12.dp))
            Text("Bis Uhrzeit: %02d:%02d Uhr".format(untilTime.hour, untilTime.minute), style = MaterialTheme.typography.titleMedium)
            RainSlider(value = until, onValueChange = { until = it }, valueRange = 0f..47f, steps = 46)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onSelectUntil(untilTime.hour, untilTime.minute) }) {
                    Text("Bis %02d:%02d Uhr".format(untilTime.hour, untilTime.minute))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Sanft aufwachen", style = MaterialTheme.typography.titleMedium)
            Text(
                "Statt eines Timers läuft der Regen die ganze Nacht. 15 Minuten vor der Uhrzeit wird er leichter " +
                    "und die Morgenvögel erwachen. Ersetzt keinen Wecker – das Handy darf dafür nicht stumm sein.",
                style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
            )
            if (wakeAt != null) {
                val t = java.time.Instant.ofEpochMilli(wakeAt).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Aktiv: %02d:%02d Uhr".format(t.hour, t.minute), color = Rain.Calm, modifier = Modifier.weight(1f))
                    TextButton(onClick = onCancelWake) { Text("Aus") }
                }
            }
            RainSlider(value = wake, onValueChange = { wake = it }, valueRange = 0f..28f, steps = 27)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onWake(wakeTime.hour, wakeTime.minute) }) {
                    Text("Wecken um %02d:%02d Uhr".format(wakeTime.hour, wakeTime.minute))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Rain.CardHigh,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it.take(40) }, singleLine = true, label = { Text("Name") })
        },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.titleMedium, color = Rain.TextDim,
        modifier = modifier.padding(top = 20.dp, bottom = 10.dp), textAlign = TextAlign.Start,
    )
}

val CardShape = RoundedCornerShape(26.dp)

@Composable
fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

/** Cards give way a little under the finger – a small, physical touch. */
@Composable
fun Modifier.pressScale(source: androidx.compose.foundation.interaction.InteractionSource, pressed: Float = 0.965f): Modifier {
    val isPressed by source.collectIsPressedAsState()
    val s by androidx.compose.animation.core.animateFloatAsState(
        if (isPressed) pressed else 1f,
        androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "press",
    )
    return this.then(Modifier.graphicsLayer { scaleX = s; scaleY = s })
}

/** Three softly moving bars: this sound is playing right now. */
@Composable
fun PlayingBars(color: Color, modifier: Modifier = Modifier) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "bars")
    val phase by t.animateFloat(
        0f, (2 * Math.PI).toFloat(),
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1600, easing = androidx.compose.animation.core.LinearEasing)),
        label = "phase",
    )
    Canvas(modifier) {
        val w = size.width / 5f
        for (i in 0..2) {
            val h = size.height * (0.35f + 0.65f * (0.5f + 0.5f * kotlin.math.sin(phase * (1f + i * 0.37f) + i * 1.9f)))
            drawRoundRect(
                color, topLeft = Offset(w * (i * 2), size.height - h), size = androidx.compose.ui.geometry.Size(w, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2, w / 2),
            )
        }
    }
}

/**
 * The app's slider: a soft, thick track filled with a gradient and a round, glowing thumb that grows
 * a little under the finger. Same parameters as Material's slider.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RainSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true,
    accent: Color = Rain.Drop,
) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val dragged by source.collectIsDraggedAsState()
    val pressed by source.collectIsPressedAsState()
    val grow by androidx.compose.animation.core.animateFloatAsState(if (dragged || pressed) 1.18f else 1f, label = "thumb")
    val alpha = if (enabled) 1f else 0.4f
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = source,
        steps = steps,
        valueRange = valueRange,
        thumb = {
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.size(22.dp * grow)
                    .shadow(8.dp, CircleShape, ambientColor = accent, spotColor = accent)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = alpha))
                    .border(3.5.dp, accent.copy(alpha = 0.95f * alpha), CircleShape),
            )
        },
        track = { st ->
            val span = (st.valueRange.endInclusive - st.valueRange.start).takeIf { it > 0f } ?: 1f
            val frac = ((st.value - st.valueRange.start) / span).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                drawRoundRect(Rain.Track, cornerRadius = r)
                val fw = size.width * frac
                if (fw > 0.5f) {
                    drawRoundRect(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            listOf(accent.copy(alpha = 0.45f * alpha), accent.copy(alpha = alpha)), startX = 0f, endX = fw,
                        ),
                        size = androidx.compose.ui.geometry.Size(maxOf(fw, size.height), size.height), cornerRadius = r,
                    )
                }
            }
        },
    )
}

/**
 * The head of every page: a small, spaced line in the accent colour, a large light title and one
 * calm sentence. No picture – the rain on the window behind is the picture.
 */
@Composable
fun PageHeader(eyebrow: String, title: String, subtitle: String? = null, modifier: Modifier = Modifier, accent: Color = Rain.DropSoft) {
    Column(modifier) {
        Text(
            eyebrow.uppercase(), color = accent.copy(alpha = 0.9f),
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.6.sp),
        )
        Text(
            title, color = Color.White,
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 40.sp, lineHeight = 46.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Light, letterSpacing = (-1).sp,
            ),
        )
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Rain.Text.copy(alpha = 0.72f))
        }
    }
}
