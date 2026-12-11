package com.rainsoundsleep.app.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

const val SAMPLE_RATE = 48000

/** Fast xorshift random generator – audio thread friendly (no allocation, no locks). */
class Rng(seed: Long = System.nanoTime()) {
    private var s = if (seed == 0L) 0x9E3779B97F4A7C15uL.toLong() else seed

    fun nextLong(): Long {
        var x = s
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        s = x
        return x
    }

    /** Uniform in [0, 1). */
    fun next(): Float = ((nextLong() ushr 40).toFloat()) / (1L shl 24).toFloat()

    /** Uniform in [-1, 1). */
    fun bipolar(): Float = next() * 2f - 1f

    fun range(a: Float, b: Float): Float = a + (b - a) * next()

    /** Approximate standard normal (sum of 4 uniforms). */
    fun gauss(): Float = (next() + next() + next() + next() - 2f) * 1.7320508f

    /** Exponentially distributed with the given mean. */
    fun exponential(mean: Float): Float = (-ln(1.0 - next().toDouble() * 0.999999) * mean).toFloat()
}

/** RBJ biquad, transposed direct form II, one channel. */
class Biquad {
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var z1 = 0f
    private var z2 = 0f

    fun process(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    fun reset() {
        z1 = 0f; z2 = 0f
    }

    private fun set(nb0: Double, nb1: Double, nb2: Double, na0: Double, na1: Double, na2: Double) {
        b0 = (nb0 / na0).toFloat(); b1 = (nb1 / na0).toFloat(); b2 = (nb2 / na0).toFloat()
        a1 = (na1 / na0).toFloat(); a2 = (na2 / na0).toFloat()
    }

    fun lowpass(freq: Float, q: Float = 0.7071f) {
        val w = 2.0 * PI * freq.coerceIn(10f, SAMPLE_RATE * 0.49f) / SAMPLE_RATE
        val alpha = sin(w) / (2.0 * q)
        val c = cos(w)
        set((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
    }

    fun highpass(freq: Float, q: Float = 0.7071f) {
        val w = 2.0 * PI * freq.coerceIn(10f, SAMPLE_RATE * 0.49f) / SAMPLE_RATE
        val alpha = sin(w) / (2.0 * q)
        val c = cos(w)
        set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
    }

    /** Constant 0 dB peak gain band-pass. */
    fun bandpass(freq: Float, q: Float) {
        val w = 2.0 * PI * freq.coerceIn(10f, SAMPLE_RATE * 0.49f) / SAMPLE_RATE
        val alpha = sin(w) / (2.0 * q)
        val c = cos(w)
        set(alpha, 0.0, -alpha, 1 + alpha, -2 * c, 1 - alpha)
    }

    fun lowShelf(freq: Float, gainDb: Float, slope: Float = 1f) {
        val a = Math.pow(10.0, gainDb / 40.0)
        val w = 2.0 * PI * freq / SAMPLE_RATE
        val c = cos(w)
        val alpha = sin(w) / 2 * sqrt((a + 1 / a) * (1 / slope - 1) + 2)
        val sa = 2 * sqrt(a) * alpha
        set(
            a * ((a + 1) - (a - 1) * c + sa), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - sa),
            (a + 1) + (a - 1) * c + sa, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - sa
        )
    }

    fun highShelf(freq: Float, gainDb: Float, slope: Float = 1f) {
        val a = Math.pow(10.0, gainDb / 40.0)
        val w = 2.0 * PI * freq / SAMPLE_RATE
        val c = cos(w)
        val alpha = sin(w) / 2 * sqrt((a + 1 / a) * (1 / slope - 1) + 2)
        val sa = 2 * sqrt(a) * alpha
        set(
            a * ((a + 1) + (a - 1) * c + sa), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - sa),
            (a + 1) - (a - 1) * c + sa, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - sa
        )
    }
}

/** First order smoothing of a control value (per sample). */
class Smoother(timeSeconds: Float, initial: Float = 0f) {
    var value = initial
        private set
    var target = initial
    private var coef = coefFor(timeSeconds)

    fun setTime(seconds: Float) {
        coef = coefFor(seconds)
    }

    fun snap(v: Float) {
        value = v; target = v
    }

    fun next(): Float {
        value += (target - value) * coef
        return value
    }

    /** Advance a whole block at once (for parameters updated per block). */
    fun nextBlock(frames: Int): Float {
        val k = 1f - Math.pow((1f - coef).toDouble(), frames.toDouble()).toFloat()
        value += (target - value) * k
        return value
    }

    val settled: Boolean get() = kotlin.math.abs(target - value) < 1e-5f

    companion object {
        fun coefFor(t: Float): Float = if (t <= 0f) 1f else (1.0 - exp(-1.0 / (t * SAMPLE_RATE))).toFloat()
    }
}

/**
 * Slow, organic random movement in [-1, 1] (smoothed random targets with cosine interpolation).
 * Used for the "living" rain intensity and for stereo drift.
 */
class SlowDrift(private val rng: Rng, private val minPeriod: Float, private val maxPeriod: Float) {
    private var from = 0f
    private var to = rng.bipolar()
    private var pos = 0
    private var len = newLen()

    private fun newLen() = (rng.range(minPeriod, maxPeriod) * SAMPLE_RATE).toInt().coerceAtLeast(1)

    fun nextBlock(frames: Int): Float {
        pos += frames
        if (pos >= len) {
            pos = 0; len = newLen(); from = to; to = rng.bipolar()
        }
        val t = pos.toFloat() / len
        val k = (1f - cos(PI.toFloat() * t)) * 0.5f
        return from + (to - from) * k
    }
}

/** Equal power crossfade lookup: sin(x·π/2) for x in [0,1]. */
object Xfade {
    private const val N = 2048
    private val table = FloatArray(N + 2) { sin(it.toDouble() / N * PI / 2).toFloat() }

    fun fadeIn(x: Float): Float {
        val p = x.coerceIn(0f, 1f) * N
        val i = p.toInt()
        val f = p - i
        return table[i] + (table[i + 1] - table[i]) * f
    }

    fun fadeOut(x: Float): Float = fadeIn(1f - x)
}

/** Simple stereo reverb (Freeverb topology) used for thunder and distant sounds. */
class Reverb(roomSize: Float = 0.86f, damping: Float = 0.45f) {
    private class Comb(size: Int) {
        val buf = FloatArray(size)
        var idx = 0
        var store = 0f
        fun process(x: Float, feedback: Float, damp: Float): Float {
            val out = buf[idx]
            store = out * (1 - damp) + store * damp
            buf[idx] = x + store * feedback
            if (++idx >= buf.size) idx = 0
            return out
        }
    }

    private class AllPass(size: Int) {
        val buf = FloatArray(size)
        var idx = 0
        fun process(x: Float): Float {
            val b = buf[idx]
            val out = -x + b
            buf[idx] = x + b * 0.5f
            if (++idx >= buf.size) idx = 0
            return out
        }
    }

    private val scale = SAMPLE_RATE / 44100f
    private val combTuning = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
    private val apTuning = intArrayOf(556, 441, 341, 225)
    private val spread = 23
    private val combsL = combTuning.map { Comb((it * scale).toInt()) }
    private val combsR = combTuning.map { Comb(((it + spread) * scale).toInt()) }
    private val apsL = apTuning.map { AllPass((it * scale).toInt()) }
    private val apsR = apTuning.map { AllPass(((it + spread) * scale).toInt()) }
    private val feedback = roomSize * 0.28f + 0.7f
    private val damp = damping * 0.4f

    /** Processes [n] frames from inL/inR, adds the wet signal (times [gain]) into outL/outR. */
    fun process(inL: FloatArray, inR: FloatArray, outL: FloatArray, outR: FloatArray, n: Int, gain: Float) {
        for (i in 0 until n) {
            val x = (inL[i] + inR[i]) * 0.015f
            var l = 0f
            var r = 0f
            for (c in combsL) l += c.process(x, feedback, damp)
            for (c in combsR) r += c.process(x, feedback, damp)
            for (a in apsL) l = a.process(l)
            for (a in apsR) r = a.process(r)
            outL[i] += l * gain
            outR[i] += r * gain
        }
    }
}

fun dbToGain(db: Float): Float = Math.pow(10.0, db / 20.0).toFloat()

/** Perceptual volume curve for sliders (0..1 → gain). */
fun sliderToGain(v: Float): Float {
    if (v <= 0.0005f) return 0f
    // -48 dB … 0 dB, slightly curved so the lower half of the slider stays usable
    return dbToGain(-48f * (1f - v) * (1f - v) * 0.85f - 48f * (1f - v) * 0.15f)
}

