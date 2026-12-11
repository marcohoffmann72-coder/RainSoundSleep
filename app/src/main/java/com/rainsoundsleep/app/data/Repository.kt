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
    }

    val alarms: Flow<List<Alarm>> = context.store.data.map { Alarm.listFromJson(it[K.alarms]) }.distinctUntilChanged()
    val snooze: Flow<Snooze?> = context.store.data.map { Snooze.fromJson(it[K.snooze]) }.distinctUntilChanged()

    suspend fun updateAlarms(transform: (List<Alarm>) -> List<Alarm>) {
        context.store.edit { it[K.alarms] = Alarm.listToJson(transform(Alarm.listFromJson(it[K.alarms]))) }
    }

    suspend fun setSnooze(s: Snooze?) {
        context.store.edit { if (s == null) it.remove(K.snooze) else it[K.snooze] = s.toJson() }
    }

    val ratings: Flow<List<SleepRating>> = context.store.data.map { SleepRating.listFromJson(it[K.ratings]) }.distinctUntilChanged()
    val worries: Flow<List<Worry>> = context.store.data.map { Worry.listFromJson(it[K.worries]) }.distinctUntilChanged()

    suspend fun addRating(r: SleepRating) {
        context.store.edit {
            val list = SleepRating.listFromJson(it[K.ratings]).filterNot { x -> x.night == r.night } + r
            it[K.ratings] = SleepRating.listToJson(list.takeLast(400))
        }
    }

    suspend fun updateWorries(transform: (List<Worry>) -> List<Worry>) {
        context.store.edit { it[K.worries] = Worry.listToJson(transform(Worry.listFromJson(it[K.worries]))) }
    }

    val favorites: Flow<List<Mix>> = context.store.data.map { Mix.listFromJson(it[K.favorites]) }.distinctUntilChanged()
    val settings: Flow<Settings> = context.store.data.map { Settings.fromJson(it[K.settings]) }.distinctUntilChanged()
    val sessions: Flow<List<Session>> = context.store.data.map { Session.listFromJson(it[K.sessions]) }.distinctUntilChanged()
    val currentMix: Flow<Mix?> = context.store.data.map { p ->
        p[K.current]?.let { runCatching { Mix.fromJson(org.json.JSONObject(it)) }.getOrNull() }
    }.distinctUntilChanged()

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
