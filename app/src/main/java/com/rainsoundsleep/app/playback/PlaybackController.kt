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
import com.rainsoundsleep.app.data.Mix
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
import kotlinx.coroutines.flow.first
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
)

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

    init {
        scope.launch {
            repo.settings.collect { s ->
                settings = s
                engine.mixer.master = s.masterVolume
            }
        }
        scope.launch {
            val saved = repo.currentMix.first()
            if (saved != null && !_state.value.isPlaying) {
                _state.update { it.copy(mix = saved) }
            }
        }
    }

    // ------------------------------------------------------------------ playback

    fun play(mix: Mix? = null) {
        if (mix != null) applyMix(mix, persist = true)
        val s = _state.value
        if (!requestFocus()) return
        val m = engine.mixer
        if (!engine.isRunning) {
            m.setFadeImmediately(0f)
            m.thunder.resetSchedule()
            engine.start()
            m.fadeTo(1f, settings.fadeInSec.toFloat())
        } else {
            m.fadeTo(1f, 1.5f)
        }
        if (!s.isPlaying) {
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
            main.post { if (!_state.value.isPlaying) engine.stop() }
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
        m.thunder.level = mix.thunderLevel
        m.thunder.frequency = mix.thunderFrequency
        m.thunder.distance = mix.thunderDistance
        if (mix.thunderOn && !m.thunder.enabled) m.thunder.resetSchedule()
        m.thunder.enabled = mix.thunderOn
        _state.update { it.copy(mix = mix) }
        if (persist) {
            saveJob?.cancel()
            saveJob = scope.launch {
                delay(600) // debounce slider drags
                repo.saveCurrentMix(mix)
            }
        }
    }

    fun strikeThunder() {
        if (!_state.value.isPlaying) return
        engine.mixer.thunder.strikeNow()
    }

    fun setMasterVolume(v: Float) {
        engine.mixer.master = v
        scope.launch { repo.updateSettings { it.copy(masterVolume = v) } }
    }

    // ------------------------------------------------------------------ sleep timer

    fun setTimer(minutes: Int) {
        timerChosen = true
        if (minutes <= 0) {
            timerEndAt = null
            timerPausedRemaining = null
            cancelFadeOut()
            _state.update { it.copy(timerRemainingMs = null, timerTotalMs = 0) }
            return
        }
        startTimer(minutes * 60_000L)
    }

    fun addTime(minutes: Int) {
        timerChosen = true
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
        val st = _state.value
        val end = timerEndAt
        val sessionMin = (sessionMs + (playingSince?.let { SystemClock.elapsedRealtime() - it } ?: 0L)) / 60000f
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
}
