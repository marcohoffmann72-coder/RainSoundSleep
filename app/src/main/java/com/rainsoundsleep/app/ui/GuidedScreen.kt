package com.rainsoundsleep.app.ui

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainsoundsleep.app.playback.PlayerState
import kotlinx.coroutines.delay
import kotlin.random.Random

/** One step of a guided exercise. */
data class GStep(val title: String, val text: String, val sec: Int, val tone: Tone = Tone.NEUTRAL) {
    enum class Tone { NEUTRAL, TENSE, RELEASE }
}

/** A guided exercise ("Übung") – the steps are built fresh on every start (cognitive shuffle is random). */
data class Guided(
    val id: String,
    val name: String,
    val subtitle: String,
    val minutes: Int,
    val evidence: String,
    /** Dark, nearly black screen for use in bed. */
    val dark: Boolean,
    val steps: () -> List<GStep>,
)

object GuidedLibrary {
    private val pmrGroups = listOf(
        "Hände & Unterarme" to "Balle beide Hände zu Fäusten.",
        "Oberarme" to "Winkle die Arme an und drücke die Ellbogen sanft nach unten.",
        "Gesicht" to "Kneife die Augen zusammen, rümpfe die Nase, presse die Lippen aufeinander.",
        "Nacken & Schultern" to "Zieh die Schultern hoch Richtung Ohren.",
        "Brust & Rücken" to "Atme ein und zieh die Schulterblätter nach hinten zusammen.",
        "Bauch" to "Spanne die Bauchmuskeln an, als würdest du dich auf einen Stups vorbereiten.",
        "Oberschenkel & Gesäß" to "Drück die Knie zusammen und spanne das Gesäß an.",
        "Waden & Füße" to "Zieh die Zehenspitzen Richtung Nase.",
    )

    private fun pmr(): List<GStep> = buildList {
        add(
            GStep(
                "Progressive Muskelentspannung",
                "Leg dich bequem hin. Du spannst gleich nacheinander Muskelgruppen kurz an – nur so fest, dass es nicht weh tut – " +
                    "und lässt dann ganz los. Verletzte Stellen lässt du einfach aus.",
                20,
            )
        )
        pmrGroups.forEach { (name, how) ->
            add(GStep("$name: anspannen", "$how\nHalten … und weiteratmen.", 7, GStep.Tone.TENSE))
            add(
                GStep(
                    "$name: loslassen",
                    "Lass schlagartig los. Spüre, wie die Spannung abfließt und die Muskeln weich und schwer werden.",
                    30, GStep.Tone.RELEASE,
                )
            )
        }
        add(
            GStep(
                "Nachspüren",
                "Spüre deinen ganzen Körper: schwer, warm, entspannt. Lass den Regen einfach weiterlaufen – du musst nichts mehr tun.",
                40, GStep.Tone.RELEASE,
            )
        )
    }

    private val grounding = listOf(
        GStep("5-4-3-2-1", "Diese Übung holt dich aus dem Gedankenkarussell zurück ins Hier und Jetzt. Atme einmal langsam aus.", 15),
        GStep("5 Dinge sehen", "Schau dich um und nenne still fünf Dinge, die du sehen kannst. Wie sehen sie genau aus?", 40),
        GStep("4 Dinge hören", "Nenne vier Geräusche. Der Regen ist eins davon – was hörst du noch?", 35),
        GStep("3 Dinge spüren", "Spüre drei Dinge: die Decke, den Boden unter den Füßen, die Luft an deiner Haut.", 30),
        GStep("2 Dinge riechen", "Was kannst du riechen? Wenn nichts: Erinnere dich an zwei Gerüche, die du magst.", 25),
        GStep("1 Ding schmecken", "Was schmeckst du gerade? Oder denk an deinen Lieblingsgeschmack.", 20),
        GStep("Gut gemacht", "Atme lang aus. Die Unruhe ist eine Welle – sie kommt und geht wieder.", 20, GStep.Tone.RELEASE),
    )

    /** Words to picture, by first letter (concrete, calm, easy to imagine). */
    private val pictures = mapOf(
        'A' to listOf("Apfel", "Anker", "Ameise", "Ahorn", "Allee", "Aquarium", "Adler", "Ast"),
        'B' to listOf("Banane", "Boot", "Birke", "Brücke", "Biene", "Buch", "Ballon", "Bach"),
        'E' to listOf("Eichhörnchen", "Elefant", "Erdbeere", "Eule", "Efeu", "Eimer", "Ente", "Eiche"),
        'F' to listOf("Feder", "Fahrrad", "Fuchs", "Fenster", "Flöte", "Farn", "Fisch", "Fackel"),
        'G' to listOf("Giraffe", "Gitarre", "Gans", "Garten", "Glocke", "Gras", "Gießkanne", "Gondel"),
        'H' to listOf("Hase", "Hängematte", "Himbeere", "Hut", "Hafen", "Heu", "Holz", "Hummel"),
        'K' to listOf("Kerze", "Katze", "Kirsche", "Kanu", "Kastanie", "Korb", "Kiesel", "Kleeblatt"),
        'L' to listOf("Laterne", "Löwe", "Leuchtturm", "Lavendel", "Leiter", "Libelle", "Linde", "Löffel"),
        'M' to listOf("Mond", "Muschel", "Möwe", "Mühle", "Mohn", "Marmelade", "Mantel", "Moos"),
        'N' to listOf("Nest", "Nashorn", "Nebel", "Nuss", "Nadel", "Narzisse", "Notenblatt", "Nachtfalter"),
        'O' to listOf("Orange", "Otter", "Ofen", "Olive", "Ozean", "Orgel", "Ohrensessel", "Oase"),
        'P' to listOf("Pinguin", "Pilz", "Palme", "Pinsel", "Pferd", "Pflaume", "Pfau", "Picknick"),
        'R' to listOf("Rose", "Rabe", "Radio", "Regenschirm", "Rentier", "Ruderboot", "Rinde", "Rucksack"),
        'S' to listOf("Sonnenblume", "Segelboot", "Schnecke", "Sand", "Stern", "Schaukel", "Seerose", "Schwan"),
        'T' to listOf("Tanne", "Teekanne", "Tulpe", "Taube", "Teppich", "Trompete", "Turm", "Tomate"),
        'W' to listOf("Wolke", "Wal", "Walnuss", "Weide", "Windmühle", "Waldweg", "Würfel", "Wasserfall"),
    )
    private val seeds = listOf("REGEN", "WOLKE", "STERN", "HAFEN", "TANNE", "BLATT", "MOOS", "LAMPE", "GARTEN", "FEDER", "KERZE", "BOOT")

    private fun shuffle(): List<GStep> {
        val word = seeds.random()
        val used = HashSet<String>()
        return buildList {
            add(
                GStep(
                    "Kognitives Mischen",
                    "Dein Wort ist „$word“. Zu jedem Buchstaben erscheinen Begriffe. Stell dir jeden ein paar Sekunden als Bild vor – " +
                        "ganz ohne Geschichte. Die zufälligen Bilder bringen das Gedankenkreisen zur Ruhe.",
                    20,
                )
            )
            word.forEach { ch ->
                val pool = pictures[ch] ?: return@forEach
                pool.filterNot { it in used }.shuffled(Random).take(5).forEach { w ->
                    used += w
                    add(GStep("$ch  ·  $w", "Stell dir „$w“ vor. Farbe, Form, vielleicht ein Geräusch.", 12, GStep.Tone.RELEASE))
                }
            }
            add(GStep("Weiter so", "Mach gern im Kopf weiter: neues Wort, neue Bilder – bis der Schlaf kommt.", 30, GStep.Tone.RELEASE))
        }
    }

    val all = listOf(
        Guided(
            "pmr", "Muskelentspannung", "Progressive Muskelentspannung, Kurzform · 6 min", 6,
            "Entspannungsverfahren wie die PMR werden in der Leitlinie der American Academy of Sleep Medicine " +
                "(Edinger et al., 2021) zur Behandlung von Schlafstörungen empfohlen und senken auch Angst und Anspannung.",
            dark = false, steps = ::pmr,
        ),
        Guided(
            "shuffle", "Kognitives Mischen", "Zufällige Bilder statt Grübeln · 5–6 min", 6,
            "Die Methode stammt vom Kognitionsforscher Luc Beaudoin (Simon Fraser University). Erste Studien zeigen weniger " +
                "Grübeln vor dem Einschlafen; die Forschung dazu ist noch jung.",
            dark = true, steps = ::shuffle,
        ),
        Guided(
            "grounding", "5-4-3-2-1 Erdung", "Bei Unruhe und Angst · 3 min", 3,
            "Eine bewährte Achtsamkeits- und Erdungstechnik aus der Angst- und Traumatherapie: Die Sinne lenken die " +
                "Aufmerksamkeit weg von bedrohlichen Gedanken.",
            dark = false, steps = { grounding },
        ),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
}

private fun buzz(context: Context, ms: Long) {
    try {
        val v = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        v?.vibrate(VibrationEffect.createOneShot(ms, 60))
    } catch (_: Exception) {
    }
}

@Composable
fun GuidedScreen(g: Guided, player: PlayerState, haptics: Boolean, vm: MainViewModel, onSleepMode: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val steps = remember(g.id) { g.steps() }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var leftMs by rememberSaveable { mutableLongStateOf(steps.first().sec * 1000L) }
    val done = index >= steps.size

    LaunchedEffect(index, paused) {
        if (done || paused) return@LaunchedEffect
        if (haptics) buzz(context, if (steps[index].tone == GStep.Tone.TENSE) 60 else 25)
        var last = SystemClock.elapsedRealtime()
        while (leftMs > 0) {
            delay(100)
            val now = SystemClock.elapsedRealtime()
            leftMs -= now - last
            last = now
        }
        index++
        if (index < steps.size) leftMs = steps[index].sec * 1000L
    }

    val total = remember(steps) { steps.sumOf { it.sec } }
    val elapsedTotal = steps.take(index.coerceAtMost(steps.size)).sumOf { it.sec } +
        if (done) 0 else (steps[index].sec - (leftMs / 1000).toInt())
    val bg = if (g.dark) Brush.verticalGradient(listOf(Color(0xFF020306), Color(0xFF05080F)))
    else Brush.verticalGradient(listOf(Color(0xFF071021), Color(0xFF0B1A2E), Color(0xFF0A1424)))
    val textColor = if (g.dark) Color(0xFF7D879A) else Rain.Text

    Box(Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(g.name, color = Rain.TextDim, modifier = Modifier.weight(1f).padding(start = 12.dp))
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Beenden", tint = Rain.TextDim) }
        }
        if (done) {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Gut gemacht.", fontSize = 30.sp, color = textColor, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(10.dp))
                Text(
                    "Bleib einfach liegen und lass den Regen weiterlaufen. Schlaf kommt von allein, wenn man ihn nicht sucht.",
                    color = Rain.TextDim, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = onSleepMode) { Text("Schlafmodus") }
                TextButton(onClick = { index = 0; leftMs = steps.first().sec * 1000L; paused = false }) { Text("Noch einmal") }
                TextButton(onClick = onClose) { Text("Zurück") }
            }
        } else {
        val step = steps[index]
        val ringColor = when (step.tone) {
            GStep.Tone.TENSE -> Color(0xFFFFB86B)
            GStep.Tone.RELEASE -> Rain.Calm
            GStep.Tone.NEUTRAL -> Rain.DropSoft
        }.copy(alpha = if (g.dark) 0.55f else 1f)
        val p by animateFloatAsState(1f - leftMs.toFloat() / (step.sec * 1000f), tween(150), label = "p")
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 28.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val sw = 6.dp.toPx()
                    val r = Size(size.width - sw, size.height - sw)
                    drawArc(Color.White.copy(alpha = 0.06f), 0f, 360f, false, Offset(sw / 2, sw / 2), r, style = Stroke(sw))
                    drawArc(ringColor, -90f, 360f * p, false, Offset(sw / 2, sw / 2), r, style = Stroke(sw, cap = StrokeCap.Round))
                }
                Text("${(leftMs + 999) / 1000}", fontSize = 44.sp, color = textColor, fontWeight = FontWeight.Light)
            }
            Spacer(Modifier.height(28.dp))
            AnimatedContent(step, transitionSpec = { fadeIn(tween(600)) togetherWith fadeOut(tween(400)) }, label = "step") { s ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s.title, fontSize = 26.sp, color = textColor, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(12.dp))
                    Text(s.text, color = if (g.dark) Color(0xFF59627A) else Rain.TextDim, textAlign = TextAlign.Center, fontSize = 17.sp, lineHeight = 25.sp)
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp, start = 28.dp, end = 28.dp)) {
            LinearProgressIndicator(
                progress = { (elapsedTotal.toFloat() / total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = ringColor, trackColor = Color.White.copy(alpha = 0.08f),
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                val c = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color(0xFF141C2B), contentColor = Color(0xFF8A9AB8))
                FilledTonalIconButton(onClick = { vm.toggle() }, colors = c, modifier = Modifier.size(54.dp)) {
                    Icon(Icons.Rounded.WaterDrop, if (player.isPlaying) "Regen pausieren" else "Regen dazu", tint = if (player.isPlaying) Rain.DropSoft else Color(0xFF55607A))
                }
                FilledTonalIconButton(onClick = { paused = !paused }, colors = c, modifier = Modifier.size(66.dp)) {
                    Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (paused) "Weiter" else "Pause")
                }
                FilledTonalIconButton(
                    onClick = {
                        index++
                        if (index < steps.size) leftMs = steps[index].sec * 1000L
                    },
                    colors = c, modifier = Modifier.size(54.dp),
                ) { Icon(Icons.Rounded.SkipNext, "Weiter zum nächsten Schritt") }
            }
        }
        }
    }
}

/**
 * "Kann nicht schlafen?" – what to do when lying awake, following stimulus control (Bootzin)
 * and paradoxical intention, with quick ways into the calming exercises.
 */
@Composable
fun NightHelpScreen(onGuided: (String) -> Unit, onBreath: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val dimText = Color(0xFF6E7890)
    Box(Modifier.fillMaxSize().background(Color(0xFF030509)).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Wach im Bett?", fontSize = 28.sp, color = Color(0xFF9AA6BE), modifier = Modifier.weight(1f), fontWeight = FontWeight.Light)
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Schließen", tint = dimText) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Das ist normal und kein Grund zur Sorge. Ein paar Dinge, die nachweislich helfen:",
                color = dimText,
            )
            Spacer(Modifier.height(16.dp))
            listOf(
                "Nicht auf die Uhr schauen" to "Rechnen („nur noch 5 Stunden“) macht wach. Dreh den Wecker weg.",
                "Nach etwa 20 Minuten: kurz aufstehen" to "Geh in einen anderen Raum, mach etwas Ruhiges bei gedämpftem Licht " +
                    "(lesen, Tee ohne Koffein) und komm erst zurück, wenn du müde wirst. So lernt dein Körper wieder: Bett = Schlafen.",
                "Nicht versuchen zu schlafen" to "Schlaf lässt sich nicht erzwingen. Sag dir lieber: „Ich ruhe mich einfach aus und " +
                    "bleibe ein wenig wach.“ Ausgerechnet das nimmt den Druck – Fachleute nennen es paradoxe Intention.",
                "Auch Ruhen erholt" to "Ruhig liegen mit geschlossenen Augen entspannt Körper und Kreislauf, selbst ohne Schlaf.",
            ).forEach { (t, d) ->
                Text(t, color = Color(0xFFA8B3C9), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text(d, color = dimText, modifier = Modifier.padding(bottom = 14.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text("Oder gleich hier:", color = Color(0xFFA8B3C9), fontSize = 17.sp)
            Spacer(Modifier.height(10.dp))
            val border = BorderStroke(1.dp, Color(0xFF1E2738))
            listOf(
                Triple("Kognitives Mischen", "Gegen Grübeln – zufällige Bilder", "shuffle"),
                Triple("Muskelentspannung", "Körper loslassen, 6 min", "pmr"),
                Triple("5-4-3-2-1 Erdung", "Bei Unruhe oder Herzklopfen", "grounding"),
            ).forEach { (name, sub, id) ->
                Surface(onClick = { onGuided(id) }, color = Color(0xFF0A0F18), border = border, shape = CardShape, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(name, color = Color(0xFFA8B3C9), fontSize = 17.sp)
                        Text(sub, color = dimText)
                    }
                }
            }
            OutlinedButton(onClick = onBreath, border = border, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text("4-7-8-Atmung mit Regen", color = Color(0xFFA8B3C9))
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "Wenn du über Wochen mindestens drei Nächte pro Woche schlecht schläfst und tagsüber darunter leidest, sprich mit " +
                    "deiner Hausärztin oder deinem Hausarzt. Die wirksamste Behandlung ist die kognitive Verhaltenstherapie bei " +
                    "Schlafstörungen (KVT-I) – auch als Online-Programm auf Rezept (DiGA).",
                color = Color(0xFF4E576B), fontSize = 13.sp,
            )
            Spacer(Modifier.width(1.dp))
        }
    }
}
