package com.rainsoundsleep.app.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.util.Log
import com.rainsoundsleep.app.audio.AudioEngine
import com.rainsoundsleep.app.data.AlarmSounds

/**
 * Plays a wake-up sound: one of the app's own nature/bowl sounds through its own engine, or the phone's
 * alarm tone. [alarmStream]: on the alarm stream (ringing) or the media stream (preview in the editor).
 */
class AlarmPlayer(private val context: Context, private val alarmStream: Boolean) {
    private var engine: AudioEngine? = null
    private var player: MediaPlayer? = null

    fun start(soundId: String, startGain: Float) {
        stop()
        val sound = AlarmSounds.byId(soundId)
        if (sound.id == "system") {
            startSystem(startGain)
            return
        }
        val e = AudioEngine(context, alarm = alarmStream)
        val m = e.mixer
        m.setVolumes(sound.volumes)
        m.liveliness = 0.35f
        m.master = startGain
        if (sound.thunder) {
            m.thunder.enabled = true
            m.thunder.level = 0.9f
            m.thunder.frequency = 0.75f
            m.thunder.distance = 0.15f
            m.thunder.resetSchedule()
        }
        m.setFadeImmediately(0f)
        m.startGate()
        m.fadeTo(1f, 1.5f)
        e.start()
        engine = e
    }

    private fun startSystem(startGain: Float) {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(if (alarmStream) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                setVolume(startGain, startGain)
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.w("AlarmPlayer", "system alarm tone failed, using the bowls", e)
            player = null
            start("bowl_birds", startGain)
        }
    }

    /** Linear gain 0..1 (crescendo). */
    fun setGain(g: Float) {
        engine?.mixer?.master = g
        player?.setVolume(g, g)
    }

    fun stop() {
        engine?.let {
            it.stop()
            it.store.clear()
        }
        engine = null
        player?.let {
            try {
                it.stop()
            } catch (_: IllegalStateException) {
            }
            it.release()
        }
        player = null
    }
}
