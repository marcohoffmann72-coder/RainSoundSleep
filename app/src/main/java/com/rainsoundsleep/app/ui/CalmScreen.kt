package com.rainsoundsleep.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.roundToInt
import kotlin.random.Random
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
import androidx.compose.runtime.collectAsState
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
        "Läuft die ganze Nacht ohne Timer. Rosa Rauschen und gleichmäßiger Regen decken plötzliche Geräusche ab, " +
            "sodass sie weniger aus dem Schlaf reißen. Kein Donner, keine Wiederholungen.",
        Icons.Rounded.NightsStay,
        Mix(
            id = "program_durchschlafen", name = "Durchschlafen", icon = "moon",
            volumes = mapOf("rain_spring" to 0.6f, "synth_pink" to 0.3f, "synth_brown" to 0.25f, "rain_roof" to 0.25f),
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
    val settings by vm.settings.collectAsState()
    val pad = Modifier.padding(horizontal = 20.dp)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(170.dp)) {
                // the rain on the window (behind every page) shows through here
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
                        "Der Klang atmet mit dir: Er schwillt beim Einatmen an und wird beim Ausatmen leiser. " +
                            "Du kannst die Augen schließen und ihm einfach folgen.",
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
                    Text("Klang", style = MaterialTheme.typography.labelLarge, color = Rain.TextDim)
                    FlowRow {
                        listOf("Klangteppich", "Meeresatmen", "Regen & Klang", "Mein Mix").forEachIndexed { i, name ->
                            FilterChip(
                                selected = settings.breathSound == i,
                                onClick = { vm.updateSettings { it.copy(breathSound = i) } },
                                label = { Text(name) }, colors = chipColors(), modifier = Modifier.padding(end = 8.dp),
                            )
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

/** Colours of the four phases: in (fresh teal), hold (soft violet), out (calm blue), rest (deep indigo). */
private val phaseColors = arrayOf(
    floatArrayOf(0.48f, 0.90f, 0.80f),
    floatArrayOf(0.74f, 0.64f, 0.97f),
    floatArrayOf(0.46f, 0.68f, 0.98f),
    floatArrayOf(0.40f, 0.46f, 0.86f),
)

/** Text over the bright orb: a soft dark glow keeps it readable on any colour. */
private val orbText = androidx.compose.ui.text.TextStyle(
    shadow = androidx.compose.ui.graphics.Shadow(Color(0xE0061224), Offset(0f, 2f), 22f),
)

private fun easeSine(x: Float) = (0.5f - 0.5f * cos(PI * x.coerceIn(0f, 1f))).toFloat()

/**
 * Everything that changes every frame lives here, outside of Compose state: the canvas reads one
 * frame counter in its draw phase, so the screen is only redrawn – never recomposed – per frame.
 *
 * The breathing clock runs on the display's frames and is gently locked to the audio clock (which
 * advances in 20 ms bursts, ~250 ms ahead of what is heard): the motion is perfectly even and
 * still exactly in time with the swelling rain.
 */
private class BreathAnim {
    var pattern = floatArrayOf(5f, 0f, 5f, 0f)
    var double = false
    var cycle = -1.0          // seconds into the breathing cycle (local, smooth)
    var stage = 0
    var progress = 0f
    var time = 0f
    var radius = 0.42f        // orb radius relative to its maximum
    var openness = 0f         // 0 closed … 1 fully opened blossom
    var spin = 0f             // blossom rotation (degrees)
    var dirSmooth = 0f
    val col = floatArrayOf(0.48f, 0.90f, 0.80f)

    // particles of light: angle, distance (0 = at the orb, 1 = far out), size, twinkle, speed
    val n = 64
    val ang = FloatArray(n) { (it * 2.39996f) % 6.2832f }
    val dist = FloatArray(n) { Random.nextFloat() }
    val sz = FloatArray(n) { 0.5f + Random.nextFloat() * 1.3f }
    val tw = FloatArray(n) { Random.nextFloat() * 6.28f }
    val spd = FloatArray(n) { 0.65f + Random.nextFloat() * 0.7f }

    // stars of the night sky
    val stars = 70
    val sx = FloatArray(stars) { Random.nextFloat() }
    val sy = FloatArray(stars) { Random.nextFloat() * 0.75f }
    val ss = FloatArray(stars) { 0.4f + Random.nextFloat() * 1.1f }
    val st = FloatArray(stars) { Random.nextFloat() * 6.28f }

    // the pond: small rings where raindrops fall (x 0…1, depth 0…1 from the horizon, start time)
    val drops = 16
    val dx = FloatArray(drops) { Random.nextFloat() }
    val dy = FloatArray(drops) { Random.nextFloat() }
    val dt0 = FloatArray(drops) { -Random.nextFloat() * 1.5f }
    // glints on the water
    val glints = 34
    val gx = FloatArray(glints) { Random.nextFloat() }
    val gy = FloatArray(glints) { Random.nextFloat().let { it * it } }
    val gl = FloatArray(glints) { 0.3f + Random.nextFloat() }
    val ga = FloatArray(glints) { 0.04f + Random.nextFloat() * 0.07f }
    // treeline on the far shore, built once per size
    val shore = androidx.compose.ui.graphics.Path()
    var shoreW = -1f
    val aurora = androidx.compose.ui.graphics.Path()
    // distant mountains and the crescent moon, built once per size
    val mountains = androidx.compose.ui.graphics.Path()
    var moon = androidx.compose.ui.graphics.Path()

    // fireflies over the shore: position (0…1), velocity, glow phase
    val flies = 12
    val fx = FloatArray(flies) { Random.nextFloat() }
    val fy = FloatArray(flies) { Random.nextFloat() }
    val fvx = FloatArray(flies)
    val fvy = FloatArray(flies)
    val fph = FloatArray(flies) { Random.nextFloat() * 6.28f }

    // a shooting star now and then
    var shootT = -100f
    var nextShoot = 9f + Random.nextFloat() * 10f
    var shootX = 0f
    var shootY = 0f
    var shootDir = 0f

    // reeds in the foreground (x 0…1, height, phase) and water lilies (x, depth, size, notch)
    val reeds = 30
    val rx = FloatArray(reeds) { if (it < reeds / 2) Random.nextFloat() * 0.24f else 1f - Random.nextFloat() * 0.24f }
    val rh = FloatArray(reeds) { 0.07f + Random.nextFloat() * 0.13f }
    val rp = FloatArray(reeds) { Random.nextFloat() * 6.28f }
    val reed = androidx.compose.ui.graphics.Path()
    val pads = 5
    val px = floatArrayOf(0.10f, 0.25f, 0.80f, 0.91f, 0.67f)
    val pd = floatArrayOf(0.30f, 0.46f, 0.40f, 0.16f, 0.52f)
    val psz = floatArrayOf(0.85f, 1.1f, 1.0f, 0.7f, 1.2f)
    // the moon's path: every dash has its own length, offset and shimmer
    val mj = FloatArray(40) { Random.nextFloat() }
    val mk = FloatArray(40) { Random.nextFloat() * 6.28f }
    val pn = FloatArray(pads) { Random.nextFloat() * 360f }

    // ripples: start time, or far in the past when unused
    val ripple = FloatArray(8) { -100f }
    var rippleIdx = 0
    var nextRipple = 0f

    fun total() = pattern.sum().coerceAtLeast(0.5f)

    private fun addRipple() {
        ripple[rippleIdx] = time
        rippleIdx = (rippleIdx + 1) % ripple.size
    }

    /** Position of [t] in the cycle → stage and progress. */
    private fun locate(t: Double) {
        var rest = t.toFloat()
        var s = 0
        while (s < 3 && rest >= pattern[s]) {
            rest -= pattern[s]; s++
        }
        stage = s
        progress = if (pattern[s] > 0f) (rest / pattern[s]).coerceIn(0f, 1f) else 1f
    }

    /** Orb size along the cycle: never quite still, like a real breath. */
    private fun shape(s: Int, p: Float): Float = when (s) {
        0 -> if (double) 0.42f + 0.44f * easeSine(p) else 0.42f + 0.56f * easeSine(p)
        1 -> if (double) 0.86f + 0.15f * easeSine(p)  // the short second in-breath fills up completely
        else 0.98f + 0.03f * easeSine(p)              // keeps opening a tiny bit while holding
        2 -> if (pattern[1] > 0f) 1.01f - 0.59f * easeSine(p) else 0.98f - 0.56f * easeSine(p)
        else -> 0.42f - 0.015f * easeSine(p)          // settles while resting
    }

    fun step(dt: Float, estimate: Double?, newPattern: FloatArray?, newDouble: Boolean) {
        time += dt
        double = newDouble
        if (newPattern != null && !newPattern.contentEquals(pattern)) {
            pattern = newPattern.copyOf(); cycle = -1.0
        }
        val total = total().toDouble()
        if (estimate != null) {
            val est = ((estimate % total) + total) % total
            if (cycle < 0) {
                cycle = est
            } else {
                cycle = (cycle + dt) % total
                var err = est - cycle
                if (err > total / 2) err -= total
                if (err < -total / 2) err += total
                if (kotlin.math.abs(err) > 0.6) cycle = est
                else cycle = ((cycle + err * minOf(1.0, dt * 2.5)) % total + total) % total
            }
        } else if (cycle >= 0) {
            cycle = (cycle + dt) % total
        } else cycle = 0.0
        val before = stage
        locate(cycle)
        if (stage != before) {
            if (stage == 2) addRipple()
            nextRipple = time + 1.2f
        }
        // the shape is a pure function of the clock – no lagging filter, no jumps
        radius = shape(stage, progress)
        openness = ((radius - 0.40f) / 0.61f).coerceIn(0f, 1f)
        val k = 1f - kotlin.math.exp(-dt * 1.8f)
        val c = phaseColors[stage]
        for (i in 0..2) col[i] += (c[i] - col[i]) * k
        for (i in 0 until drops) {
            if (time - dt0[i] > 1.4f) {
                dx[i] = Random.nextFloat(); dy[i] = Random.nextFloat(); dt0[i] = time + Random.nextFloat() * 0.6f
            }
        }
        if (stage == 2 && time > nextRipple) {
            addRipple(); nextRipple = time + 1.7f
        }
        // the blossom turns a little with each breath and drifts back, like a flower in water
        val spinV = when (stage) { 0 -> 7f; 2 -> -5f; else -> 1.2f }
        spin += spinV * dt
        // light flows in on the in-breath and out on the out-breath; the change of direction is soft
        val dir = when (stage) { 0 -> -0.30f; 2 -> 0.22f; else -> 0.02f }
        dirSmooth += (dir - dirSmooth) * (1f - kotlin.math.exp(-dt * 2.5f))
        // fireflies wander slowly; a soft, damped random walk
        for (i in 0 until flies) {
            fvx[i] = fvx[i] * 0.985f + (Random.nextFloat() - 0.5f) * 0.0009f
            fvy[i] = fvy[i] * 0.985f + (Random.nextFloat() - 0.5f) * 0.0009f
            fx[i] += fvx[i] * dt * 6f
            fy[i] += fvy[i] * dt * 6f
            if (fx[i] < 0f || fx[i] > 1f) { fvx[i] = -fvx[i]; fx[i] = fx[i].coerceIn(0f, 1f) }
            if (fy[i] < 0f || fy[i] > 1f) { fvy[i] = -fvy[i]; fy[i] = fy[i].coerceIn(0f, 1f) }
        }
        if (time > nextShoot) {
            shootT = time
            shootX = 0.15f + Random.nextFloat() * 0.6f
            shootY = 0.04f + Random.nextFloat() * 0.18f
            shootDir = if (Random.nextBoolean()) 0.42f else PI.toFloat() - 0.42f
            nextShoot = time + 18f + Random.nextFloat() * 22f
        }
        for (i in 0 until n) {
            dist[i] += dirSmooth * spd[i] * dt
            if (dist[i] < 0f) { dist[i] += 1f; ang[i] = Random.nextFloat() * 6.2832f }
            if (dist[i] > 1f) { dist[i] -= 1f; ang[i] = Random.nextFloat() * 6.2832f }
            ang[i] += dt * (0.025f + 0.09f * (1f - kotlin.math.abs(dirSmooth) / 0.3f).coerceIn(0f, 1f)) * spd[i]
        }
    }
}

/** Full screen breathing guide, in sync with the rain (the mixer drives the rhythm). */
@Composable
fun BreathingScreen(player: PlayerState, haptics: Boolean, vm: MainViewModel) {
    BackHandler { vm.stopBreathing() }
    val anim = remember { BreathAnim() }
    val frame = remember { mutableLongStateOf(0L) }
    val blob = remember { androidx.compose.ui.graphics.Path() }
    // only these change the layout, and only a few times per breath
    var stage by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }
    var breaths by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val vibrator = remember { vibratorOf(context) }
    LaunchedEffect(haptics) {
        var last = -1
        var lastNs = 0L
        while (true) {
            val now = withFrameNanos { it }
            val dt = if (lastNs == 0L) 0f else ((now - lastNs) / 1e9f).coerceIn(0f, 0.05f)
            lastNs = now
            val (stamp, latency) = vm.controller.breathClock()
            val estimate = stamp?.let { it.cycleSec + (System.nanoTime() - it.atNanos) / 1e9 - latency }
            anim.step(dt, estimate, stamp?.pattern, stamp?.double ?: false)
            val s = anim.stage
            if (s != last) {
                // gentle cue at every new phase: one tap to breathe in, two to breathe out
                if (haptics && last != -1 && vibrator != null) {
                    when (s) {
                        0 -> vibrator.vibrate(VibrationEffect.createOneShot(45, 90))
                        2 -> vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 35, 110, 35), intArrayOf(0, 70, 0, 70), -1))
                        else -> vibrator.vibrate(VibrationEffect.createOneShot(20, 40))
                    }
                }
                if (s == 0 && last != -1) breaths++
                last = s
                stage = s
            }
            val c = kotlin.math.ceil(anim.pattern[s] * (1f - anim.progress)).toInt().coerceAtLeast(1)
            if (c != countdown) countdown = c
            frame.longValue = now
        }
    }
    val label = when (stage) {
        0 -> "Einatmen"
        1 -> if (anim.double) "Nachatmen" else "Halten"
        2 -> "Ausatmen"
        else -> "Ruhen"
    }
    val total = player.breathTotalMs.coerceAtLeast(1L)
    val done = (1f - player.breathRemainingMs.toFloat() / total).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize().background(Rain.Night)) {
        Canvas(Modifier.fillMaxSize()) {
            frame.longValue // redraw every frame (draw phase only)
            val a = anim
            val tint = Color(a.col[0], a.col[1], a.col[2])
            val w = size.width
            val h = size.height
            val c = Offset(w / 2, h * 0.38f)
            val maxR = size.minDimension * 0.25f
            val r = maxR * a.radius
            val open = a.openness
            val hz = h * 0.64f // horizon: a still pond at night

            // sky, warmed at the horizon by the colour of the breath
            drawRect(
                Brush.verticalGradient(
                    0f to Color(0xFF050912), 0.55f to Color(0xFF0A1426),
                    1f to Color(a.col[0] * 0.25f, a.col[1] * 0.30f, a.col[2] * 0.40f),
                    startY = 0f, endY = hz,
                ),
                size = Size(w, hz),
            )
            // aurora: three slow ribbons of light
            for (b in 0 until 3) {
                val yb = h * (0.12f + b * 0.07f)
                val amp = h * 0.03f
                val ph = a.time * (0.12f + b * 0.05f) + b * 2f
                a.aurora.reset()
                val steps = 40
                for (k in 0..steps) {
                    val x = k.toFloat() / steps
                    val y = yb + kotlin.math.sin(x * 5.5f + ph) * amp + kotlin.math.sin(x * 2.1f - ph * 0.7f) * amp * 0.6f
                    if (k == 0) a.aurora.moveTo(0f, y) else a.aurora.lineTo(x * w, y)
                }
                for (k in steps downTo 0) {
                    val x = k.toFloat() / steps
                    val y = yb + kotlin.math.sin(x * 5.5f + ph) * amp + kotlin.math.sin(x * 2.1f - ph * 0.7f) * amp * 0.6f
                    val top = h * (0.09f + 0.045f * kotlin.math.sin(x * 7f + ph * 1.3f))
                    a.aurora.lineTo(x * w, y - top)
                }
                a.aurora.close()
                val rib = if (b == 1) Color((a.col[0] * 0.7f + 0.25f).coerceAtMost(1f), a.col[1] * 0.7f, a.col[2]) else tint
                drawPath(
                    a.aurora,
                    Brush.verticalGradient(
                        0f to Color.Transparent, 0.75f to rib.copy(alpha = 0.10f * (0.5f + 0.5f * open)), 1f to Color.Transparent,
                        startY = yb - amp * 1.6f - h * 0.135f, endY = yb + amp * 1.6f,
                    ),
                    blendMode = BlendMode.Plus,
                )
            }
            for (i in 0 until a.stars) {
                val tw = 0.5f + 0.5f * kotlin.math.sin(a.time * (0.6f + a.ss[i] * 0.5f) + a.st[i])
                val y = a.sy[i] * hz * 0.9f / 0.75f * 0.75f
                drawCircle(
                    Color.White.copy(alpha = (0.10f + 0.4f * tw * a.ss[i] / 1.5f) * (1f - y / hz)), a.ss[i] * 0.9.dp.toPx(),
                    Offset(a.sx[i] * w, y),
                )
            }
            // a shooting star: a short streak that fades out
            val sAge = a.time - a.shootT
            if (sAge in 0f..1.1f) {
                val len = w * 0.22f
                val head = Offset(
                    (a.shootX * w) + cos(a.shootDir) * len * 1.6f * sAge,
                    (a.shootY * h) + kotlin.math.sin(a.shootDir) * len * 1.6f * sAge,
                )
                val tail = Offset(head.x - cos(a.shootDir) * len * 0.6f, head.y - kotlin.math.sin(a.shootDir) * len * 0.6f)
                val fadeS = kotlin.math.sin(PI.toFloat() * sAge / 1.1f)
                drawLine(
                    Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.75f * fadeS)), tail, head),
                    tail, head, strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round,
                )
                drawCircle(Color.White.copy(alpha = 0.9f * fadeS), 1.6.dp.toPx(), head)
            }
            // the moon: a thin crescent with a wide, soft halo
            val moonC = Offset(w * 0.82f, h * 0.16f)
            val moonR = size.minDimension * 0.042f
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFDCE6FF).copy(alpha = 0.16f), Color.Transparent), moonC, moonR * 7f),
                moonR * 7f, moonC,
            )
            // far shore, mountains and moon shape: built once per size
            if (a.shoreW != w) {
                a.mountains.reset()
                a.mountains.moveTo(0f, hz)
                for (k in 0..60) {
                    val x = k / 60f
                    val y = hz - h * 0.012f - h * 0.05f * (
                        0.55f + 0.45f * kotlin.math.sin(x * 3.1f + 0.8f)) * (0.6f + 0.4f * kotlin.math.sin(x * 9.3f + 1.7f).let { it * it }
                    )
                    a.mountains.lineTo(x * w, y)
                }
                a.mountains.lineTo(w, hz)
                a.mountains.close()
                val disc = androidx.compose.ui.graphics.Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(moonC, moonR))
                }
                val cut = androidx.compose.ui.graphics.Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(Offset(moonC.x - moonR * 0.42f, moonC.y - moonR * 0.18f), moonR * 0.92f))
                }
                a.moon = androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, disc, cut)
            }
            drawPath(a.moon, Brush.linearGradient(listOf(Color(0xFFFFF6DC), Color(0xFFCFDCF5)), moonC - Offset(moonR, moonR), moonC + Offset(moonR, moonR)))
            // distant mountains, lighter than the shore: air between them
            drawPath(
                a.mountains,
                Brush.verticalGradient(
                    0f to Color(0xFF0D1830), 1f to Color(a.col[0] * 0.10f + 0.03f, a.col[1] * 0.12f + 0.05f, a.col[2] * 0.16f + 0.09f),
                    startY = hz - h * 0.07f, endY = hz,
                ),
            )
            // far shore
            if (a.shoreW != w) {
                a.shoreW = w
                a.shore.reset()
                a.shore.moveTo(0f, hz)
                for (k in 0..80) {
                    val x = k / 80f * w
                    val y = hz - h * 0.016f - kotlin.math.abs(kotlin.math.sin(k * 0.9f)) * h * 0.010f - kotlin.math.sin(k * 0.23f) * h * 0.009f
                    a.shore.lineTo(x, y)
                }
                a.shore.lineTo(w, hz)
                a.shore.close()
            }
            drawPath(a.shore, Color(0xFF03060C))
            // water
            drawRect(
                Brush.verticalGradient(
                    0f to Color(a.col[0] * 0.18f, a.col[1] * 0.22f, a.col[2] * 0.32f), 0.35f to Color(0xFF060B16), 1f to Color(0xFF020408),
                    startY = hz, endY = h,
                ),
                topLeft = Offset(0f, hz), size = Size(w, h - hz),
            )
            // the moon's path on the water: many small, irregular glints that come and go
            for (k in 0 until 40) {
                val f = k / 39f
                val y = hz + 2.dp.toPx() + f * f * (h - hz) * 0.85f
                val spread = (4f + 30f * f) * 1.dp.toPx()
                val x = moonC.x + (a.mj[k] - 0.5f) * spread * 1.6f + kotlin.math.sin(a.time * 0.7f + a.mk[k]) * spread * 0.25f
                val half = (2f + 12f * f) * 1.dp.toPx() * (0.4f + 0.6f * a.mj[(k * 7) % 40])
                val sh = (0.5f + 0.5f * kotlin.math.sin(a.time * (1.1f + a.mj[k]) + a.mk[k])).let { it * it }
                drawLine(
                    Color(0xFFEFF3FF).copy(alpha = 0.20f * sh * (1f - f * 0.6f)),
                    Offset(x - half, y), Offset(x + half, y),
                    strokeWidth = (0.7f + 1.2f * f).dp.toPx(), cap = StrokeCap.Round, blendMode = BlendMode.Plus,
                )
            }
            // mist drifting along the horizon
            for (m in 0 until 3) {
                val mx = w * (0.2f + 0.3f * m + 0.12f * kotlin.math.sin(a.time * (0.02f + 0.01f * m) + m * 2f))
                val my = hz + (m - 1) * h * 0.012f
                val mr = w * 0.16f
                withTransform({ scale(3.2f, 1f, Offset(mx, my)) }) {
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFFB9C8E6).copy(alpha = 0.07f), Color.Transparent), Offset(mx, my), mr * 0.35f),
                        mr * 0.35f, Offset(mx, my),
                    )
                }
            }
            // water lilies, bobbing a little; a lotus on one of them glows with the breath
            for (i in 0 until a.pads) {
                val depth = a.pd[i]
                val y = hz + depth * (h - hz) + kotlin.math.sin(a.time * 0.7f + i * 1.3f) * 1.5f
                val pw = (14f + 26f * depth) * a.psz[i] * 1.dp.toPx()
                val tl = Offset(a.px[i] * w - pw, y - pw * 0.3f)
                val sz = Size(pw * 2f, pw * 0.6f)
                drawArc(
                    Brush.verticalGradient(listOf(Color(0xFF173A38), Color(0xFF0B1F22)), startY = tl.y, endY = tl.y + sz.height),
                    a.pn[i] + 18f, 324f, true, topLeft = tl, size = sz, alpha = 0.92f,
                )
                drawArc(Color(0xFF6FD3B8).copy(alpha = 0.16f), a.pn[i] + 18f, 324f, true, topLeft = tl, size = sz, style = Stroke(width = 0.8.dp.toPx()))
                if (i == 2) {
                    val lc = Offset(a.px[i] * w + pw * 0.15f, y - pw * 0.12f)
                    val lr = pw * 0.30f
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFFFFB8D6).copy(alpha = 0.22f + 0.30f * open), Color.Transparent), lc, lr * 3.5f),
                        lr * 3.5f, lc, blendMode = BlendMode.Plus,
                    )
                    for (pi in 0 until 5) {
                        val th = (-PI / 2 + (pi - 2) * 0.42).toFloat()
                        val tip = Offset(lc.x + cos(th) * lr * 1.25f, lc.y + kotlin.math.sin(th) * lr * 1.25f)
                        drawLine(
                            Color(0xFFFFD3E6).copy(alpha = 0.55f + 0.35f * open), lc, tip,
                            strokeWidth = lr * 0.55f, cap = StrokeCap.Round,
                        )
                    }
                }
            }
            // aura
            drawCircle(
                Brush.radialGradient(listOf(tint.copy(alpha = 0.12f + 0.16f * open), Color.Transparent), c, maxR * 3f),
                maxR * 3f, c,
            )
            // the orb's reflection, broken into trembling strips
            val ry = hz + (hz - c.y) * 0.42f
            val strips = 16
            for (k in -strips..strips) {
                val y = ry + k * r * 0.05f
                val f = k.toFloat() / strips
                val half = kotlin.math.sqrt((1f - f * f).coerceAtLeast(0f)) * r * (1f + 0.05f * kotlin.math.sin(k * 1.7f + a.time * 2f))
                if (half < 1f) continue
                val off = kotlin.math.sin(k * 0.9f + a.time * 1.6f) * r * 0.06f
                val al = 0.34f * (1f - kotlin.math.abs(f) * 0.9f)
                drawRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, tint.copy(alpha = al), Color.Transparent),
                        startX = c.x - half + off, endX = c.x + half + off,
                    ),
                    topLeft = Offset(c.x - half + off, y), size = Size(half * 2, r * 0.032f),
                    blendMode = BlendMode.Plus,
                )
            }
            // glints drifting on the water
            for (i in 0 until a.glints) {
                val depth = a.gy[i]
                val y = hz + depth * (h - hz)
                val len = (20f + 70f * a.gl[i]) * (1f + depth) * 1.dp.toPx() / 2.6f * 2f
                val x = ((a.gx[i] * w + kotlin.math.sin(a.time * 0.25f + i) * 24f) % w + w) % w
                drawLine(Color(0xFFB4D2FF).copy(alpha = a.ga[i] * (0.6f + 0.4f * kotlin.math.sin(a.time * 0.8f + i * 2f))),
                    Offset(x, y), Offset(x + len, y), strokeWidth = 0.8.dp.toPx())
            }
            // raindrops on the pond
            for (i in 0 until a.drops) {
                val age = (a.time - a.dt0[i])
                if (age < 0f || age > 1.4f) continue
                val x01 = age / 1.4f
                val depth = 0.04f + a.dy[i] * 0.92f
                val y = hz + depth * (h - hz)
                val scale = 0.35f + depth * 1.5f
                val rr = (6f + 40f * x01) * scale * 1.dp.toPx()
                drawOval(
                    Color(0xFFC8E1FF).copy(alpha = (1f - x01) * 0.28f),
                    topLeft = Offset(a.dx[i] * w - rr, y - rr * 0.22f), size = Size(rr * 2, rr * 0.44f),
                    style = Stroke(width = 0.8.dp.toPx()),
                )
            }
            // every out-breath: rings spread over the water below the orb
            val rc = hz + (hz - c.y) * 0.12f
            for (st in a.ripple) {
                val age = a.time - st
                if (age < 0f || age > 6f) continue
                val x = age / 6f
                val rr = r * 0.6f + maxR * 2.6f * (1f - (1f - x) * (1f - x) * (1f - x))
                val al = (1f - x) * (1f - x) * 0.55f
                drawOval(
                    tint.copy(alpha = al * 0.5f), topLeft = Offset(c.x - rr, rc - rr * 0.16f), size = Size(rr * 2, rr * 0.32f),
                    style = Stroke(width = (5f - 3f * x).dp.toPx()),
                )
                drawOval(
                    Color.White.copy(alpha = al * 0.6f), topLeft = Offset(c.x - rr * 0.98f, rc + 2.dp.toPx() - rr * 0.157f),
                    size = Size(rr * 1.96f, rr * 0.314f), style = Stroke(width = 0.9.dp.toPx()),
                )
            }
            // light streaming in and out: short streaks along the direction of motion
            val streak = a.dirSmooth * maxR * 0.35f
            for (i in 0 until a.n) {
                val d = a.dist[i]
                val pr = r * 1.08f + d * maxR * 1.7f
                val fade = kotlin.math.sin(PI.toFloat() * d)
                val twinkle = 0.7f + 0.3f * kotlin.math.sin(a.time * 2.1f + a.tw[i])
                val alpha = (fade * twinkle * 0.85f).coerceIn(0f, 1f)
                if (alpha < 0.02f) continue
                val ca = cos(a.ang[i])
                val sa = kotlin.math.sin(a.ang[i])
                val pos = Offset(c.x + ca * pr, c.y + sa * pr)
                if (pos.y > hz - 6f) continue
                val ps = a.sz[i] * 1.3.dp.toPx()
                drawLine(
                    tint.copy(alpha = alpha * 0.45f), pos, Offset(pos.x - ca * streak * a.spd[i], pos.y - sa * streak * a.spd[i]),
                    strokeWidth = ps * 1.2f, cap = StrokeCap.Round, blendMode = BlendMode.Plus,
                )
                drawCircle(Color.White.copy(alpha = alpha), ps, pos, blendMode = BlendMode.Plus)
            }
            // halo of the orb
            drawCircle(
                Brush.radialGradient(listOf(tint.copy(alpha = 0.50f), tint.copy(alpha = 0.15f), Color.Transparent), c, r * 1.6f),
                r * 1.6f, c,
            )
            // the blossom: eight petals of light that open with the in-breath
            val petals = 8
            val pDist = r * (0.32f + 0.40f * open)
            val pRad = r * (0.55f + 0.14f * open)
            rotate(a.spin, c) {
                for (k in 0 until petals) {
                    val th = (k * 2.0 * PI / petals).toFloat()
                    val pc = Offset(c.x + cos(th) * pDist, c.y + kotlin.math.sin(th) * pDist)
                    val hue = if (k % 2 == 0) tint else Color(
                        (a.col[0] * 0.75f + 0.25f).coerceAtMost(1f), a.col[1] * 0.8f, a.col[2],
                    )
                    drawCircle(
                        Brush.radialGradient(listOf(hue.copy(alpha = 0.10f), hue.copy(alpha = 0.26f), hue.copy(alpha = 0.04f)), pc, pRad),
                        pRad, pc, blendMode = BlendMode.Plus,
                    )
                    drawCircle(hue.copy(alpha = 0.22f + 0.18f * open), pRad, pc, style = Stroke(width = 1.dp.toPx()), blendMode = BlendMode.Plus)
                }
            }
            // the orb, with a softly living outline
            blob.reset()
            val pts = 72
            for (k in 0..pts) {
                val th = (k * 2.0 * PI / pts).toFloat()
                val wob = 1f + 0.007f * kotlin.math.sin(2f * th + a.time * 0.6f) +
                    0.005f * kotlin.math.sin(3f * th - a.time * 0.9f) + 0.003f * kotlin.math.sin(5f * th + a.time * 0.45f)
                val x = c.x + cos(th) * r * wob
                val y = c.y + kotlin.math.sin(th) * r * wob
                if (k == 0) blob.moveTo(x, y) else blob.lineTo(x, y)
            }
            blob.close()
            drawPath(
                blob,
                Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = 0.92f),
                        tint.copy(alpha = 0.88f),
                        tint.copy(alpha = 0.6f).compositeOver(Color(0xFF0A1730)),
                    ),
                    center = Offset(c.x - r * 0.30f, c.y - r * 0.36f), radius = r * 1.5f,
                ),
            )
            rotate(a.time * 8f, c) {
                drawCircle(
                    Brush.sweepGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent, tint.copy(alpha = 0.25f), Color.Transparent),
                        c,
                    ),
                    r * 0.94f, c,
                )
            }
            val hl = Offset(c.x - r * 0.36f, c.y - r * 0.42f)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.6f), Color.Transparent), hl, r * 0.45f), r * 0.45f, hl)
            drawPath(blob, Color.White.copy(alpha = 0.4f), style = Stroke(width = 1.2.dp.toPx()))

            // one breath = one turn: each phase is an arc in its colour, a light travels along
            val ringR = maxR * 1.48f
            val sw = 3.dp.toPx()
            val tot = a.total()
            var start = -90f
            val gap = 4f
            for (s in 0..3) {
                val len = a.pattern[s]
                if (len <= 0f) continue
                val sweep = 360f * len / tot
                val pcol = phaseColors[s].let { Color(it[0], it[1], it[2]) }
                drawArc(
                    pcol.copy(alpha = if (s == a.stage) 0.30f else 0.14f), start + gap / 2, sweep - gap, false,
                    topLeft = Offset(c.x - ringR, c.y - ringR), size = Size(ringR * 2, ringR * 2),
                    style = Stroke(width = sw, cap = StrokeCap.Round),
                )
                if (s == a.stage) {
                    drawArc(
                        pcol.copy(alpha = 0.95f), start + gap / 2, (sweep - gap) * a.progress, false,
                        topLeft = Offset(c.x - ringR, c.y - ringR), size = Size(ringR * 2, ringR * 2),
                        style = Stroke(width = sw, cap = StrokeCap.Round),
                    )
                }
                start += sweep
            }
            val ang = Math.toRadians((-90.0 + 360.0 * a.cycle.coerceAtLeast(0.0) / tot))
            val tp = Offset(c.x + (cos(ang) * ringR).toFloat(), c.y + (kotlin.math.sin(ang) * ringR).toFloat())
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.6f), Color.Transparent), tp, sw * 5f), sw * 5f, tp)
            drawCircle(Color.White, sw * 0.95f, tp)

            // fireflies over the shore and the water: they glow brighter while you breathe in
            for (i in 0 until a.flies) {
                val x = a.fx[i] * w
                val y = hz - h * 0.05f + a.fy[i] * h * 0.16f
                val glow = (0.5f + 0.5f * kotlin.math.sin(a.time * (0.9f + i * 0.07f) + a.fph[i])).let { it * it }
                val al = glow * (0.35f + 0.45f * open)
                if (al < 0.03f) continue
                val fr = 9.dp.toPx()
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFE9F7A6).copy(alpha = al * 0.55f), Color.Transparent), Offset(x, y), fr),
                    fr, Offset(x, y), blendMode = BlendMode.Plus,
                )
                drawCircle(Color(0xFFF6FFD2).copy(alpha = al), 1.4.dp.toPx(), Offset(x, y), blendMode = BlendMode.Plus)
                if (y > hz) {
                    // its reflection
                    val ry2 = hz + (y - hz) * 1.9f + 6.dp.toPx()
                    if (ry2 < h) drawCircle(Color(0xFFE9F7A6).copy(alpha = al * 0.25f), 1.2.dp.toPx(), Offset(x, ry2), blendMode = BlendMode.Plus)
                }
            }
            // reeds in the foreground, swaying in a light breeze; the breath leans them a little
            val lean = a.dirSmooth * 0.5f
            for (i in 0 until a.reeds) {
                val bx = a.rx[i] * w
                val top = h * (1f - a.rh[i])
                val sway = (kotlin.math.sin(a.time * 0.55f + a.rp[i]) * 0.012f + lean * 0.02f) * h
                a.reed.reset()
                a.reed.moveTo(bx, h + 4f)
                a.reed.quadraticTo(bx + sway * 0.2f, (h + top) / 2f, bx + sway, top)
                drawPath(a.reed, Color(0xFF020409), style = Stroke(width = (1.6f + (i % 3) * 0.7f).dp.toPx(), cap = StrokeCap.Round))
                if (i % 4 == 0) {
                    // a cattail head on some of them
                    val hc = Offset(bx + sway, top + 7.dp.toPx())
                    drawOval(Color(0xFF03060D), topLeft = hc - Offset(2.2.dp.toPx(), 7.dp.toPx()), size = Size(4.4.dp.toPx(), 14.dp.toPx()))
                }
                drawPath(a.reed, tint.copy(alpha = 0.06f), style = Stroke(width = 0.6.dp.toPx()), blendMode = BlendMode.Plus)
            }
        }
        // session progress
        Column(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding().padding(top = 20.dp, start = 32.dp, end = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(player.breathPatternName, style = MaterialTheme.typography.titleMedium, color = Color(0xFFE3ECF7))
            Text(
                anim.pattern.filter { it > 0f }.joinToString(" · ") { "${it.roundToInt()}" } + " Sekunden",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFFAFC2D6),
            )
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.12f))) {
                Box(
                    Modifier.fillMaxWidth(done).height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(Brush.horizontalGradient(listOf(Rain.Calm.copy(alpha = 0.6f), Rain.Calm))),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "Atemzug ${breaths + 1}",
                    style = MaterialTheme.typography.bodySmall, color = Color(0xFFAFC2D6), modifier = Modifier.weight(1f),
                )
                Text("noch ${formatClock(player.breathRemainingMs)}", style = MaterialTheme.typography.bodySmall, color = Color(0xFFAFC2D6))
            }
        }
        // phase and seconds, at the orb's centre
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = maxHeight * 0.38f - 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedContent(
                    targetState = label,
                    transitionSpec = {
                        (fadeIn(tween(900)) + slideInVertically(tween(900, easing = FastOutSlowInEasing)) { it / 4 }) togetherWith
                            (fadeOut(tween(600)) + slideOutVertically(tween(600)) { -it / 4 })
                    },
                    label = "phase",
                ) { l ->
                    Text(
                        l, fontSize = 28.sp, fontWeight = FontWeight.Light, color = Color.White,
                        textAlign = TextAlign.Center, letterSpacing = 1.5.sp, style = orbText,
                    )
                }
                AnimatedContent(
                    targetState = countdown,
                    transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(350)) },
                    label = "count",
                ) { n ->
                    Text("$n", fontSize = 38.sp, fontWeight = FontWeight.ExtraLight, color = Color.White.copy(alpha = 0.95f), style = orbText)
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedContent(
                targetState = stage,
                transitionSpec = { fadeIn(tween(900)) togetherWith fadeOut(tween(600)) },
                label = "hint",
            ) { s ->
                Text(
                    when (s) {
                        0 -> "Langsam durch die Nase – der Bauch hebt sich."
                        1 -> if (anim.double) "Noch ein kurzer Atemzug obendrauf – die Lunge ganz füllen." else "Ganz ruhig halten, die Schultern sinken lassen."
                        2 -> if (anim.double) "Langer Seufzer durch den Mund – alles loslassen." else "Lang und weich ausatmen, wie durch einen Strohhalm."
                        else -> "Einfach da sein. Der Regen trägt dich."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC5D5E5),
                    textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            TextButton(onClick = { vm.stopBreathing() }) { Text("Beenden", color = Color.White) }
        }
    }
}
