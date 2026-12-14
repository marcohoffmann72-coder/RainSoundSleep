package com.rainsoundsleep.app.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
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

/** Sine oscillator as a rotating phasor (no sin() per sample); renormalised now and then. */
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

/**
 * "Klangteppich": a warm chord that breathes with you (D major with an added ninth, low and open).
 * It has no movement of its own – everything it does follows the breath, so it is clearly in time:
 * breathing in, the upper voices bloom and the tone opens; breathing out, they fade and only the
 * warm low drone stays. Every voice is two slightly detuned oscillators, one leaning left, one right.
 */
class PadSynth(private val rng: Rng) {
    private class Voice(f: Double, val amp: Float, val bloom: Boolean) {
        val l1 = Osc(f * (1.0 - 0.0011)); val r1 = Osc(f * (1.0 + 0.0013))
        val l2 = Osc(2 * f * (1.0 + 0.0007)); val r2 = Osc(2 * f * (1.0 - 0.0009))
    }

    private val voices = listOf(
        Voice(73.42, 0.30f, false),  // D2
        Voice(110.0, 0.40f, false),  // A2
        Voice(146.83, 0.42f, false), // D3
        Voice(184.99, 0.30f, true),  // F#3
        Voice(220.0, 0.34f, true),   // A3
        Voice(293.66, 0.20f, true),  // D4
        Voice(329.63, 0.16f, true),  // E4 – the open, hopeful ninth
    )
    private var count = 0
    private var lvSmooth = 0.6f

    /**
     * [breath]: breath level per frame (0 out … 1 in) or null when not breathing; [depth] 0…1 how much
     * the breath leads (fades in and out with the exercise).
     */
    fun render(outL: FloatArray, outR: FloatArray, n: Int, gains: FloatArray, breath: FloatArray?, depth: Float) {
        for (i in 0 until n) {
            val target = if (breath != null) 0.6f + (breath[i] - 0.6f) * depth else 0.6f
            lvSmooth += (target - lvSmooth) * 0.0005f // ~40 ms: no zipper noise, no audible lag
            val lv = lvSmooth
            val base = (0.42f + 0.58f * lv) * 0.13f
            val bloom = lv * lv * 0.13f
            val h2 = 0.10f + 0.22f * lv
            var a = 0f
            var b = 0f
            for (v in voices) {
                val g = v.amp * (if (v.bloom) bloom else base)
                a += (v.l1.next() + v.l2.next() * h2) * g
                b += (v.r1.next() + v.r2.next() * h2) * g
            }
            val gg = gains[i]
            outL[i] += a * gg
            outR[i] += b * gg
        }
        if (++count % 64 == 0) for (v in voices) {
            v.l1.renorm(); v.r1.renorm(); v.l2.renorm(); v.r2.renorm()
        }
    }
}

/**
 * "Meeresatmen": a synthetic surf that breathes with you. Breathing in, a wave rolls in – it grows
 * louder and brighter; at the top it breaks into soft foam; breathing out, it washes back and the
 * sea becomes a low, quiet murmur. Outside the exercise it keeps its own slow rhythm (about 11 s).
 * Pink noise, independent for left and right, so the sea is wide and has no pitch.
 */
class OceanSynth(private val rng: Rng) {
    private val pinkL = Pink(rng)
    private val pinkR = Pink(rng)
    private val lp = Array(4) { Biquad() }
    private val foamHpL = Biquad().apply { highpass(2200f, 0.6f) }
    private val foamHpR = Biquad().apply { highpass(2200f, 0.6f) }
    private val foamLpL = Biquad().apply { lowpass(9000f, 0.6f) }
    private val foamLpR = Biquad().apply { lowpass(9000f, 0.6f) }
    private val hpL = Biquad().apply { highpass(35f) }
    private val hpR = Biquad().apply { highpass(35f) }
    private var lvSmooth = 0.3f
    private var foam = 0f
    private val foamRelease = (1.0 - exp(-1.0 / (1.6 * SAMPLE_RATE))).toFloat()
    private val foamAttack = (1.0 - exp(-1.0 / (0.35 * SAMPLE_RATE))).toFloat()
    // own rhythm when not breathing
    private var autoT = 0.0
    private var autoLen = 11.0
    private var lastCut = -1f
    private var body = 0f

    private fun autoLevel(): Float {
        val inPart = 0.42
        val x = autoT / autoLen
        val e = if (x < inPart) x / inPart else 1.0 - (x - inPart) / (1.0 - inPart)
        return (0.5 - 0.5 * cos(PI * e)).toFloat()
    }

    fun render(outL: FloatArray, outR: FloatArray, n: Int, gains: FloatArray, breath: FloatArray?, depth: Float) {
        for (i in 0 until n) {
            autoT += 1.0 / SAMPLE_RATE
            if (autoT >= autoLen) {
                autoT -= autoLen; autoLen = 9.5 + rng.next() * 4.0
            }
            val own = autoLevel()
            val target = if (breath != null) own + (breath[i] - own) * depth else own
            lvSmooth += (target - lvSmooth) * 0.0005f
            val w = lvSmooth
            if (i and 31 == 0) {
                val cut = exp(ln(260f) + (ln(3200f) - ln(260f)) * w)
                if (abs(cut - lastCut) > 2f) {
                    lp[0].lowpass(cut, 0.54f); lp[1].lowpass(cut, 1.31f)
                    lp[2].lowpass(cut, 0.54f); lp[3].lowpass(cut, 1.31f)
                    lastCut = cut
                }
                body = dbToGain(-15f * (1f - w)) * 0.55f
            }
            val wl = pinkL.next()
            val wr = pinkR.next()
            val bl = hpL.process(lp[1].process(lp[0].process(wl))) * body
            val br = hpR.process(lp[3].process(lp[2].process(wr))) * body
            // foam: rises as the wave breaks, lingers while it washes back
            val ft = w * w * w * w
            foam += (ft - foam) * (if (ft > foam) foamAttack else foamRelease)
            val fl = foamLpL.process(foamHpL.process(wr)) * foam * 0.22f
            val fr = foamLpR.process(foamHpR.process(wl)) * foam * 0.22f
            val g = gains[i]
            outL[i] += (bl + fl) * g
            outR[i] += (br + fr) * g
        }
    }
}
