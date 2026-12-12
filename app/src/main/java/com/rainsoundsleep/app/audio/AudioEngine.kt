package com.rainsoundsleep.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import android.util.Log

/**
 * Runs the [Mixer] on a high priority audio thread and streams it to an [AudioTrack] (48 kHz float stereo).
 * [alarm]: plays on the alarm stream (own volume, allowed in "Do not disturb" when alarms are allowed).
 */
class AudioEngine(context: Context, private val alarm: Boolean = false) {
    val store = PcmStore(context.applicationContext)
    val mixer = Mixer(
        requestPcm = { id, cb -> store.request(id, cb) },
        pcmIfReady = { id -> store.getIfReady(id) },
        releasePcm = { id -> store.release(id) },
    )

    @Volatile private var running = false
    private var thread: Thread? = null
    @Volatile private var track: AudioTrack? = null

    val isRunning: Boolean get() = running

    /** Where the sound currently goes, for the diagnosis in the settings. */
    fun outputName(): String {
        val type = try { track?.routedDevice?.type } catch (_: Exception) { null } ?: return "unbekannt"
        return when (type) {
            android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Lautsprecher"
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES, android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Kopfhörer (Kabel)"
            android.media.AudioDeviceInfo.TYPE_USB_HEADSET, android.media.AudioDeviceInfo.TYPE_USB_DEVICE -> "USB"
            else -> "Gerät $type"
        }
    }

    private fun buildTrack(): AudioTrack {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        val minBytes = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                    .setContentType(if (alarm) AudioAttributes.CONTENT_TYPE_SONIFICATION else AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minBytes, SAMPLE_RATE * 8 / 4)) // ~250 ms: robust and battery friendly
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_POWER_SAVING)
            .build()
    }

    @Synchronized
    fun start() {
        if (running) return
        // the loop may have ended on its own (repeated output errors): clean up its leftovers first
        thread?.join(200)
        thread = null
        track?.let { runCatching { it.release() } }
        track = null
        val t = try {
            buildTrack()
        } catch (e: Exception) {
            Log.e("AudioEngine", "could not create the audio track", e)
            return
        }
        framesWritten = 0
        track = t
        running = true
        t.play()
        thread = Thread({ loop() }, "rain-audio").also { it.start() }
    }

    /**
     * Renders and writes until stopped. If Android takes the output away under us (Bluetooth or
     * route change, audio server restart: ERROR_DEAD_OBJECT), the track is rebuilt and the rain
     * goes on instead of falling silent; after repeated failures the engine stops cleanly so the
     * next play() starts fresh.
     */
    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val frames = 960 // 20 ms
        val buf = FloatArray(frames * 2)
        var failures = 0
        try {
            while (running) {
                mixer.render(buf, frames)
                var off = 0
                while (off < buf.size && running) {
                    val t = track ?: break
                    val w = t.write(buf, off, buf.size - off, AudioTrack.WRITE_BLOCKING)
                    if (w < 0) {
                        Log.w("AudioEngine", "write error $w, rebuilding the track")
                        if (++failures > 5 || !rebuildTrack()) {
                            running = false; break
                        }
                        Thread.sleep(50)
                        off = 0
                        continue
                    }
                    failures = 0
                    off += w
                    framesWritten += w / 2
                }
                measureLatency()
            }
        } catch (e: Throwable) {
            Log.e("AudioEngine", "audio thread crashed", e)
        } finally {
            running = false
        }
    }

    @Volatile private var framesWritten = 0L
    private val ts = android.media.AudioTimestamp()
    private var lastMeasure = 0L

    /**
     * Seconds between rendering a sample and hearing it (output buffer, device, Bluetooth), measured
     * from the track's own timestamps; null until the track has reported one.
     */
    @Volatile var latencySec: Double? = null
        private set

    private fun measureLatency() {
        val now = System.nanoTime()
        if (now - lastMeasure < 500_000_000L) return
        lastMeasure = now
        val t = track ?: return
        try {
            if (t.getTimestamp(ts) && ts.framePosition > 0) {
                val presented = ts.framePosition + (now - ts.nanoTime) * SAMPLE_RATE / 1e9
                val lat = (framesWritten - presented) / SAMPLE_RATE
                if (lat in 0.0..2.0) {
                    latencySec = latencySec?.let { it * 0.7 + lat * 0.3 } ?: lat
                    mixer.thunder.outputLatencySec = latencySec!!.toFloat()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun rebuildTrack(): Boolean = synchronized(this) {
        if (!running) return false
        track?.let {
            try {
                it.release()
            } catch (_: Exception) {
            }
        }
        framesWritten = 0
        track = try {
            buildTrack().also { it.play() }
        } catch (e: Exception) {
            Log.e("AudioEngine", "rebuilding the audio track failed", e)
            null
        }
        track != null
    }

    @Synchronized
    fun stop() {
        if (!running && thread == null) return
        running = false
        thread?.join(1500)
        thread = null
        track?.let {
            try {
                it.pause(); it.flush(); it.stop()
            } catch (_: IllegalStateException) {
            }
            it.release()
        }
        track = null
    }
}
