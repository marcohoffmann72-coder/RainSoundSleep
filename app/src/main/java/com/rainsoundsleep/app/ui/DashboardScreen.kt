package com.rainsoundsleep.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rainsoundsleep.app.data.Mix
import com.rainsoundsleep.app.data.Presets
import com.rainsoundsleep.app.data.Stats
import com.rainsoundsleep.app.data.formatMinutes
import com.rainsoundsleep.app.playback.PlayerState
import java.time.LocalTime

@Composable
fun DashboardScreen(
    player: PlayerState,
    favorites: List<Mix>,
    stats: Stats,
    vm: MainViewModel,
    onOpenTimer: () -> Unit,
    onSleepMode: () -> Unit,
    onOpenMixer: () -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
    ) {
        item { Greeting() }
        item { PlayerCard(player, favorites, vm, onOpenTimer, onSleepMode, onOpenMixer) }
        item { QuickTimers(player, vm) }
        if (favorites.isNotEmpty()) {
            item { SectionTitle("Deine Favoriten") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(favorites, key = { it.id }) { f ->
                        FavoriteChip(f, active = player.isPlaying && player.mix.id == f.id) { vm.play(f) }
                    }
                }
            }
        }
        item { SectionTitle("Szenen") }
        val rows = Presets.all.chunked(2)
        items(rows.size) { i ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rows[i].forEach { p ->
                    SceneCard(
                        p, Modifier.weight(1f),
                        active = player.isPlaying && player.mix.id == p.id,
                        favorite = vm.isFavorite(p, favorites),
                        onClick = { vm.play(p) },
                        onFavorite = { vm.toggleFavorite(p) },
                    )
                }
                if (rows[i].size == 1) Spacer(Modifier.weight(1f))
            }
        }
        item { SectionTitle("Deine Nächte") }
        item { StatsCard(stats) }
        item { TipCard() }
    }
}

@Composable
private fun Greeting() {
    val h = LocalTime.now().hour
    val text = when (h) {
        in 5..10 -> "Guten Morgen"
        in 11..16 -> "Zeit zum Entspannen"
        in 17..21 -> "Guten Abend"
        else -> "Gute Nacht"
    }
    Column(Modifier.padding(top = 8.dp, bottom = 16.dp)) {
        Text(text, style = MaterialTheme.typography.displaySmall)
        Text("Regen an, Bildschirm aus, loslassen.", style = MaterialTheme.typography.bodyLarge, color = Rain.TextDim)
    }
}

@Composable
private fun PlayerCard(
    player: PlayerState,
    favorites: List<Mix>,
    vm: MainViewModel,
    onOpenTimer: () -> Unit,
    onSleepMode: () -> Unit,
    onOpenMixer: () -> Unit,
) {
    val glow by animateColorAsState(if (player.isPlaying) Rain.Drop.copy(alpha = 0.35f) else Rain.Line, label = "glow")
    Box(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF15264A), Color(0xFF0C1528))))
            .border(1.dp, glow, CardShape)
    ) {
        RainCanvas(Modifier.matchParentSize(), playing = player.isPlaying, density = 60)
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(mixIcon(player.mix.icon), null, tint = Rain.DropSoft, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    player.mix.name, style = MaterialTheme.typography.titleLarge, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                val fav = vm.isFavorite(player.mix, favorites)
                IconButton(onClick = { vm.toggleFavorite(player.mix) }) {
                    Icon(
                        if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorit", tint = if (fav) Color(0xFFFF8FA3) else Rain.TextDim
                    )
                }
            }
            Text(
                describe(player.mix), style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(18.dp))

            val scale by animateFloatAsState(if (player.isPlaying) 1f else 0.94f, label = "scale")
            Box(
                Modifier
                    .size(108.dp * scale)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Rain.DropSoft, Rain.Drop)))
                    .clickable { vm.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (player.isPlaying) "Pause" else "Abspielen",
                    tint = Color(0xFF04122B), modifier = Modifier.size(56.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            val timer = player.timerRemainingMs
            Text(
                when {
                    timer != null && player.fadingOut -> "Blendet aus … ${formatClock(timer)}"
                    timer != null -> "Timer: ${formatClock(timer)}"
                    player.isPlaying -> "Läuft ohne Timer · ${formatMinutes(player.sessionMinutes)}"
                    else -> "Tippe zum Starten"
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (timer != null) Rain.Text else Rain.TextDim,
            )
            if (timer != null && player.timerTotalMs > 0) {
                Spacer(Modifier.height(8.dp))
                val p = (timer.toFloat() / player.timerTotalMs).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth(0.6f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Rain.Line)) {
                    Box(Modifier.fillMaxWidth(p).height(4.dp).background(Rain.Drop))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onOpenTimer) {
                    Icon(Icons.Rounded.Timer, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Timer")
                }
                FilledTonalButton(onClick = onSleepMode) {
                    Icon(Icons.Rounded.Bedtime, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Schlafmodus")
                }
                if (player.isPlaying || player.timerRemainingMs != null) {
                    FilledTonalButton(onClick = { vm.stop() }) {
                        Icon(Icons.Rounded.Stop, "Beenden", Modifier.size(18.dp))
                    }
                }
            }
            if (player.mix.thunderOn && player.isPlaying) {
                Spacer(Modifier.height(4.dp))
                androidx.compose.material3.TextButton(onClick = { vm.strike() }) {
                    Icon(Icons.Rounded.Bolt, null, Modifier.size(18.dp), tint = Rain.Bolt)
                    Spacer(Modifier.width(6.dp))
                    Text("Donner jetzt", color = Rain.Bolt)
                }
            }
            androidx.compose.material3.TextButton(onClick = onOpenMixer) { Text("Klang anpassen im Mixer") }
        }
    }
}

private fun describe(mix: Mix): String {
    if (mix.description.isNotBlank()) return mix.description
    val names = mix.volumes.filter { it.value > 0.001f }.keys.mapNotNull {
        com.rainsoundsleep.app.audio.SoundCatalog.byId[it]?.name
    }
    val base = names.joinToString(" · ").ifBlank { "Noch keine Klänge ausgewählt" }
    return if (mix.thunderOn) "$base · Gewitter" else base
}

@Composable
private fun QuickTimers(player: PlayerState, vm: MainViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(15, 30, 60, 90).forEach { m ->
            val selected = player.timerTotalMs == m * 60_000L
            FilterChip(
                selected = selected, onClick = { vm.setTimer(if (selected) 0 else m) },
                label = { Text(if (m < 60) "$m min" else if (m == 60) "1 h" else "1,5 h") },
                colors = chipColors(), modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FavoriteChip(mix: Mix, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(16.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else Rain.Card,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) Rain.Drop else Rain.Line),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(mixIcon(mix.icon), null, tint = Rain.DropSoft, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(mix.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun SceneCard(
    mix: Mix,
    modifier: Modifier,
    active: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
) {
    Surface(
        onClick = onClick, modifier = modifier.heightIn(min = 118.dp), shape = CardShape,
        color = if (active) Color(0xFF1A2E55) else Rain.Card,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) Rain.Drop else Rain.Line),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape)
                        .background(if (mix.thunderOn) Rain.Storm.copy(alpha = 0.18f) else Rain.Drop.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(mixIcon(mix.icon), null, tint = if (mix.thunderOn) Rain.Storm else Rain.DropSoft, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorit",
                    tint = if (favorite) Color(0xFFFF8FA3) else Rain.TextDim.copy(alpha = 0.6f),
                    modifier = Modifier.size(22.dp).clip(CircleShape).clickable(onClick = onFavorite),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(mix.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                mix.description, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatsCard(stats: Stats) {
    Surface(shape = CardShape, color = Rain.Card, border = androidx.compose.foundation.BorderStroke(1.dp, Rain.Line)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(Modifier.fillMaxWidth()) {
                StatItem("Heute", formatMinutes(stats.todayMinutes), Modifier.weight(1f))
                StatItem("7 Tage", formatMinutes(stats.weekMinutes), Modifier.weight(1f))
                Column(Modifier.weight(1f)) {
                    Text("Serie", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocalFireDepartment, null, tint = Color(0xFFFFA26B), modifier = Modifier.size(20.dp))
                        Text(" ${stats.streakDays} ${if (stats.streakDays == 1) "Nacht" else "Nächte"}", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            WeekChart(stats.last7)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                StatItem("Gesamt", formatMinutes(stats.totalMinutes), Modifier.weight(1f), small = true)
                StatItem("Ø Sitzung", formatMinutes(stats.averageMinutes), Modifier.weight(1f), small = true)
                StatItem("Längste", formatMinutes(stats.longestMinutes), Modifier.weight(1f), small = true)
            }
            stats.topMix?.let {
                Spacer(Modifier.height(10.dp))
                Text("Am liebsten gehört: $it", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String, modifier: Modifier, small: Boolean = false) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
        Text(value, style = if (small) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WeekChart(days: List<Pair<String, Float>>) {
    val max = (days.maxOfOrNull { it.second } ?: 0f).coerceAtLeast(30f)
    Column {
        Canvas(Modifier.fillMaxWidth().height(70.dp)) {
            val n = days.size
            val gap = size.width / n
            val barW = gap * 0.46f
            days.forEachIndexed { i, (_, v) ->
                val h = (v / max) * size.height
                val x = gap * i + (gap - barW) / 2
                drawRoundRect(
                    color = Rain.Line, topLeft = Offset(x, 0f), size = Size(barW, size.height),
                    cornerRadius = CornerRadius(barW / 2, barW / 2)
                )
                if (v > 0f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(Rain.DropSoft, Rain.Drop), startY = size.height - h, endY = size.height),
                        topLeft = Offset(x, size.height - h.coerceAtLeast(barW)), size = Size(barW, h.coerceAtLeast(barW)),
                        cornerRadius = CornerRadius(barW / 2, barW / 2)
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            days.forEachIndexed { i, (label, _) ->
                Text(
                    label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    color = if (i == days.lastIndex) Rain.Text else Rain.TextDim,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

private val tips = listOf(
    "Du kannst den Bildschirm einfach ausschalten – der Regen läuft im Hintergrund weiter.",
    "Der Schlafmodus zeigt nur ein fast schwarzes Bild mit gedimmter Uhr – ideal für OLED-Displays.",
    "Mit Kopfhörern klingt „Regen am Fenster“ besonders räumlich.",
    "Der Timer blendet am Ende sanft aus und schließt dann die App. Die Dauer der Ausblendung stellst du in den Einstellungen ein.",
    "„Lebendigkeit“ im Mixer lässt den Regen in natürlichen Wellen stärker und schwächer werden.",
    "„Drinnen“ im Mixer dämpft alles, was draußen passiert – das Kaminfeuer bleibt klar.",
    "Gewitter wiederholt sich nie: jeder Donner wird in Entfernung, Tonhöhe, Richtung und Hall neu variiert.",
    "In der Benachrichtigung kannst du den Timer mit „+15 min“ verlängern, ohne das Handy zu entsperren.",
)

@Composable
private fun TipCard() {
    var i by remember { mutableStateOf((System.currentTimeMillis() / 3_600_000L % tips.size).toInt()) }
    Surface(
        onClick = { i = (i + 1) % tips.size }, shape = CardShape, color = Rain.Card.copy(alpha = 0.6f),
        modifier = Modifier.padding(top = 16.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("Tipp", style = MaterialTheme.typography.labelLarge, color = Rain.Drop)
            Spacer(Modifier.height(4.dp))
            Text(tips[i], style = MaterialTheme.typography.bodyMedium, color = Rain.Text)
        }
    }
}
