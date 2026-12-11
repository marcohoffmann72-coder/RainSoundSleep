package com.rainsoundsleep.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Sos
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainsoundsleep.app.data.Mix
import com.rainsoundsleep.app.data.Presets
import com.rainsoundsleep.app.data.Worry
import com.rainsoundsleep.app.playback.BreathPattern
import com.rainsoundsleep.app.playback.PlayerState
import kotlin.math.PI
import kotlin.math.cos

/** Programs for a restless mind and for sleep problems. */
private data class Program(
    val title: String,
    val forWhat: String,
    val how: String,
    val icon: ImageVector,
    val mix: Mix?,
    val timerMin: Int,
)

private val programs = listOf(
    Program(
        "Gedankenkarussell", "Grübeln, innere Unruhe, Angst vor dem Einschlafen",
        "Gleichmäßiger, warmer Regen ohne Donner und ohne Lautstärkespitzen (Sanft-Modus). " +
            "Er gibt den Gedanken einen ruhigen Hintergrund, an dem sie abgleiten können. Dazu: „Sorgen ablegen“ weiter unten.",
        Icons.Rounded.Spa, Presets.all.first { it.id == "preset_hafen" }, 45,
    ),
    Program(
        "Einschlafhilfe", "Lange wach liegen, nicht abschalten können",
        "Weicher Regen mit Einschlaf-Kurve: Über die Timer-Dauer wird er leiser und dunkler, wie ein Schauer, " +
            "der weiterzieht – so weckt dich kein plötzliches Ende.",
        Icons.Rounded.Bedtime, Presets.all.first { it.id == "preset_tiefschlaf" }, 45,
    ),
    Program(
        "Durchschlafen", "Aufwachen durch Geräusche: Straße, Nachbarn, Schnarchen",
        "Läuft die ganze Nacht ohne Timer. Rosa Rauschen und Endlos-Regen decken plötzliche Geräusche ab, " +
            "sodass sie weniger aus dem Schlaf reißen. Kein Donner, keine Wiederholungen.",
        Icons.Rounded.NightsStay,
        Mix(
            id = "program_durchschlafen", name = "Durchschlafen", icon = "moon",
            volumes = mapOf("synth_rain" to 0.55f, "synth_pink" to 0.35f, "synth_brown" to 0.25f, "rain_roof" to 0.25f),
            liveliness = 0.05f, warmth = 0.3f, gentle = true,
        ), 0,
    ),
    Program(
        "Ohrgeräusche", "Tinnitus wird in der Stille lauter",
        "Breitbandiger, heller Regen lenkt die Aufmerksamkeit vom Ohrgeräusch weg (Geräusch-Maskierung). " +
            "Stell ihn nur so laut, dass der Tinnitus gerade noch hörbar ist. Ersetzt keine HNO-Abklärung.",
        Icons.Rounded.Hearing,
        Mix(
            id = "program_tinnitus", name = "Tinnitus-Regen", icon = "window",
            volumes = mapOf("rain_window" to 0.5f, "synth_pink" to 0.45f, "synth_rain" to 0.35f),
            liveliness = 0.1f, gentle = true,
        ), 60,
    ),
)

data class Fact(val title: String, val text: String, val source: String)

private val facts = listOf(
    Fact(
        "Die wirksamste Hilfe bei Schlafstörungen",
        "Die kognitive Verhaltenstherapie bei Insomnie (KVT-I) ist laut deutscher, europäischer und amerikanischer Leitlinie " +
            "die Behandlung der ersten Wahl – noch vor Schlafmitteln, und mit dauerhafter Wirkung. Ihre Bausteine findest du in " +
            "dieser App: Schlaftagebuch, Schlaffenster, feste Aufstehzeit, „Wach im Bett?“, Entspannung und Umgang mit Grübeln.",
        "Riemann et al., J. Sleep Res. 2023 · Edinger et al., J. Clin. Sleep Med. 2021",
    ),
    Fact(
        "Das Bett ist zum Schlafen da",
        "Wer lange wach im Bett liegt, verknüpft das Bett mit Grübeln und Anspannung. Die „Stimuluskontrolle“ dreht das um: nur " +
            "müde ins Bett, nach etwa 20 Minuten Wachliegen kurz aufstehen, jeden Morgen zur selben Zeit raus, tagsüber kein Nickerchen.",
        "Bootzin 1972 · AASM-Leitlinie 2021",
    ),
    Fact(
        "Sorgen mit Plan",
        "Sorgen am Abend aufschreiben – mit einem kleinen nächsten Schritt – senkte in Studien das Grübeln vor dem Schlafen. " +
            "Wer vor dem Zubettgehen eine To-do-Liste für morgen schrieb, schlief im Schlaflabor im Schnitt etwa 9 Minuten schneller ein.",
        "Carney & Waters, Behav. Sleep Med. 2006 · Scullin et al., J. Exp. Psychol. 2018",
    ),
    Fact(
        "Warum gerade Regen?",
        "Regen ist ein gleichmäßiges, breitbandiges Rauschen ohne Melodie und ohne Bedeutung. Das Gehirn stuft es als „sicher“ ein " +
            "und muss nicht hinhören. In einer Studie verschoben Naturklänge die Aufmerksamkeit von innen nach außen und erhöhten " +
            "die Aktivität des Ruhenervs (Parasympathikus) – künstliche Geräusche taten das nicht.",
        "Gould van Praag et al., Scientific Reports 2017",
    ),
    Fact(
        "Rosa Rauschen und Tiefschlaf",
        "Rosa Rauschen hat in jeder Oktave gleich viel Energie und klingt wie gleichmäßiger Landregen. Kurze Rauschimpulse im Takt " +
            "der langsamen Hirnwellen verstärkten in Laborstudien den Tiefschlaf und das Gedächtnis am nächsten Morgen. " +
            "Die Studien sind klein – ein Hinweis, kein Wundermittel.",
        "Ngo et al., Neuron 2013 · Papalambros et al., Front. Hum. Neurosci. 2017",
    ),
    Fact(
        "Langsam atmen beruhigt messbar",
        "Etwa 6 Atemzüge pro Minute – mit längerem Ausatmen – steigern die Herzratenvariabilität und dämpfen die Stressreaktion. " +
            "Darauf beruhen „Kohärenz“ und „Entspannt“ im Atem-Regen; der Regen schwillt beim Einatmen an und wird beim Ausatmen leiser.",
        "Zaccaro et al., Front. Hum. Neurosci. 2018 (Übersicht)",
    ),
    Fact(
        "Sorgen aufschreiben hilft beim Einschlafen",
        "Wer vor dem Schlafen fünf Minuten lang aufschrieb, was morgen zu erledigen ist, schlief im Schlaflabor deutlich schneller " +
            "ein als die Vergleichsgruppe. Der Kopf muss die Dinge nicht mehr „festhalten“.",
        "Scullin et al., J. Exp. Psychol. General 2018",
    ),
    Fact(
        "Gleichmäßiges Rauschen schützt vor Geräuschen",
        "Nicht das Geräusch selbst weckt, sondern der Unterschied zur Stille. Ein ruhiges Grundrauschen verkleinert diesen " +
            "Unterschied – Türen, Autos und Schnarchen fallen weniger auf.",
        "Stanchina et al., Sleep Medicine 2005",
    ),
    Fact(
        "Leise ist gesünder",
        "Für die ganze Nacht sollte der Regen leise bleiben – etwa so laut wie ein ruhiges Gespräch in einigen Metern Abstand " +
            "(unter ~50 dB). Leg das Handy nicht direkt neben das Ohr. Der Timer mit Einschlaf-Kurve ist für viele die beste Wahl.",
        "WHO Night Noise Guidelines 2009 · Hugh et al., Pediatrics 2014",
    ),
    Fact(
        "Wenn es nicht besser wird",
        "Halten Ein- oder Durchschlafprobleme länger als drei Monate an, sprich mit deiner Ärztin oder deinem Arzt. Die " +
            "wirksamste Behandlung ist die kognitive Verhaltenstherapie für Insomnie (KVT-I), die es auch als App auf Rezept gibt. " +
            "Bei akuter Krise: Telefonseelsorge 0800 111 0 111 (kostenlos, rund um die Uhr).",
        "S3-Leitlinie Insomnie (DGSM 2017)",
    ),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalmScreen(
    player: PlayerState, worries: List<Worry>, vm: MainViewModel,
    onGuided: (String) -> Unit = {}, onDiary: () -> Unit = {}, onNightHelp: () -> Unit = {},
) {
    var pattern by rememberSaveable { mutableIntStateOf(1) }
    var minutes by rememberSaveable { mutableIntStateOf(5) }
    val pad = Modifier.padding(horizontal = 20.dp)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(250.dp)) {
                SceneArt("breath", Modifier.matchParentSize())
                Column(Modifier.statusBarsPadding().padding(20.dp)) {
                    Text("Ruhe", style = MaterialTheme.typography.displaySmall, color = Color.White)
                    Text(
                        "Für unruhige Abende, kreisende Gedanken und Nächte, die zu kurz werden.",
                        style = MaterialTheme.typography.bodyLarge, color = Color(0xFFD5E2F0),
                    )
                }
            }
        }

        // ---------------- breathing
        item {
            Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Calm.copy(alpha = 0.35f)), modifier = pad) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Air, null, tint = Rain.Calm)
                        Spacer(Modifier.width(8.dp))
                        Text("Atem-Regen", style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        "Der Regen atmet mit dir: Er schwillt beim Einatmen an und wird beim Ausatmen leiser. " +
                            "Du kannst die Augen schließen und einfach dem Regen folgen.",
                        style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                    )
                    Spacer(Modifier.height(12.dp))
                    BreathPattern.all.forEachIndexed { i, p ->
                        val sel = i == pattern
                        Surface(
                            onClick = { pattern = i }, shape = RoundedCornerShape(14.dp),
                            color = if (sel) Rain.Calm.copy(alpha = 0.16f) else Color.Transparent,
                            border = BorderStroke(1.dp, if (sel) Rain.Calm else Rain.Line),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        ) {
                            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(p.name, style = MaterialTheme.typography.titleMedium, color = if (sel) Rain.Calm else Rain.Text)
                                Text(p.subtitle, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        listOf(3, 5, 10).forEach { m ->
                            FilterChip(
                                selected = minutes == m, onClick = { minutes = m }, label = { Text("$m min") },
                                colors = chipColors(), modifier = Modifier.padding(end = 8.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { vm.startBreathing(BreathPattern.all[pattern], minutes) },
                            colors = ButtonDefaults.buttonColors(containerColor = Rain.Calm, contentColor = Color(0xFF062A22)),
                        ) { Text("Start") }
                    }
                }
            }
        }

        // ---------------- SOS
        item {
            Surface(
                onClick = { vm.startBreathing(BreathPattern.all[1], 3) },
                shape = CardShape, color = Color(0xFF2A1630), border = BorderStroke(1.dp, Color(0xFFE58BB0).copy(alpha = 0.4f)),
                modifier = pad.padding(top = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Sos, null, tint = Color(0xFFFFA6C9), modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Akute Unruhe oder Panik", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "3 Minuten langes Ausatmen mit Regen. Dabei hilft: Nenne still 5 Dinge, die du siehst, 4, die du hörst, " +
                                "3, die du spürst. Die Welle geht vorbei.",
                            style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                        )
                    }
                }
            }
        }

        // ---------------- guided exercises
        item { SectionTitle("Übungen", pad) }
        items(GuidedLibrary.all) { g ->
            Surface(
                onClick = { onGuided(g.id) }, shape = CardShape, color = Rain.Card,
                border = BorderStroke(1.dp, Rain.Line), modifier = pad.padding(bottom = 10.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(g.name, style = MaterialTheme.typography.titleMedium)
                    Text(g.subtitle, style = MaterialTheme.typography.bodyMedium, color = Rain.Calm)
                    Spacer(Modifier.height(4.dp))
                    Text(g.evidence, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                }
            }
        }
        item {
            Surface(
                onClick = onNightHelp, shape = CardShape, color = Color(0xFF0C111C),
                border = BorderStroke(1.dp, Rain.Line), modifier = pad.padding(bottom = 10.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NightsStay, null, tint = Rain.DropSoft)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Wach im Bett?", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Was hilft, wenn der Schlaf nicht kommt – nach den Regeln der Schlaftherapie.",
                            style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                        )
                    }
                }
            }
        }
        item {
            Surface(
                onClick = onDiary, shape = CardShape, color = Color(0xFF13213B),
                border = BorderStroke(1.dp, Rain.Drop.copy(alpha = 0.4f)), modifier = pad,
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bedtime, null, tint = Rain.DropSoft)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Schlaftagebuch & Schlaffenster", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Deine Nächte erfassen, Muster erkennen, als PDF zum Arzt mitnehmen.",
                            style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                        )
                    }
                }
            }
        }

        // ---------------- programs
        item { SectionTitle("Programme", pad) }
        items(programs) { p -> ProgramCard(p, player, vm, pad) }

        // ---------------- worries
        item { SectionTitle("Sorgen ablegen", pad) }
        item { WorryCard(worries, vm, pad) }

        // ---------------- knowledge
        item { SectionTitle("Was die Forschung sagt", pad) }
        items(facts) { f -> FactCard(f, pad) }
        item {
            Text(
                "RainSoundSleep ist eine Entspannungs-App und kein Medizinprodukt.",
                style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                modifier = pad.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun ProgramCard(p: Program, player: PlayerState, vm: MainViewModel, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val active = player.isPlaying && p.mix != null && player.mix.id == p.mix.id
    Surface(
        onClick = { open = !open }, shape = CardShape, color = Rain.Card,
        border = BorderStroke(1.dp, if (active) Rain.Calm else Rain.Line),
        modifier = modifier.padding(bottom = 10.dp).animateContentSize(),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(Rain.Calm.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(p.icon, null, tint = Rain.Calm) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.title, style = MaterialTheme.typography.titleMedium)
                    Text(p.forWhat, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                }
                Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Rain.TextDim)
            }
            if (open) {
                Spacer(Modifier.height(10.dp))
                Text(p.how, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (p.timerMin > 0) "Timer: ${p.timerMin} min" else "Ohne Timer, die ganze Nacht",
                        style = MaterialTheme.typography.labelLarge, color = Rain.TextDim, modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            p.mix?.let { vm.play(it) }
                            vm.setTimer(p.timerMin)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Rain.Calm, contentColor = Color(0xFF062A22)),
                    ) { Text(if (active) "Läuft" else "Starten") }
                }
            }
        }
    }
}

@Composable
private fun WorryCard(worries: List<Worry>, vm: MainViewModel, modifier: Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    var step by rememberSaveable { mutableStateOf("") }
    Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                "Schreib auf, was dir im Kopf herumgeht oder was morgen ansteht. Es ist hier sicher aufgehoben – " +
                    "du darfst es für heute loslassen.",
                style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
            )
            Spacer(Modifier.height(10.dp))
            val send = { vm.addWorry(text, step); text = ""; step = "" }
            OutlinedTextField(
                value = text, onValueChange = { text = it.take(200) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("z. B. Morgen den Arzt anrufen") },
                trailingIcon = {
                    IconButton(onClick = send, enabled = text.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, "Ablegen") }
                },
                keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { send() }),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Rain.Line),
                maxLines = 3,
            )
            if (text.isNotBlank()) {
                OutlinedTextField(
                    value = step, onValueChange = { step = it.take(200) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    label = { Text("Kleinster nächster Schritt (optional)") },
                    placeholder = { Text("z. B. Um 9 Uhr die Nummer raussuchen") },
                    keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { send() }),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Rain.Line),
                    maxLines = 2,
                )
            }
            worries.forEach { w ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.toggleWorry(w) }) {
                        Icon(
                            if (w.done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, "Erledigt",
                            tint = if (w.done) Rain.Calm else Rain.TextDim,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            w.text, style = MaterialTheme.typography.bodyLarge,
                            color = if (w.done) Rain.TextDim else Rain.Text,
                            textDecoration = if (w.done) TextDecoration.LineThrough else null,
                        )
                        if (w.step.isNotBlank()) {
                            Text("→ " + w.step, style = MaterialTheme.typography.bodyMedium, color = Rain.Calm.copy(alpha = if (w.done) 0.5f else 1f))
                        }
                    }
                    IconButton(onClick = { vm.deleteWorry(w) }) { Icon(Icons.Rounded.Close, "Löschen", tint = Rain.TextDim) }
                }
            }
            if (worries.any { it.done }) {
                TextButton(onClick = { vm.clearDoneWorries() }) { Text("Erledigtes entfernen") }
            }
        }
    }
}

@Composable
fun FactCard(f: Fact, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Surface(
        onClick = { open = !open }, shape = RoundedCornerShape(18.dp), color = Rain.Card.copy(alpha = 0.7f),
        modifier = modifier.padding(bottom = 8.dp).animateContentSize(),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Rain.TextDim)
            }
            if (open) {
                Spacer(Modifier.height(8.dp))
                Text(f.text, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Text(f.source, style = MaterialTheme.typography.bodyMedium, color = Rain.Drop, fontSize = 12.sp)
            }
        }
    }
}

private fun vibratorOf(context: Context): Vibrator? = try {
    val v = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    v.takeIf { it.hasVibrator() }
} catch (_: Exception) {
    null
}

/** Full screen breathing guide, in sync with the rain (the mixer drives the rhythm). */
@Composable
fun BreathingScreen(player: PlayerState, haptics: Boolean, vm: MainViewModel) {
    BackHandler { vm.stopBreathing() }
    var stage by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    val vibrator = remember { vibratorOf(context) }
    LaunchedEffect(haptics) {
        var last = -1
        while (true) {
            withFrameNanos { }
            val (s, p) = vm.controller.breathPhase()
            if (s != last) {
                // gentle cue at every new phase: one tap to breathe in, two to breathe out
                if (haptics && last != -1 && vibrator != null) {
                    when (s) {
                        0 -> vibrator.vibrate(VibrationEffect.createOneShot(45, 90))
                        2 -> vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 35, 110, 35), intArrayOf(0, 70, 0, 70), -1))
                        else -> vibrator.vibrate(VibrationEffect.createOneShot(20, 40))
                    }
                }
                last = s
            }
            stage = s; progress = p
        }
    }
    val ease = { x: Float -> (0.5f - 0.5f * cos(PI * x)).toFloat() }
    val scale = when (stage) {
        0 -> 0.45f + 0.55f * ease(progress)
        1 -> 1f
        2 -> 1f - 0.55f * ease(progress)
        else -> 0.45f
    }
    val label = when (stage) {
        0 -> "Einatmen"
        1 -> "Halten"
        2 -> "Ausatmen"
        else -> "Ruhen"
    }
    Box(Modifier.fillMaxSize().background(Rain.Night)) {
        SceneArt("breath", Modifier.fillMaxSize(), fadeBottom = false, dim = 0.45f)
        RainCanvas(Modifier.fillMaxSize(), playing = true, density = 50, color = Color(0xFF9FD8CB))
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.45f)
            val maxR = size.minDimension * 0.36f
            val r = maxR * scale
            drawCircle(
                Brush.radialGradient(listOf(Rain.Calm.copy(alpha = 0.3f), Color.Transparent), c, r * 1.7f),
                r * 1.7f, c,
            )
            drawCircle(Rain.Calm.copy(alpha = 0.2f), r, c)
            drawCircle(Rain.Calm.copy(alpha = 0.85f), r, c, style = Stroke(width = 3.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.22f), maxR, c, style = Stroke(width = 1.dp.toPx()))
        }
        Column(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding().padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(player.breathPatternName, style = MaterialTheme.typography.titleMedium, color = Color(0xFFD5E2F0))
            Text(
                "noch ${formatClock(player.breathRemainingMs)}", style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFAFC2D6),
            )
        }
        Text(
            label, fontSize = 34.sp, fontWeight = FontWeight.Light, color = Color.White, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).padding(bottom = 60.dp),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Folge dem Kreis – oder schließ die Augen und folge dem Regen.",
                style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC5D5E5),
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp),
            )
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = { vm.stopBreathing() }) { Text("Beenden", color = Color.White) }
        }
    }
}
