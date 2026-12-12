package com.rainsoundsleep.app.ui

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.rainsoundsleep.app.alarm.AlarmPlayer
import com.rainsoundsleep.app.alarm.AlarmScheduler
import com.rainsoundsleep.app.data.Alarm
import com.rainsoundsleep.app.data.AlarmSounds
import com.rainsoundsleep.app.data.Settings
import com.rainsoundsleep.app.data.SleepCalc
import com.rainsoundsleep.app.data.Snooze
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** "in 7 h 12 min" */
fun untilText(at: Long, now: Long = System.currentTimeMillis()): String {
    val min = ((at - now + 59_999) / 60_000).coerceAtLeast(0)
    val h = min / 60
    val m = min % 60
    return when {
        h >= 24 -> "in ${h / 24} T ${h % 24} h"
        h > 0 -> "in $h h $m min"
        else -> "in $m min"
    }
}

private val alarmFacts = listOf(
    Fact(
        "Sanft statt schrill",
        "Wer mit melodischen, ansteigenden Klängen geweckt wird, berichtet weniger Schlaftrunkenheit als mit schrillem Piepen. " +
            "Darum beginnt der Wecker leise (−35 dB) und wird über die eingestellte Zeit gleichmäßig lauter.",
        "McFarlane et al., PLOS ONE 2020",
    ),
    Fact(
        "Licht weckt mit",
        "Simuliertes Morgenlicht vor und beim Aufwachen verbesserte in Studien Wohlbefinden, Stimmung und Leistung nach dem " +
            "Aufstehen. Der „Sonnenaufgang“ lässt den Bildschirm von fast schwarz bis warmhell aufgehen.",
        "Thompson et al., Eur. J. Appl. Physiol. 2014",
    ),
    Fact(
        "Schlafzyklen",
        "Ein Schlafzyklus dauert etwa 90 Minuten – bei jedem Menschen und in jeder Nacht etwas anders (70–120 min). " +
            "Am Ende eines Zyklus ist der Schlaf leichter. Der Schlafrechner ist deshalb eine Orientierung, kein exakter Plan.",
        "Carskadon & Dement, Principles and Practice of Sleep Medicine",
    ),
    Fact(
        "Schlummern – schlimm?",
        "Kurzes Schlummern (bis ~30 min) schadete in einer Studie gewohnheitsmäßigen Schlummerern nicht und half sogar beim " +
            "Wachwerden. Wer aber jeden Morgen dreimal schlummert, stellt den Wecker besser gleich später – ungestörter Schlaf erholt mehr.",
        "Sundelin et al., J. Sleep Research 2023",
    ),
    Fact(
        "Jeden Tag zur gleichen Zeit",
        "Eine feste Aufstehzeit – auch am Wochenende – stabilisiert die innere Uhr und macht das Einschlafen am Abend leichter. " +
            "Das ist eine der wirksamsten Regeln gegen Schlafprobleme.",
        "S3-Leitlinie Insomnie (DGSM)",
    ),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmScreen(alarms: List<Alarm>, snooze: Snooze?, settings: Settings, vm: MainViewModel) {
    var editing by remember { mutableStateOf<Alarm?>(null) }
    editing?.let { a ->
        AlarmEditor(
            initial = a, isNew = alarms.none { it.id == a.id }, vm = vm,
            onDone = { editing = null },
        )
        return
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000); now = System.currentTimeMillis()
        }
    }
    val next = AlarmScheduler.nextAlarm(alarms, now)
    val pad = Modifier.padding(horizontal = 20.dp)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(230.dp)) {
                SceneArt("night", Modifier.matchParentSize())
                Column(Modifier.statusBarsPadding().padding(20.dp)) {
                    Text("Wecker", style = MaterialTheme.typography.displaySmall, color = Color.White)
                    Text(
                        next?.let { "Nächster Wecker ${weekdayAndTime(it.second)} · ${untilText(it.second, now)}" }
                            ?: "Kein Wecker aktiv",
                        style = MaterialTheme.typography.bodyLarge, color = Color(0xFFD5E2F0),
                    )
                }
            }
        }
        item { PermissionHints(pad) }
        if (snooze != null && snooze.at > now) {
            item {
                Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Bolt.copy(alpha = 0.5f)), modifier = pad.padding(bottom = 10.dp)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Snooze, null, tint = Rain.Bolt)
                        Spacer(Modifier.width(12.dp))
                        Text("Schlummert bis ${clockOf(snooze.at)} Uhr", modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.cancelSnooze() }) { Text("Beenden") }
                    }
                }
            }
        }
        items(alarms.sortedBy { it.hour * 60 + it.minute }, key = { it.id }) { a ->
            AlarmCard(a, now, isNext = next?.first?.id == a.id, vm, onEdit = { editing = a }, modifier = pad)
        }
        item {
            Button(onClick = { editing = vm.newAlarm() }, modifier = pad.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text("Neuer Wecker")
            }
        }
        item { SectionTitle("Schlafrechner", pad) }
        item { SleepCalculator(next?.second, now, vm, pad) }
        item { SectionTitle("Schlafenszeit-Erinnerung", pad) }
        item { BedtimeCard(settings, next?.second, vm, pad) }
        item { SectionTitle("Gut aufwachen", pad) }
        items(alarmFacts) { f -> FactCard(f, pad) }
    }
}

private fun weekdayAndTime(at: Long): String {
    val t = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault())
    val today = java.time.LocalDate.now()
    val day = when (t.toLocalDate()) {
        today -> "heute"
        today.plusDays(1) -> "morgen"
        else -> Alarm.DAY_SHORT[t.dayOfWeek.value - 1]
    }
    return "$day %02d:%02d".format(t.hour, t.minute)
}

@Composable
private fun AlarmCard(a: Alarm, now: Long, isNext: Boolean, vm: MainViewModel, onEdit: () -> Unit, modifier: Modifier) {
    val at = a.nextTrigger(now)
    Surface(
        onClick = onEdit, shape = CardShape,
        color = if (a.enabled) Color(0xFF13213B) else Rain.Card,
        border = BorderStroke(1.dp, if (isNext) Rain.Drop.copy(alpha = 0.6f) else Rain.Line),
        modifier = modifier.padding(bottom = 10.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "%02d:%02d".format(a.hour, a.minute), fontSize = 44.sp, fontWeight = FontWeight.Light,
                        color = if (a.enabled) Rain.Text else Rain.TextDim,
                    )
                    Text(
                        listOf(a.label, a.daysText()).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(checked = a.enabled, onCheckedChange = { vm.setAlarmEnabled(a, it) })
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Alarm.DAY_SHORT.forEachIndexed { i, d ->
                    val on = a.days and (1 shl i) != 0
                    Box(
                        Modifier.size(26.dp).clip(CircleShape)
                            .background(if (on && a.enabled) Rain.Drop.copy(alpha = 0.25f) else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) { Text(d, fontSize = 11.sp, color = if (on) Rain.DropSoft else Rain.TextDim.copy(alpha = 0.5f)) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        !a.enabled -> "Aus"
                        at == null -> ""
                        a.skipUntil > now -> "Übersprungen · dann ${weekdayAndTime(at)}"
                        else -> "Klingelt ${untilText(at, now)} · ${AlarmSounds.byId(a.sound).name}"
                    },
                    style = MaterialTheme.typography.bodyMedium, color = if (isNext) Rain.DropSoft else Rain.TextDim,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (a.enabled && a.repeating) {
                    if (a.skipUntil > now) TextButton(onClick = { vm.unskip(a) }) { Text("Doch klingeln") }
                    else TextButton(onClick = { vm.skipNext(a) }) { Text("Überspringen") }
                }
            }
        }
    }
}

@Composable
private fun SleepCalculator(nextAlarm: Long?, now: Long, vm: MainViewModel, modifier: Modifier) {
    Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            if (nextAlarm != null) {
                Text("Für deinen Wecker um ${clockOf(nextAlarm)} Uhr ins Bett gehen um …", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SleepCalc.bedtimes(nextAlarm).forEach { (cycles, t) ->
                        CalcTile(clockOf(t), "$cycles Zyklen · ${hoursText(cycles * 90)}", Modifier.weight(1f), highlight = cycles == 5, onClick = null)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            Text("Wenn du jetzt einschläfst, aufwachen um …", style = MaterialTheme.typography.bodyLarge)
            Text("Tippe auf eine Zeit, um dafür einen Wecker zu stellen.", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepCalc.wakeTimes(now).forEach { (cycles, t) ->
                    CalcTile(clockOf(t), "$cycles Zyklen · ${hoursText(cycles * 90)}", Modifier.weight(1f), highlight = cycles == 5) { vm.quickAlarm(t) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Gerechnet mit 90-Minuten-Zyklen und ${SleepCalc.FALL_ASLEEP_MIN} Minuten zum Einschlafen.",
                style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
            )
        }
    }
}

private fun hoursText(min: Int): String = if (min % 60 == 0) "${min / 60} h" else "${min / 60},5 h"

@Composable
private fun CalcTile(time: String, sub: String, modifier: Modifier, highlight: Boolean, onClick: (() -> Unit)?) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp))
            .background(if (highlight) Rain.Drop.copy(alpha = 0.18f) else Color(0x14FFFFFF))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(time, fontSize = 22.sp, color = if (highlight) Rain.DropSoft else Rain.Text)
        Text(sub, fontSize = 11.sp, color = Rain.TextDim)
    }
}

@Composable
private fun BedtimeCard(settings: Settings, nextAlarm: Long?, vm: MainViewModel, modifier: Modifier) {
    var goal by remember(settings.sleepGoalMin) { mutableIntStateOf(settings.sleepGoalMin) }
    Surface(shape = CardShape, color = Rain.Card, border = BorderStroke(1.dp, Rain.Line), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, null, tint = Rain.Calm)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Erinnere mich ans Schlafengehen", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "30 Minuten vor der Schlafenszeit – mit einem Knopf, der gleich den Regen startet.",
                        style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                    )
                }
                Switch(checked = settings.bedtimeReminder, onCheckedChange = { on -> vm.updateSettingsAndReplan { it.copy(bedtimeReminder = on) } })
            }
            Spacer(Modifier.height(8.dp))
            Text("Schlafziel: ${hoursText(goal)}")
            RainSlider(
                value = goal.toFloat(), onValueChange = { goal = (it / 30f).roundToInt() * 30 },
                onValueChangeFinished = { vm.updateSettingsAndReplan { it.copy(sleepGoalMin = goal) } },
                valueRange = 360f..600f, steps = 7,
            )
            if (nextAlarm != null) {
                val bed = nextAlarm - (goal + SleepCalc.FALL_ASLEEP_MIN) * 60_000L
                Text(
                    "Schlafenszeit für den nächsten Wecker: ${clockOf(bed)} Uhr" +
                        if (settings.bedtimeReminder) " · Erinnerung um ${clockOf(bed - 30 * 60_000L)} Uhr" else "",
                    style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
                )
            } else {
                Text("Stell einen Wecker, dann rechnet die App deine Schlafenszeit aus.", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
            }
        }
    }
}

// ------------------------------------------------------------------ permissions

/** confirmKey: Android cannot report this setting, so the user confirms it once and the card goes away. */
private data class Hint(val title: String, val text: String, val button: String, val confirmKey: String? = null, val intent: () -> Intent)

private fun hintPrefs(context: Context) = context.getSharedPreferences("alarm_hints", Context.MODE_PRIVATE)

private fun hints(context: Context): List<Hint> {
    val list = ArrayList<Hint>()
    val pkg = Uri.parse("package:" + context.packageName)
    if (!androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()) {
        list += Hint(
            "Benachrichtigungen sind aus", "Ohne sie kann der Wecker nicht über dem Sperrbildschirm erscheinen.", "Erlauben",
        ) {
            Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
        }
    }
    if (!AlarmScheduler.canExact(context)) {
        list += Hint("Genaue Wecker nicht erlaubt", "Ohne diese Erlaubnis kann Android den Wecker um einige Minuten verschieben.", "Erlauben") {
            Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)
        }
    }
    if (Build.VERSION.SDK_INT >= 34 && !context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()) {
        list += Hint(
            "Vollbild-Wecker nicht erlaubt", "Dann erscheint beim Klingeln nur eine Benachrichtigung statt des Weckbildschirms mit Sonnenaufgang.", "Erlauben",
        ) { Intent(AndroidSettings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg) }
    }
    if (!AndroidSettings.canDrawOverlays(context)) {
        list += Hint(
            "Über anderen Apps anzeigen",
            "Damit der Weckbildschirm auch bei ausgeschaltetem Display angezeigt wird, statt nur Ton abzuspielen.", "Erlauben",
        ) { Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg) }
    }
    val pm = context.getSystemService(PowerManager::class.java)
    if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
        list += Hint(
            "Akku-Optimierung aktiv", "Manche Handys beenden Apps im Hintergrund. Für einen zuverlässigen Wecker die Optimierung abschalten.", "Abschalten",
        ) {
            @Suppress("BatteryLife")
            Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)
        }
    }
    val brand = Build.MANUFACTURER.lowercase()
    if (brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")) {
        list += Hint(
            "Xiaomi: Autostart erlauben",
            "Auf Xiaomi-Handys muss „Autostart“ für RainSoundSleep an sein, sonst klingelt der Wecker nach einem Neustart nicht. " +
                "Außerdem unter Akku: „Keine Einschränkungen“ wählen.",
            "Öffnen", confirmKey = "xiaomi_autostart",
        ) {
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        }
        list += Hint(
            "Xiaomi: Weckbildschirm erlauben",
            "Unter „Weitere Berechtigungen“ bitte „Auf dem Sperrbildschirm anzeigen“ und „Pop-up-Fenster beim Ausführen im Hintergrund anzeigen“ erlauben. " +
                "Sonst bleibt der Bildschirm aus und nur der Ton läuft.",
            "Öffnen", confirmKey = "xiaomi_popup",
        ) {
            Intent("miui.intent.action.APP_PERM_EDITOR").setClassName(
                "com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity",
            ).putExtra("extra_pkgname", context.packageName)
        }
    }
    val prefs = hintPrefs(context)
    return list.filter { it.confirmKey == null || !prefs.getBoolean(it.confirmKey, false) }
}

@Composable
private fun PermissionHints(modifier: Modifier) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(hints(context)) }
    LifecycleResumeEffect(Unit) {
        list = hints(context)
        onPauseOrDispose { }
    }
    list.forEach { h ->
        Surface(
            shape = CardShape, color = Color(0xFF2A2116), border = BorderStroke(1.dp, Rain.Bolt.copy(alpha = 0.35f)),
            modifier = modifier.padding(top = 10.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Warning, null, tint = Rain.Bolt)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(h.title, style = MaterialTheme.typography.titleMedium)
                    Text(h.text, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
                }
                Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = {
                    try {
                        context.startActivity(h.intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                        context.startActivity(
                            Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Text(h.button) }
                if (h.confirmKey != null) {
                    TextButton(onClick = {
                        hintPrefs(context).edit().putBoolean(h.confirmKey, true).apply()
                        list = hints(context)
                    }) { Text("Erledigt", color = Rain.Calm) }
                }
                }
            }
        }
    }
    if (list.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
    } else {
        Row(modifier.padding(top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, null, tint = Rain.Calm, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Wecker zuverlässig eingerichtet", style = MaterialTheme.typography.bodyMedium, color = Rain.Calm)
        }
    }
}

// ------------------------------------------------------------------ editor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AlarmEditor(initial: Alarm, isNew: Boolean, vm: MainViewModel, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    val context = LocalContext.current
    var a by remember { mutableStateOf(initial) }
    val time = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    var previewing by rememberSaveable { mutableStateOf(false) }
    val preview = remember { AlarmPlayer(context, alarmStream = false) }
    DisposableEffect(Unit) { onDispose { preview.stop() } }
    LaunchedEffect(previewing, a.sound) {
        if (previewing) preview.start(a.sound, 0.7f) else preview.stop()
    }
    fun current() = a.copy(hour = time.hour, minute = time.minute)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
            Text(if (isNew) "Neuer Wecker" else "Wecker bearbeiten", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TimePicker(
                state = time,
                colors = TimePickerDefaults.colors(
                    clockDialColor = Rain.Card, selectorColor = Rain.Drop, containerColor = Rain.Deep,
                    timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    timeSelectorUnselectedContainerColor = Rain.Card,
                    timeSelectorSelectedContentColor = Rain.DropSoft, timeSelectorUnselectedContentColor = Rain.Text,
                    clockDialSelectedContentColor = Color(0xFF04122B), clockDialUnselectedContentColor = Rain.Text,
                ),
            )
        }
        val at = current().copy(enabled = true, skipUntil = 0).nextTrigger(System.currentTimeMillis())
        Text(
            at?.let { "Klingelt ${weekdayAndTime(it)} – ${untilText(it)}" } ?: "",
            style = MaterialTheme.typography.titleMedium, color = Rain.DropSoft,
        )

        EditorSection("Name")
        OutlinedTextField(
            value = a.label, onValueChange = { v -> a = a.copy(label = v.take(30)) }, singleLine = true,
            placeholder = { Text("z. B. Arbeit, Sport, Medikament") }, modifier = Modifier.fillMaxWidth(),
        )

        EditorSection("Wiederholen")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Alarm.DAY_SHORT.forEachIndexed { i, d ->
                val on = a.days and (1 shl i) != 0
                Box(
                    Modifier.size(42.dp).clip(CircleShape)
                        .background(if (on) Rain.Drop else Color.Transparent)
                        .border(1.dp, if (on) Rain.Drop else Rain.Line, CircleShape)
                        .clickable { a = a.copy(days = a.days xor (1 shl i)) },
                    contentAlignment = Alignment.Center,
                ) { Text(d, color = if (on) Color(0xFF04122B) else Rain.Text, fontWeight = FontWeight.SemiBold) }
            }
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Einmalig" to 0, "Werktags" to 0b0011111, "Wochenende" to 0b1100000, "Täglich" to 0b1111111).forEach { (n, d) ->
                FilterChip(selected = a.days == d, onClick = { a = a.copy(days = d) }, label = { Text(n) }, colors = chipColors())
            }
        }

        EditorSection("Weckklang")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(AlarmSounds.all) { s ->
                val sel = a.sound == s.id
                Surface(
                    onClick = { a = a.copy(sound = s.id) }, shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) Rain.DropSoft else Rain.Line),
                    modifier = Modifier.width(124.dp).height(92.dp), color = Rain.Card,
                ) {
                    Box {
                        SceneArt(s.art, Modifier.matchParentSize(), fadeBottom = false, dim = if (sel) 0.2f else 0.5f, small = true)
                        Text(
                            s.name, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 2,
                            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                        )
                    }
                }
            }
        }
        OutlinedButton(onClick = { previewing = !previewing }, modifier = Modifier.padding(top = 8.dp)) {
            Icon(if (previewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(if (previewing) "Probehören stoppen" else "Probehören")
        }

        EditorSection("Sanft lauter werden")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 1, 3, 5, 10, 15).forEach { m ->
                FilterChip(
                    selected = a.crescendoMin == m, onClick = { a = a.copy(crescendoMin = m) },
                    label = { Text(if (m == 0) "Sofort laut" else "$m min") }, colors = chipColors(),
                )
            }
        }
        Text("Wecker-Lautstärke: ${(a.volume * 100).roundToInt()} %", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
        RainSlider(value = a.volume, onValueChange = { a = a.copy(volume = it) }, valueRange = 0.1f..1f)
        EditorSwitch("Sonnenaufgang", "Der Bildschirm geht über die Zeit des Lauterwerdens wie ein Sonnenaufgang langsam auf.", a.sunrise) {
            a = a.copy(sunrise = it)
        }

        EditorSection("Vibration")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Aus", "Sanft", "Stark").forEachIndexed { i, n ->
                FilterChip(selected = a.vibrate == i, onClick = { a = a.copy(vibrate = i) }, label = { Text(n) }, colors = chipColors())
            }
        }
        Text("Beginnt, wenn der Wecker die halbe Lautstärke erreicht.", style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)

        EditorSection("Schlummern")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 9, 10, 15, 20).forEach { m ->
                FilterChip(selected = a.snoozeMin == m && a.maxSnoozes > 0, onClick = { a = a.copy(snoozeMin = m, maxSnoozes = if (a.maxSnoozes == 0) 3 else a.maxSnoozes) }, label = { Text("$m min") }, colors = chipColors())
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Kein Schlummern" to 0, "1×" to 1, "3×" to 3, "5×" to 5, "Unbegrenzt" to 99).forEach { (n, c) ->
                FilterChip(selected = a.maxSnoozes == c, onClick = { a = a.copy(maxSnoozes = c) }, label = { Text(n) }, colors = chipColors())
            }
        }

        EditorSection("Aufgabe zum Ausschalten")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Keine", "Rechnen leicht", "Rechnen schwer", "3 s gedrückt halten").forEachIndexed { i, n ->
                FilterChip(selected = a.challenge == i, onClick = { a = a.copy(challenge = i) }, label = { Text(n) }, colors = chipColors())
            }
        }
        Text(
            "Für alle, die den Wecker im Halbschlaf ausmachen: erst drei Aufgaben lösen, dann ist Ruhe.",
            style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim,
        )
        EditorSwitch(
            "Wach-Check", "3 Minuten nach dem Ausschalten fragt die App „Bist du wach?“. Ohne Antwort klingelt es nach 2 Minuten erneut.",
            a.wakeCheck,
        ) { a = a.copy(wakeCheck = it) }

        EditorSection("Automatisch aus nach")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15, 30).forEach { m ->
                FilterChip(selected = a.autoStopMin == m, onClick = { a = a.copy(autoStopMin = m) }, label = { Text("$m min") }, colors = chipColors())
            }
        }

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { preview.stop(); vm.saveAlarm(current().copy(enabled = true, skipUntil = 0)); onDone() },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Icon(Icons.Rounded.Alarm, null); Spacer(Modifier.width(8.dp)); Text("Speichern") }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { previewing = false; preview.stop(); vm.testAlarm(current()) }) { Text("Jetzt testen") }
            if (!isNew) TextButton(onClick = { vm.deleteAlarm(initial); onDone() }) { Text("Löschen", color = Color(0xFFFF9C9C)) }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun EditorSection(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = Rain.TextDim, modifier = Modifier.padding(top = 22.dp, bottom = 8.dp))
}

@Composable
private fun EditorSwitch(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Rain.TextDim)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
