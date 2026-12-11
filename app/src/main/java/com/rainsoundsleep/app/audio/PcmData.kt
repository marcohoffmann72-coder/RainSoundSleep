package com.rainsoundsleep.app.audio

/** Decoded 48 kHz stereo 16-bit PCM (interleaved). */
class PcmData(val frames: Int, private val data: ShortArray) {
    fun left(frame: Int): Float = data[frame shl 1] * INV
    fun right(frame: Int): Float = data[(frame shl 1) + 1] * INV

    companion object {
        private const val INV = 1f / 32768f
    }
}
