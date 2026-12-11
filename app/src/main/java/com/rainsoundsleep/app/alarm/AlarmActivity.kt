package com.rainsoundsleep.app.alarm

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.rainsoundsleep.app.RainApp
import com.rainsoundsleep.app.data.SleepJournal
import com.rainsoundsleep.app.data.SleepRating
import com.rainsoundsleep.app.ui.Rain
import com.rainsoundsleep.app.ui.RainCanvas
import com.rainsoundsleep.app.ui.RainTheme
import com.rainsoundsleep.app.ui.SceneArt
import com.rainsoundsleep.app.ui.clockOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

/** Shown over the lock screen while the alarm rings, then as a short "good morning". */
class AlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        if (AlarmService.ringing.value == null) {
            finish(); return
        }
        lifecycleScope.launch {
            // finished elsewhere (notification, auto stop): close
            AlarmService.ringing.collect { if (it == null) finish() }
        }
        setContent { RainTheme { AlarmScreen(onClose = { AlarmService.clear(); finish() }, onBrightness = ::setBrightness) } }
    }

    private fun setBrightness(b: Float?) {
        val p = window.attributes
        p.screenBrightness = b ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = p
    }

    /** Volume keys: snooze (and they never turn the alarm down by accident). */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val r = AlarmService.ringing.value
            if (r != null && !r.dismissed && r.snoozedUntil == null) {
                if (r.canSnooze) AlarmService.snooze(this)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

private val sunrise = listOf(
    0f to Color(0xFF05070F), 0.3f to Color(0xFF1B1640), 0.55f to Color(0xFF55295C),
    0.75f to Color(0xFFB9514A), 0.9f to Color(0xFFF0954A), 1f to Color(0xFFFFD58A),
)

private fun sunColor(p: Float): Color {
    for (i in 1 until sunrise.size) {
        val (b, cb) = sunrise[i]
        val (a, ca) = sunrise[i - 1]
        if (p <= b) return lerp(ca, cb, ((p - a) / (b - a)).coerceIn(0f, 1f))
    }
    return sunrise.last().second
}

@Composable
private fun AlarmScreen(onClose: () -> Unit, onBrightness: (Float?) -> Unit) {
    val ringing by AlarmService.ringing.collectAsState()
    val r = ringing ?: return
    BackHandler { if (r.dismissed || r.snoozedUntil != null) onClose() }

    // sunrise / clock: refreshed a few times per second
    var progress by remember { mutableFloatStateOf(r.progress()) }
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(r.startedAt, r.dismissed, r.snoozedUntil) {
        val ringingNow = !r.dismissed && r.snoozedUntil == null
        while (true) {
            progress = r.progress()
            now = LocalTime.now()
            if (r.alarm.sunrise && ringingNow) onBrightness(0.02f + 0.98f * progress * progress)
            delay(250)
        }
    }
    LaunchedEffect(r.dismissed) { if (r.dismissed) onBrightness(null) }
    LaunchedEffect(r.snoozedUntil) {
        if (r.snoozedUntil != null) {
            onBrightness(null)
            delay(2500)
            onClose()
        }
    }

    Box(Modifier.fillMaxSize().background(Rain.Night)) {
        if (r.alarm.sunrise) {
            val p = if (r.dismissed) 1f else progress
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(sunColor(p * 0.6f), sunColor(p * 0.85f), sunColor(p))))
                // the sun rises from below the horizon
                val sunY = size.height * (1.15f - 0.4f * p)
                val c = Offset(size.width / 2, sunY)
                val rad = size.width * 0.32f
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFFFF1C9).copy(alpha = 0.9f * p), Color.Transparent), c, rad * 2.2f),
                    rad * 2.2f, c,
                )
                drawCircle(Color(0xFFFFE3A3).copy(alpha = p), rad * 0.55f, c)
            }
        } else {
            SceneArt("night", Modifier.fillMaxSize(), fadeBottom = false, dim = 0.35f)
            RainCanvas(Modifier.fillMaxSize(), playing = true, density = 60)
        }

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(36.dp))
            Text(
                "%02d:%02d".format(now.hour, now.minute), fontSize = 88.sp, fontWeight = FontWeight.Thin, color = Color.White,
                style = MaterialTheme.typography.displaySmall.copy(shadow = androidx.compose.ui.graphics.Shadow(Color(0x88000000), blurRadius = 18f)),
            )
            Text(
                r.alarm.label.ifBlank { if (r.dismissed) "Guten Morgen" else "Zeit aufzuwachen" },
                style = MaterialTheme.typography.headlineSmall, color = Color.White,
            )
            Spacer(Modifier.weight(1f))
            when {
                r.snoozedUntil != null -> Glass {
                    Text("Schlummern bis ${clockOf(r.snoozedUntil)} Uhr", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text("Schlaf noch ein bisschen weiter.", color = Color(0xFFDDE4F0))
                }
                r.dismissed -> Morning(r, onClose)
                else -> Controls(r)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Glass(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0xAA0A1020)).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
private fun Controls(r: AlarmService.Ringing) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Glass {
        if (r.canSnooze) {
            Button(
                onClick = { AlarmService.snooze(context) },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FFFFFF), contentColor = Color.White),
            ) {
                Text("Schlummern · ${r.alarm.snoozeMin} min", fontSize = 20.sp)
            }
            val left = r.alarm.maxSnoozes - r.snoozes
            Text(
                if (left >= 99) "Lautstärketaste = Schlummern" else "noch $left× möglich · auch mit der Lautstärketaste",
                style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC5D0E4), modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(18.dp))
        }
        when (r.alarm.challenge) {
            1, 2 -> MathChallenge(hard = r.alarm.challenge == 2) { AlarmService.dismiss(context) }
            3 -> HoldChallenge { AlarmService.dismiss(context) }
            else -> Button(
                onClick = { AlarmService.dismiss(context) },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD58A), contentColor = Color(0xFF3A2200)),
            ) { Text("Ausschalten", fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** Three sums in a row – enough to get the brain going, too much to do half asleep. */
@Composable
private fun MathChallenge(hard: Boolean, onSolved: () -> Unit) {
    fun task(): Pair<String, Int> = if (hard) {
        val a = Random.nextInt(6, 16); val b = Random.nextInt(3, 10); val c = Random.nextInt(10, 100)
        "$a × $b + $c" to a * b + c
    } else {
        val a = Random.nextInt(11, 60); val b = Random.nextInt(11, 40)
        "$a + $b" to a + b
    }
    var current by remember { mutableStateOf(task()) }
    var input by remember { mutableStateOf("") }
    var solved by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableStateOf(false) }
    Text("Aufgabe ${solved + 1} von 3", color = Color(0xFFC5D0E4))
    Text("${current.first} = ${input.ifEmpty { "?" }}", fontSize = 34.sp, color = if (wrong) Color(0xFFFF9C9C) else Color.White)
    Spacer(Modifier.height(10.dp))
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "OK")
    keys.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { k ->
                Box(
                    Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (k == "OK") Color(0xFFFFD58A) else Color(0x26FFFFFF))
                        .clickable {
                            wrong = false
                            when (k) {
                                "⌫" -> input = input.dropLast(1)
                                "OK" -> if (input.toIntOrNull() == current.second) {
                                    solved++
                                    input = ""
                                    if (solved >= 3) onSolved() else current = task()
                                } else {
                                    wrong = true; input = ""
                                }
                                else -> if (input.length < 4) input += k
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(k, fontSize = 22.sp, color = if (k == "OK") Color(0xFF3A2200) else Color.White) }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** Press and hold for three seconds. */
@Composable
private fun HoldChallenge(onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.size(150.dp).pointerInput(Unit) {
            detectTapGestures(onPress = {
                val job = scope.launch {
                    progress.animateTo(1f, tween(((1f - progress.value) * 3000).toInt(), easing = LinearEasing))
                    onDone()
                }
                tryAwaitRelease()
                if (progress.value < 1f) {
                    job.cancel()
                    scope.launch { progress.animateTo(0f, tween(400)) }
                }
            })
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color(0x26FFFFFF))
            drawArc(
                Color(0xFFFFD58A), -90f, 360f * progress.value, false,
                style = Stroke(width = 8.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
        Text("Gedrückt\nhalten", textAlign = TextAlign.Center, color = Color.White, fontSize = 18.sp)
    }
}

/** After switching off: date, a tip against grogginess, and the sleep diary in one tap. */
@Composable
private fun Morning(r: AlarmService.Ringing, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as RainApp
    val scope = rememberCoroutineScope()
    var rated by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(90_000)
        onClose()
    }
    Glass {
        val date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN))
        Text(date, style = MaterialTheme.typography.titleLarge, color = Color.White)
        Spacer(Modifier.height(6.dp))
        Text(
            "Licht an, ein Glas Wasser, ein paar tiefe Atemzüge – das vertreibt die Morgenmüdigkeit am schnellsten.",
            color = Color(0xFFDDE4F0), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
        )
        if (!r.test) {
            Spacer(Modifier.height(16.dp))
            if (!rated) {
                Text("Wie hast du geschlafen?", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("😣", "🙁", "😐", "🙂", "😴").forEachIndexed { i, f ->
                        Text(
                            f, fontSize = 34.sp,
                            modifier = Modifier.clip(CircleShape).clickable {
                                rated = true
                                scope.launch {
                                    val last = app.repository.sessions.first().lastOrNull()
                                    val recent = last != null && System.currentTimeMillis() - last.start < 16 * 3_600_000L
                                    app.repository.addRating(
                                        SleepRating(
                                            SleepJournal.nightKey(System.currentTimeMillis()), i + 1,
                                            if (recent) last!!.mixName else "Ohne Regen",
                                        )
                                    )
                                    delay(1200)
                                    onClose()
                                }
                            }.padding(6.dp),
                        )
                    }
                }
            } else {
                Text("Danke! Im Schlaftagebuch gespeichert.", color = Color.White)
            }
            TextButton(onClick = {
                context.startActivity(
                    android.content.Intent(context, com.rainsoundsleep.app.MainActivity::class.java)
                        .putExtra("tab", "diary")
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
                onClose()
            }) { Text("Ausführliches Tagebuch ausfüllen", color = Color(0xFFBFD6FF)) }
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onClose) { Text("Schließen", color = Color.White) }
    }
}
