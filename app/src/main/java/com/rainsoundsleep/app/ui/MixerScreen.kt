package com.rainsoundsleep.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rainsoundsleep.app.audio.LayerCategory
import com.rainsoundsleep.app.audio.LayerDef
import com.rainsoundsleep.app.audio.SoundCatalog
import com.rainsoundsleep.app.data.Mix
import com.rainsoundsleep.app.playback.PlayerState
import kotlin.math.roundToInt

@Composable
fun MixerScreen(player: PlayerState, masterVolume: Float, vm: MainViewModel) {
    val mix = player.mix
    var saveDialog by remember { mutableStateOf(false) }
    fun edit(transform: (Mix) -> Mix) {
        // a changed sound is no longer the named scene – keep the name but mark it as own mix
        val m = transform(mix)
        vm.updateMix(if (m.id.startsWith("preset_") || m.id.startsWith("fav_")) m.copy(id = "custom", name = m.name + " (angepasst)", description = "") else m)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Mixer", style = MaterialTheme.typography.displaySmall)
                    Text(mix.name, style = MaterialTheme.typography.bodyLarge, color = Rain.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(
                    onClick = { vm.toggle() },
                    modifier = Modifier.size(56.dp).clip(CircleShape).background(Rain.Drop),
                ) {
                    Icon(
                        if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Abspielen/Pause", tint = Color(0xFF04122B), modifier = Modifier.size(32.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { saveDialog = true }) {
                    Icon(Icons.Rounded.Favorite, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Als Favorit speichern")
                }
                FilledTonalButton(onClick = {
                    vm.updateMix(mix.copy(id = "custom", name = "Eigener Mix", description = "", volumes = emptyMap(), thunderOn = false))
                }) {
                    Icon(Icons.Rounded.RestartAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Leeren")
                }
            }
        }

        // ---------- thunder ----------
        item {
            SectionTitle("Gewitter")
            Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, if (mix.thunderOn) Rain.Storm.copy(alpha = 0.6f) else Rain.Line)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Rain.Storm.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Bolt, null, tint = Rain.Bolt)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Donner", style = MaterialTheme.typography.titleMedium)
                            Text("16 echte Aufnahmen – vom nahen Krachen bis zum fernen Grollen", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = mix.thunderOn, onCheckedChange = { on -> edit { it.copy(thunderOn = on) } })
                    }
                    if (mix.thunderOn) {
                        LabeledSlider("Lautstärke", mix.thunderLevel, "${(mix.thunderLevel * 100).roundToInt()} %") { v -> edit { it.copy(thunderLevel = v) } }
                        LabeledSlider("Häufigkeit", mix.thunderFrequency, frequencyLabel(mix.thunderFrequency)) { v -> edit { it.copy(thunderFrequency = v) } }
                        LabeledSlider(
                            if (mix.stormPass) "Kommt am nächsten bis" else "Entfernung",
                            mix.thunderDistance, distanceLabel(mix.thunderDistance),
                        ) { v -> edit { it.copy(thunderDistance = v) } }
                        SwitchRow(
                            "Gewitter zieht vorbei",
                            "Das Gewitter nähert sich aus der Ferne, zieht über dich hinweg und verschwindet wieder – etwa alle 30 Minuten.",
                            mix.stormPass,
                        ) { on -> edit { it.copy(stormPass = on) } }
                        TextButton(onClick = { vm.strike() }, enabled = player.isPlaying) {
                            Icon(Icons.Rounded.Bolt, null, Modifier.size(18.dp), tint = Rain.Bolt); Spacer(Modifier.width(6.dp))
                            Text("Donner jetzt auslösen")
                        }
                    }
                }
            }
        }

        // ---------- layers ----------
        LayerCategory.entries.forEach { cat ->
            item { SectionTitle(cat.title) }
            SoundCatalog.layers.filter { it.category == cat }.forEach { def ->
                item(key = def.id) {
                    LayerRow(def, mix.volumes[def.id] ?: 0f) { v -> edit { it.copy(volumes = it.volumes + (def.id to v)) } }
                }
            }
        }

        // ---------- character ----------
        item {
            SectionTitle("Klang")
            Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    LabeledSlider("Perspektive", mix.indoor, if (mix.indoor < 0.15f) "Draußen" else if (mix.indoor < 0.6f) "Unter dem Vordach" else "Drinnen") { v ->
                        edit { it.copy(indoor = v) }
                    }
                    Text("Drinnen dämpft Regen, Wind und Donner wie durch Wände – das Kaminfeuer bleibt klar.", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    Spacer(Modifier.height(10.dp))
                    LabeledSlider("Lebendigkeit", mix.liveliness, if (mix.liveliness < 0.2f) "Ruhig & gleichmäßig" else if (mix.liveliness < 0.6f) "Natürlich" else "Wechselhaft") { v ->
                        edit { it.copy(liveliness = v) }
                    }
                    Text("Der Regen wird in langsamen Wellen stärker und schwächer, nach nahem Donner kurz heftiger.", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    Spacer(Modifier.height(10.dp))
                    LabeledSlider("Klangfarbe", mix.warmth, if (mix.warmth < 0.15f) "Klar" else if (mix.warmth < 0.6f) "Warm" else "Sehr weich & dunkel") { v ->
                        edit { it.copy(warmth = v) }
                    }
                    Text("Nimmt die Höhen zurück – dunkler Regen wirkt beruhigender und stört weniger.", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    Spacer(Modifier.height(6.dp))
                    SwitchRow(
                        "Sanft-Modus", "Glättet Lautstärkespitzen und plötzliche Tropfen – gut bei Unruhe und Schreckhaftigkeit.",
                        mix.gentle,
                    ) { on -> edit { it.copy(gentle = on) } }
                    SwitchRow(
                        "Einschlaf-Kurve", "Mit Timer: Der Regen wird bis zum Ende langsam leiser und dunkler, wie ein abziehender Schauer.",
                        mix.windDown,
                    ) { on -> edit { it.copy(windDown = on) } }
                    Spacer(Modifier.height(10.dp))
                    LabeledSlider("Gesamtlautstärke", masterVolume, "${(masterVolume * 100).roundToInt()} %") { v -> vm.setMaster(v) }
                }
            }
        }
    }

    if (saveDialog) {
        NameDialog(
            title = "Favorit speichern", initial = mix.name.removeSuffix(" (angepasst)"), confirm = "Speichern",
            onDismiss = { saveDialog = false },
            onConfirm = { name -> vm.saveFavorite(mix, name); saveDialog = false },
        )
    }
}

private fun frequencyLabel(f: Float) = when {
    f < 0.2f -> "Selten"
    f < 0.45f -> "Gelegentlich"
    f < 0.75f -> "Häufig"
    else -> "Unwetter"
}

private fun distanceLabel(d: Float) = when {
    d < 0.25f -> "Direkt über dir"
    d < 0.5f -> "Nah"
    d < 0.75f -> "Einige Kilometer"
    else -> "Weit entfernt"
}

@Composable
private fun LayerRow(def: LayerDef, volume: Float, onChange: (Float) -> Unit) {
    val on = volume > 0.001f
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(
        shape = CardShape, color = Rain.Card,
        border = BorderStroke(1.dp, if (on) Rain.Drop.copy(alpha = 0.45f) else Rain.Line),
        modifier = Modifier.padding(bottom = 8.dp).pressScale(src, 0.98f),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .background(
                    if (on) Brush.horizontalGradient(listOf(Rain.Drop.copy(alpha = 0.16f), Rain.Drop.copy(alpha = 0.03f)))
                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                )
                // the whole card switches a sound on or off; the slider appears only when it plays
                .clickable(interactionSource = src, indication = null) { onChange(if (on) 0f else 0.6f) }
                .padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = if (on) 2.dp else 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape)
                        .background(if (on) Rain.Drop.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(layerIcon(def.id), null, tint = if (on) Rain.DropSoft else Rain.TextDim, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(def.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        def.description, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                        maxLines = if (on) 2 else 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (on) {
                    Text(
                        "${(volume * 100).roundToInt()}", style = MaterialTheme.typography.labelLarge, color = Rain.DropSoft,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
                Switch(checked = on, onCheckedChange = { onChange(if (it) 0.6f else 0f) })
            }
            AnimatedVisibility(visible = on) {
                RainSlider(value = volume, onValueChange = onChange, modifier = Modifier.padding(start = 50.dp))
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun LabeledSlider(label: String, value: Float, valueText: String, onChange: (Float) -> Unit) {
    Column(Modifier.padding(top = 8.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
        }
        RainSlider(value = value, onValueChange = onChange)
    }
}
