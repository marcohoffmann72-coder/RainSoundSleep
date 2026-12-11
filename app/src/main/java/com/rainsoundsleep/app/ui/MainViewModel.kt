package com.rainsoundsleep.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rainsoundsleep.app.RainApp
import com.rainsoundsleep.app.data.Mix
import com.rainsoundsleep.app.data.Settings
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

    fun play(mix: Mix) = controller.play(mix)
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
