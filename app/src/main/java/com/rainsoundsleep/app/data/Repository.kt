package com.rainsoundsleep.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "rainsoundsleep")

class Repository(private val context: Context) {
    private object K {
        val favorites = stringPreferencesKey("favorites")
        val settings = stringPreferencesKey("settings")
        val sessions = stringPreferencesKey("sessions")
        val current = stringPreferencesKey("current_mix")
        val ratings = stringPreferencesKey("ratings")
        val worries = stringPreferencesKey("worries")
        val alarms = stringPreferencesKey("alarms")
        val snooze = stringPreferencesKey("snooze")
        val diary = stringPreferencesKey("diary")
        val lastWake = stringPreferencesKey("last_wake")
    }

    /**
     * Each flow first picks its own raw string and drops unchanged values *before* parsing, so an edit
     * of one key no longer re-parses every list in the store (sessions, diary, ...).
     */
    private fun <T> key(k: Preferences.Key<String>, parse: (String?) -> T): Flow<T> =
        context.store.data.map { it[k] }.distinctUntilChanged().map { parse(it) }
            .flowOn(kotlinx.coroutines.Dispatchers.Default) // JSON parsing never on the UI thread

    val diary: Flow<List<DiaryEntry>> = key(K.diary) { DiaryEntry.listFromJson(it) }

    suspend fun saveDiary(e: DiaryEntry) {
        context.store.edit {
            val list = DiaryEntry.listFromJson(it[K.diary]).filterNot { x -> x.night == e.night } + e
            it[K.diary] = DiaryEntry.listToJson(list.sortedBy { x -> x.night }.takeLast(1000))
        }
    }

    suspend fun deleteDiary(night: Long) {
        context.store.edit { it[K.diary] = DiaryEntry.listToJson(DiaryEntry.listFromJson(it[K.diary]).filterNot { x -> x.night == night }) }
    }

    /** When the alarm was last switched off (for the diary's "aufgewacht"). */
    val lastWake: Flow<Long?> = key(K.lastWake) { it?.toLongOrNull() }

    suspend fun setLastWake(at: Long) {
        context.store.edit { it[K.lastWake] = at.toString() }
    }

    val alarms: Flow<List<Alarm>> = key(K.alarms) { Alarm.listFromJson(it) }
    val snooze: Flow<Snooze?> = key(K.snooze) { Snooze.fromJson(it) }

    suspend fun updateAlarms(transform: (List<Alarm>) -> List<Alarm>) {
        context.store.edit { it[K.alarms] = Alarm.listToJson(transform(Alarm.listFromJson(it[K.alarms]))) }
    }

    suspend fun setSnooze(s: Snooze?) {
        context.store.edit { if (s == null) it.remove(K.snooze) else it[K.snooze] = s.toJson() }
    }

    val ratings: Flow<List<SleepRating>> = key(K.ratings) { SleepRating.listFromJson(it) }
    val worries: Flow<List<Worry>> = key(K.worries) { Worry.listFromJson(it) }

    suspend fun addRating(r: SleepRating) {
        context.store.edit {
            val list = SleepRating.listFromJson(it[K.ratings]).filterNot { x -> x.night == r.night } + r
            it[K.ratings] = SleepRating.listToJson(list.takeLast(400))
        }
    }

    suspend fun updateWorries(transform: (List<Worry>) -> List<Worry>) {
        context.store.edit { it[K.worries] = Worry.listToJson(transform(Worry.listFromJson(it[K.worries]))) }
    }

    val favorites: Flow<List<Mix>> = key(K.favorites) { Mix.listFromJson(it) }
    val settings: Flow<Settings> = key(K.settings) { Settings.fromJson(it) }
    val sessions: Flow<List<Session>> = key(K.sessions) { Session.listFromJson(it) }
    val currentMix: Flow<Mix?> = key(K.current) { s -> s?.let { runCatching { Mix.fromJson(org.json.JSONObject(it)) }.getOrNull() } }

    suspend fun setFavorites(list: List<Mix>) {
        context.store.edit { it[K.favorites] = Mix.listToJson(list) }
    }

    suspend fun updateFavorites(transform: (List<Mix>) -> List<Mix>) {
        context.store.edit { it[K.favorites] = Mix.listToJson(transform(Mix.listFromJson(it[K.favorites]))) }
    }

    suspend fun updateSettings(transform: (Settings) -> Settings) {
        context.store.edit { it[K.settings] = transform(Settings.fromJson(it[K.settings])).toJson() }
    }

    suspend fun saveCurrentMix(mix: Mix) {
        context.store.edit { it[K.current] = mix.toJson().toString() }
    }

    suspend fun addSession(s: Session) {
        if (s.minutes < 0.5f) return
        context.store.edit {
            val list = Session.listFromJson(it[K.sessions]) + s
            it[K.sessions] = Session.listToJson(list.takeLast(500))
        }
    }

    suspend fun clearSessions() {
        context.store.edit { it.remove(K.sessions); it.remove(K.ratings) }
    }
}
