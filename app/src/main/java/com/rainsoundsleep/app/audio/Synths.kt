package com.rainsoundsleep.app.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Paul Kellet's refined pink noise filter. */
private class Pink(private val rng: Rng) {
    private var b0 = 0f
    private var b1 = 0f
    private var b2 = 0f
    private var b3 = 0f
    private var b4 = 0f
    private var b5 = 0f
    private var b6 = 0f

    fun next(): Float {
        val w = rng.bipolar()
        b0 = 0.99886f * b0 + w * 0.0555179f
        b1 = 0.99332f * b1 + w * 0.0750759f
        b2 = 0.96900f * b2 + w * 0.1538520f
        b3 = 0.86650f * b3 + w * 0.3104856f
        b4 = 0.55000f * b4 + w * 0.5329522f
        b5 = -0.7616f * b5 - w * 0.0168980f
        val out = b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362f
        b6 = w * 0.115926f
        return out * 0.11f
    }
}

/**
 * Real-time rain. The long term spectrum follows measurements of the shipped rain recordings
 * (≈ +4 dB at 63 Hz … 0 dB at 1 kHz … −14 dB at 8 kHz … −26 dB at 16 kHz), so it blends with them:
 *  - "wash": partially correlated stereo pink noise, low shelf −8 dB, gentle 9 kHz roll-off,
 *  - "sizzle": thousands of tiny impacts per second (sparse impulses through a 2–7 kHz band),
 *  - "near drops": individual drops hitting surfaces close by (short resonant noise bursts, random pan).
 */
class RainSynth(private val rng: Rng) {
    private val pinkL = Pink(rng)
    private val pinkR = Pink(rng)
    private val pinkC = Pink(rng)
    private val shelfL = Biquad().apply { lowShelf(250f, -8f) }
    private val shelfR = Biquad().apply { lowShelf(250f, -8f) }
    private val lpL = Biquad().apply { lowpass(9000f, 0.5f) }
    private val lpR = Biquad().apply { lowpass(9000f, 0.5f) }
    private val hpL = Biquad().apply { highpass(35f) }
    private val hpR = Biquad().apply { highpass(35f) }
    private val sizzleL = Biquad().apply { bandpass(4200f, 0.55f) }
    private val sizzleR = Biquad().apply { bandpass(4200f, 0.55f) }
    private val washDrift = SlowDrift(rng, 2f, 6f)

    private class Drop {
        var active = false
        val filter = Biquad()
        var amp = 0f
        var decay = 0f
        var panL = 0f
        var panR = 0f
    }

    private val drops = Array(40) { Drop() }
    private val sizzleDensity = 1800f / SAMPLE_RATE
    private val dropRate = 22f / SAMPLE_RATE

    fun render(outL: FloatArray, outR: FloatArray, n: Int, gains: FloatArray) {
        val washMod = dbToGain(washDrift.nextBlock(n) * 1.5f)
        for (i in 0 until n) {
            val c = pinkC.next()
            var l = (pinkL.next() * 0.55f + c * 0.45f)
            var r = (pinkR.next() * 0.55f + c * 0.45f)
            l = hpL.process(lpL.process(shelfL.process(l))) * washMod
            r = hpR.process(lpR.process(shelfR.process(r))) * washMod

            // sizzle: sparse impulses with a heavy-tailed amplitude distribution
            var sl = 0f
            var sr = 0f
            if (rng.next() < sizzleDensity) {
                val a = rng.bipolar() * (0.15f + rng.next() * rng.next() * 0.85f)
                val p = rng.next()
                sl = a * (1f - p); sr = a * p
            }
            l += sizzleL.process(sl) * 0.9f
            r += sizzleR.process(sr) * 0.9f

            // near drops
            if (rng.next() < dropRate) spawnDrop()
            for (d in drops) {
                if (!d.active) continue
                val v = d.filter.process(rng.bipolar() * d.amp)
                d.amp *= d.decay
                if (d.amp < 1e-4f) d.active = false
                l += v * d.panL
                r += v * d.panR
            }
            val g = gains[i]
            outL[i] += l * g
            outR[i] += r * g
        }
    }

    private fun spawnDrop() {
        val d = drops.firstOrNull { !it.active } ?: return
        d.active = true
        val size = rng.next()
        d.filter.reset()
        d.filter.bandpass(rng.range(900f, 5200f) * (1.2f - 0.5f * size), rng.range(1.5f, 4.5f))
        d.amp = 0.05f + 0.35f * size * size
        val tau = rng.range(0.002f, 0.009f)
        d.decay = exp(-1f / (tau * SAMPLE_RATE))
        val pan = rng.next()
        d.panL = Xfade.fadeOut(pan)
        d.panR = Xfade.fadeIn(pan)
    }
}

/**
 * A few drips from a gutter into a puddle. Each drip is a short click plus the rising "plink" of the
 * air bubble that the drop traps (Minnaert resonance), which is what makes water drops sound like water.
 */
class DripSynth(private val rng: Rng) {
    private class Source(val pan: Float, var period: Float, val pitch: Float) {
        var countdown = 0
    }

    private class Voice {
        var active = false
        var phase = 0.0
        var freq = 0.0
        var freqTarget = 0.0
        var glide = 0.0
        var amp = 0f
        var decay = 0f
        var click = 0
        var panL = 0f
        var panR = 0f
    }

    private val sources = List(3) {
        Source(rng.range(0.15f, 0.85f), rng.range(0.7f, 2.6f), rng.range(1100f, 2400f)).also {
            it.countdown = (rng.range(0.2f, 2f) * SAMPLE_RATE).toInt()
        }
    }
    private val voices = Array(8) { Voice() }
    private val hp = Biquad().apply { highpass(300f) }
    private val hpR = Biquad().apply { highpass(300f) }
    private val dripDrift = SlowDrift(rng, 20f, 60f)

    fun render(outL: FloatArray, outR: FloatArray, n: Int, gains: FloatArray) {
        val drift = dripDrift.nextBlock(n)
        for (s in sources) {
            s.countdown -= n
            if (s.countdown <= 0) {
                trigger(s)
                val jitter = 1f + rng.gauss() * 0.12f
                s.countdown = (s.period * (1f + drift * 0.35f) * jitter * SAMPLE_RATE).toInt().coerceAtLeast(SAMPLE_RATE / 5)
            }
        }
        for (i in 0 until n) {
            var l = 0f
            var r = 0f
            for (v in voices) {
                if (!v.active) continue
                v.freq += (v.freqTarget - v.freq) * v.glide
                v.phase += 2.0 * PI * v.freq / SAMPLE_RATE
                var x = (sin(v.phase) * v.amp).toFloat()
                if (v.click > 0) {
                    x += rng.bipolar() * v.amp * 0.6f * (v.click / 48f); v.click--
                }
                v.amp *= v.decay
                if (v.amp < 1e-4f) v.active = false
                l += x * v.panL
                r += x * v.panR
            }
            val g = gains[i]
            outL[i] += hp.process(l) * g
            outR[i] += hpR.process(r) * g
        }
    }

    private fun trigger(s: Source) {
        val v = voices.firstOrNull { !it.active } ?: return
        v.active = true
        v.phase = 0.0
        val f0 = s.pitch * (1f + rng.gauss() * 0.04f)
        v.freq = f0.toDouble()
        v.freqTarget = f0 * rng.range(1.25f, 1.6f).toDouble()
        v.glide = 1.0 - exp(-1.0 / (rng.range(0.008f, 0.02f) * SAMPLE_RATE))
        v.amp = rng.range(0.12f, 0.3f)
        v.decay = exp(-1f / (rng.range(0.018f, 0.045f) * SAMPLE_RATE))
        v.click = 48
        v.panL = Xfade.fadeOut(s.pan)
        v.panR = Xfade.fadeIn(s.pan)
    }
}

/** Soft brown noise (integrated white noise with leak), gently low-passed, decorrelated stereo. */
class BrownSynth(private val rng: Rng) {
    private var l = 0f
    private var r = 0f
    private val lpL = Biquad().apply { lowpass(1200f, 0.6f) }
    private val lpR = Biquad().apply { lowpass(1200f, 0.6f) }
    private val hpL = Biquad().apply { highpass(28f) }
    private val hpR = Biquad().apply { highpass(28f) }

    fun render(outL: FloatArray, outR: FloatArray, n: Int, gains: FloatArray) {
        for (i in 0 until n) {
            l = (l + rng.bipolar() * 0.02f) * 0.998f
            r = (r + rng.bipolar() * 0.02f) * 0.998f
            val g = gains[i] * 1.6f
            outL[i] += hpL.process(lpL.process(l)) * g
            outR[i] += hpR.process(lpR.process(r)) * g
        }
    }
}

/** Pink noise (equal energy per octave), stereo-decorrelated, gently rolled off above 12 kHz. */
class PinkSynth(private val rng: Rng) {
    private val l = Pink(rng)
    private val r = Pink(rng)
    private val lpL = Biquad().apply { lowpass(12000f, 0.6f) }
    private val lpR = Biquad().apply { lowpass(12000f, 0.6f) }
    private val hpL = Biquad().apply { highpass(30f) }
    private val hpR = Biquad().apply { highpass(30f) }

    fun render(outL: FloatArray, outR: FloatArray, n: Int, gains: FloatArray) {
        for (i in 0 until n) {
            val g = gains[i]
            outL[i] += hpL.process(lpL.process(l.next())) * g
            outR[i] += hpR.process(lpR.process(r.next())) * g
        }
    }
}

/**
 * Singing bowls, struck softly every 6–11 s: each strike is a set of inharmonic partials (like a real
 * bowl, ratios ≈ 1 : 2.7 : 5.2 : 8.4) with long decays, each partial split into two slightly detuned
 * oscillators for the typical slow beating. Oscillators are rotating phasors (no sin() per sample).
 */
class BowlSynth(private val rng: Rng) {
    private class Partial(freq: Float, val amp: Float, decaySec: Float, val pan: Float) {
        private val w = 2.0 * Math.PI * freq / SAMPLE_RATE
        private val cw = cos(w).toFloat()
        private val sw = sin(w).toFloat()
        private var c = 1f
        private var s = 0f
        private val decay = exp(-1.0 / (decaySec * SAMPLE_RATE)).toFloat()
        var env = 0f

        fun next(): Float {
            val nc = c * cw - s * sw
            s = c * sw + s * cw
            c = nc
            val v = s * env
            env *= decay
            return v
        }

        fun renorm() {
            val m = 1f / kotlin.math.sqrt(c * c + s * s)
            c *= m; s *= m
        }
    }

    private class Strike(val partials: List<Partial>, var attack: Int)

    // three bowls of a soft pentatonic triad (F3, A3, C4)
    private val bowls = floatArrayOf(174.6f, 220f, 261.6f)
    private val ratios = floatArrayOf(1f, 2.71f, 5.18f, 8.42f)
    private val amps = floatArrayOf(1f, 0.45f, 0.2f, 0.08f)
    private val decays = floatArrayOf(11f, 6f, 3f, 1.4f)
    private val strikes = ArrayList<Strike>()
    private var untilNext = SAMPLE_RATE / 3
    private var renormCount = 0

    private fun strike() {
        val f0 = bowls[(rng.next() * bowls.size).toInt().coerceAtMost(bowls.size - 1)]
        val vel = rng.range(0.6f, 1f)
        val ps = ArrayList<Partial>()
        for (k in ratios.indices) {
            val f = f0 * ratios[k]
            val beat = rng.range(0.4f, 1.2f) // Hz
            ps.add(Partial(f - beat / 2, amps[k] * vel * 0.5f, decays[k], -0.35f))
            ps.add(Partial(f + beat / 2, amps[k] * vel * 0.5f, decays[k] * 0.95f, 0.35f))
        }
        strikes.add(Strike(ps, (0.012f * SAMPLE_RATE).toInt()))
        if (strikes.size > 4) strikes.removeAt(0)
    }

    fun render(outL: FloatArray, outR: FloatArray, n: Int, gains: FloatArray) {
        for (i in 0 until n) {
            if (--untilNext <= 0) {
                strike()
                untilNext = (rng.range(6f, 11f) * SAMPLE_RATE).toInt()
            }
            var l = 0f
            var r = 0f
            for (st in strikes) {
                if (st.attack > 0) {
                    // soft mallet: the partials swell in over ~12 ms instead of a hard click
                    val a = 1f - st.attack / (0.012f * SAMPLE_RATE)
                    for (p in st.partials) p.env = p.amp * a * a
                    st.attack--
                }
                for (p in st.partials) {
                    val v = p.next()
                    l += v * (1f - p.pan)
                    r += v * (1f + p.pan)
                }
            }
            val g = gains[i]
            outL[i] += l * g
            outR[i] += r * g
        }
        renormCount += n
        if (renormCount > SAMPLE_RATE) {
            renormCount = 0
            for (st in strikes) for (p in st.partials) p.renorm()
            strikes.removeAll { s -> s.attack == 0 && s.partials.all { it.env < 1e-4f } }
        }
    }
}

/**
 * "Klangteppich": a warm, floating chord for breathing and meditation (D major with an added ninth,
 * low and open). Every note is two slightly detuned oscillators – one leaning left, one right – with
 * soft 2nd and 3rd harmonics, so the chord beats slowly and lives; each note also swells on its own
 * very slow cycle. Pure tones, no noise: nothing in it can sound harsh. Rotating phasors, no sin() per sample.
 */
class PadSynth(private val rng: Rng) {
    private class Osc(freq: Double) {
        private val cw: Float
        private val sw: Float
        private var c = 1f
        private var s = 0f

        init {
            val w = 2.0 * PI * freq / SAMPLE_RATE
            cw = cos(w).toFloat(); sw = sin(w).toFloat()
        }

        fun next(): Float {
            val nc = c * cw - s * sw
            s = c * sw + s * cw
            c = nc
            return s
        }

        fun renorm() {
            val m = 1f / kotlin.math.sqrt(c * c + s * s)
            c *= m; s *= m
        }
    }

    private class Note(f: Double, val amp: Float, rng: Rng) {
        val l1 = Osc(f * (1.0 - 0.0011)); val r1 = Osc(f * (1.0 + 0.0013))
        val l2 = Osc(2 * f * (1.0 + 0.0007)); val r2 = Osc(2 * f * (1.0 - 0.0009))
        val l3 = Osc(3 * f)
        val swellW = 2.0 * PI * (0.025 + rng.next() * 0.04) / SAMPLE_RATE
        var swellPh = rng.next() * 2.0 * PI
    }

    private val notes = listOf(
        73.42 to 0.30f,  // D2
        110.0 to 0.42f,  // A2
        146.83 to 0.50f, // D3
        184.99 to 0.30f, // F#3
        220.0 to 0.38f,  // A3
        329.63 to 0.16f, // E4 – the open, hopeful ninth
    ).map { (f, a) -> Note(f, a, rng) }
    private var count = 0

    fun render(outL: FloatArray, outR: FloatArray, n: Int, gains: FloatArray) {
        for (note in notes) {
            note.swellPh += note.swellW * n
            val sw = (0.7 + 0.3 * sin(note.swellPh)).toFloat() * note.amp * 0.12f
            for (i in 0 until n) {
                val g = gains[i] * sw
                val h3 = note.l3.next() * 0.05f
                outL[i] += (note.l1.next() + note.l2.next() * 0.22f + h3) * g
                outR[i] += (note.r1.next() + note.r2.next() * 0.22f + h3) * g
            }
        }
        if (++count % 64 == 0) for (note in notes) {
            note.l1.renorm(); note.r1.renorm(); note.l2.renorm(); note.r2.renorm(); note.l3.renorm()
        }
    }
}
