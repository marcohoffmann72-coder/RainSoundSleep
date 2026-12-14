package com.rainsoundsleep.app.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * The complete sound engine without any Android dependency (so it can be tested on the JVM).
 * Renders interleaved stereo float frames at 48 kHz.
 */
class Mixer(
    private val requestPcm: (asset: String, onReady: (PcmData) -> Unit) -> Unit,
    private val pcmIfReady: (asset: String) -> PcmData?,
    private val releasePcm: (asset: String) -> Unit = {},
    seed: Long = System.nanoTime(),
) {
    private val rng = Rng(seed)

    // ---------- settings written from the UI thread ----------
    private val volumes = ConcurrentHashMap<String, Float>()
    @Volatile var indoor = 0f
    @Volatile var liveliness = 0.5f
    @Volatile var master = 1f
    @Volatile var duck = 1f
    /** Tone: −1 bright … 0 neutral … +1 warm/dark. */
    @Volatile var warmth = 0f
    /** 0..1 – "Einschlaf-Kurve": quieter and darker towards the end of the timer. */
    @Volatile var windDown = 0f
    /** Gentle mode for anxiety: softens transients and sharp highs. */
    @Volatile var gentle = false
    /** "Leise Nacht": the soft compressor of the gentle mode for every scene (thunder and drops rounded off). */
    @Volatile var nightComp = false
    /** The listener's own sound settings (bass, treble, width, headphones, phone speaker). */
    val userSound = UserSound()
    val room = RoomVerb()
    /** "Räumlich": second, mirrored voice for every recording (0…1). */
    @Volatile var spread = 0f

    /** Lightning callback (audio thread!): strength 0..1, distance 0..1. */
    @Volatile var onLightning: ((Float, Float) -> Unit)? = null

    // ---------- breathing ("Atem-Regen") ----------
    /** Seconds for inhale, hold, exhale, hold. */
    @Volatile var breathPattern = floatArrayOf(4f, 0f, 6f, 0f)
    @Volatile var breathOn = false
    /** physiological sigh: phase 1 is a short second in-breath instead of a hold */
    @Volatile var breathDouble = false
    private val breathDepth = Smoother(2f)
    private var breathT = 0.0
    /** Current stage 0 inhale, 1 hold, 2 exhale, 3 hold; and progress 0..1 within it (for the UI). */
    @Volatile var breathStage = 0
        private set
    @Volatile var breathProgress = 0f
        private set

    fun restartBreath() {
        breathT = 0.0
    }

    /** Position in the breathing cycle (s) and when it was rendered (System.nanoTime), for a smooth UI clock. */
    class BreathStamp(val cycleSec: Double, val atNanos: Long, val pattern: FloatArray, val double: Boolean)

    @Volatile var breathStamp: BreathStamp? = null
        internal set

    val thunder = ThunderEngine(
        rng,
        clipProvider = { id -> pcmIfReady(id) ?: run { requestPcm(id) {}; null } },
        load = { id -> requestPcm(id) {} },
        unload = { id -> releasePcm(id) },
    )

    fun setVolumes(map: Map<String, Float>) {
        for (def in SoundCatalog.layers) volumes[def.id] = (map[def.id] ?: 0f).coerceIn(0f, 1f)
    }

    /** The volume the engine currently has for a layer (tests, diagnosis). */
    fun volumeOf(id: String): Float = volumes[id] ?: 0f

    fun setVolume(id: String, v: Float) {
        volumes[id] = v.coerceIn(0f, 1f)
    }

    // ---------- fade envelope (start / pause / sleep timer) ----------
    // Works directly on the output gain. Fading in rises linearly in amplitude, so the rain is audible
    // right away (-20 dB after 10 % of the fade) instead of creeping out of silence; fading out falls
    // quadratically for a soft, natural tail.
    private class FadeRequest(val target: Float, val frames: Int, val onDone: (() -> Unit)?)
    @Volatile private var fadeRequest: FadeRequest? = null
    private var fadeGain = 0f
    private var fadeStart = 0f
    private var fadeTarget = 0f
    private var fadeTotal = 0
    private var fadePos = 0
    private var fadeDone: (() -> Unit)? = null
    val fadeLevel: Float get() = fadeGain

    fun fadeTo(target: Float, seconds: Float, onDone: (() -> Unit)? = null) {
        fadeRequest = FadeRequest(target.coerceIn(0f, 1f), max(1f, seconds * SAMPLE_RATE).toInt(), onDone)
    }

    /** Only while the audio thread is not running. */
    fun setFadeImmediately(v: Float) {
        fadeRequest = null
        fadeGain = v; fadeTarget = v; fadeTotal = 0; fadeDone = null
    }

    // ---------- start gate & start-up measurement ----------
    @Volatile private var holdFrames = -1
    @Volatile private var markFrames = -1
    /** Called (on the audio thread) with the number of frames from [startGate] until sound was produced. */
    @Volatile var onAudible: ((Int) -> Unit)? = null

    /**
     * The fade-in waits (at most [MAX_HOLD]) until all recordings of the mix are ready, so a mix always
     * starts as a whole instead of one layer after another.
     */
    fun startGate() {
        holdFrames = 0
        markFrames = 0
    }

    // ---------- layers ----------
    private inner class Layer(val def: LayerDef) {
        val texture = if (def.kind == LayerKind.RECORDING) TextureLayer(rng) else null
        val rain = if (def.kind == LayerKind.SYNTH_RAIN) RainSynth(rng) else null
        val drips = if (def.kind == LayerKind.SYNTH_DRIPS) DripSynth(rng) else null
        val brown = if (def.kind == LayerKind.SYNTH_BROWN) BrownSynth(rng) else null
        val pink = if (def.kind == LayerKind.SYNTH_PINK) PinkSynth(rng) else null
        val bowl = if (def.kind == LayerKind.SYNTH_BOWL) BowlSynth(rng) else null
        val pad = if (def.kind == LayerKind.SYNTH_PAD) PadSynth(rng) else null
        val ocean = if (def.kind == LayerKind.SYNTH_OCEAN) OceanSynth(rng) else null
        val gain = Smoother(0.6f)
        val drift = SlowDrift(rng, 12f, 45f)
        val calib = dbToGain(def.calibrationDb) * when (def.kind) {
            LayerKind.RECORDING -> 1f
            LayerKind.SYNTH_RAIN -> 0.55f
            LayerKind.SYNTH_DRIPS -> 0.7f // measured −38.5 LUFS at 0.5 (others ≈ −29): a little more present
            LayerKind.SYNTH_BROWN -> 0.5f
            LayerKind.SYNTH_PINK -> 0.3f // measured 3.5 dB louder than the rain layers at 0.45
            LayerKind.SYNTH_BOWL -> 0.15f
            LayerKind.SYNTH_PAD -> 1f
            LayerKind.SYNTH_OCEAN -> 1f
        }
        /** Recordings with very spiky drops or crackles get their extreme peaks softened. */
        val tamer = TAMED[def.id]?.let { TransientTamer(it) }
        var requested = false
        var silentFrames = 0
        val isRain = def.category == LayerCategory.RAIN || def.kind == LayerKind.SYNTH_RAIN
        /** follows the breath in the breathing exercise */
        val breathes = isRain || def.id == "waves" || def.id == "stream"

        fun render(l: FloatArray, r: FloatArray, n: Int, gains: FloatArray) {
            when {
                texture != null -> {
                    if (texture.pcm == null) {
                        if (!requested) {
                            requested = true
                            requestPcm(def.id) { texture.pcm = it }
                        }
                        return
                    }
                    texture.render(l, r, n, gains)
                }
                rain != null -> rain.render(l, r, n, gains)
                drips != null -> drips.render(l, r, n, gains)
                brown != null -> brown.render(l, r, n, gains)
                pink != null -> pink.render(l, r, n, gains)
                bowl != null -> bowl.render(l, r, n, gains)
                pad != null -> pad.render(l, r, n, gains, breathNow, breathDepthNow)
                ocean != null -> ocean.render(l, r, n, gains, breathNow, breathDepthNow)
            }
        }
    }

    private val layers = SoundCatalog.layers.map { Layer(it) }

    // ---------- buses & processing ----------
    private val maxBlock = 4096
    private val outL = FloatArray(maxBlock)
    private val outR = FloatArray(maxBlock)
    private val inL = FloatArray(maxBlock)
    private val inR = FloatArray(maxBlock)
    private val gains = FloatArray(maxBlock)
    private val tmpL = FloatArray(maxBlock)
    private val tmpR = FloatArray(maxBlock)

    private val indoorSmooth = Smoother(0.5f)
    private val indoorLp = Array(4) { Biquad() }
    private var lastCutoff = -1f
    private val showerDrift = SlowDrift(rng, 25f, 90f)
    private var swellDb = 0f
    private var thunderLoaded = false
    private var thunderOffFrames = 0

    // look-ahead peak limiter
    private val la = 96
    private val delayL = FloatArray(la)
    private val delayR = FloatArray(la)
    private var dIdx = 0
    private var limTarget = 1f
    private var limGain = 1f
    private val limRelease = (1.0 - exp(-1.0 / (0.35 * SAMPLE_RATE))).toFloat()
    private val limAttack = (1.0 - exp(-1.0 / (0.0006 * SAMPLE_RATE))).toFloat()
    private val masterSmooth = Smoother(0.2f, 1f)

    init {
        thunder.onStrike = { strength, distance ->
            swellDb = max(swellDb, strength * 3f)
            onLightning?.invoke(strength, distance)
        }
    }

    /** Is anything audible configured? */
    fun hasSound(): Boolean = volumes.values.any { it > 0.001f } || thunder.enabled

    /** Renders [frames] stereo frames into [dst] (interleaved). */
    fun render(dst: FloatArray, frames: Int) {
        var done = 0
        while (done < frames) {
            val n = minOf(maxBlock, frames - done)
            renderBlock(n)
            for (i in 0 until n) {
                dst[(done + i) * 2] = outL[i]
                dst[(done + i) * 2 + 1] = outR[i]
            }
            done += n
        }
    }

    private fun renderBlock(n: Int) {
        java.util.Arrays.fill(outL, 0, n, 0f)
        java.util.Arrays.fill(outR, 0, n, 0f)
        java.util.Arrays.fill(inL, 0, n, 0f)
        java.util.Arrays.fill(inR, 0, n, 0f)

        val breathing = breathBlock(n)
        breathNow = if (breathing) breathLv else null
        // while breathing, the rain's own swells would blur the rhythm: it becomes steady
        val live = liveliness.coerceIn(0f, 1f) * (1f - 0.85f * breathDepthNow)
        val shower = showerDrift.nextBlock(n) * live * 2.5f
        swellDb *= exp(-n / (14f * SAMPLE_RATE))

        fadeRequest?.let { req ->
            fadeRequest = null
            fadeStart = fadeGain; fadeTarget = req.target; fadeTotal = req.frames; fadePos = 0
            fadeDone = req.onDone
        }
        if (fadeGain == 0f && fadeTotal == 0 && holdFrames < 0) {
            // paused (engine kept alive for a quick restart): silence, nearly no CPU
            java.util.Arrays.fill(outL, 0, n, 0f)
            java.util.Arrays.fill(outR, 0, n, 0f)
            fadeDone?.let { cb -> fadeDone = null; cb() }
            return
        }
        var waiting = false
        // fresh start: layers take their level at once, the fade-in alone shapes the start
        val snapLayers = holdFrames >= 0

        for (layer in layers) {
            val vol = volumes[layer.def.id] ?: 0f
            val drift = layer.drift.nextBlock(n) * live * 3f
            var db = drift
            if (layer.isRain) db += shower + swellDb
            val target = sliderToGain(vol) * layer.calib * dbToGain(db)
            layer.gain.target = target
            if (layer.texture != null && layer.texture.pcm == null && target > 1e-6f) {
                // not decoded yet: request it and keep the gain at zero, so it fades in once ready
                layer.gain.snap(0f)
                layer.render(outL, outR, 0, gains)
                waiting = true
                continue
            }
            if (target < 1e-6f && layer.gain.value < 1e-6f) {
                // free the memory of sounds that have not been used for a while
                layer.silentFrames += n
                if (layer.silentFrames > UNLOAD_AFTER && layer.texture != null && layer.requested) {
                    layer.texture.unload()
                    layer.requested = false
                    releasePcm(layer.def.id)
                }
                continue
            }
            layer.silentFrames = 0
            layer.texture?.spread = spread
            if (snapLayers) layer.gain.snap(target)
            for (i in 0 until n) gains[i] = layer.gain.next()
            // the breath acts sample-exact on the rain (no smoothing lag): heard exactly when shown
            if (breathing && layer.breathes) for (i in 0 until n) gains[i] *= breathGain[i]
            val dstL = if (layer.def.inside) inL else outL
            val dstR = if (layer.def.inside) inR else outR
            val tamer = layer.tamer
            if (tamer != null) {
                java.util.Arrays.fill(tmpL, 0, n, 0f)
                java.util.Arrays.fill(tmpR, 0, n, 0f)
                layer.render(tmpL, tmpR, n, gains)
                tamer.process(tmpL, tmpR, n)
                for (i in 0 until n) {
                    dstL[i] += tmpL[i]; dstR[i] += tmpR[i]
                }
            } else {
                layer.render(dstL, dstR, n, gains)
            }
        }

        if (thunder.enabled) {
            thunderOffFrames = 0
            if (!thunderLoaded) {
                thunderLoaded = true
                thunder.loadClips()
            }
        } else if (thunderLoaded) {
            thunderOffFrames += n
            if (thunderOffFrames > UNLOAD_AFTER) {
                thunderLoaded = false
                thunder.unloadClips()
            }
        }
        thunder.render(outL, outR, n)
        if (breathing || breathLpOn) breathFilter(n)
        bell.render(outL, outR, n)

        if (holdFrames >= 0) {
            holdFrames += n
            if (!waiting || holdFrames > MAX_HOLD) holdFrames = -1
        }
        val holding = holdFrames >= 0

        // perspective: "Drinnen" muffles everything that happens outside (24 dB/oct low-pass)
        indoorSmooth.target = indoor.coerceIn(0f, 1f)
        val ind = indoorSmooth.nextBlock(n)
        if (ind > 0.01f) {
            val cutoff = exp(ln(20000f) + (ln(1400f) - ln(20000f)) * ind)
            if (abs(cutoff - lastCutoff) > 1f) {
                indoorLp[0].lowpass(cutoff, 0.54f); indoorLp[1].lowpass(cutoff, 1.31f)
                indoorLp[2].lowpass(cutoff, 0.54f); indoorLp[3].lowpass(cutoff, 1.31f)
                lastCutoff = cutoff
            }
            val g = dbToGain(-2.5f * ind)
            for (i in 0 until n) {
                outL[i] = indoorLp[1].process(indoorLp[0].process(outL[i])) * g
                outR[i] = indoorLp[3].process(indoorLp[2].process(outR[i])) * g
            }
        } else if (lastCutoff > 0f) {
            for (b in indoorLp) b.reset()
            lastCutoff = -1f
        }

        toneBlock(n)
        // the listener's sound settings act on everything, the inside sounds (fire) included
        for (i in 0 until n) {
            outL[i] += inL[i]; outR[i] += inR[i]
        }
        java.util.Arrays.fill(inL, 0, n, 0f)
        java.util.Arrays.fill(inR, 0, n, 0f)
        room.process(outL, outR, n)
        userSound.process(outL, outR, n)

        masterSmooth.target = master.coerceIn(0f, 1f) * duck * dbToGain(-9f * windDown.coerceIn(0f, 1f))
        var peakOut = 0f
        for (i in 0 until n) {
            // fade envelope
            if (fadeTotal > 0 && !holding) {
                fadePos++
                val x = fadePos.toFloat() / fadeTotal
                fadeGain = if (fadeTarget >= fadeStart) fadeStart + (fadeTarget - fadeStart) * x
                else fadeTarget + (fadeStart - fadeTarget) * (1f - x) * (1f - x)
                if (fadePos >= fadeTotal) {
                    fadeGain = fadeTarget; fadeTotal = 0
                }
            }
            val m = masterSmooth.next()
            val g = fadeGain * m * OUTPUT_GAIN
            var l = (outL[i] + inL[i]) * g
            var r = (outR[i] + inR[i]) * g

            // limiter with 2 ms look-ahead
            val peak = max(abs(l), abs(r))
            val need = if (peak > LIMIT) LIMIT / peak else 1f
            limTarget = if (need < limTarget) need else limTarget + (1f - limTarget) * limRelease
            limGain += (limTarget - limGain) * (if (limTarget < limGain) limAttack else 1f)
            val dl = delayL[dIdx]
            val dr = delayR[dIdx]
            delayL[dIdx] = l
            delayR[dIdx] = r
            dIdx = (dIdx + 1) % la
            l = (dl * limGain).coerceIn(-1f, 1f)
            r = (dr * limGain).coerceIn(-1f, 1f)
            outL[i] = l
            outR[i] = r
            val a = abs(l)
            if (a > peakOut) peakOut = a
        }
        if (markFrames >= 0) {
            markFrames += n
            if (peakOut > 0.001f) {
                val f = markFrames
                markFrames = -1
                onAudible?.invoke(f)
            } else if (markFrames > 30 * SAMPLE_RATE) markFrames = -1
        }
        if (fadeTotal == 0) {
            fadeDone?.let { cb ->
                fadeDone = null
                cb()
            }
        }
    }

    // ---------- tone (warmth, wind-down, gentle mode) ----------
    private val tone = Array(4) { Biquad() }
    private val toneSmooth = Smoother(1.5f)
    private val gentleSmooth = Smoother(1.5f)
    private var lastTone = Float.NaN
    private var compEnv = 0f
    private val compAttack = (1.0 - exp(-1.0 / (0.004 * SAMPLE_RATE))).toFloat()
    private val compRelease = (1.0 - exp(-1.0 / (0.35 * SAMPLE_RATE))).toFloat()

    private fun toneBlock(n: Int) {
        toneSmooth.target = (warmth + 0.7f * windDown + (if (gentle) 0.45f else 0f)).coerceIn(-1f, 1.6f)
        gentleSmooth.target = if (gentle || nightComp) 1f else 0f
        val t = toneSmooth.nextBlock(n)
        val gm = gentleSmooth.nextBlock(n)
        if (abs(t) > 0.01f) {
            if (lastTone.isNaN() || abs(t - lastTone) > 0.005f) {
                val hs = -t * 7f
                val ls = t * 2.5f
                tone[0].highShelf(2500f, hs, 0.7f); tone[1].lowShelf(180f, ls, 0.7f)
                tone[2].highShelf(2500f, hs, 0.7f); tone[3].lowShelf(180f, ls, 0.7f)
                lastTone = t
            }
            for (i in 0 until n) {
                outL[i] = tone[1].process(tone[0].process(outL[i]))
                outR[i] = tone[3].process(tone[2].process(outR[i]))
            }
        } else if (!lastTone.isNaN()) {
            tone.forEach { it.reset() }; lastTone = Float.NaN
        }
        if (gm > 0.01f) {
            // soft compressor: drops, crackles and thunder get rounded off (−26 dBFS, 3:1)
            val thr = 0.05f
            for (i in 0 until n) {
                val lvl = max(abs(outL[i]), abs(outR[i]))
                compEnv += (lvl - compEnv) * (if (lvl > compEnv) compAttack else compRelease)
                val red = if (compEnv > thr) Math.pow((thr / compEnv).toDouble(), 2.0 / 3.0).toFloat() else 1f
                val g = (1f + (red - 1f) * gm) * (1f + 0.55f * gm) // with make-up gain
                outL[i] *= g
                outR[i] *= g
            }
        }
    }

    /** 0 … 1: how present the breathing is (fades in and out). */
    private var breathDepthNow = 0f
    private val breathGain = FloatArray(maxBlock)
    /** breath level per frame (0 out … 1 in) for the synths that follow the breath themselves */
    private val breathLv = FloatArray(maxBlock)
    private var breathNow: FloatArray? = null
    private var breathLevelLast = 0.5f
    private var lastStage = -1
    private val breathLp = Array(4) { Biquad() }
    private var breathLpOn = false
    private var breathCutoffLast = -1f
    @Volatile var breathCue = true
    private val bell = Bell()

    /** Breath level 0 (fully out) … 1 (fully in) at cycle time [t]; sine-eased like the orb on screen. */
    private fun breathLevel(p: FloatArray, t0: Float): Float {
        var t = t0
        var stage = 0
        while (stage < 3 && t >= p[stage]) {
            t -= p[stage]; stage++
        }
        val prog = if (p[stage] > 0f) (t / p[stage]).coerceIn(0f, 1f) else 1f
        val e = (0.5f - 0.5f * cos(PI.toFloat() * prog))
        return when (stage) {
            0 -> if (breathDouble) 0.8f * e else e
            1 -> if (breathDouble) 0.8f + 0.2f * e else 1f
            2 -> 1f - e
            else -> 0f
        }
    }

    /** Advances the breathing clock; fills [breathGain] for the rain. Returns whether breathing is audible. */
    private fun breathBlock(n: Int): Boolean {
        breathDepth.target = if (breathOn) 1f else 0f
        val depth = breathDepth.nextBlock(n)
        breathDepthNow = depth
        if (depth < 0.001f && !breathOn) {
            lastStage = -1
            return false
        }
        val p = breathPattern
        val total = p.sum().coerceAtLeast(1f)
        breathT = (breathT + n.toDouble() / SAMPLE_RATE) % total
        breathStamp = BreathStamp(breathT, System.nanoTime(), p, breathDouble)
        var t = breathT.toFloat()
        var stage = 0
        while (stage < 3 && t >= p[stage]) {
            t -= p[stage]; stage++
        }
        val prog = if (p[stage] > 0f) (t / p[stage]).coerceIn(0f, 1f) else 1f
        breathStage = stage
        breathProgress = prog
        if (stage != lastStage) {
            // a soft singing-bowl tone marks the turn: higher to breathe in, lower to breathe out
            if (lastStage != -1 && breathCue && breathOn) when (stage) {
                0 -> bell.strike(587.3f, 0.032f)
                1 -> if (breathDouble) bell.strike(784f, 0.018f)
                2 -> bell.strike(440f, 0.03f)
            }
            lastStage = stage
        }
        // rain swells while breathing in and softens while breathing out: ±4 dB, sample-exact.
        // (±7 dB together with a strong filter sounded like a whoosh; this stays rain.)
        val level = breathLevel(p, breathT.toFloat())
        val from = breathLevelLast
        for (i in 0 until n) {
            val l = from + (level - from) * (i + 1) / n
            breathGain[i] = dbToGain((l - 0.5f) * 8f * depth)
            breathLv[i] = l
        }
        breathLevelLast = level
        return true
    }

    /** Darker when breathing out, open and bright when breathing in – like a wave coming and going. */
    private fun breathFilter(n: Int) {
        val depth = breathDepthNow
        if (depth < 0.002f) {
            if (breathLpOn) { breathLp.forEach { it.reset() }; breathLpOn = false; breathCutoffLast = -1f }
            return
        }
        breathLpOn = true
        // gentle: 12 dB/oct, never darker than ~5.5 kHz – the rain only gets a little softer, not muffled
        val lv = breathLevelLast
        val full = ln(5500f) + (ln(20000f) - ln(5500f)) * lv
        val cutoff = exp(ln(20000f) + (full - ln(20000f)) * depth)
        if (abs(cutoff - breathCutoffLast) > 1f) {
            breathLp[0].lowpass(cutoff, 0.707f); breathLp[2].lowpass(cutoff, 0.707f)
            breathCutoffLast = cutoff
        }
        if (cutoff > 19000f) return
        for (i in 0 until n) {
            outL[i] = breathLp[0].process(outL[i])
            outR[i] = breathLp[2].process(outR[i])
        }
    }

    companion object {
        private const val LIMIT = 0.89f
        /** +4 dB: the spiky recordings are tamed now, so there is room for a fuller level. */
        private val OUTPUT_GAIN = dbToGain(4f)
        private const val UNLOAD_AFTER = 60 * SAMPLE_RATE
        /** Layer → allowed crest above the median level (dB). */
        private val TAMED = mapOf(
            // only the rare, startling extremes: the drops themselves keep their life
            "rain_forest" to 26f, "rain_tent" to 26f, "rain_umbrella" to 26f, "rain_soft" to 26f,
            "rain_woods" to 26f, "rain_skylight" to 26f, "rain_coast" to 26f, "fireplace" to 30f,
            // very close drops on leaves: only the loudest few are rounded off
            "rain_leaves" to 18f,
        )
        private const val MAX_HOLD = SAMPLE_RATE * 3 / 2
    }
}
