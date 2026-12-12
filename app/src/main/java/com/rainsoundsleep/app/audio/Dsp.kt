package com.rainsoundsleep.app.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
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


/**
 * Softens only the rare, extreme spikes of a recording (a big drop right at the microphone, a
 * crackle of the fire) – everything up to [crestDb] above the running level stays untouched.
 * Above it the level is reduced 4:1 with a 2 ms look-ahead, so nothing clicks. Rain then stays
 * lively but never startles, and the master limiter no longer has to pump.
 */
class TransientTamer(crestDb: Float = 22f) {
    private val crestGain = Math.pow(10.0, crestDb / 20.0).toFloat()
    private val la = 96
    private val dl = FloatArray(la)
    private val dr = FloatArray(la)
    private var idx = 0
    private var gain = 1f
    // the lowest gain needed is held for the whole look-ahead, so even a 0.1 ms click is fully caught
    private var held = 1f
    private var holdLeft = 0
    private val attack = (1.0 - exp(-5.0 / la)).toFloat()
    private val release = (1.0 - exp(-1.0 / (0.06 * SAMPLE_RATE))).toFloat()

    // Background level of the rain: the median of the last second, measured in 5 ms blocks. A loud
    // drop or crackle fills only one or two blocks and cannot move the median, while a real change
    // of the rain (or a fade-in) is followed within half a second.
    private val step = 240
    private var acc = 0f
    private var accN = 0
    private val hist = FloatArray(200)
    private val sorted = FloatArray(200)
    private var histN = 0
    private var histIdx = 0
    private var thr = Float.MAX_VALUE

    /** In place. */
    fun process(l: FloatArray, r: FloatArray, n: Int) {
        for (i in 0 until n) {
            val xl = l[i]
            val xr = r[i]
            acc += 0.5f * (xl * xl + xr * xr)
            if (++accN == step) {
                hist[histIdx] = acc / step
                histIdx = if (histIdx + 1 == hist.size) 0 else histIdx + 1
                if (histN < hist.size) histN++
                System.arraycopy(hist, 0, sorted, 0, histN)
                java.util.Arrays.sort(sorted, 0, histN)
                val ms = sorted[histN / 2]
                // mean square → amplitude, plus the allowed crest
                thr = (kotlin.math.sqrt(ms) * crestGain).coerceAtLeast(1e-5f)
                acc = 0f; accN = 0
            }
            val peak = max(abs(xl), abs(xr))
            val target = if (peak > thr) Math.pow((thr / peak).toDouble(), 0.75).toFloat() else 1f
            if (target <= held) {
                held = target; holdLeft = la
            } else if (holdLeft > 0) holdLeft-- else held = target
            gain += (held - gain) * (if (held < gain) attack else release)
            val ol = dl[idx]
            val or = dr[idx]
            dl[idx] = xl
            dr[idx] = xr
            idx = if (idx + 1 == la) 0 else idx + 1
            l[i] = ol * gain
            r[i] = or * gain
        }
    }

    fun reset() {
        dl.fill(0f); dr.fill(0f); gain = 1f; held = 1f; holdLeft = 0; thr = Float.MAX_VALUE; acc = 0f; accN = 0; histN = 0; histIdx = 0
    }
}

/**
 * The listener's sound settings, after the scene's own tone: bass and treble shelves, a high-pass
 * for phone speakers, stereo width and a headphone crossfeed (a little of each side, low-passed
 * and 0.3 ms late, reaches the other ear – as with speakers in a room; less tiring on headphones).
 */
class UserSound {
    @Volatile var bassDb = 0f
    @Volatile var trebleDb = 0f
    @Volatile var width = 1f
    @Volatile var crossfeed = false
    @Volatile var speaker = false

    private val eq = Array(4) { Biquad() }
    private val hp = Array(2) { Biquad() }
    private val xLp = Array(2) { Biquad() }
    private var lastBass = Float.NaN
    private var lastTreble = Float.NaN
    private var hpOn = false
    private var eqOn = false
    private val xd = 14
    private val xl = FloatArray(xd)
    private val xr = FloatArray(xd)
    private var xi = 0
    private val widthSmooth = Smoother(0.3f, 1f)
    private val xfSmooth = Smoother(0.3f, 0f)

    init {
        xLp[0].lowpass(700f, 0.5f); xLp[1].lowpass(700f, 0.5f)
        hp[0].highpass(150f, 0.71f); hp[1].highpass(150f, 0.71f)
    }

    fun process(l: FloatArray, r: FloatArray, n: Int) {
        val b = bassDb.coerceIn(-12f, 12f)
        val t = trebleDb.coerceIn(-12f, 12f)
        if (b != lastBass || t != lastTreble) {
            eq[0].lowShelf(120f, b, 0.8f); eq[1].lowShelf(120f, b, 0.8f)
            eq[2].highShelf(5000f, t, 0.8f); eq[3].highShelf(5000f, t, 0.8f)
            lastBass = b; lastTreble = t
        }
        val doEq = abs(b) > 0.05f || abs(t) > 0.05f
        if (doEq != eqOn) {
            if (doEq) eq.forEach { it.reset() }
            eqOn = doEq
        }
        val doHp = speaker
        if (doHp != hpOn) {
            hp.forEach { it.reset() }; hpOn = doHp
        }
        widthSmooth.target = width.coerceIn(0f, 1.6f)
        xfSmooth.target = if (crossfeed) 0.32f else 0f
        val wNow = widthSmooth.value
        val xfNow = xfSmooth.value
        if (!doEq && !doHp && abs(wNow - 1f) < 0.001f && abs(widthSmooth.target - 1f) < 0.001f && xfNow < 0.0005f && !crossfeed) return
        for (i in 0 until n) {
            var a = l[i]
            var c = r[i]
            if (doEq) {
                a = eq[2].process(eq[0].process(a)); c = eq[3].process(eq[1].process(c))
            }
            if (doHp) {
                a = hp[0].process(a); c = hp[1].process(c)
            }
            val w = widthSmooth.next()
            val m = 0.5f * (a + c)
            val s = 0.5f * (a - c) * w
            a = m + s; c = m - s
            val xf = xfSmooth.next()
            if (xf > 0.0005f) {
                val dla = xl[xi]
                val dlc = xr[xi]
                xl[xi] = a; xr[xi] = c
                xi = if (xi + 1 == xd) 0 else xi + 1
                val norm = 1f / (1f + 0.6f * xf)
                val na = (a + xf * xLp[0].process(dlc)) * norm
                val nc = (c + xf * xLp[1].process(dla)) * norm
                a = na; c = nc
            }
            l[i] = a; r[i] = c
        }
    }
}

/**
 * A small, soft room (feedback delay network, 8 lines, Householder mixing). It gives the layers a
 * common space and depth, like rain heard from a sheltered porch – never a "hall" effect: short
 * decay (~1.3 s), no low end (no boom), damped highs (no hiss tail).
 */
class RoomVerb {
    @Volatile var amount = 0f

    private val lens = intArrayOf(1427, 1777, 2063, 2333, 2647, 2903, 3221, 3517)
    private val lines = Array(8) { FloatArray(lens[it]) }
    private val pos = IntArray(8)
    private val damp = FloatArray(8)
    private val fb = FloatArray(8)
    private val pre = 576 // 12 ms pre-delay
    private val preL = FloatArray(pre)
    private val preR = FloatArray(pre)
    private var preIdx = 0
    private val inHp = Array(2) { Biquad().apply { highpass(220f, 0.7f) } }
    private val inLp = Array(2) { Biquad().apply { lowpass(6500f, 0.7f) } }
    private val dampCoef = 0.38f // one-pole low-pass in the loop
    private val smooth = Smoother(0.5f, 0f)
    private val v = FloatArray(8)

    init {
        val t60 = 1.3f
        for (i in 0 until 8) fb[i] = Math.pow(10.0, -3.0 * lens[i] / (t60 * SAMPLE_RATE)).toFloat()
    }

    /** Adds the room to l/r in place. */
    fun process(l: FloatArray, r: FloatArray, n: Int) {
        smooth.target = amount.coerceIn(0f, 1f)
        if (smooth.target < 0.001f && smooth.value < 0.001f) return
        for (i in 0 until n) {
            val wet = smooth.next() * 0.3f
            // pre-delay, band-limited send
            val sl = preL[preIdx]
            val sr = preR[preIdx]
            preL[preIdx] = inLp[0].process(inHp[0].process(l[i]))
            preR[preIdx] = inLp[1].process(inHp[1].process(r[i]))
            preIdx = if (preIdx + 1 == pre) 0 else preIdx + 1
            var sum = 0f
            for (k in 0 until 8) {
                v[k] = lines[k][pos[k]]
                sum += v[k]
            }
            val h = sum * 0.25f // Householder: x - 2/N * sum
            var outL = 0f
            var outR = 0f
            for (k in 0 until 8) {
                val x = v[k]
                val signed = if ((k and 2) == 0) x else -x
                if ((k and 1) == 0) outL += signed else outR += signed
                var y = (x - h) * fb[k]
                damp[k] += (y - damp[k]) * (1f - dampCoef)
                y = damp[k]
                y += if ((k and 1) == 0) sl else sr
                lines[k][pos[k]] = y
                pos[k] = if (pos[k] + 1 == lens[k]) 0 else pos[k] + 1
            }
            l[i] += outL * 0.93f * wet
            r[i] += outR * 0.93f * wet
        }
    }
}

/** A soft singing-bowl tone (three inharmonic partials, slow decay) for breathing cues. */
class Bell {
    private val ratios = floatArrayOf(1f, 2.71f, 5.18f)
    private val amps = floatArrayOf(1f, 0.32f, 0.1f)
    private val decay = floatArrayOf(3.2f, 1.6f, 0.7f)
    private val phase = FloatArray(6)
    private val inc = FloatArray(6)
    private val env = FloatArray(3)
    private val mul = FloatArray(3)
    private var level = 0f
    private var attack = 1f
    private val attackInc = 1f / (0.012f * SAMPLE_RATE)
    private var active = false

    fun strike(freq: Float, gain: Float) {
        for (k in 0 until 3) {
            val f = freq * ratios[k]
            // left and right a hair apart: the tone floats gently
            inc[k] = (2.0 * Math.PI * f / SAMPLE_RATE).toFloat()
            inc[k + 3] = (2.0 * Math.PI * f * 1.0015 / SAMPLE_RATE).toFloat()
            env[k] = amps[k]
            mul[k] = kotlin.math.exp(-1.0 / (decay[k] * SAMPLE_RATE)).toFloat()
        }
        level = gain
        attack = 0f
        active = true
    }

    fun render(l: FloatArray, r: FloatArray, n: Int) {
        if (!active) return
        var sumEnv = 0f
        for (i in 0 until n) {
            if (attack < 1f) attack = minOf(1f, attack + attackInc)
            var a = 0f
            var b = 0f
            for (k in 0 until 3) {
                val e = env[k]
                a += kotlin.math.sin(phase[k]) * e
                b += kotlin.math.sin(phase[k + 3]) * e
                phase[k] += inc[k]; if (phase[k] > 6.2831855f) phase[k] -= 6.2831855f
                phase[k + 3] += inc[k + 3]; if (phase[k + 3] > 6.2831855f) phase[k + 3] -= 6.2831855f
                env[k] = e * mul[k]
            }
            val g = level * attack
            l[i] += a * g
            r[i] += b * g
        }
        for (k in 0 until 3) sumEnv += env[k]
        if (sumEnv < 1e-4f) active = false
    }
}
