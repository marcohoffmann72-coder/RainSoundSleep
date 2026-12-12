package com.rainsoundsleep.app.audio

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Plays a recording as an endless texture that never repeats audibly:
 * long random passages (25–55 s) of the recording are joined with equal-power crossfades (up to 3 s).
 * Long passages keep the natural flow of the rain; short ones (we had 6–14 s) made it sound shuffled.
 * For noise-like sounds such as rain this is seamless, and there is no loop point to notice.
 * Works while the recording is still being decoded (only uses what is available so far).
 *
 * "Räumlich" (immersive): a second, independent voice plays another part of the same recording
 * with left and right swapped. The two are uncorrelated, so together they keep the loudness but
 * the rain becomes denser and surrounds the listener instead of coming from two speakers.
 */
class TextureLayer(private val rng: Rng) {
    @Volatile
    var pcm: PcmData? = null

    /** 0 = the recording as it is, 1 = both voices equally loud. */
    @Volatile
    var spread = 0f

    private var active: PcmData? = null
    private val a = Voice()
    private val b = Voice()
    private var bStarted = false
    private val spreadSmooth = Smoother(0.8f, 0f)

    /** Drops the reference to the decoded audio so it can be garbage collected. */
    fun unload() {
        pcm = null
        active = null
        bStarted = false
    }

    private fun xfadeFor(avail: Int) = minOf((3f * SAMPLE_RATE).toInt(), avail / 8).coerceAtLeast(256)

    private fun grainLen(avail: Int): Int {
        val xf = xfadeFor(avail)
        val maxLen = minOf((55f * SAMPLE_RATE).toInt(), avail / 2)
        val minLen = minOf((25f * SAMPLE_RATE).toInt(), maxLen * 2 / 3)
        return (minLen + rng.next() * (maxLen - minLen)).toInt().coerceAtLeast(xf * 2 + 1).coerceAtMost(avail - 1)
    }

    private inner class Voice {
        var aPos = 0
        var aRemain = 0
        var bPos = 0
        var fading = false
        var fadeT = 0
        var fadeLen = 1
        var nextLen = 0
        var lastStart = 0
        /** the other voice, whose position this one keeps away from */
        var other: Voice? = null

        fun init(p: PcmData) {
            val avail = p.available
            fadeLen = xfadeFor(avail)
            val len = grainLen(avail)
            aPos = pickStart(avail, len)
            aRemain = len
            fading = false
        }

        private fun pickStart(avail: Int, len: Int): Int {
            val span = (avail - len).coerceAtLeast(1)
            var best = 0
            var bestScore = -1
            // a few tries: far from this voice's last grain and from where the other voice plays
            repeat(6) {
                val s = (rng.next() * span).toInt()
                val o = other
                val dOther = if (o != null) abs(s - o.aPos) else Int.MAX_VALUE
                val score = minOf(abs(s - lastStart), dOther)
                if (score > bestScore) {
                    bestScore = score; best = s
                }
                if (score > len) return s.also { lastStart = it }
            }
            lastStart = best
            return best
        }

        /** Next stereo frame into [frame] (0 = left, 1 = right). */
        fun next(p: PcmData, frame: FloatArray) {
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
            frame[0] = l
            frame[1] = r
        }
    }

    init {
        a.other = b
        b.other = a
    }

    // the second voice is placed wider: its centre a little softer, its sides (above 250 Hz, so the
    // bass stays centred and calm) twice as strong – this is what lets the rain surround you
    private val sideHp = Biquad().apply { highpass(250f, 0.7f) }
    private val fa = FloatArray(2)
    private val fb = FloatArray(2)

    /** Adds [n] frames multiplied by [gains] (per-frame gain ramp) into outL/outR. */
    fun render(outL: FloatArray, outR: FloatArray, n: Int, gains: FloatArray) {
        val p = pcm ?: return
        if (p !== active) {
            active = p
            a.init(p)
            bStarted = false
        }
        spreadSmooth.target = spread.coerceIn(0f, 1f)
        val needB = spreadSmooth.target > 0.001f || spreadSmooth.value > 0.001f
        if (needB && !bStarted) {
            b.init(p); bStarted = true
        }
        if (!needB) {
            bStarted = false
            for (i in 0 until n) {
                a.next(p, fa)
                val g = gains[i]
                outL[i] += fa[0] * g
                outR[i] += fa[1] * g
            }
            return
        }
        for (i in 0 until n) {
            // equal power: the two voices are uncorrelated
            val th = spreadSmooth.next() * (Math.PI.toFloat() / 4f)
            val ca = cos(th)
            val cb = sin(th)
            a.next(p, fa)
            b.next(p, fb)
            val mB = 0.35f * (fb[0] + fb[1])
            val sB0 = 0.5f * (fb[1] - fb[0]) // mirrored
            val sB = sB0 + sideHp.process(sB0)
            val g = gains[i]
            outL[i] += (fa[0] * ca + (mB + sB) * cb) * g
            outR[i] += (fa[1] * ca + (mB - sB) * cb) * g
        }
    }
}
