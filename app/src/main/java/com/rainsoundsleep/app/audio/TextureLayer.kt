package com.rainsoundsleep.app.audio

import kotlin.math.abs

/**
 * Plays a recording as an endless texture that never repeats audibly:
 * long random "grains" (6–14 s) of the recording are joined with equal-power crossfades (up to 2.5 s).
 * For noise-like sounds such as rain this is seamless, and there is no loop point to notice.
 * Works while the recording is still being decoded (only uses what is available so far).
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
    private var fadeLen = 1
    private var nextLen = 0
    private var lastStart = 0

    /** Drops the reference to the decoded audio so it can be garbage collected. */
    fun unload() {
        pcm = null
        active = null
    }

    private fun xfadeFor(avail: Int) = minOf((2.5f * SAMPLE_RATE).toInt(), avail / 6).coerceAtLeast(256)

    private fun init(p: PcmData) {
        active = p
        val avail = p.available
        fadeLen = xfadeFor(avail)
        val len = grainLen(avail)
        aPos = (rng.next() * (avail - len).coerceAtLeast(1)).toInt()
        aRemain = len
        lastStart = aPos
        fading = false
    }

    private fun grainLen(avail: Int): Int {
        val xf = xfadeFor(avail)
        val maxLen = minOf((14f * SAMPLE_RATE).toInt(), avail / 2)
        val minLen = minOf((6f * SAMPLE_RATE).toInt(), maxLen * 2 / 3)
        return (minLen + rng.next() * (maxLen - minLen)).toInt().coerceAtLeast(xf * 2 + 1).coerceAtMost(avail - 1)
    }

    private fun pickStart(avail: Int, len: Int): Int {
        val span = (avail - len).coerceAtLeast(1)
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
        for (i in 0 until n) {
            var l = p.left(aPos)
            var r = p.right(aPos)
            if (!fading && aRemain <= fadeLen) {
                val avail = p.available
                fadeLen = xfadeFor(avail)
                nextLen = grainLen(avail)
                bPos = pickStart(avail, nextLen)
                fadeT = 0
                fading = true
            }
            if (fading) {
                val t = fadeT.toFloat() / fadeLen
                val go = Xfade.fadeOut(t)
                val gi = Xfade.fadeIn(t)
                l = l * go + p.left(bPos) * gi
                r = r * go + p.right(bPos) * gi
                fadeT++
                bPos++
                if (fadeT >= fadeLen) {
                    aPos = bPos - 1
                    aRemain = nextLen - fadeLen + 1
                    fading = false
                }
            }
            aPos++
            aRemain--
            val lim = p.available - 1
            if (aPos > lim) aPos = lim // safety, should not happen
            if (bPos > lim) bPos = lim
            val g = gains[i]
            outL[i] += l * g
            outR[i] += r * g
        }
    }
}
