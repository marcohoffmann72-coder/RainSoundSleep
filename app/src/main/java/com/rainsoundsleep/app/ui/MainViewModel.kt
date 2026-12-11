package com.rainsoundsleep.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rainsoundsleep.app.RainApp
import com.rainsoundsleep.app.data.Mix
import com.rainsoundsleep.app.data.Settings
import com.rainsoundsleep.app.data.Alarm
import com.rainsoundsleep.app.data.Snooze
import com.rainsoundsleep.app.alarm.AlarmScheduler
import com.rainsoundsleep.app.alarm.AlarmService
import com.rainsoundsleep.app.data.SleepJournal
import com.rainsoundsleep.app.data.SleepRating
import com.rainsoundsleep.app.data.Worry
import com.rainsoundsleep.app.playback.BreathPattern
import kotlinx.coroutines.flow.combine
import com.rainsoundsleep.app.data.Stats
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val rain = app as RainApp
    private val repo = rain.repository
    val controller = rain.controller

    val player = controller.state
    val favorites: StateFlow<List<Mix>> = repo.favorites.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val settings: StateFlow<Settings> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val stats: StateFlow<Stats> = repo.sessions.map { Stats.from(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Stats.from(emptyList()))

    val ratings: StateFlow<List<SleepRating>> = repo.ratings.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val worries: StateFlow<List<Worry>> = repo.worries.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val pendingRating: StateFlow<String?> = combine(repo.sessions, repo.ratings) { s, r -> SleepJournal.pendingRating(s, r) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val lightning = controller.lightning

    // ------------------------------------------------------------------ alarm clock
    val alarms: StateFlow<List<Alarm>> = repo.alarms.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val snooze: StateFlow<Snooze?> = repo.snooze.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** A tab requested from outside (status bar alarm icon, notification). */
    val requestedTab = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)


    fun newAlarm(): Alarm = Alarm(id = (alarms.value.maxOfOrNull { it.id } ?: 0) + 1)

    fun saveAlarm(a: Alarm) = viewModelScope.launch {
        repo.updateAlarms { l -> if (l.any { it.id == a.id }) l.map { if (it.id == a.id) a else it } else l + a }
        AlarmScheduler.reschedule(getApplication<Application>())
    }

    fun deleteAlarm(a: Alarm) = viewModelScope.launch {
        repo.updateAlarms { l -> l.filterNot { it.id == a.id } }
        if (snooze.value?.alarmId == a.id) repo.setSnooze(null)
        AlarmScheduler.reschedule(getApplication<Application>())
    }

    fun setAlarmEnabled(a: Alarm, on: Boolean) = saveAlarm(a.copy(enabled = on, skipUntil = 0))

    /** Skip the next ringing of a repeating alarm (e.g. a day off). */
    fun skipNext(a: Alarm) {
        val next = a.copy(skipUntil = 0).nextTrigger(System.currentTimeMillis()) ?: return
        saveAlarm(a.copy(skipUntil = next + 60_000L))
    }

    fun unskip(a: Alarm) = saveAlarm(a.copy(skipUntil = 0))

    fun testAlarm(a: Alarm) = AlarmService.ring(getApplication<Application>(), a, snoozes = 0, test = true)

    fun cancelSnooze() = viewModelScope.launch {
        repo.setSnooze(null)
        AlarmScheduler.reschedule(getApplication<Application>())
    }

    /** One-time alarm, e.g. from the sleep calculator. */
    fun quickAlarm(at: Long) {
        val t = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault())
        saveAlarm(newAlarm().copy(hour = t.hour, minute = t.minute, days = 0, label = "Ausgeschlafen"))
    }

    fun updateSettingsAndReplan(transform: (Settings) -> Settings) = viewModelScope.launch {
        repo.updateSettings(transform)
        AlarmScheduler.reschedule(getApplication<Application>())
    }

    fun play(mix: Mix) = controller.play(mix)
    fun setTimerUntil(h: Int, m: Int) = controller.setTimerUntil(h, m)
    fun setWake(h: Int, m: Int) = controller.setWake(h, m)
    fun cancelWake() = controller.cancelWake()
    val startInfo = controller.startInfo
    fun startBreathing(p: BreathPattern, minutes: Int) = controller.startBreathing(p, minutes)
    fun stopBreathing() = controller.stopBreathing()

    fun rateNight(rating: Int, mixName: String) = viewModelScope.launch {
        repo.addRating(SleepRating(SleepJournal.nightKey(System.currentTimeMillis()), rating, mixName))
    }

    fun addWorry(text: String) = viewModelScope.launch {
        if (text.isNotBlank()) repo.updateWorries { it + Worry(System.currentTimeMillis(), text.trim().take(200)) }
    }

    fun toggleWorry(w: Worry) = viewModelScope.launch {
        repo.updateWorries { l -> l.map { if (it.id == w.id) it.copy(done = !it.done) else it } }
    }

    fun deleteWorry(w: Worry) = viewModelScope.launch { repo.updateWorries { l -> l.filterNot { it.id == w.id } } }
    fun clearDoneWorries() = viewModelScope.launch { repo.updateWorries { l -> l.filterNot { it.done } } }
    fun toggle() = controller.toggle()
    fun stop() = controller.stopAll()
    fun setTimer(min: Int) = controller.setTimer(min)
    fun addTime(min: Int) = controller.addTime(min)
    fun strike() = controller.strikeThunder()
    fun updateMix(mix: Mix) = controller.applyMix(mix)
    fun setMaster(v: Float) = controller.setMasterVolume(v)

    fun isFavorite(mix: Mix, favs: List<Mix>) = favs.any { it.id == mix.id || it.sameSoundAs(mix) }

    fun saveFavorite(mix: Mix, name: String) = viewModelScope.launch {
        val fav = mix.copy(id = "fav_" + UUID.randomUUID(), name = name.ifBlank { mix.name })
        repo.updateFavorites { it + fav }
        // the current mix now carries the favourite's name
        if (player.value.mix.sameSoundAs(mix)) controller.applyMix(player.value.mix.copy(name = fav.name, id = fav.id))
    }

    fun toggleFavorite(mix: Mix) = viewModelScope.launch {
        repo.updateFavorites { list ->
            val existing = list.firstOrNull { it.id == mix.id || it.sameSoundAs(mix) }
            if (existing != null) list - existing else list + mix.copy(id = "fav_" + UUID.randomUUID())
        }
    }

    fun renameFavorite(mix: Mix, name: String) = viewModelScope.launch {
        repo.updateFavorites { list -> list.map { if (it.id == mix.id) it.copy(name = name) else it } }
    }

    fun deleteFavorite(mix: Mix) = viewModelScope.launch {
        repo.updateFavorites { list -> list.filterNot { it.id == mix.id } }
    }

    fun moveFavorite(mix: Mix, delta: Int) = viewModelScope.launch {
        repo.updateFavorites { list ->
            val i = list.indexOfFirst { it.id == mix.id }
            val j = i + delta
            if (i < 0 || j < 0 || j >= list.size) list
            else list.toMutableList().apply { add(j, removeAt(i)) }
        }
    }

    fun updateSettings(transform: (Settings) -> Settings) = viewModelScope.launch { repo.updateSettings(transform) }

    fun clearStats() = viewModelScope.launch { repo.clearSessions() }
}
