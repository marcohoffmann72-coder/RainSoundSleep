package com.rainsoundsleep.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rainsoundsleep.app.alarm.AlarmScheduler

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Start", Icons.Rounded.Dashboard),
    MIXER("Mixer", Icons.Rounded.Tune),
    ALARM("Wecker", Icons.Rounded.Alarm),
    CALM("Ruhe", Icons.Rounded.SelfImprovement),
    SETTINGS("Mehr", Icons.Rounded.Settings),
}

@Composable
fun MainScreen(vm: MainViewModel) {
    val player by vm.player.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val settings by vm.settings.collectAsState()
    val stats by vm.stats.collectAsState()
    val pendingRating by vm.pendingRating.collectAsState()
    val ratings by vm.ratings.collectAsState()
    val worries by vm.worries.collectAsState()
    val alarms by vm.alarms.collectAsState()
    val snooze by vm.snooze.collectAsState()
    val requested by vm.requestedTab.collectAsState()
    val diary by vm.diary.collectAsState()

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var sleepMode by rememberSaveable { mutableStateOf(false) }
    var credits by rememberSaveable { mutableStateOf(false) }
    var timerSheet by rememberSaveable { mutableStateOf(false) }
    var favoritesOpen by rememberSaveable { mutableStateOf(false) }
    var diaryOpen by rememberSaveable { mutableStateOf(false) }
    var guided by rememberSaveable { mutableStateOf<String?>(null) }
    var nightHelp by rememberSaveable { mutableStateOf(false) }

    // opened from the alarm notification / the system clock's "next alarm" entry
    LaunchedEffect(requested) {
        when (requested) {
            "alarm" -> {
                tab = Tab.ALARM; favoritesOpen = false; sleepMode = false; diaryOpen = false
            }
            "diary" -> {
                favoritesOpen = false; sleepMode = false; diaryOpen = true
            }
            "sleep" -> {
                favoritesOpen = false; diaryOpen = false
                if (!vm.player.value.isPlaying) vm.toggle()
                sleepMode = true
            }
        }
        if (requested != null) vm.requestedTab.value = null
    }

    // Android 13+: ask once for the notification (needed for the controls while the screen is off)
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    if (player.breathing) {
        BreathingScreen(player, settings.breathHaptics, vm)
        return
    }
    guided?.let { id ->
        val g = GuidedLibrary.byId(id)
        if (g != null) {
            GuidedScreen(
                g, player, settings.breathHaptics, vm,
                onSleepMode = { guided = null; nightHelp = false; if (!player.isPlaying) vm.toggle(); sleepMode = true },
                onClose = { guided = null },
            )
            return
        }
    }
    if (nightHelp) {
        NightHelpScreen(
            onGuided = { guided = it },
            onBreath = { nightHelp = false; vm.startBreathing(com.rainsoundsleep.app.playback.BreathPattern.all[2], 5) },
            onClose = { nightHelp = false },
        )
        return
    }
    if (sleepMode) {
        SleepScreen(player, settings, vm, onExit = { sleepMode = false }, onNightHelp = { nightHelp = true })
        return
    }
    if (diaryOpen) {
        Box(Modifier.fillMaxSize().auroraBackground()) {
            val wake = AlarmScheduler.nextAlarm(alarms, System.currentTimeMillis())?.second?.let {
                val t = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault())
                com.rainsoundsleep.app.data.DiaryEntry.relMin(t.hour, t.minute)
            }
            Box(Modifier.navigationBarsPadding()) { DiaryScreen(diary, wake, vm, onBack = { diaryOpen = false }) }
        }
        return
    }
    if (credits) {
        BackHandler { credits = false }
        CreditsScreen(onBack = { credits = false })
        return
    }
    if (favoritesOpen) {
        BackHandler { favoritesOpen = false }
        Box(Modifier.fillMaxSize().auroraBackground().statusBarsPadding()) {
            Column {
                IconButton(onClick = { favoritesOpen = false }, modifier = Modifier.padding(start = 8.dp, top = 4.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück")
                }
                FavoritesScreen(player, favorites, vm, onOpenMixer = { favoritesOpen = false; tab = Tab.MIXER })
            }
        }
        return
    }
    BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }

    // rain on the window pane behind every page; darker behind the text-heavy ones
    val backDim by androidx.compose.animation.core.animateFloatAsState(
        if (tab == Tab.HOME) 0f else 0.62f, androidx.compose.animation.core.tween(600), label = "backDim",
    )
    Box(Modifier.fillMaxSize()) {
    RainWindow(
        Modifier.fillMaxSize(), playing = player.isPlaying, flashes = vm.lightning,
        flashEnabled = settings.showLightning && player.isPlaying, dim = backDim,
        // the calm pages barely show it: fewer pixels and frames there, kinder to the battery
        quality = if (tab == Tab.HOME) 0.6f else 0.45f, fps = if (tab == Tab.HOME) 30 else 20,
        animated = settings.liveBackground,
    )
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = Rain.Text,
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { GlassBar(tab, onSelect = { tab = it }, alarmBadge = alarms.any { it.enabled }) },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            AnimatedContent(
                tab,
                transitionSpec = {
                    // a short glide in the direction of the tab, the old page fades quickly
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (fadeIn(tween(260, delayMillis = 60)) + slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { dir * it / 14 }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { -dir * it / 24 })
                },
                label = "tab",
            ) { t ->
                val inset = if (t == Tab.HOME || t == Tab.CALM || t == Tab.ALARM) Modifier else Modifier.statusBarsPadding()
                Box(inset.fillMaxSize()) {
                when (t) {
                    Tab.HOME -> DashboardScreen(
                        player, favorites, stats, settings, pendingRating, ratings, vm,
                        onOpenTimer = { timerSheet = true },
                        onSleepMode = {
                            if (!player.isPlaying) vm.toggle()
                            sleepMode = true
                        },
                        onOpenMixer = { tab = Tab.MIXER },
                        onOpenCalm = { tab = Tab.CALM },
                        nextAlarm = AlarmScheduler.nextAlarm(alarms, System.currentTimeMillis())?.second,
                        onOpenAlarm = { tab = Tab.ALARM },
                        onOpenFavorites = { favoritesOpen = true },
                        diary = diary,
                        onOpenDiary = { diaryOpen = true },
                    )
                    Tab.CALM -> CalmScreen(
                        player, worries, vm,
                        onGuided = { guided = it }, onDiary = { diaryOpen = true }, onNightHelp = { nightHelp = true },
                    )
                    Tab.MIXER -> MixerScreen(player, settings.masterVolume, vm)
                    Tab.ALARM -> AlarmScreen(alarms, snooze, settings, vm)
                    Tab.SETTINGS -> SettingsScreen(settings, vm, onCredits = { credits = true }, onFavorites = { favoritesOpen = true })
                }
                }
            }
            // the status bar keeps a dark backdrop, so scrolled content never runs under the clock
            Box(
                Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(Brush.verticalGradient(if (tab == Tab.HOME) listOf(Rain.Night.copy(alpha = 0.35f), Color.Transparent) else listOf(Rain.Night.copy(alpha = 0.92f), Rain.Night.copy(alpha = 0.75f))))
            )
        }
    }
    }

    if (timerSheet) {
        TimerSheet(
            currentRemaining = player.timerRemainingMs,
            onDismiss = { timerSheet = false },
            onSelect = { m -> vm.setTimer(m); timerSheet = false },
            onSelectUntil = { h, m -> vm.setTimerUntil(h, m); timerSheet = false },
            wakeAt = player.wakeAt,
            onWake = { h, m -> vm.setWake(h, m); timerSheet = false },
            onCancelWake = { vm.cancelWake() },
        )
    }
}

/** Floating glass pill bar: five destinations, the active one sits in a soft pill. */
@Composable
private fun GlassBar(current: Tab, onSelect: (Tab) -> Unit, alarmBadge: Boolean) {
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Rain.Night.copy(alpha = 0.85f))))
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xE6101A2E))
                .border(1.dp, Rain.GlassLine, RoundedCornerShape(26.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Tab.entries.forEach { t ->
                val sel = t == current
                val pill by animateColorAsState(if (sel) Rain.Drop.copy(alpha = 0.22f) else Color.Transparent, label = "pill")
                val tint by animateColorAsState(if (sel) Rain.DropSoft else Rain.TextDim, label = "tint")
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null,
                        ) { onSelect(t) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(16.dp)).background(pill).padding(horizontal = 16.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(24.dp))
                        if (t == Tab.ALARM && alarmBadge) {
                            Box(
                                Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-2).dp)
                                    .size(7.dp).clip(CircleShape).background(Rain.Bolt)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        t.label, fontSize = 11.sp, maxLines = 1, color = tint,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

private data class Credit(val sound: String, val source: String, val author: String, val license: String)

private val credits = listOf(
    Credit("Regen auf Ziegeldach", "Freesound #466241 „Soft rain on a tile roof“", "richwise", "CC0"),
    Credit("Regen am Fenster", "Freesound #158689 „Rain from Half Open Window 2“", "RutgerMuller", "CC0"),
    Credit("Gewitterregen, Donnerrollen 1–6", "Freesound #369547 „Rain and Thunder Ambience Tübingen“", "Sheyvan", "CC0"),
    Credit("Regen auf dem Dach", "Freesound #394600", "Simon Spiers", "CC0"),
    Credit("Regen im Garten", "Freesound #524605 „Rain“", "alex36917", "CC BY 4.0"),
    Credit("Wind", "Freesound #711106", "felix.blume", "CC0"),
    Credit("Bach", "Freesound #722875 „Relaxing River Sound“", "IceVFX", "CC0"),
    Credit("Meeresrauschen", "Freesound #817075 „Crashing Waves - Pacific Ocean“", "SecureSubset", "CC0"),
    Credit("Grillen", "Freesound #476672 „Crickets (close recording)“", "felix.blume", "CC0"),
    Credit("Morgenvögel", "Freesound #414098 „Forest quiet atmosphere with some birds“", "felix.blume", "CC0"),
    Credit("Bilder", "Generativ gemalt für diese App (tools/art)", "RainSoundSleep", "—"),
    Credit(
        "Sanfter Regen, Starkregen, Zelt, Regenschirm, Wald, Kaminfeuer, Nahe Donner 1–3",
        "Klangsammlung des Open-Source-Projekts Moodist (github.com/remvze/moodist)", "Pixabay / Freesound", "Pixabay-Lizenz bzw. CC0",
    ),
    Credit("Fragen im Schlaftagebuch", "Nach dem Consensus Sleep Diary (Carney et al., SLEEP 2012)", "—", "—"),
    Credit("Klangschalen (Wecker & Mixer)", "In Echtzeit synthetisiert: verstimmte Teiltonpaare mit natürlichem Ausklingen", "RainSoundSleep", "—"),
    Credit("Endlos-Regen, Regenrinne, Tiefes & Rosa Rauschen, fernes Grollen", "In Echtzeit synthetisiert", "RainSoundSleep", "—"),
)

@Composable
private fun CreditsScreen(onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().auroraBackground()) {
        SceneArt("rain", Modifier.fillMaxWidth().height(320.dp), dim = 0.3f)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 48.dp, bottom = 48.dp),
        ) {
            item {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                Text("RainSoundSleep", style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Regen an, Bildschirm aus, entspannen. Alle Aufnahmen wurden auf 48 kHz gebracht, in der Lautheit angeglichen " +
                        "(EBU R128) und werden von einer eigenen Klang-Engine abgespielt: Lange, zufällige Ausschnitte werden mit " +
                        "Equal-Power-Überblendungen aneinandergefügt, sodass sich der Regen nie hörbar wiederholt. Donner wird bei " +
                        "jedem Einschlag in Entfernung, Tonhöhe, Richtung und Hall neu variiert.",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
                SectionTitle("Klangquellen")
            }
            items(credits) { c ->
                Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                    Text(c.sound, style = MaterialTheme.typography.titleMedium)
                    Text(c.source, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                    Text("${c.author} · ${c.license}", style = MaterialTheme.typography.bodyMedium, color = Rain.Drop)
                }
            }
            item {
                Text(
                    "Vielen Dank an alle, die ihre Aufnahmen frei zur Verfügung stellen.",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
            }
        }
    }
}
