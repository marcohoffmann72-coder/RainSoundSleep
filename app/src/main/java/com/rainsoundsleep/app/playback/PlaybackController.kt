package com.rainsoundsleep.app.playback

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.rainsoundsleep.app.audio.AudioEngine
import com.rainsoundsleep.app.audio.LayerKind
import com.rainsoundsleep.app.audio.SoundCatalog
import com.rainsoundsleep.app.data.Mix
import com.rainsoundsleep.app.widget.Widgets
import com.rainsoundsleep.app.data.Presets
import com.rainsoundsleep.app.data.Repository
import com.rainsoundsleep.app.data.Session
import com.rainsoundsleep.app.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerState(
    val isPlaying: Boolean = false,
    val mix: Mix = Presets.default,
    /** Timer: remaining milliseconds (null = no timer). */
    val timerRemainingMs: Long? = null,
    val timerTotalMs: Long = 0,
    val fadingOut: Boolean = false,
    /** Minutes listened in the running session. */
    val sessionMinutes: Float = 0f,
    /** Breathing exercise ("Atem-Regen") running, with remaining time. */
    val breathing: Boolean = false,
    val breathRemainingMs: Long = 0,
    val breathTotalMs: Long = 0,
    val breathPatternName: String = "",
    /** "Sanft aufwachen": wall clock time (ms) at which the birds are fully awake. */
    val wakeAt: Long? = null,
)

/** A breathing rhythm: seconds for inhale, hold, exhale, hold. */
data class BreathPattern(
    val name: String,
    val subtitle: String,
    val seconds: FloatArray,
    /** the second phase is a short extra in-breath (physiological sigh), not a hold */
    val doubleInhale: Boolean = false,
) {
    val perMinute: Float get() = 60f / seconds.sum()

    companion object {
        val all = listOf(
            BreathPattern("Kohärenz", "5 s ein · 5 s aus – etwa 6 Atemzüge pro Minute", floatArrayOf(5f, 0f, 5f, 0f)),
            BreathPattern("Entspannt", "4 s ein · 6 s aus – langes Ausatmen beruhigt", floatArrayOf(4f, 0f, 6f, 0f)),
            BreathPattern("4-7-8", "4 s ein · 7 s halten · 8 s aus – zum Einschlafen", floatArrayOf(4f, 7f, 8f, 0f)),
            BreathPattern("Box", "4 · 4 · 4 · 4 – Fokus bei Anspannung", floatArrayOf(4f, 4f, 4f, 4f)),
            BreathPattern(
                "Seufzer-Atmung",
                "2 s ein · 1 s nachatmen · 6 s aus – senkte in einer Stanford-Studie (2023) Angst und hob die Stimmung stärker als Meditation",
                floatArrayOf(2.5f, 1f, 6f, 0f), doubleInhale = true,
            ),
        )
    }
}

/**
 * The single place that controls playback. Lives as long as the process; the UI, the notification and
 * the media session all talk to it. [PlaybackService] only keeps the process in the foreground.
 */
class PlaybackController(
    private val context: Context,
    private val repo: Repository,
    private val scope: CoroutineScope,
) {
    val engine = AudioEngine(context)
    private val main = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var wakeLock: PowerManager.WakeLock? = null

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** Emitted when the sleep timer has finished and the app should close itself. */
    private val _finish = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val finishRequests: SharedFlow<Unit> = _finish

    /** Lightning flashes (intensity 0..1). The thunder follows after a distance dependent delay. */
    private val _lightning = MutableSharedFlow<Float>(extraBufferCapacity = 4)
    val lightning: SharedFlow<Float> = _lightning

    private var breathEndAt: Long? = null
    /** What played before a breathing exercise replaced it (restored afterwards), and whether it played. */
    private var beforeBreath: Mix? = null
    private var beforeBreathPlaying = false
    private var stormStart = 0L

    /** How long the last start took until the rain could be heard (diagnosis in the settings). */
    data class StartInfo(val ms: Long, val output: String, val warm: Boolean)
    private val _startInfo = MutableStateFlow<StartInfo?>(null)
    val startInfo: StateFlow<StartInfo?> = _startInfo.asStateFlow()
    private var playPressedAt = 0L
    private var warmStart = false

    /** After a pause the audio output stays open for a while: Bluetooth stays connected and Play is instant. */
    private val idleStop = Runnable { if (!_state.value.isPlaying) engine.stop() }

    @Volatile var settings: Settings = Settings()
        private set

    // timer bookkeeping (elapsedRealtime based, continues while the screen is off)
    private var timerEndAt: Long? = null
    private var timerPausedRemaining: Long? = null
    private var tickJob: Job? = null
    private var playingSince: Long? = null
    private var sessionMs = 0L
    private var sessionStart = 0L
    private var resumeOnFocusGain = false
    private var timerChosen = false // the user (or the default) decided about the timer in this session
    private var focusRequest: AudioFocusRequest? = null
    private var saveJob: Job? = null

    var service: PlaybackService? = null

    /** Settings and the last mix are loaded (needed when the app is started by a widget or shortcut). */
    private val ready = kotlinx.coroutines.CompletableDeferred<Unit>()
    suspend fun awaitReady() = ready.await()

    init {
        engine.mixer.onAudible = { _ ->
            val ms = SystemClock.elapsedRealtime() - playPressedAt
            main.post { _startInfo.value = StartInfo(ms, engine.outputName(), warmStart) }
        }
        engine.mixer.onLightning = { strength, distance ->
            _lightning.tryEmit((strength * (1f - 0.75f * distance)).coerceIn(0.1f, 1f))
        }
        // keep the home screen widget in sync (only when something visible changes)
        scope.launch {
            state.map { listOf(it.isPlaying, it.mix.id + "|" + it.mix.name + "|" + it.mix.icon, it.timerRemainingMs?.let { t -> (t + 59_999) / 60_000 }, it.wakeAt) }
                .distinctUntilChanged()
                .collect { Widgets.refresh(context) }
        }
        scope.launch {
            repo.settings.collect { s ->
                settings = s
                engine.mixer.master = s.masterVolume
                applySound(s)
            }
        }
        scope.launch {
            settings = repo.settings.first()
            val saved = repo.currentMix.first()
            if (!_state.value.isPlaying) {
                // hand the mix to the engine as well (before, only the screen knew it – Play then stayed silent)
                applyMix(saved ?: _state.value.mix, persist = false)
            }
            // start decoding the last mix right away, so "play" is instant
            engine.store.prefetch(recordingsOf(_state.value.mix))
            ready.complete(Unit)
        }
    }

    // ------------------------------------------------------------------ playback

    fun play(mix: Mix? = null) {
        // always make sure the engine plays exactly what the screen shows
        applyMix(mix ?: _state.value.mix, persist = mix != null)
        val s = _state.value
        if (!requestFocus()) return
        val m = engine.mixer
        main.removeCallbacks(idleStop)
        playPressedAt = SystemClock.elapsedRealtime()
        engine.store.prefetch(recordingsOf(s.mix))
        if (!engine.isRunning) {
            warmStart = false
            m.setFadeImmediately(0f)
            m.thunder.resetSchedule()
            m.startGate()
            m.fadeTo(1f, settings.fadeInSec.toFloat())
            engine.start()
        } else if (!s.isPlaying) {
            warmStart = true
            m.startGate()
            m.fadeTo(1f, minOf(settings.fadeInSec.toFloat(), 2f))
        } else {
            m.fadeTo(1f, 1.5f)
        }
        if (!s.isPlaying) {
            if (stormStart == 0L) stormStart = SystemClock.elapsedRealtime()
            playingSince = SystemClock.elapsedRealtime()
            if (sessionStart == 0L) sessionStart = System.currentTimeMillis()
        }
        acquireWakeLock()
        // resume a paused timer, or start the default timer for a fresh session
        timerPausedRemaining?.let { timerEndAt = SystemClock.elapsedRealtime() + it }
        timerPausedRemaining = null
        if (!timerChosen) {
            timerChosen = true
            if (timerEndAt == null && settings.defaultTimerMin > 0) startTimer(settings.defaultTimerMin * 60_000L)
        }
        _state.update { it.copy(isPlaying = true, fadingOut = false) }
        ensureTicking()
        ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java))
    }

    /** Pause with a short fade. [transient]: paused because of a phone call etc. */
    fun pause(transient: Boolean = false) {
        if (!_state.value.isPlaying) return
        accumulateListening()
        // freeze the timer while paused
        timerEndAt?.let { timerPausedRemaining = (it - SystemClock.elapsedRealtime()).coerceAtLeast(1000) }
        timerEndAt = null
        _state.update { it.copy(isPlaying = false, fadingOut = false, timerRemainingMs = timerPausedRemaining) }
        engine.mixer.fadeTo(0f, 1.2f) {
            main.post {
                main.removeCallbacks(idleStop)
                if (!_state.value.isPlaying) main.postDelayed(idleStop, KEEP_ALIVE_MS)
            }
        }
        releaseWakeLock()
        if (!transient) abandonFocus()
        resumeOnFocusGain = transient
    }

    fun toggle() = if (_state.value.isPlaying) pause() else play()

    /** Stops everything, saves the session and removes the notification. */
    fun stopAll(closeApp: Boolean = false) {
        accumulateListening()
        flushSession()
        tickJob?.cancel()
        timerEndAt = null
        timerPausedRemaining = null
        timerChosen = false
        stormStart = 0L
        _state.update { it.copy(wakeAt = null) }
        beforeBreath?.let { applyMix(it) } // remember the listener's own mix, not the breathing sound
        beforeBreath = null
        stopBreathing()
        engine.mixer.windDown = 0f
        main.removeCallbacks(idleStop)
        engine.stop()
        engine.store.clear()
        releaseWakeLock()
        abandonFocus()
        _state.update { it.copy(isPlaying = false, fadingOut = false, timerRemainingMs = null, timerTotalMs = 0, sessionMinutes = 0f) }
        service?.shutdown()
        if (closeApp) _finish.tryEmit(Unit)
    }

    // ------------------------------------------------------------------ mix

    /** Applies a mix live (sliders in the mixer call this on every change). */
    fun applyMix(mix: Mix, persist: Boolean = true) {
        val m = engine.mixer
        m.setVolumes(mix.volumes)
        m.indoor = mix.indoor
        m.liveliness = mix.liveliness
        m.warmth = mix.warmth
        m.gentle = mix.gentle
        if (!mix.windDown) m.windDown = 0f
        m.thunder.level = mix.thunderLevel
        m.thunder.frequency = mix.thunderFrequency
        m.thunder.distance = mix.thunderDistance
        if (mix.thunderOn && !m.thunder.enabled) m.thunder.resetSchedule()
        m.thunder.enabled = mix.thunderOn
        engine.store.prefetch(recordingsOf(mix))
        _state.update { it.copy(mix = mix) }
        stormTick(_state.value)
        if (persist) {
            saveJob?.cancel()
            saveJob = scope.launch {
                delay(600) // debounce slider drags
                repo.saveCurrentMix(mix)
            }
        }
    }

    private fun recordingsOf(mix: Mix): List<String> =
        mix.volumes.filter { it.value > 0.001f && SoundCatalog.byId[it.key]?.kind == LayerKind.RECORDING }
            .entries.sortedByDescending { it.value }.map { it.key }

    // ------------------------------------------------------------------ breathing

    /** Starts the breathing exercise: the rain swells while breathing in and softens while breathing out. */
    fun startBreathing(pattern: BreathPattern, minutes: Int) {
        val m = engine.mixer
        val mix = _state.value.mix
        // a storm is not a good companion for a breathing exercise
        val chosen = Presets.breathSounds.getOrNull(settings.breathSound)
        if (!_state.value.breathing) {
            beforeBreath = if (chosen != null && _state.value.mix.id != chosen.id) _state.value.mix else null
            beforeBreathPlaying = _state.value.isPlaying
        }
        when {
            chosen != null -> if (_state.value.mix.id != chosen.id || !_state.value.isPlaying) play(chosen)
            // "my mix" – but a storm is not a good companion for a breathing exercise
            mix.thunderOn || mix.activeLayerCount == 0 -> play(Presets.breath)
            !_state.value.isPlaying -> play()
        }
        m.breathPattern = pattern.seconds.copyOf()
        m.breathDouble = pattern.doubleInhale
        m.restartBreath()
        m.breathOn = true
        val ms = minutes * 60_000L
        breathEndAt = SystemClock.elapsedRealtime() + ms
        _state.update { it.copy(breathing = true, breathRemainingMs = ms, breathTotalMs = ms, breathPatternName = pattern.name) }
        ensureTicking()
    }

    fun stopBreathing() {
        val wasBreathing = _state.value.breathing
        engine.mixer.breathOn = false
        breathEndAt = null
        _state.update { it.copy(breathing = false, breathRemainingMs = 0) }
        // the exercise had its own sound: bring back what was there before
        val before = beforeBreath
        beforeBreath = null
        if (wasBreathing && before != null) {
            if (beforeBreathPlaying && _state.value.isPlaying) play(before)
            else {
                applyMix(before)
                pause()
            }
        }
    }

    /** Stage 0 inhale, 1 hold, 2 exhale, 3 hold and progress within it; read by the UI every frame. */
    fun breathPhase(): Pair<Int, Float> = engine.mixer.breathStage to engine.mixer.breathProgress

    /** Rendering runs ahead of what is heard by about the output buffer (~250 ms) plus the device latency. */
    fun breathClock(): Pair<com.rainsoundsleep.app.audio.Mixer.BreathStamp?, Double> = engine.mixer.breathStamp to (engine.latencySec ?: 0.28)

    fun strikeThunder() {
        if (!_state.value.isPlaying) return
        engine.mixer.thunder.strikeNow()
    }

    /** Hands the listener's sound settings to the engine (also used live while a slider moves). */
    fun applySound(s: Settings) {
        val u = engine.mixer.userSound
        u.bassDb = s.soundBass
        u.trebleDb = s.soundTreble
        u.width = s.soundWidth
        u.crossfeed = s.crossfeed
        u.speaker = s.speakerMode
        engine.mixer.nightComp = s.nightComp
        // a phone speaker is mono: the wide voice would partly cancel there
        engine.mixer.spread = if (s.speakerMode) minOf(s.soundSpread, 0.3f) else s.soundSpread
        engine.mixer.room.amount = s.soundRoom
        engine.mixer.breathCue = s.breathCue
    }

    private var volumeJob: Job? = null

    /** Applied at once; saved only when the slider rests (every save rewrites the whole data file). */
    fun setMasterVolume(v: Float) {
        engine.mixer.master = v
        settings = settings.copy(masterVolume = v)
        volumeJob?.cancel()
        volumeJob = scope.launch {
            delay(600)
            repo.updateSettings { it.copy(masterVolume = v) }
        }
    }

    // ------------------------------------------------------------------ sleep timer

    fun setTimer(minutes: Int) {
        timerChosen = true
        cancelWake()
        if (minutes <= 0) {
            timerEndAt = null
            timerPausedRemaining = null
            cancelFadeOut()
            engine.mixer.windDown = 0f
            _state.update { it.copy(timerRemainingMs = null, timerTotalMs = 0) }
            return
        }
        startTimer(minutes * 60_000L)
    }

    /** Timer that ends at a clock time (tomorrow if the time has already passed today). */
    fun setTimerUntil(hour: Int, minute: Int) {
        timerChosen = true
        cancelWake()
        val now = java.util.Calendar.getInstance()
        val target = (now.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour); set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            if (!after(now)) add(java.util.Calendar.DAY_OF_MONTH, 1)
        }
        startTimer(target.timeInMillis - now.timeInMillis)
    }

    // ------------------------------------------------------------------ gentle wake-up

    /**
     * "Sanft aufwachen": the rain runs through the night (no sleep timer). From [WAKE_LEAD_MS] before the
     * chosen time it gets lighter and morning birds wake up; half an hour after it the app stops.
     */
    fun setWake(hour: Int, minute: Int) {
        timerChosen = true
        timerEndAt = null
        timerPausedRemaining = null
        cancelFadeOut()
        val now = java.util.Calendar.getInstance()
        val target = (now.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour); set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            if (!after(now)) add(java.util.Calendar.DAY_OF_MONTH, 1)
        }
        engine.mixer.windDown = 0f
        _state.update { it.copy(wakeAt = target.timeInMillis, timerRemainingMs = null, timerTotalMs = 0) }
        engine.store.prefetch(listOf("birds"))
        ensureTicking()
    }

    fun cancelWake() {
        if (_state.value.wakeAt == null) return
        _state.update { it.copy(wakeAt = null) }
        applyMix(_state.value.mix, persist = false) // undo the morning changes
    }

    private fun wakeTick(st: PlayerState) {
        val wake = st.wakeAt ?: return
        if (!st.isPlaying) return
        val now = System.currentTimeMillis()
        if (now > wake + WAKE_AFTER_MS) {
            stopAll(closeApp = false)
            return
        }
        val p = ((now - (wake - WAKE_LEAD_MS)).toFloat() / WAKE_LEAD_MS).coerceIn(0f, 1f)
        if (p <= 0f) return
        val m = engine.mixer
        val mix = st.mix
        val vols = mix.volumes.mapValues { (id, v) -> if (id == "birds") v else v * (1f - 0.6f * p) }.toMutableMap()
        vols["birds"] = maxOf(mix.volumes["birds"] ?: 0f, 0.75f * p)
        m.setVolumes(vols)
        m.warmth = mix.warmth * (1f - p)
        m.windDown = 0f
        m.thunder.enabled = false
        m.liveliness = mix.liveliness * (1f - p) + 0.4f * p
    }

    // ------------------------------------------------------------------ storm passing

    private fun stormTick(st: PlayerState) {
        val mix = st.mix
        if (!mix.thunderOn || !mix.stormPass || !st.isPlaying || stormStart == 0L) return
        val t = (SystemClock.elapsedRealtime() - stormStart).toDouble() / STORM_PERIOD_MS
        // 0 = far away, 1 = closest; the storm starts far away and keeps coming back
        val close = kotlin.math.sin(Math.PI * (t % 1.0)).let { (it * it).toFloat() }
        val m = engine.mixer
        m.thunder.distance = mix.thunderDistance + (1f - mix.thunderDistance) * (1f - close)
        m.thunder.frequency = (mix.thunderFrequency * (0.35f + 0.9f * close)).coerceIn(0.05f, 1f)
    }

    fun addTime(minutes: Int) {
        timerChosen = true
        _state.value.wakeAt?.let { wake ->
            // in the morning "+15 min" means: let me sleep a little longer
            val later = maxOf(wake, System.currentTimeMillis() + WAKE_LEAD_MS) + minutes * 60_000L
            _state.update { it.copy(wakeAt = later) }
            applyMix(_state.value.mix, persist = false)
            return
        }
        val remaining = currentRemaining() ?: 0L
        startTimer(remaining + minutes * 60_000L)
    }

    private fun startTimer(ms: Long) {
        cancelFadeOut()
        if (_state.value.isPlaying) {
            timerEndAt = SystemClock.elapsedRealtime() + ms
            timerPausedRemaining = null
        } else {
            timerEndAt = null
            timerPausedRemaining = ms
        }
        _state.update { it.copy(timerRemainingMs = ms, timerTotalMs = ms) }
        ensureTicking()
    }

    private fun currentRemaining(): Long? =
        timerEndAt?.let { it - SystemClock.elapsedRealtime() } ?: timerPausedRemaining

    private fun cancelFadeOut() {
        if (_state.value.fadingOut) {
            _state.update { it.copy(fadingOut = false) }
            if (_state.value.isPlaying) engine.mixer.fadeTo(1f, 3f)
        }
    }

    private fun ensureTicking() {
        if (tickJob?.isActive == true) return
        tickJob = scope.launch {
            while (isActive) {
                tick()
                delay(1000)
            }
        }
    }

    private fun tick() {
        breathEndAt?.let { end ->
            val left = end - SystemClock.elapsedRealtime()
            if (left <= 0) stopBreathing() else _state.update { it.copy(breathRemainingMs = left) }
        }
        wakeTick(_state.value)
        stormTick(_state.value)
        val st = _state.value
        val end = timerEndAt
        // whole minutes only: the state (and with it every screen) then changes once a minute without a timer, not every second
        val sessionMin = ((sessionMs + (playingSince?.let { SystemClock.elapsedRealtime() - it } ?: 0L)) / 60000L).toFloat()
        if (end != null && st.isPlaying) {
            val remaining = end - SystemClock.elapsedRealtime()
            val fadeMs = settings.fadeOutSec * 1000L
            if (remaining <= 0) {
                stopAll(closeApp = settings.closeAppOnTimerEnd)
                return
            }
            if (remaining <= fadeMs && !st.fadingOut) {
                engine.mixer.fadeTo(0f, remaining / 1000f)
                _state.update { it.copy(fadingOut = true) }
            }
            // "Einschlaf-Kurve": over the timer the sound gets quieter and darker
            if (st.mix.windDown && st.timerTotalMs > 0) {
                val p = 1f - remaining.toFloat() / st.timerTotalMs
                engine.mixer.windDown = ((p - 0.15f) / 0.85f).coerceIn(0f, 1f)
            }
            _state.update { it.copy(timerRemainingMs = remaining, sessionMinutes = sessionMin) }
        } else {
            _state.update { it.copy(sessionMinutes = sessionMin) }
        }
    }

    // ------------------------------------------------------------------ statistics

    private fun accumulateListening() {
        playingSince?.let { sessionMs += SystemClock.elapsedRealtime() - it }
        playingSince = null
    }

    private fun flushSession() {
        val minutes = sessionMs / 60000f
        val start = sessionStart
        val name = _state.value.mix.name
        sessionMs = 0L
        sessionStart = 0L
        if (start > 0 && minutes >= 0.5f) scope.launch { repo.addSession(Session(start, minutes, name)) }
    }

    // ------------------------------------------------------------------ audio focus & wake lock

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        main.post {
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> pause(transient = false)
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (_state.value.isPlaying) pause(transient = true)
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> engine.mixer.duck = 0.3f
                AudioManager.AUDIOFOCUS_GAIN -> {
                    engine.mixer.duck = 1f
                    if (resumeOnFocusGain) {
                        resumeOnFocusGain = false
                        play()
                    }
                }
            }
        }
    }

    private fun requestFocus(): Boolean {
        if (settings.mixWithOthers) return true
        if (focusRequest != null) return true
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setOnAudioFocusChangeListener(focusListener, main)
            .setWillPauseWhenDucked(false)
            .build()
        val granted = audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (granted) focusRequest = req
        return granted
    }

    private fun abandonFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RainSoundSleep:playback").apply {
            setReferenceCounted(false)
            acquire(16 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    companion object {
        private const val KEEP_ALIVE_MS = 45_000L
        private const val WAKE_LEAD_MS = 15 * 60_000L
        private const val WAKE_AFTER_MS = 30 * 60_000L
        private const val STORM_PERIOD_MS = 32 * 60_000L
    }
}
