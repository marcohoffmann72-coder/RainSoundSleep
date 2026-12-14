package com.rainsoundsleep.app.ui

import androidx.compose.foundation.interaction.MutableInteractionSource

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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Alarm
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
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import com.rainsoundsleep.app.data.Mix
import com.rainsoundsleep.app.data.Settings
import com.rainsoundsleep.app.data.SleepJournal
import com.rainsoundsleep.app.data.SleepRating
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
    settings: Settings,
    pendingRating: String?,
    ratings: List<SleepRating>,
    vm: MainViewModel,
    onOpenTimer: () -> Unit,
    onSleepMode: () -> Unit,
    onOpenMixer: () -> Unit,
    onOpenCalm: () -> Unit,
    nextAlarm: Long?,
    onOpenAlarm: () -> Unit,
    onOpenFavorites: () -> Unit,
    diary: List<com.rainsoundsleep.app.data.DiaryEntry> = emptyList(),
    onOpenDiary: () -> Unit = {},
) {
    val pad = Modifier.padding(horizontal = 20.dp)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Hero(player, favorites, settings, vm, onOpenTimer, onSleepMode, onOpenMixer) }
        item { QuickTimers(player, vm, pad) }
        item { AlarmTeaser(nextAlarm, pad, onOpenAlarm) }
        if (pendingRating != null) item { MorningCard(pendingRating, vm, pad) }
        item { CalmTeaser(pad, onOpenCalm) }
        if (favorites.isNotEmpty()) {
            item {
                Row(pad.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Deine Favoriten", Modifier.weight(1f))
                    TextButton(onClick = onOpenFavorites) { Text("Alle") }
                }
            }
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                ) {
                    items(favorites, key = { it.id }) { f ->
                        FavoriteTile(f, active = player.isPlaying && player.mix.id == f.id) { vm.play(f) }
                    }
                }
            }
        }
        item { SectionTitle("Szenen", pad) }
        val rows = Presets.all.chunked(2)
        items(rows.size) { i ->
            Row(pad.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
        item { SectionTitle("Deine Nächte", pad) }
        item { DiaryTeaser(diary, pad, onOpenDiary) }
        item { StatsCard(stats, ratings, pad) }
        item { TipCard(pad) }
    }
}

@Composable
private fun DiaryTeaser(diary: List<com.rainsoundsleep.app.data.DiaryEntry>, modifier: Modifier, onOpen: () -> Unit) {
    val night = com.rainsoundsleep.app.data.DiaryEntry.defaultNight()
    val last = diary.maxByOrNull { it.night }
    val missing = diary.none { it.night == night }
    Surface(
        onClick = onOpen, shape = CardShape,
        color = if (missing) Color(0xFF16243F) else Rain.Card,
        border = BorderStroke(1.dp, if (missing) Rain.Drop.copy(alpha = 0.4f) else Rain.Line),
        modifier = modifier.padding(bottom = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Bedtime, null, tint = Rain.DropSoft)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (missing) "Schlaftagebuch: letzte Nacht eintragen" else "Schlaftagebuch", style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        last == null -> "1 Minute am Morgen – Muster erkennen, Schlaffenster finden, PDF für den Arzt."
                        else -> "Zuletzt: ${com.rainsoundsleep.app.data.durationText(last.tstMin)} Schlaf · " +
                            "${(last.efficiency * 100).toInt()} % Effizienz"
                    },
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
            }
            Text(if (missing) "Eintragen" else "Öffnen", color = Rain.DropSoft, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun AlarmTeaser(nextAlarm: Long?, modifier: Modifier, onOpen: () -> Unit) {
    Surface(
        onClick = onOpen, shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line),
        modifier = modifier.padding(top = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Alarm, null, tint = if (nextAlarm != null) Rain.Bolt else Rain.TextDim)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (nextAlarm != null) {
                    Text("Wecker ${clockOf(nextAlarm)} Uhr", style = MaterialTheme.typography.titleMedium)
                    Text(untilText(nextAlarm), style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                } else {
                    Text("Kein Wecker gestellt", style = MaterialTheme.typography.titleMedium)
                    Text("Sanft wecken mit Klangschalen, Vögeln und Sonnenaufgang", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                }
            }
            Text(if (nextAlarm != null) "Ändern" else "Stellen", color = Rain.DropSoft, style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun greeting(): String = when (LocalTime.now().hour) {
    in 5..10 -> "Guten Morgen"
    in 11..16 -> "Zeit zum Entspannen"
    in 17..21 -> "Guten Abend"
    else -> "Gute Nacht"
}

/** Full-bleed scene picture of the current mix with animated rain, lightning and the player. */
@Composable
private fun Hero(
    player: PlayerState,
    favorites: List<Mix>,
    settings: Settings,
    vm: MainViewModel,
    onOpenTimer: () -> Unit,
    onSleepMode: () -> Unit,
    onOpenMixer: () -> Unit,
) {
    // the rain on the window pane (drawn behind every page) is the picture: the first screen is the
    // night outside, the time and the player – nothing else
    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    Box(Modifier.fillMaxWidth().height(maxOf(600, screenH - 84).dp)) {
        val clock by androidx.compose.runtime.produceState(java.time.LocalTime.now()) {
            while (true) {
                value = java.time.LocalTime.now()
                kotlinx.coroutines.delay(((60 - value.second) * 1000L).coerceAtLeast(500L))
            }
        }
        Column(Modifier.statusBarsPadding().padding(horizontal = 28.dp).padding(top = 36.dp)) {
            val shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 24f)
            Text(
                greeting().uppercase(), color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 3.sp, shadow = shadow),
            )
            Text(
                "%02d:%02d".format(clock.hour, clock.minute), color = Color.White,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 92.sp, lineHeight = 96.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraLight,
                    letterSpacing = (-4).sp, shadow = shadow,
                ),
            )
            Text(
                "Regen an, Bildschirm aus, loslassen.",
                style = MaterialTheme.typography.bodyLarge.copy(shadow = shadow), color = Color.White.copy(alpha = 0.78f),
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val glow by animateColorAsState(if (player.isPlaying) Rain.Drop.copy(alpha = 0.55f) else Rain.GlassLine, label = "glow")
            Column(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).glass(PanelShape, glow)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (player.isPlaying) "Läuft gerade" else "Bereit", style = MaterialTheme.typography.labelLarge,
                            color = if (player.isPlaying) Rain.DropSoft else Rain.TextDim,
                        )
                        Text(
                            player.mix.name, style = MaterialTheme.typography.headlineSmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            describe(player.mix), style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val fav = vm.isFavorite(player.mix, favorites)
                    IconButton(onClick = { vm.toggleFavorite(player.mix) }) {
                        Icon(
                            if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorit", tint = if (fav) Color(0xFFFF8FA3) else Rain.TextDim,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RoundAction(Icons.Rounded.Timer, "Timer", onOpenTimer)
                    Spacer(Modifier.weight(1f))
                    val scale by animateFloatAsState(if (player.isPlaying) 1f else 0.94f, label = "scale")
                    // a soft halo breathes around the button while the rain plays
                    val halo = androidx.compose.animation.core.rememberInfiniteTransition(label = "halo")
                    val pulse by halo.animateFloat(
                        0f, 1f,
                        androidx.compose.animation.core.infiniteRepeatable(
                            tween(4200, easing = androidx.compose.animation.core.LinearEasing),
                        ),
                        label = "pulse",
                    )
                    Box(
                        Modifier.size(84.dp * scale)
                            .drawBehind {
                                if (player.isPlaying) {
                                    val p = pulse
                                    drawCircle(Rain.DropSoft.copy(alpha = 0.30f * (1f - p)), radius = size.minDimension / 2f * (1f + 0.45f * p))
                                }
                                drawCircle(
                                    Brush.radialGradient(listOf(Rain.DropSoft.copy(alpha = 0.35f), Color.Transparent), radius = size.minDimension),
                                    radius = size.minDimension,
                                )
                            }
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color.White, Color(0xFFCFE0FF), Color(0xFF9CC3FF))))
                            .clickable { vm.toggle() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (player.isPlaying) "Pause" else "Abspielen",
                            tint = Color(0xFF04122B), modifier = Modifier.size(46.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    RoundAction(Icons.Rounded.Bedtime, "Schlafmodus", onSleepMode)
                }
                Spacer(Modifier.height(12.dp))
                val timer = player.timerRemainingMs
                Text(
                    when {
                        player.wakeAt != null -> "Sanft wecken um ${clockOf(player.wakeAt)} Uhr"
                        timer != null && player.fadingOut -> "Blendet sanft aus … ${formatClock(timer)}"
                        timer != null -> "Schlaf-Timer ${formatClock(timer)}" +
                            if (player.mix.windDown) " · Einschlaf-Kurve" else ""
                        player.isPlaying -> "Ohne Timer · ${formatMinutes(player.sessionMinutes)}"
                        else -> "Tippe auf Play – der Regen beginnt sofort"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (player.wakeAt != null) Rain.Calm else if (timer != null) Rain.Text else Rain.TextDim,
                )
                if (timer != null && player.timerTotalMs > 0) {
                    Spacer(Modifier.height(8.dp))
                    val p = (timer.toFloat() / player.timerTotalMs).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth(0.7f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Rain.Track)) {
                        Box(Modifier.fillMaxWidth(p).height(4.dp).background(Rain.Drop))
                    }
                }
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onOpenMixer) {
                        Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Anpassen")
                    }
                    if (player.mix.thunderOn && player.isPlaying) {
                        TextButton(onClick = { vm.strike() }) {
                            Icon(Icons.Rounded.Bolt, null, Modifier.size(18.dp), tint = Rain.Bolt)
                            Spacer(Modifier.width(6.dp)); Text("Donner", color = Rain.Bolt)
                        }
                    }
                    if (player.isPlaying || player.timerRemainingMs != null) {
                        TextButton(onClick = { vm.stop() }) {
                            Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Beenden")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
        Box(
            Modifier.size(50.dp).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x1AFFFFFF))))
                .border(1.dp, Color(0x33FFFFFF), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = Color.White) }
        Text(
            label, style = MaterialTheme.typography.labelLarge, color = Rain.TextDim, maxLines = 1, softWrap = false,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** "Wie hast du geschlafen?" – one tap in the morning, later shows which sounds help most. */
@Composable
private fun MorningCard(mixName: String, vm: MainViewModel, modifier: Modifier) {
    val faces = listOf("😣", "🙁", "😐", "🙂", "😴")
    val labels = listOf("Schlecht", "Mäßig", "Okay", "Gut", "Tief & fest")
    Surface(
        shape = CardShape, color = Color(0xFF16243F),
        border = BorderStroke(1.dp, Rain.Drop.copy(alpha = 0.4f)), modifier = modifier.padding(top = 16.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("Wie hast du geschlafen?", style = MaterialTheme.typography.titleMedium)
            Text(
                "Mit „$mixName“. Ein Tipp genügt – so zeigt dir die App mit der Zeit, welcher Regen dir am besten hilft.",
                style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                faces.forEachIndexed { i, f ->
                    Column(
                        Modifier.clip(RoundedCornerShape(14.dp)).clickable { vm.rateNight(i + 1, mixName) }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(f, fontSize = 30.sp)
                        Text(labels[i], style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalmTeaser(modifier: Modifier, onOpenCalm: () -> Unit) {
    Surface(
        onClick = onOpenCalm, shape = CardShape, color = Color.Transparent,
        border = BorderStroke(1.dp, Rain.Calm.copy(alpha = 0.35f)), modifier = modifier.padding(top = 16.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(110.dp)) {
            SceneArt("breath", Modifier.matchParentSize(), fadeBottom = false, dim = 0.35f)
            Row(Modifier.fillMaxSize().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Unruhig? Gedanken kreisen?", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        "Atem-Regen, Sorgen ablegen und Programme gegen Grübeln",
                        style = MaterialTheme.typography.bodyMedium, color = Color(0xFFD5E2F0),
                    )
                }
                Icon(Icons.Rounded.SelfImprovement, null, tint = Rain.Calm, modifier = Modifier.size(34.dp))
            }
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
private fun QuickTimers(player: PlayerState, vm: MainViewModel, modifier: Modifier) {
    // one glass bar with four segments; the chosen one lights up
    Row(
        modifier.fillMaxWidth().padding(top = 4.dp).height(46.dp).clip(RoundedCornerShape(23.dp))
            .background(Rain.Glass).border(1.dp, Rain.GlassLine, RoundedCornerShape(23.dp)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Timer, null, tint = Rain.TextDim, modifier = Modifier.padding(start = 10.dp, end = 6.dp).size(18.dp))
        listOf(15, 30, 60, 90).forEach { m ->
            val selected = player.timerTotalMs == m * 60_000L
            val bg by animateColorAsState(if (selected) Rain.Drop else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(19.dp)).background(bg)
                    .clickable { vm.setTimer(if (selected) 0 else m) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (m < 60) "$m min" else if (m == 60) "1 h" else "1,5 h",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) Color(0xFF04122B) else Rain.Text,
                )
            }
        }
    }
}

@Composable
private fun FavoriteTile(mix: Mix, active: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick, shape = RoundedCornerShape(18.dp), color = Rain.Card,
        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) Rain.Drop else Rain.Line),
        modifier = Modifier.width(132.dp).height(96.dp).pressScale(src), interactionSource = src,
    ) {
        Box {
            SceneArt(artKeyFor(mix), Modifier.matchParentSize(), fadeBottom = false, dim = 0.25f, small = true)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC050912)))))
            Text(
                mix.name, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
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
    val src = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick, modifier = modifier.height(196.dp).pressScale(src), shape = CardShape, color = Rain.Card,
        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) Rain.DropSoft else Rain.GlassLine),
        interactionSource = src,
    ) {
        Box {
            SceneArt(mix.icon, Modifier.matchParentSize(), fadeBottom = false, small = true)
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color(0x22050912), 1f to Color(0xEE050912))
                )
            )
            Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (active) {
                    Surface(shape = RoundedCornerShape(10.dp), color = Rain.Drop) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            PlayingBars(Color(0xFF04122B), Modifier.size(12.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("läuft", style = MaterialTheme.typography.labelLarge, color = Color(0xFF04122B))
                        }
                    }
                }
                if (mix.gentle || mix.windDown) {
                    Spacer(Modifier.width(6.dp))
                    Surface(shape = RoundedCornerShape(10.dp), color = Color(0x88050912)) {
                        Text(
                            if (mix.gentle) "sanft" else "Einschlaf-Kurve", style = MaterialTheme.typography.labelLarge,
                            color = Rain.Calm, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color(0x55050912)).clickable(onClick = onFavorite),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorit", tint = if (favorite) Color(0xFFFF8FA3) else Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (mix.thunderOn) {
                        Icon(Icons.Rounded.Bolt, null, tint = Rain.Bolt, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(mix.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    mix.description, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC5D0E4),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StatsCard(stats: Stats, ratings: List<SleepRating>, modifier: Modifier) {
    Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line), modifier = modifier) {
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
            val ins = SleepJournal.insight(ratings)
            if (ins.count > 0) {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Rain.Line))
                Spacer(Modifier.height(12.dp))
                Text("Schlaftagebuch", style = MaterialTheme.typography.labelLarge, color = Rain.Drop)
                ins.average7?.let {
                    Text(
                        "Schlafqualität der letzten 7 Nächte: %.1f von 5".format(it),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    if (ins.bestMix != null) "Am besten schläfst du nach „${ins.bestMix}“ (Ø %.1f).".format(ins.bestAverage)
                    else "Bewerte noch ein paar Nächte – dann zeigt dir die App, welcher Regen dir am besten hilft.",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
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
    "Leise ist besser: Für die Nacht reicht eine Lautstärke, bei der du den Regen gerade noch angenehm hörst (unter etwa 50 dB).",
    "Die „Einschlaf-Kurve“ macht den Regen über die Timer-Dauer langsam leiser und dunkler – wie ein Schauer, der weiterzieht.",
    "Der „Sanft-Modus“ glättet Lautstärkespitzen – gut, wenn du schreckhaft bist oder Gedanken kreisen.",
    "Halte den App-Icon gedrückt: Gewitternacht, Tiefschlaf und Atem-Regen starten direkt.",
    "Blitze im Bild kommen vor dem Donner – je weiter weg das Gewitter, desto länger die Pause.",
    "Im Timer kannst du „Sanft aufwachen“ wählen: Der Regen läuft die Nacht durch und morgens erwachen die Vögel.",
    "Leg dir das RainSoundSleep-Widget auf den Startbildschirm – Regen mit einem Tipp, ohne die App zu öffnen.",
    "„Gewitter zieht vorbei“ im Mixer: Das Gewitter kommt näher, zieht über dich hinweg und verschwindet wieder.",
)

@Composable
private fun TipCard(modifier: Modifier) {
    var i by remember { mutableStateOf((System.currentTimeMillis() / 3_600_000L % tips.size).toInt()) }
    Surface(
        onClick = { i = (i + 1) % tips.size }, shape = CardShape, color = Rain.Card.copy(alpha = 0.6f),
        modifier = modifier.padding(top = 16.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("Tipp", style = MaterialTheme.typography.labelLarge, color = Rain.Drop)
            Spacer(Modifier.height(4.dp))
            Text(tips[i], style = MaterialTheme.typography.bodyMedium, color = Rain.Text)
        }
    }
}
