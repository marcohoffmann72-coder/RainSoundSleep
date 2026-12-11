package com.rainsoundsleep.app.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Decodes the Ogg assets on demand (streaming: a sound is handed to the player after ~1 s of audio is
 * decoded, the rest follows in the background) and frees them when they have not been used for a while.
 * Every sound layer gets its own decoder thread at once – nothing ever waits in a queue behind another
 * sound (that was the cause of the "sometimes delayed" start). Thunder clips decode one after another on
 * a low-priority thread so they never compete with the rain.
 */
class PcmStore(private val context: Context) {
    private val cache = ConcurrentHashMap<String, PcmData>()
    private val waiters = ConcurrentHashMap<String, MutableList<(PcmData) -> Unit>>()
    private val layerExec = Executors.newCachedThreadPool { r -> Thread(r, "pcm-decoder").apply { priority = Thread.NORM_PRIORITY + 1; isDaemon = true } }
    // one decoder for thunder; its thread ends after 30 s idle, so short-lived engines (alarm, preview) leave nothing behind
    private val thunderExec = java.util.concurrent.ThreadPoolExecutor(
        1, 1, 30, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue(),
    ) { r -> Thread(r, "pcm-thunder").apply { priority = Thread.MIN_PRIORITY + 1; isDaemon = true } }.apply { allowCoreThreadTimeOut(true) }

    /** Fully decoded data (thunder clips need the whole clip). */
    fun getIfReady(asset: String): PcmData? = cache[asset]?.takeIf { it.complete }

    fun request(asset: String, onReady: (PcmData) -> Unit) {
        val have = cache[asset]
        if (have != null && have.writtenFrames >= START_FRAMES || have?.complete == true) {
            onReady(have!!); return
        }
        var start = false
        synchronized(waiters) {
            val list = waiters[asset]
            if (list != null) list.add(onReady) else {
                waiters[asset] = mutableListOf(onReady); start = true
            }
        }
        if (!start) return
        val exec = if (asset.startsWith("thunder")) thunderExec else layerExec
        exec.execute {
            try {
                decode("sounds/$asset.ogg") { pcm ->
                    // first chunk is ready: start playing it
                    cache[asset] = pcm
                    val list = synchronized(waiters) { waiters.remove(asset) } ?: emptyList()
                    list.forEach { it(pcm) }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Could not decode $asset", t)
                synchronized(waiters) { waiters.remove(asset) }
                cache.remove(asset)
                failed.add(asset)
            }
        }
    }

    /** Decode in advance (e.g. the last mix when the app opens) so that Play starts instantly. */
    fun prefetch(assets: Collection<String>) = assets.forEach { request(it) {} }

    fun release(asset: String) {
        cache.remove(asset)
    }

    fun clear() = cache.clear()

    /** Assets that could not be decoded (the mixer then stops waiting for them). */
    val failed: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Is a layer far enough decoded to start playing? */
    fun isStartable(asset: String): Boolean = cache[asset] != null

    private fun decode(assetPath: String, onStart: (PcmData) -> Unit): PcmData {
        val extractor = MediaExtractor()
        context.assets.openFd(assetPath).use { afd ->
            extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
        }
        var trackIndex = -1
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                trackIndex = i; break
            }
        }
        require(trackIndex >= 0) { "no audio track in $assetPath" }
        extractor.selectTrack(trackIndex)
        val format = extractor.getTrackFormat(trackIndex)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()

        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var floatPcm = false
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        val resampler = LinearResampler()

        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 120_000_000L
        val pcm = PcmData((durationUs / 1e6 * SAMPLE_RATE).toInt() + SAMPLE_RATE * 2)
        var started = false
        var sincePublish = 0
        fun writeFrame(l: Float, r: Float) {
            pcm.put((l.coerceIn(-1f, 1f) * 32767f).toInt().toShort(), (r.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
            if (++sincePublish >= 4800) {
                sincePublish = 0
                pcm.publish()
                if (!started && pcm.writtenFrames >= START_FRAMES) {
                    started = true; onStart(pcm)
                }
            }
        }
        run {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        floatPcm = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    outIdx >= 0 -> {
                        val buf = codec.getOutputBuffer(outIdx)!!
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        buf.order(ByteOrder.nativeOrder())
                        val bytesPerSample = if (floatPcm) 4 else 2
                        val frameCount = info.size / (bytesPerSample * channels)
                        for (f in 0 until frameCount) {
                            val l: Float
                            val r: Float
                            if (floatPcm) {
                                l = buf.getFloat()
                                r = if (channels > 1) buf.getFloat() else l
                                for (c in 2 until channels) buf.getFloat()
                            } else {
                                l = buf.getShort() / 32768f
                                r = if (channels > 1) buf.getShort() / 32768f else l
                                for (c in 2 until channels) buf.getShort()
                            }
                            if (rate == SAMPLE_RATE) writeFrame(l, r)
                            else resampler.push(l, r, rate) { a, b -> writeFrame(a, b) }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
        }
        codec.stop()
        codec.release()
        extractor.release()
        pcm.finish()
        require(pcm.writtenFrames > SAMPLE_RATE) { "decoded too little audio from $assetPath" }
        if (!started) onStart(pcm)
        return pcm
    }

    /** Fallback for assets that are not 48 kHz (all shipped assets are; this keeps things safe). */
    private class LinearResampler {
        private var pos = 0.0
        private var prevL = 0f
        private var prevR = 0f
        private var started = false

        fun push(l: Float, r: Float, rate: Int, emit: (Float, Float) -> Unit) {
            if (!started) {
                prevL = l; prevR = r; started = true; return
            }
            val step = rate.toDouble() / SAMPLE_RATE
            while (pos < 1.0) {
                val t = pos.toFloat()
                emit(prevL + (l - prevL) * t, prevR + (r - prevR) * t)
                pos += step
            }
            pos -= 1.0
            prevL = l; prevR = r
        }
    }

    companion object {
        private const val TAG = "PcmStore"
        private const val START_FRAMES = SAMPLE_RATE
    }
}
