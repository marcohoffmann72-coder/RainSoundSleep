package com.rainsoundsleep.app.audio

import kotlin.math.max
import kotlin.math.pow

/**
 * Thunder from real, full-band field recordings.
 *
 * Distance is what a real storm gives you: a close strike is a crack with a bright, ripping attack,
 * a mid-distance strike is a heavy boom, a far one a soft roll. So every event picks a recording of
 * the right kind – the recordings are never re-pitched and only get a gentle 12 dB/oct low-pass for
 * the air between you and the storm (open nearby, ~4.5 kHz far away). Their own outdoor echo is kept;
 * no artificial reverb, no synthesised rumble.
 *
 * Memory: only a few clips per kind are decoded at a time; after a clip has played it is swapped for
 * another one, so over the night every recording comes round.
 */
class ThunderEngine(
    private val rng: Rng,
    private val clipProvider: (String) -> PcmData?,
    private val load: (String) -> Unit = {},
    private val unload: (String) -> Unit = {},
) {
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
        val lpL = Biquad()
        val lpR = Biquad()
        var filtered = false
        var delay = 0
    }

    private enum class Kind(val base: Float) { NEAR(0f), MID(-1f), FAR(-2f) }

    private val pools = mapOf(
        Kind.NEAR to SoundCatalog.thunderNear,
        Kind.MID to SoundCatalog.thunderMid,
        Kind.FAR to SoundCatalog.thunderFar,
    )
    private val resident = mutableMapOf<Kind, MutableList<String>>()
    private var loaded = false

    private val voices = Array(4) { Voice() }
    private var countdown = (8f * SAMPLE_RATE).toInt()
    private var cellEnergy = 0.5f
    private val cellDrift = SlowDrift(rng, 60f, 180f)
    private val recent = ArrayDeque<String>()
    /** Seconds between rendering and hearing (set by the audio engine); the flash waits for it. */
    @Volatile var outputLatencySec = 0.3f
    private var flashIn = -1
    private var flashStrength = 0f
    private var flashD = 0f

    /** "Donner jetzt" while the clips are still being decoded: retried for a few seconds, never dropped. */
    private var pendingForced = 0

    fun strikeNow() {
        triggerNow = true
    }

    fun resetSchedule() {
        countdown = (rng.range(6f, 20f) * SAMPLE_RATE).toInt()
    }

    /** Decodes a few clips of every kind (audio thread). */
    fun loadClips() {
        if (loaded) return
        loaded = true
        for ((k, pool) in pools) {
            val pick = pool.shuffled(java.util.Random(rng.nextLong())).take(RESIDENT).toMutableList()
            resident[k] = pick
            pick.forEach(load)
        }
    }

    /** Frees the decoded clips (audio thread); voices that still play keep their own reference. */
    fun unloadClips() {
        if (!loaded) return
        loaded = false
        resident.values.forEach { it.forEach(unload) }
        resident.clear()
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
            loadClips()
            pendingForced = 5 * SAMPLE_RATE
        }
        if (pendingForced > 0) {
            if (spawn(forced = true)) pendingForced = 0 else pendingForced -= n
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
        if (flashIn >= 0) {
            flashIn -= n
            if (flashIn < 0) onStrike?.invoke(flashStrength, flashD)
        }
        for (v in voices) if (v.active) renderVoice(v, outL, outR, n)
    }

    private fun spawn(forced: Boolean): Boolean {
        // pressed by hand: it should answer at once and be clearly heard, so never from far away
        val d = if (forced) (minOf(distance, 0.45f) + rng.gauss() * 0.08f).coerceIn(0f, 0.5f)
        else (distance + rng.gauss() * 0.18f).coerceIn(0f, 1f)
        val kind = chooseKind(d)
        val pick = choose(kind, forced) ?: return false
        val (id, clip, k) = pick
        // light is faster than sound: ~3 s per kilometre. Close strikes crack almost at once.
        val delay = if (forced) 0
        else ((0.1f + d * d * 4.5f + rng.next() * 0.4f) * SAMPLE_RATE).toInt()
        // a free voice, else the one that is furthest into its (quiet) tail
        val v = voices.firstOrNull { !it.active }
            ?: voices.maxByOrNull { it.pos / maxOf(1, it.clip?.frames ?: 1) }!!
        v.active = true
        v.clip = clip
        v.pos = 0.0
        // a hair of variation only: real thunder is never slowed down
        v.rate = 1.0 + rng.gauss() * 0.008
        // the air: open for close strikes, ~4.5 kHz far away (12 dB/oct, Butterworth)
        val cutoff = 18000f * 0.25f.pow(d)
        v.filtered = cutoff < 16000f
        v.lpL.reset(); v.lpR.reset()
        if (v.filtered) {
            v.lpL.lowpass(cutoff); v.lpR.lowpass(cutoff)
        }
        v.gain = sliderToGain(level) * dbToGain(k.base - d * 3f + rng.gauss() * 1.5f)
        val pan = rng.range(0.25f, 0.75f)
        // stereo recordings: keep their width, just lean them to one side
        v.panL = Xfade.fadeOut(pan) * 1.41f
        v.panR = Xfade.fadeIn(pan) * 1.41f
        v.delay = delay
        val strength = when (k) {
            Kind.NEAR -> 1f; Kind.MID -> 0.7f; Kind.FAR -> 0.4f
        } * rng.range(0.75f, 1f)
        // the flash is shown when this moment is actually heard (output buffer), so a strike by hand
        // flashes and cracks together; a distant one still rolls in after the flash
        flashStrength = strength * level
        flashD = d
        flashIn = (outputLatencySec.coerceIn(0f, 1.5f) * SAMPLE_RATE).toInt()
        rotate(k, id)
        return true
    }

    private fun chooseKind(d: Float): Kind {
        val r = rng.next()
        return when {
            d < 0.3f -> if (r < 0.7f) Kind.NEAR else Kind.MID
            d < 0.6f -> if (r < 0.2f) Kind.NEAR else if (r < 0.7f) Kind.MID else Kind.FAR
            else -> if (r < 0.3f) Kind.MID else Kind.FAR
        }
    }

    /** A decoded clip of this kind (or a neighbouring one), avoiding the last few. */
    private fun choose(kind: Kind, forced: Boolean): Triple<String, PcmData, Kind>? {
        loadClips()
        val order = when (kind) {
            Kind.NEAR -> listOf(Kind.NEAR, Kind.MID, Kind.FAR)
            Kind.MID -> listOf(Kind.MID, Kind.NEAR, Kind.FAR)
            Kind.FAR -> listOf(Kind.FAR, Kind.MID, Kind.NEAR)
        }
        // without force only the wanted kind or its direct neighbour: a far roll must not turn into a crack
        for (k in if (forced) order else order.take(2)) {
            val ids = resident[k] ?: continue
            val ready = ids.mapNotNull { id -> clipProvider(id)?.let { id to it } }
            if (ready.isEmpty()) continue
            val fresh = ready.filter { it.first !in recent }.ifEmpty { ready }
            val (id, clip) = fresh[(rng.next() * fresh.size).toInt().coerceAtMost(fresh.size - 1)]
            recent.addLast(id)
            while (recent.size > 4) recent.removeFirst()
            return Triple(id, clip, k)
        }
        return null
    }

    /** Swaps a played clip for another one of the same kind. */
    private fun rotate(k: Kind, played: String) {
        val ids = resident[k] ?: return
        val pool = pools[k] ?: return
        val others = pool.filter { it !in ids }
        if (others.isEmpty()) return
        val next = others[(rng.next() * others.size).toInt().coerceAtMost(others.size - 1)]
        ids.remove(played)
        unload(played)
        ids.add(next)
        load(next)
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
                v.active = false; v.clip = null; return
            }
            val f = (v.pos - ip).toFloat()
            // cubic hermite interpolation
            var l = hermite(c.left(maxOf(ip - 1, 0)), c.left(ip), c.left(ip + 1), c.left(ip + 2), f)
            var r = hermite(c.right(maxOf(ip - 1, 0)), c.right(ip), c.right(ip + 1), c.right(ip + 2), f)
            if (v.filtered) {
                l = v.lpL.process(l); r = v.lpR.process(r)
            }
            outL[i] += l * v.gain * v.panL
            outR[i] += r * v.gain * v.panR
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

    companion object {
        /** Decoded clips per kind (~25 s each ≈ 4.8 MB). */
        private const val RESIDENT = 2
    }
}
