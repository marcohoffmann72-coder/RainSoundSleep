package com.rainsoundsleep.app.ui

import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rainsoundsleep.app.data.Settings
import com.rainsoundsleep.app.data.SoundPreset
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(settings: Settings, vm: MainViewModel, onCredits: () -> Unit, onFavorites: () -> Unit) {
    var confirmReset by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp)) {
        item {
            PageHeader("Einstellungen", "Mehr", modifier = Modifier.padding(top = 16.dp, bottom = 16.dp))
            Surface(
                onClick = onFavorites, shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line),
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            ) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Favorite, null, tint = Color(0xFFFF8FA3))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Favoriten verwalten", style = MaterialTheme.typography.titleMedium)
                        Text("Umbenennen, sortieren, löschen", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Rain.TextDim)
                }
            }
        }
        item {
            SectionTitle("Schlaf-Timer")
            Card {
                Text("Standard-Timer beim Start", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0, 15, 30, 45, 60, 90, 120).forEach { m ->
                        FilterChip(
                            selected = settings.defaultTimerMin == m, colors = chipColors(),
                            onClick = { vm.updateSettings { it.copy(defaultTimerMin = m) } },
                            label = { Text(if (m == 0) "Aus" else "$m min") },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                SecondsSlider(
                    "Ausblenden am Ende", settings.fadeOutSec, 10f..600f,
                    { s -> if (s < 60) "$s s" else "${s / 60} min${if (s % 60 != 0) " ${s % 60} s" else ""}" },
                ) { v -> vm.updateSettings { it.copy(fadeOutSec = v) } }
                SwitchRow("App am Ende schließen", "Nach dem Ausblenden wird die Wiedergabe beendet und die App geschlossen.", settings.closeAppOnTimerEnd) { v ->
                    vm.updateSettings { it.copy(closeAppOnTimerEnd = v) }
                }
            }
        }
        item {
            SectionTitle("Wiedergabe")
            Card {
                SecondsSlider("Einblenden beim Start", settings.fadeInSec, 1f..60f, { "$it s" }) { v -> vm.updateSettings { it.copy(fadeInSec = v) } }
                SwitchRow("Pause bei Kopfhörer-Trennung", "Stoppt, wenn Kopfhörer oder Bluetooth getrennt werden – damit es nicht plötzlich laut aus dem Lautsprecher regnet.", settings.pauseOnNoisy) { v ->
                    vm.updateSettings { it.copy(pauseOnNoisy = v) }
                }
                SwitchRow("Mit anderen Apps mischen", "Regen läuft weiter, wenn z. B. ein Hörbuch oder Podcast startet.", settings.mixWithOthers) { v ->
                    vm.updateSettings { it.copy(mixWithOthers = v) }
                }
            }
        }
        item {
            SectionTitle("Klang")
            Card { SoundCard(settings, vm) }
        }
        item {
            SectionTitle("Schlafmodus")
            Card {
                SwitchRow("Uhr anzeigen", "Sehr gedimmte Uhrzeit und Timer, die langsam wandern (schont OLED-Displays).", settings.sleepClock) { v ->
                    vm.updateSettings { it.copy(sleepClock = v) }
                }
                SwitchRow("Helligkeit auf Minimum", "Der Bildschirm wird im Schlafmodus so dunkel wie möglich.", settings.sleepDim) { v ->
                    vm.updateSettings { it.copy(sleepDim = v) }
                }
                SwitchRow(
                    "Lebendiger Hintergrund",
                    "Regen läuft über die Scheibe. Aus: ein ruhiges Standbild – spart Akku und entlastet ältere Handys.",
                    settings.liveBackground,
                ) { v -> vm.updateSettings { it.copy(liveBackground = v) } }
                SwitchRow("Blitze anzeigen", "Bei Gewitter leuchtet das Bild auf der Startseite kurz vor dem Donner auf (nie im Schlafmodus).", settings.showLightning) { v ->
                    vm.updateSettings { it.copy(showLightning = v) }
                }
            }
        }
        item {
            SectionTitle("Ruhe")
            Card {
                SwitchRow("Klangschale beim Atem-Wechsel", "Ein sanfter Ton markiert den Wechsel: höher zum Einatmen, tiefer zum Ausatmen. Zusätzlich wird der Klang beim Einatmen lauter und heller, beim Ausatmen leiser und dunkler.", settings.breathCue) { v ->
                    vm.previewSound { it.copy(breathCue = v) }; vm.updateSettings { it.copy(breathCue = v) }
                }
                SwitchRow("Atem-Vibration", "Beim Atem-Regen kündigt ein sanftes Vibrieren Ein- und Ausatmen an – so geht es auch mit geschlossenen Augen.", settings.breathHaptics) { v ->
                    vm.updateSettings { it.copy(breathHaptics = v) }
                }
            }
        }
        item {
            SectionTitle("Diagnose")
            Card {
                val info by vm.startInfo.collectAsState()
                Text("Startzeit", style = MaterialTheme.typography.bodyLarge)
                Text(
                    info?.let {
                        "Letzter Start: ${it.ms} ms bis zum ersten Ton" + (if (it.warm) " (Ausgabe war noch offen)" else "") +
                            " · Ausgabe: ${it.output}"
                    } ?: "Noch keine Messung – starte einmal die Wiedergabe.",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Gemessen wird, wann die App den ersten Ton erzeugt. Bei Bluetooth-Kopfhörern und -Lautsprechern " +
                        "kommt die Verbindungszeit des Geräts hinzu (oft 0,5–2 s). Deshalb bleibt die Ausgabe nach einer Pause " +
                        "noch 45 Sekunden offen – dann geht es sofort weiter.",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
                val context = androidx.compose.ui.platform.LocalContext.current
                val app = context.applicationContext as com.rainsoundsleep.app.RainApp
                var crash by remember { mutableStateOf(app.lastCrash()) }
                Spacer(Modifier.height(12.dp))
                Text("Letzter Absturz", style = MaterialTheme.typography.bodyLarge)
                val c = crash
                if (c == null) {
                    Text("Keiner aufgezeichnet.", style = MaterialTheme.typography.bodyMedium, color = Rain.Calm)
                } else {
                    Text(c.lines().take(4).joinToString("\n"), style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim, maxLines = 6)
                    Row {
                        TextButton(onClick = {
                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("RainSoundSleep Absturz", c))
                            android.widget.Toast.makeText(context, "Kopiert – gern an den Entwickler schicken", android.widget.Toast.LENGTH_SHORT).show()
                        }) { Text("Kopieren") }
                        TextButton(onClick = { app.clearCrash(); crash = null }) { Text("Löschen") }
                    }
                }
            }
        }
        item {
            SectionTitle("Daten")
            Card {
                TextButton(onClick = { confirmReset = true }) { Text("Statistik zurücksetzen") }
                TextButton(onClick = onCredits) { Text("Über die App & Klangquellen") }
            }
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false }, containerColor = Rain.CardHigh,
            title = { Text("Statistik zurücksetzen?") },
            text = { Text("Alle gespeicherten Hörzeiten werden gelöscht.") },
            confirmButton = { TextButton(onClick = { vm.clearStats(); confirmReset = false }) { Text("Zurücksetzen") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Abbrechen") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundCard(settings: Settings, vm: MainViewModel) {
    val preset = SoundPreset.entries.firstOrNull { it.matches(settings) }
    Text("Klangprofil", style = MaterialTheme.typography.bodyLarge)
    Text(
        preset?.hint ?: "Eigene Einstellung – mit den Reglern unten angepasst.",
        style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
    )
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SoundPreset.entries.forEach { p ->
            FilterChip(
                selected = preset == p, colors = chipColors(),
                onClick = { vm.previewSound { p.applyTo(it) }; vm.updateSettings { p.applyTo(it) } },
                label = { Text(p.label) },
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    SoundSlider("Tiefen", settings.soundBass, -6f..6f, { dbText(it) },
        preview = { v -> vm.previewSound { it.copy(soundBass = v) } },
        save = { v -> vm.updateSettings { it.copy(soundBass = v) } })
    SoundSlider("Höhen", settings.soundTreble, -6f..6f, { dbText(it) },
        preview = { v -> vm.previewSound { it.copy(soundTreble = v) } },
        save = { v -> vm.updateSettings { it.copy(soundTreble = v) } })
    SoundSlider("Raumbreite", settings.soundWidth, 0.4f..1.6f,
        { w -> when { w < 0.75f -> "eng"; w < 0.95f -> "etwas enger"; w <= 1.05f -> "original"; w < 1.3f -> "weiter"; else -> "sehr weit" } },
        step = 0.05f,
        preview = { v -> vm.previewSound { it.copy(soundWidth = v) } },
        save = { v -> vm.updateSettings { it.copy(soundWidth = v) } })
    SoundSlider("Räumlichkeit", settings.soundSpread, 0f..1f, { pctText(it, "aus") }, step = 0.05f,
        preview = { v -> vm.previewSound { it.copy(soundSpread = v) } },
        save = { v -> vm.updateSettings { it.copy(soundSpread = v) } })
    Text(
        "Eine zweite, unabhängige Regen-Stimme von der anderen Seite: dichter und rundherum statt aus zwei Lautsprechern.",
        style = MaterialTheme.typography.bodySmall, color = Rain.TextDim, modifier = Modifier.padding(bottom = 6.dp),
    )
    SoundSlider("Raumtiefe", settings.soundRoom, 0f..1f, { pctText(it, "trocken") }, step = 0.05f,
        preview = { v -> vm.previewSound { it.copy(soundRoom = v) } },
        save = { v -> vm.updateSettings { it.copy(soundRoom = v) } })
    Text(
        "Ein weicher, kurzer Raum verbindet alle Klänge – wie Regen, gehört von einer geschützten Veranda.",
        style = MaterialTheme.typography.bodySmall, color = Rain.TextDim, modifier = Modifier.padding(bottom = 6.dp),
    )
    SwitchRow("Kopfhörer-Raumklang", "Ein wenig von jeder Seite erreicht leise das andere Ohr – wie bei Lautsprechern im Zimmer. Der Regen klingt natürlicher und nicht mehr „im Kopf“.", settings.crossfeed) { v ->
        vm.previewSound { it.copy(crossfeed = v) }; vm.updateSettings { it.copy(crossfeed = v) }
    }
    SwitchRow("Handy-Lautsprecher", "Schneidet den Tiefbass ab, den kleine Lautsprecher nur als Brummen oder Scheppern wiedergeben.", settings.speakerMode) { v ->
        vm.previewSound { it.copy(speakerMode = v) }; vm.updateSettings { it.copy(speakerMode = v) }
    }
    SwitchRow("Nachtmodus (Dynamik)", "Rundet laute Tropfen, Knistern und Donner sanft ab – nichts reißt aus dem Schlaf, leise Details bleiben hörbar.", settings.nightComp) { v ->
        vm.previewSound { it.copy(nightComp = v) }; vm.updateSettings { it.copy(nightComp = v) }
    }
}

private fun pctText(v: Float, zero: String) = if (v < 0.025f) zero else "${(v * 100).roundToInt()} %"

private fun dbText(v: Float): String {
    val r = (v * 2f).roundToInt() / 2f
    return when {
        r == 0f -> "0 dB"
        r > 0f -> "+${if (r % 1f == 0f) r.toInt().toString() else r.toString()} dB"
        else -> "${if (r % 1f == 0f) r.toInt().toString() else r.toString()} dB".replace('-', '−')
    }
}

@Composable
private fun SoundSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    step: Float = 0.5f,
    preview: (Float) -> Unit,
    save: (Float) -> Unit,
) {
    var local by remember(value) { mutableFloatStateOf(value) }
    Column {
        Row {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(format(local), style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
        }
        RainSlider(
            value = local,
            onValueChange = {
                // snap, so the presets can be matched exactly again
                local = (it / step).roundToInt() * step
                preview(local)
            },
            valueRange = range,
            onValueChangeFinished = { save(local) },
        )
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) { content() }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SecondsSlider(
    title: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    format: (Int) -> String,
    onChange: (Int) -> Unit,
) {
    // local state while dragging, saved when released
    var local by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column {
        Row {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(format(local.roundToInt()), style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
        }
        RainSlider(
            value = local, onValueChange = { local = it }, valueRange = range,
            onValueChangeFinished = { onChange(local.roundToInt()) },
        )
    }
}
