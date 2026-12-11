package com.rainsoundsleep.app.audio

/**
 * Decoded 48 kHz stereo 16-bit PCM (interleaved). Filled progressively by the decoder:
 * players may already use the first [available] frames while the rest is still being decoded,
 * so a sound starts within a fraction of a second.
 */
class PcmData(capacityFrames: Int) {
    private val data = ShortArray(capacityFrames * 2)
    val capacity: Int = capacityFrames

    @Volatile var available: Int = 0
        private set
    @Volatile var complete: Boolean = false
        private set

    /** Total frames once complete, otherwise what is there so far. */
    val frames: Int get() = available

    fun left(frame: Int): Float = data[frame shl 1] * INV
    fun right(frame: Int): Float = data[(frame shl 1) + 1] * INV

    private var written = 0

    /** Decoder side: append one frame (ignored when full). */
    fun put(l: Short, r: Short): Boolean {
        val n = written
        if (n >= capacity) return false
        data[n shl 1] = l
        data[(n shl 1) + 1] = r
        written = n + 1
        return true
    }

    /** Decoder side: make everything written so far visible to the players. */
    fun publish() {
        available = written
    }

    val writtenFrames: Int get() = written

    fun finish() {
        available = written
        complete = true
    }

    companion object {
        private const val INV = 1f / 32768f

        /** Fully filled buffer from interleaved samples (tests / tools). */
        fun of(samples: ShortArray): PcmData {
            val p = PcmData(samples.size / 2)
            System.arraycopy(samples, 0, p.data, 0, samples.size)
            p.written = samples.size / 2
            p.finish()
            return p
        }
    }
}
