package com.rainsoundsleep.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.rainsoundsleep.app.data.DiaryEntry
import com.rainsoundsleep.app.data.DiaryInsights
import com.rainsoundsleep.app.data.DiarySummary
import com.rainsoundsleep.app.data.DiaryTag
import com.rainsoundsleep.app.data.SleepWindow
import com.rainsoundsleep.app.data.clockRel
import com.rainsoundsleep.app.data.durationText
import com.rainsoundsleep.app.export.DiaryPdf
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val faces = listOf("😣", "🙁", "😐", "🙂", "😴")

private fun effColor(e: Float) = when {
    e >= 0.85f -> Rain.Calm
    e >= 0.75f -> Rain.Bolt
    else -> Color(0xFFFF9C9C)
}

private val diaryFacts = listOf(
    Fact(
        "Warum ein Schlaftagebuch?",
        "Das Schlaftagebuch ist das wichtigste Werkzeug in Schlafmedizin und Schlaftherapie. Schon das Aufschreiben verändert " +
            "den Blick: Viele merken, dass sie mehr schlafen als gefühlt. Die Fragen folgen dem international abgestimmten " +
            "„Consensus Sleep Diary“. Das PDF kannst du zum Arzt mitnehmen.",
        "Carney et al., SLEEP 2012",
    ),
    Fact(
        "Schlafeffizienz",
        "Der Anteil der Zeit im Bett, in der du wirklich schläfst. Ab etwa 85 % gilt sie als gut. Liegt sie darunter, " +
            "hilft paradoxerweise oft weniger Zeit im Bett: Der Schlaf wird dichter und tiefer – das Prinzip der Schlafrestriktion.",
        "Spielman et al., SLEEP 1987 · Europäische Insomnie-Leitlinie 2023",
    ),
    Fact(
        "Regelmäßigkeit zählt",
        "Wie gleichmäßig du schläfst, sagt viel über die Gesundheit – in einer großen Studie mit über 60.000 Menschen sogar " +
            "mehr als die reine Schlafdauer. Am wichtigsten: jeden Tag zur ähnlichen Zeit aufstehen.",
        "Windred et al., SLEEP 2024",
    ),
    Fact(
        "Drei gute Dinge",
        "Wer abends an Dinge denkt, für die er dankbar ist, hat vor dem Einschlafen weniger negative Gedanken und schläft " +
            "besser und länger.",
        "Wood et al., J. Psychosom. Res. 2009",
    ),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiaryScreen(entries: List<DiaryEntry>, nextAlarmRel: Int?, vm: MainViewModel, onBack: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var exportOpen by rememberSaveable { mutableStateOf(false) }
    var range by rememberSaveable { mutableIntStateOf(14) }
    editing?.let { night ->
        DiaryEditor(vm.diaryDraft(night), exists = entries.any { it.night == night }, vm, onDone = { editing = null }, onNight = { editing = it })
        return
    }
    BackHandler(onBack = onBack)

    val today = DiaryEntry.defaultNight()
    val inRange = entries.filter { today - it.night in 0 until range }
    val summary = DiarySummary.of(inRange)
    val window = SleepWindow.recommend(entries, today, nextAlarmRel)
    val pad = Modifier.padding(horizontal = 20.dp)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(200.dp)) {
                SceneArt("night", Modifier.matchParentSize())
                Column(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White) }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { exportOpen = true }, enabled = entries.isNotEmpty()) {
                            Icon(Icons.Rounded.IosShare, "Als PDF exportieren", tint = if (entries.isNotEmpty()) Color.White else Rain.TextDim)
                        }
                    }
                    Text("Schlaftagebuch", style = MaterialTheme.typography.displaySmall, color = Color.White, modifier = Modifier.padding(start = 12.dp))
                    Text(
                        "1 Minute am Morgen – für Muster, Fortschritt und das Gespräch mit dem Arzt.",
                        style = MaterialTheme.typography.bodyLarge, color = Color(0xFFD5E2F0), modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
        if (entries.none { it.night == today }) {
            item {
                Surface(
                    onClick = { editing = today }, shape = CardShape, color = Color(0xFF16243F),
                    border = BorderStroke(1.dp, Rain.Drop.copy(alpha = 0.45f)), modifier = pad.padding(top = 12.dp),
                ) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.EditNote, null, tint = Rain.DropSoft, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Letzte Nacht eintragen", style = MaterialTheme.typography.titleMedium)
                            Text(DiaryInsights.nightLabel(today), style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                        }
                        Text("Los", color = Rain.DropSoft, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        if (entries.isEmpty()) {
            item {
                Text(
                    "Trag ein paar Nächte ein – nach 5 Nächten berechnet die App dein persönliches Schlaffenster, und mit der " +
                        "Zeit zeigt sie, was deinen Schlaf beeinflusst.",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim, modifier = pad.padding(top = 14.dp),
                )
            }
        } else {
            item {
                Row(pad.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 14, 30, 90).forEach { d ->
                        FilterChip(selected = range == d, onClick = { range = d }, label = { Text("$d Tage") }, colors = chipColors())
                    }
                }
            }
            item { SummaryCard(summary, pad) }
            item { SleepBars(entries.filter { today - it.night in 0 until minOf(range, 21) }, pad) }
        }
        item { SectionTitle("Dein Schlaffenster", pad) }
        item { WindowCard(window, entries.size, vm, pad) }
        val effects = DiaryInsights.tagEffects(entries.filter { today - it.night < 90 })
        val rain = DiaryInsights.rainEffect(entries.filter { today - it.night < 90 })
        if (effects.isNotEmpty() || rain != null) {
            item { SectionTitle("Was deinen Schlaf beeinflusst", pad) }
            item { InsightCard(effects, rain, pad) }
        }
        if (entries.isNotEmpty()) {
            item {
                Row(pad.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Nächte", Modifier.weight(1f))
                    TextButton(onClick = { editing = (entries.minOf { it.night } - 1).coerceAtLeast(today - 60) }) { Text("Frühere Nacht") }
                }
            }
            items(entries.sortedByDescending { it.night }.take(120), key = { it.night }) { e ->
                EntryRow(e, pad) { editing = e.night }
            }
        }
        item { SectionTitle("Hintergrund", pad) }
        items(diaryFacts) { FactCard(it, pad) }
    }

    if (exportOpen) ExportSheet(entries, vm, onDismiss = { exportOpen = false })
}

@Composable
private fun SummaryCard(s: DiarySummary?, modifier: Modifier) {
    Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line), modifier = modifier.padding(top = 10.dp)) {
        if (s == null) {
            Text("Keine Einträge in diesem Zeitraum.", color = Rain.TextDim, modifier = Modifier.padding(18.dp))
        } else Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("Ø Schlaf", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    Text(durationText(s.tst), fontSize = 34.sp, fontWeight = FontWeight.Light)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Schlafeffizienz", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    Text("${(s.efficiency * 100).roundToInt()} %", fontSize = 34.sp, fontWeight = FontWeight.Light, color = effColor(s.efficiency))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                Mini("Im Bett", durationText(s.tib), Modifier.weight(1f))
                Mini("Einschlafen", "${s.sol} min", Modifier.weight(1f))
                Mini("Wach nachts", "${s.waso} min", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Mini("Qualität", s.quality?.let { faces[(it.roundToInt() - 1).coerceIn(0, 4)] + " %.1f".format(it) } ?: "–", Modifier.weight(1f))
                Mini("Aufstehen", "± ${s.wakeSd} min", Modifier.weight(1f))
                Mini("Nächte", "${s.count}", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    s.count < 3 -> "Noch wenige Nächte – die Werte werden mit jedem Eintrag aussagekräftiger."
                    s.efficiency < 0.85f && s.sol > 30 ->
                        "Du liegst oft lange wach, bevor du einschläfst. Das Schlaffenster unten und „Wach im Bett?“ können helfen."
                    s.efficiency < 0.85f -> "Deine Zeit im Bett ist deutlich länger als dein Schlaf. Ein engeres Schlaffenster kann den Schlaf vertiefen."
                    s.wakeSd > 60 -> "Deine Aufstehzeit schwankt stark. Ein fester Wecker – auch am Wochenende – stabilisiert die innere Uhr."
                    else -> "Gute Effizienz – dein Schlaf nutzt die Zeit im Bett gut."
                },
                style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
            )
        }
    }
}

@Composable
private fun Mini(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim, fontSize = 12.sp)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

/** One bar per night on a 20:00–12:00 axis: light = in bed, strong = asleep. */
@Composable
private fun SleepBars(nights: List<DiaryEntry>, modifier: Modifier) {
    if (nights.isEmpty()) return
    val sorted = nights.sortedBy { it.night }
    val start = 20 * 60
    val end = 36 * 60
    Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line), modifier = modifier.padding(top = 10.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 44.dp)) {
                listOf("20 Uhr", "0", "4", "8").forEach { h ->
                    Text(h, fontSize = 10.sp, color = Rain.TextDim, modifier = Modifier.weight(1f))
                }
            }
            sorted.forEach { e ->
                Row(Modifier.fillMaxWidth().height(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(DiaryInsights.nightLabel(e.night).take(9), fontSize = 10.sp, color = Rain.TextDim, modifier = Modifier.width(44.dp), maxLines = 1)
                    Canvas(Modifier.weight(1f).height(10.dp)) {
                        fun x(rel: Int) = size.width * ((rel - start).toFloat() / (end - start)).coerceIn(0f, 1f)
                        for (q in 1..3) drawLine(Color.White.copy(alpha = 0.05f), Offset(size.width * q / 4f, -4f), Offset(size.width * q / 4f, size.height + 4f))
                        val r = CornerRadius(size.height / 2)
                        drawRoundRect(Rain.Drop.copy(alpha = 0.25f), Offset(x(e.bedMin), 0f), Size(x(e.outOfBedMin) - x(e.bedMin), size.height), r)
                        val s0 = x(e.lightsOutMin + e.solMin)
                        drawRoundRect(effColor(e.efficiency), Offset(s0, 0f), Size((x(e.finalWakeMin) - s0).coerceAtLeast(1f), size.height), r)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("hell: im Bett · farbig: geschlafen (grün = gute Effizienz)", fontSize = 11.sp, color = Rain.TextDim)
        }
    }
}

@Composable
private fun WindowCard(w: SleepWindow?, count: Int, vm: MainViewModel, modifier: Modifier) {
    var info by remember { mutableStateOf(false) }
    Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Calm.copy(alpha = 0.35f)), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            if (w == null) {
                Text("Noch ${(SleepWindow.NEEDED - count).coerceAtLeast(1)} Nächte bis zur Auswertung", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Das Schlaffenster ist ein Baustein der kognitiven Verhaltenstherapie bei Schlafstörungen (KVT-I), der " +
                        "wirksamsten Behandlung von Ein- und Durchschlafproblemen. Es braucht mindestens 5 Nächte der letzten zwei Wochen.",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
            } else {
                Text("${clockRel(w.bedRel)} – ${clockRel(w.wakeRel)}", fontSize = 36.sp, fontWeight = FontWeight.Light, color = Rain.Calm)
                Text(
                    "${durationText(w.tibMin)} im Bett · Effizienz zuletzt ${(w.efficiency * 100).roundToInt()} % (${w.nights} Nächte)",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    when (w.action) {
                        SleepWindow.Action.SHORTEN -> "Du liegst länger wach im Bett, als du schläfst. Geh für eine Woche erst um " +
                            "${clockRel(w.bedRel)} ins Bett und steh jeden Tag um ${clockRel(w.wakeRel)} auf – auch am Wochenende. " +
                            "Die ersten Tage machen müde, danach wird der Schlaf meist tiefer und ruhiger."
                        SleepWindow.Action.KEEP -> "Bleib eine weitere Woche bei diesem Fenster. Feste Zeiten sind jetzt das Wichtigste."
                        SleepWindow.Action.EXTEND -> "Sehr gut – dein Schlaf ist dicht. Du darfst das Fenster um 15 Minuten verlängern."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.applySleepWindow(w) }) { Text("Wecker & Erinnerung stellen") }
                }
            }
            TextButton(onClick = { info = !info }) { Text(if (info) "Weniger" else "Wichtig: Wann nicht?") }
            if (info) {
                Text(
                    "Nicht ohne ärztliche Begleitung bei: bipolarer Störung, Epilepsie, Schlafapnoe, Schwangerschaft oder wenn du " +
                        "beruflich fährst oder Maschinen bedienst – die Müdigkeit der ersten Tage kann gefährlich sein. Die App geht nie " +
                        "unter 6 Stunden im Bett. Bei anhaltenden Schlafproblemen (über 3 Monate, 3 Nächte pro Woche) hilft eine KVT-I, " +
                        "in Deutschland auch als App auf Rezept (DiGA).",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
            }
        }
    }
}

@Composable
private fun InsightCard(effects: List<com.rainsoundsleep.app.data.TagEffect>, rain: Pair<DiarySummary, DiarySummary>?, modifier: Modifier) {
    Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            rain?.let { (r, n) ->
                Text("Mit Regen vs. ohne", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Einschlafen ${r.sol} vs. ${n.sol} min · Schlaf ${durationText(r.tst)} vs. ${durationText(n.tst)}" +
                        (if (r.quality != null && n.quality != null) " · Qualität %.1f vs. %.1f".format(r.quality, n.quality) else ""),
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
                Spacer(Modifier.height(10.dp))
            }
            effects.take(4).forEach { e ->
                val parts = buildList {
                    e.qualityDiff?.takeIf { abs(it) >= 0.4f }?.let { add((if (it < 0) "Qualität −" else "Qualität +") + "%.1f".format(abs(it))) }
                    if (abs(e.solDiff) >= 10) add("Einschlafen ${if (e.solDiff > 0) "+" else "−"}${abs(e.solDiff)} min")
                    if (abs(e.tstDiff) >= 30) add("Schlaf ${if (e.tstDiff > 0) "+" else "−"}${durationText(abs(e.tstDiff))}")
                }
                Text(e.tag.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    parts.joinToString(" · ") + " (${e.with} Nächte mit, ${e.without} ohne)",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim, modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Text(
                "Einfacher Vergleich deiner Nächte – Zusammenhänge, keine Beweise.",
                style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim, fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun EntryRow(e: DiaryEntry, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = Rain.Card, modifier = modifier.padding(bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (e.quality > 0) faces[e.quality - 1] else "·", fontSize = 26.sp, modifier = Modifier.width(40.dp))
            Column(Modifier.weight(1f)) {
                Text(DiaryInsights.nightLabel(e.night), style = MaterialTheme.typography.titleMedium)
                val tags = DiaryTag.entries.filter { e.has(it) }.joinToString(" · ") { it.short }
                Text(
                    "${clockRel(e.lightsOutMin)}–${clockRel(e.finalWakeMin)}" + if (tags.isNotEmpty()) " · $tags" else "",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(durationText(e.tstMin), style = MaterialTheme.typography.titleMedium)
                Text("${(e.efficiency * 100).roundToInt()} %", color = effColor(e.efficiency), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ------------------------------------------------------------------ export

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ExportSheet(entries: List<DiaryEntry>, vm: MainViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var days by rememberSaveable { mutableIntStateOf(28) }
    var busy by remember { mutableStateOf(false) }
    val today = DiaryEntry.defaultNight()
    val chosen = if (days == 0) entries else entries.filter { today - it.night in 0 until days }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val ok = vm.writeDiaryPdf(uri, chosen)
            busy = false
            Toast.makeText(context, if (ok) "PDF gespeichert" else "Speichern fehlgeschlagen", Toast.LENGTH_SHORT).show()
            if (ok) onDismiss()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Rain.Deep) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text("Als PDF exportieren", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Mit Zusammenfassung, Schlafbalken, allen Einträgen und Notizen – ideal für Arzt oder Schlaftherapie.",
                style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
            )
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(14 to "2 Wochen", 28 to "4 Wochen", 90 to "3 Monate", 0 to "Alles").forEach { (d, n) ->
                    FilterChip(selected = days == d, onClick = { days = d }, label = { Text(n) }, colors = chipColors())
                }
            }
            Text("${chosen.size} Nächte", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(16.dp))
            Button(
                enabled = chosen.isNotEmpty() && !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        val intent = vm.diaryShareIntent(chosen)
                        busy = false
                        if (intent != null) {
                            try {
                                context.startActivity(intent); onDismiss()
                            } catch (_: Exception) {
                                Toast.makeText(context, "Keine App zum Teilen gefunden", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "PDF konnte nicht erstellt werden", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Icon(Icons.Rounded.IosShare, null); Spacer(Modifier.width(8.dp)); Text(if (busy) "Wird erstellt …" else "Teilen (E-Mail, Messenger, Drucken …)") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                enabled = chosen.isNotEmpty() && !busy,
                onClick = { save.launch(DiaryPdf.fileName()) },
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Icon(Icons.Rounded.SaveAlt, null); Spacer(Modifier.width(8.dp)); Text("Als Datei speichern") }
        }
    }
}

// ------------------------------------------------------------------ editor

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiaryEditor(initial: DiaryEntry, exists: Boolean, vm: MainViewModel, onDone: () -> Unit, onNight: (Long) -> Unit) {
    BackHandler(onBack = onDone)
    var e by remember(initial.night) { mutableStateOf(initial) }
    var confirmDelete by remember { mutableStateOf(false) }
    val today = DiaryEntry.defaultNight()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
            Text("Nacht", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = { onNight(e.night - 1) }, enabled = today - e.night < 365) { Icon(Icons.Rounded.ChevronLeft, "Nacht davor") }
            IconButton(onClick = { onNight(e.night + 1) }, enabled = e.night < today) { Icon(Icons.Rounded.ChevronRight, "Nacht danach") }
        }
        Text(DiaryInsights.nightLabel(e.night), style = MaterialTheme.typography.titleLarge, color = Rain.DropSoft, modifier = Modifier.padding(start = 12.dp))
        if (e.mix.isNotBlank()) {
            Text("Mit Regen: ${e.mix}", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim, modifier = Modifier.padding(start = 12.dp))
        }

        // live result
        Surface(shape = CardShape, color = Rain.Card, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Geschlafen", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    Text(durationText(e.tstMin), fontSize = 28.sp, fontWeight = FontWeight.Light)
                }
                Column(Modifier.weight(1f)) {
                    Text("Im Bett", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    Text(durationText(e.tibMin), fontSize = 28.sp, fontWeight = FontWeight.Light)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Effizienz", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    Text("${(e.efficiency * 100).roundToInt()} %", fontSize = 28.sp, fontWeight = FontWeight.Light, color = effColor(e.efficiency))
                }
            }
        }
        val problem = when {
            e.lightsOutMin < e.bedMin -> "„Licht aus“ liegt vor „Ins Bett“."
            e.finalWakeMin < e.lightsOutMin + e.solMin -> "Das Aufwachen liegt vor dem Einschlafen – bitte die Zeiten prüfen."
            e.outOfBedMin < e.finalWakeMin -> "„Aufgestanden“ liegt vor „Aufgewacht“."
            e.tibMin > 16 * 60 -> "Über 16 Stunden im Bett – stimmen die Zeiten?"
            else -> null
        }
        problem?.let { Text(it, color = Rain.Bolt, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp)) }

        DSection("Abend")
        TimeRow("Ins Bett gegangen", e.bedMin) { e = e.copy(bedMin = it) }
        TimeRow("Licht aus, schlafen versucht", e.lightsOutMin) { e = e.copy(lightsOutMin = it) }
        Text("Anspannung beim Zubettgehen", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
        ScaleRow(e.tension, listOf("ruhig", "", "mittel", "", "sehr")) { e = e.copy(tension = it) }

        DSection("Nacht")
        MinutesRow("Bis zum Einschlafen", e.solMin, 0, 180) { e = e.copy(solMin = it) }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Aufgewacht", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { e = e.copy(wakeCount = (e.wakeCount - 1).coerceAtLeast(0), wasoMin = if (e.wakeCount <= 1) 0 else e.wasoMin) }) {
                Icon(Icons.Rounded.Remove, "Weniger")
            }
            Text("${e.wakeCount}×", style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { e = e.copy(wakeCount = (e.wakeCount + 1).coerceAtMost(20)) }) { Icon(Icons.Rounded.Add, "Mehr") }
        }
        if (e.wakeCount > 0) MinutesRow("Insgesamt wach", e.wasoMin, 0, 240) { e = e.copy(wasoMin = it) }

        DSection("Morgen")
        TimeRow("Endgültig aufgewacht", e.finalWakeMin) { e = e.copy(finalWakeMin = it) }
        TimeRow("Aufgestanden", e.outOfBedMin) { e = e.copy(outOfBedMin = it) }
        Text("Wie war der Schlaf?", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
        FaceRow(e.quality) { e = e.copy(quality = it) }
        Text("Wie erholt fühlst du dich?", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
        ScaleRow(e.rested, listOf("gar nicht", "", "etwas", "", "sehr")) { e = e.copy(rested = it) }

        DSection("Der Tag davor")
        Text("Nickerchen", style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 10, 20, 30, 60, 90).forEach { m ->
                FilterChip(selected = e.napMin == m, onClick = { e = e.copy(napMin = m) }, label = { Text(if (m == 0) "Keins" else "$m min") }, colors = chipColors())
            }
        }
        Text("Was war los?", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DiaryTag.entries.forEach { t ->
                FilterChip(selected = e.has(t), onClick = { e = e.copy(tags = e.tags xor t.bit) }, label = { Text(t.label) }, colors = chipColors())
            }
        }

        DSection("Drei gute Dinge")
        OutlinedTextField(
            value = e.gratitude, onValueChange = { e = e.copy(gratitude = it.take(400)) }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Was war gestern schön, gelungen oder freundlich?") }, minLines = 2,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Rain.Line),
        )
        DSection("Notiz")
        OutlinedTextField(
            value = e.note, onValueChange = { e = e.copy(note = it.take(600)) }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Träume, Gedanken, Besonderheiten …") }, minLines = 2,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Rain.Line),
        )

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { vm.saveDiary(sanitize(e)); onDone() },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Speichern") }
        if (exists) {
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Eintrag löschen", color = Color(0xFFFF9C9C))
            }
        }
        Spacer(Modifier.height(40.dp))
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eintrag löschen?") },
            text = { Text(DiaryInsights.nightLabel(e.night)) },
            confirmButton = { TextButton(onClick = { vm.deleteDiary(e.night); confirmDelete = false; onDone() }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

/** Puts the times into a possible order before saving. */
private fun sanitize(e: DiaryEntry): DiaryEntry {
    val lights = maxOf(e.lightsOutMin, e.bedMin)
    val wake = maxOf(e.finalWakeMin, lights + e.solMin)
    val out = maxOf(e.outOfBedMin, wake)
    val waso = if (e.wakeCount == 0) 0 else e.wasoMin.coerceAtMost((wake - lights - e.solMin).coerceAtLeast(0))
    return e.copy(lightsOutMin = lights, finalWakeMin = wake, outOfBedMin = out, wasoMin = waso)
}

@Composable
private fun DSection(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = Rain.TextDim, modifier = Modifier.padding(top = 24.dp, bottom = 4.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeRow(label: String, rel: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = true }.padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            clockRel(rel), fontSize = 22.sp, color = Rain.DropSoft,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Rain.Drop.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
    if (open) {
        val m = ((rel % 1440) + 1440) % 1440
        val state = rememberTimePickerState(m / 60, m % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.padding(horizontal = 12.dp),
            containerColor = Rain.Deep,
            title = { Text(label) },
            text = {
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = Rain.Card, selectorColor = Rain.Drop,
                        clockDialSelectedContentColor = Color(0xFF04122B), clockDialUnselectedContentColor = Rain.Text,
                        timeSelectorUnselectedContainerColor = Rain.Card, timeSelectorUnselectedContentColor = Rain.Text,
                        timeSelectorSelectedContentColor = Rain.DropSoft,
                    ),
                )
            },
            confirmButton = { TextButton(onClick = { onChange(DiaryEntry.relMin(state.hour, state.minute)); open = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun MinutesRow(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(if (value >= max) "$max+ min" else "$value min", style = MaterialTheme.typography.titleMedium, color = Rain.DropSoft)
        }
        RainSlider(
            value = value.toFloat(), onValueChange = { onChange(((it / 5f).roundToInt() * 5).coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat(),
        )
    }
}

@Composable
private fun FaceRow(value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        faces.forEachIndexed { i, f ->
            val sel = value == i + 1
            Box(
                Modifier.size(54.dp).clip(CircleShape)
                    .background(if (sel) Rain.Drop.copy(alpha = 0.25f) else Color.Transparent)
                    .clickable { onChange(if (sel) 0 else i + 1) },
                contentAlignment = Alignment.Center,
            ) { Text(f, fontSize = if (sel) 32.sp else 26.sp) }
        }
    }
}

@Composable
private fun ScaleRow(value: Int, labels: List<String>, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        (1..5).forEach { i ->
            val sel = value == i
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(56.dp)) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape)
                        .background(if (sel) Rain.Calm.copy(alpha = 0.3f) else Color(0x14FFFFFF))
                        .clickable { onChange(if (sel) 0 else i) },
                    contentAlignment = Alignment.Center,
                ) { Text("$i", color = if (sel) Rain.Calm else Rain.Text, fontWeight = FontWeight.SemiBold) }
                Text(labels[i - 1], fontSize = 11.sp, color = Rain.TextDim, maxLines = 1)
            }
        }
    }
}
