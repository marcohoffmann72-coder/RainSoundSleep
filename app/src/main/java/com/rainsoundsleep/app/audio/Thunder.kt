package com.rainsoundsleep.app.audio

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow

/**
 * Thunder that never sounds the same twice.
 *
 * Every event picks a recording (close strikes or rolls from a real storm) or synthesises a distant
 * rumble, then varies it: playback speed (bigger/further away when slower), distance low-pass,
 * level, stereo position and how much of it reaches the "landscape" reverb. Events come in storm
 * cells – sometimes a few strikes close together, then quiet for a while.
 */
class ThunderEngine(private val rng: Rng, private val clipProvider: (String) -> PcmData?) {
    // settings (written from the UI thread)
    @Volatile var enabled = false
    @Volatile var level = 0.7f
    @Volatile var frequency = 0.4f   // 0 = rare … 1 = often
    @Volatile var distance = 0.5f    // 0 = right above you … 1 = far away
    @Volatile private var triggerNow = false

    /** Called when the lightning flashes: strength (0..1) and distance (0..1). The sound follows later. */
    var onStrike: ((Float, Float) -> Unit)? = null

    private class Voice {
        var active = false
        var clip: PcmData? = null
        var pos = 0.0
        var rate = 1.0
        var gain = 0f
        var panL = 0f
        var panR = 0f
        var send = 0f
        val lp1L = Biquad()
        val lp1R = Biquad()
        val lp2L = Biquad()
        val lp2R = Biquad()
        var delay = 0
    }

    private class Rumble {
        var active = false
        var t = 0
        var length = 0
        var gain = 0f
        var pan = 0.5f
        var send = 0.5f
        val rolls = FloatArray(16)
        val rollDecay = FloatArray(16)
        val rollAttack = FloatArray(16)
        var rollCount = 0
        var brownL = 0f
        var brownR = 0f
        val lpL = Biquad()
        val lpR = Biquad()
        val midL = Biquad()
        val midR = Biquad()
        var env = 0f
        var delay = 0
    }

    private val voices = Array(4) { Voice() }
    private val rumbles = Array(2) { Rumble() }
    private val reverb = Reverb(0.9f, 0.55f)
    private val sendL = FloatArray(4096)
    private val sendR = FloatArray(4096)
    private var countdown = (8f * SAMPLE_RATE).toInt()
    private var cellEnergy = 0.5f
    private val cellDrift = SlowDrift(rng, 60f, 180f)
    private val recent = ArrayDeque<String>()

    fun strikeNow() {
        triggerNow = true
    }

    fun resetSchedule() {
        countdown = (rng.range(6f, 20f) * SAMPLE_RATE).toInt()
    }

    private fun meanInterval(): Float {
        // 0 → every ~4 min, 1 → every ~20 s
        val f = frequency.coerceIn(0f, 1f)
        return 240f * (20f / 240f).pow(f)
    }

    /** Renders thunder into the given buffers (added). */
    fun render(outL: FloatArray, outR: FloatArray, n: Int) {
        if (triggerNow) {
            triggerNow = false
            spawn(forced = true)
        } else if (enabled) {
            countdown -= n
            if (countdown <= 0) {
                spawn(forced = false)
                // storm cells: after a strike, a follow-up is more likely for a while
                cellEnergy = (cellEnergy * 0.6f + 0.4f + cellDrift.nextBlock(0) * 0.2f).coerceIn(0.2f, 1f)
                val burst = rng.next() < 0.28f * cellEnergy
                val mean = meanInterval()
                val wait = if (burst) rng.range(6f, 18f) else max(10f, rng.exponential(mean) * 0.7f + mean * 0.3f)
                countdown = (wait * SAMPLE_RATE).toInt()
            }
        }
        java.util.Arrays.fill(sendL, 0, n, 0f)
        java.util.Arrays.fill(sendR, 0, n, 0f)
        var any = false
        for (v in voices) if (v.active) {
            renderVoice(v, outL, outR, n); any = true
        }
        for (r in rumbles) if (r.active) {
            renderRumble(r, outL, outR, n); any = true
        }
        // reverb only while something sounds (plus its tail) – saves battery
        if (any || tailFrames > 0) {
            reverb.process(sendL, sendR, outL, outR, n, 2.2f)
            tailFrames = if (any) 6 * SAMPLE_RATE else max(0, tailFrames - n)
        }
    }

    private var tailFrames = 0

    private fun spawn(forced: Boolean) {
        val d = (distance + rng.gauss() * 0.18f).coerceIn(0f, 1f)
        val strength = (1f - d * 0.65f) * rng.range(0.7f, 1f)
        val useSynth = d > 0.72f && rng.next() < 0.55f
        // light is faster than sound: ~3 s per kilometre. Close strikes crack almost at once.
        val delay = ((0.15f + d * d * 4.5f + rng.next() * 0.4f) * SAMPLE_RATE).toInt()
        val ok = if (useSynth) spawnRumble(d, delay) else spawnClip(d, forced, delay)
        if (ok) onStrike?.invoke(strength * level, d)
    }

    private fun chooseClip(d: Float): String {
        val pool = when {
            d < 0.3f -> if (rng.next() < 0.75f) SoundCatalog.thunderNear else SoundCatalog.thunderRolls
            d < 0.55f -> if (rng.next() < 0.35f) SoundCatalog.thunderNear else SoundCatalog.thunderRolls
            else -> SoundCatalog.thunderRolls
        }
        val candidates = pool.filter { it !in recent }.ifEmpty { pool }
        val c = candidates[(rng.next() * candidates.size).toInt().coerceAtMost(candidates.size - 1)]
        recent.addLast(c)
        while (recent.size > 3) recent.removeFirst()
        return c
    }

    private fun spawnClip(d: Float, forced: Boolean, delay: Int): Boolean {
        val id = chooseClip(d)
        val clip = clipProvider(id) ?: return if (forced) spawnRumble(d, delay) else false
        val v = voices.firstOrNull { !it.active } ?: voices.minByOrNull { it.gain }!!
        v.active = true
        v.clip = clip
        v.pos = 0.0
        v.rate = (1.0 + rng.gauss() * 0.035 - d * 0.10).coerceIn(0.82, 1.08)
        val cutoff = 16000f * (0.045f).pow(d)            // 16 kHz close … ~720 Hz far
        v.lp1L.reset(); v.lp1R.reset(); v.lp2L.reset(); v.lp2R.reset()
        v.lp1L.lowpass(cutoff); v.lp1R.lowpass(cutoff); v.lp2L.lowpass(cutoff); v.lp2R.lowpass(cutoff)
        v.gain = sliderToGain(level) * dbToGain(5f - d * 12f + rng.gauss() * 1.5f)
        val pan = rng.range(0.2f, 0.8f)
        // stereo recordings: keep their width, just lean them to one side
        v.panL = Xfade.fadeOut(pan) * 1.41f
        v.panR = Xfade.fadeIn(pan) * 1.41f
        v.send = 0.12f + 0.5f * d
        v.delay = delay
        return true
    }

    private fun renderVoice(v: Voice, outL: FloatArray, outR: FloatArray, n: Int) {
        val c = v.clip ?: run { v.active = false; return }
        val last = c.frames - 3
        var start = 0
        if (v.delay > 0) {
            start = minOf(n, v.delay); v.delay -= start
            if (start == n) return
        }
        for (i in start until n) {
            val ip = v.pos.toInt()
            if (ip >= last) {
                v.active = false; return
            }
            val f = (v.pos - ip).toFloat()
            // cubic hermite interpolation – clean when slowing down the recording
            val l = hermite(c.left(maxOf(ip - 1, 0)), c.left(ip), c.left(ip + 1), c.left(ip + 2), f)
            val r = hermite(c.right(maxOf(ip - 1, 0)), c.right(ip), c.right(ip + 1), c.right(ip + 2), f)
            val fl = v.lp2L.process(v.lp1L.process(l)) * v.gain
            val fr = v.lp2R.process(v.lp1R.process(r)) * v.gain
            outL[i] += fl * v.panL
            outR[i] += fr * v.panR
            sendL[i] += fl * v.send
            sendR[i] += fr * v.send
            v.pos += v.rate
        }
    }

    private fun hermite(xm1: Float, x0: Float, x1: Float, x2: Float, t: Float): Float {
        val c0 = x0
        val c1 = 0.5f * (x1 - xm1)
        val c2 = xm1 - 2.5f * x0 + 2f * x1 - 0.5f * x2
        val c3 = 0.5f * (x2 - xm1) + 1.5f * (x0 - x1)
        return ((c3 * t + c2) * t + c1) * t + c0
    }

    /** Synthesised distant thunder: brown noise shaped by a series of overlapping "rolls". */
    private fun spawnRumble(d: Float, delay: Int): Boolean {
        val r = rumbles.firstOrNull { !it.active } ?: return false
        r.active = true
        r.delay = delay
        r.t = 0
        r.length = (rng.range(7f, 14f) * SAMPLE_RATE).toInt()
        r.gain = sliderToGain(level) * dbToGain(-17f - d * 5f) * rng.range(0.7f, 1f)
        r.pan = rng.range(0.15f, 0.85f)
        r.send = 0.45f + 0.4f * d
        r.rollCount = 3 + (rng.next() * 7).toInt()
        var start = 0f
        for (k in 0 until r.rollCount) {
            r.rolls[k] = start
            r.rollAttack[k] = rng.range(0.15f, 0.7f)
            r.rollDecay[k] = rng.range(0.8f, 2.8f)
            start += rng.exponential(0.9f) + 0.15f
        }
        val cutoff = 120f + (1f - d) * 260f
        r.lpL.reset(); r.lpR.reset(); r.midL.reset(); r.midR.reset()
        r.lpL.lowpass(cutoff, 0.6f); r.lpR.lowpass(cutoff, 0.6f)
        r.midL.bandpass(380f + (1f - d) * 300f, 0.8f); r.midR.bandpass(380f + (1f - d) * 300f, 0.8f)
        r.brownL = 0f; r.brownR = 0f
        r.env = 0f
        return true
    }

    private fun renderRumble(r: Rumble, outL: FloatArray, outR: FloatArray, n: Int) {
        val pl = Xfade.fadeOut(r.pan)
        val pr = Xfade.fadeIn(r.pan)
        // envelope evaluated per 32-frame chunk (cheap) and interpolated
        var i = 0
        if (r.delay > 0) {
            i = minOf(n, r.delay); r.delay -= i
            if (i == n) return
        }
        while (i < n) {
            val chunk = minOf(32, n - i)
            val ts = (r.t + chunk / 2).toFloat() / SAMPLE_RATE
            var e = 0f
            for (k in 0 until r.rollCount) {
                val dt = ts - r.rolls[k]
                if (dt < 0) continue
                val a = if (dt < r.rollAttack[k]) dt / r.rollAttack[k] else exp(-(dt - r.rollAttack[k]) / r.rollDecay[k])
                e += a * (0.6f + 0.4f * (k % 3) / 2f)
            }
            val fadeTail = ((r.length - r.t).toFloat() / SAMPLE_RATE).coerceIn(0f, 1f)
            e = (e * fadeTail).coerceAtMost(1.6f)
            for (j in 0 until chunk) {
                val idx = i + j
                r.env += (e - r.env) * 0.002f
                r.brownL = (r.brownL + rng.bipolar() * 0.05f) * 0.997f
                r.brownR = (r.brownR + rng.bipolar() * 0.05f) * 0.997f
                val low = r.lpL.process(r.brownL) * 2.2f
                val lowR = r.lpR.process(r.brownR) * 2.2f
                val mid = r.midL.process(rng.bipolar()) * 0.06f * r.env
                val midR = r.midR.process(rng.bipolar()) * 0.06f * r.env
                val l = (low + mid) * r.env * r.gain
                val rr = (lowR + midR) * r.env * r.gain
                outL[idx] += l * pl
                outR[idx] += rr * pr
                sendL[idx] += l * r.send
                sendR[idx] += rr * r.send
            }
            r.t += chunk
            i += chunk
        }
        if (r.t >= r.length) r.active = false
    }
}
