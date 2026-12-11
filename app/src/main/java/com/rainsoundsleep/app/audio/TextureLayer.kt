package com.rainsoundsleep.app.audio

import kotlin.math.abs

/**
 * Plays a recording as an endless texture that never repeats audibly:
 * long random "grains" (6–14 s) of the recording are joined with 2.5 s equal-power crossfades.
 * For noise-like sounds such as rain this is seamless, and there is no loop point to notice.
 */
class TextureLayer(private val rng: Rng) {
    @Volatile
    var pcm: PcmData? = null

    private var active: PcmData? = null
    private var aPos = 0
    private var aRemain = 0
    private var bPos = 0
    private var fading = false
    private var fadeT = 0
    private var xfade = 0
    private var nextLen = 0
    private var lastStart = 0

    /** Drops the reference to the decoded audio so it can be garbage collected. */
    fun unload() {
        pcm = null
        active = null
    }

    private fun init(p: PcmData) {
        active = p
        xfade = minOf((2.5f * SAMPLE_RATE).toInt(), p.frames / 6)
        val len = grainLen(p)
        aPos = rng.next().let { (it * (p.frames - len).coerceAtLeast(1)).toInt() }
        aRemain = len
        lastStart = aPos
        fading = false
    }

    private fun grainLen(p: PcmData): Int {
        val maxLen = minOf((14f * SAMPLE_RATE).toInt(), p.frames / 2)
        val minLen = minOf((6f * SAMPLE_RATE).toInt(), maxLen * 2 / 3)
        return (minLen + rng.next() * (maxLen - minLen)).toInt().coerceAtLeast(xfade * 2 + 1)
    }

    private fun pickStart(p: PcmData, len: Int): Int {
        val span = (p.frames - len).coerceAtLeast(1)
        var best = 0
        var bestDist = -1
        // a few tries: prefer a position far away from the grain that is currently playing
        repeat(4) {
            val s = (rng.next() * span).toInt()
            val d = abs(s - lastStart)
            if (d > bestDist) {
                bestDist = d; best = s
            }
            if (d > len) return s.also { lastStart = it }
        }
        lastStart = best
        return best
    }

    /** Adds [n] frames multiplied by [gains] (per-frame gain ramp) into outL/outR. */
    fun render(outL: FloatArray, outR: FloatArray, n: Int, gains: FloatArray) {
        val p = pcm ?: return
        if (p !== active) init(p)
        val xf = xfade.toFloat()
        for (i in 0 until n) {
            var l = p.left(aPos)
            var r = p.right(aPos)
            if (!fading && aRemain <= xfade) {
                nextLen = grainLen(p)
                bPos = pickStart(p, nextLen)
                fadeT = 0
                fading = true
            }
            if (fading) {
                val t = fadeT / xf
                val go = Xfade.fadeOut(t)
                val gi = Xfade.fadeIn(t)
                l = l * go + p.left(bPos) * gi
                r = r * go + p.right(bPos) * gi
                fadeT++
                bPos++
                if (fadeT >= xfade) {
                    aPos = bPos - 1
                    aRemain = nextLen - xfade + 1
                    fading = false
                }
            }
            aPos++
            aRemain--
            if (aPos >= p.frames) aPos = p.frames - 1 // safety, should not happen
            val g = gains[i]
            outL[i] += l * g
            outR[i] += r * g
        }
    }
}
