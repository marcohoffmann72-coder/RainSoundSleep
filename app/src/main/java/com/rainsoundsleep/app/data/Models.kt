package com.rainsoundsleep.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Mix(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val icon: String = "rain",
    val volumes: Map<String, Float>,
    val thunderOn: Boolean = false,
    val thunderLevel: Float = 0.7f,
    val thunderFrequency: Float = 0.4f,
    val thunderDistance: Float = 0.5f,
    val indoor: Float = 0f,
    val liveliness: Float = 0.5f,
    val description: String = "",
    /** Tone −1 bright … +1 warm. */
    val warmth: Float = 0f,
    /** Anxiety-friendly: softened transients and peaks (gentle presets come without thunder). */
    val gentle: Boolean = false,
    /** Quieter and darker towards the end of the sleep timer. */
    val windDown: Boolean = false,
    /** The storm moves: far away → overhead → far away again, over about half an hour. */
    val stormPass: Boolean = false,
) {
    val activeLayerCount: Int get() = volumes.count { it.value > 0.001f }

    /** Same sound, ignoring identity and name. */
    fun sameSoundAs(o: Mix): Boolean {
        fun close(a: Float, b: Float) = kotlin.math.abs(a - b) < 0.01f
        val keys = volumes.keys + o.volumes.keys
        return keys.all { close(volumes[it] ?: 0f, o.volumes[it] ?: 0f) } && thunderOn == o.thunderOn &&
            (!thunderOn || (close(thunderLevel, o.thunderLevel) && close(thunderFrequency, o.thunderFrequency) &&
                close(thunderDistance, o.thunderDistance) && stormPass == o.stormPass)) && close(indoor, o.indoor) && close(liveliness, o.liveliness) &&
            close(warmth, o.warmth) && gentle == o.gentle && windDown == o.windDown
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("icon", icon); put("description", description)
        put("volumes", JSONObject().apply { volumes.forEach { (k, v) -> if (v > 0.0005f) put(k, v.toDouble()) } })
        put("thunderOn", thunderOn); put("thunderLevel", thunderLevel.toDouble())
        put("thunderFrequency", thunderFrequency.toDouble()); put("thunderDistance", thunderDistance.toDouble())
        put("indoor", indoor.toDouble()); put("liveliness", liveliness.toDouble())
        put("warmth", warmth.toDouble()); put("gentle", gentle); put("windDown", windDown); put("stormPass", stormPass)
    }

    companion object {
        fun fromJson(o: JSONObject): Mix {
            val v = o.optJSONObject("volumes") ?: JSONObject()
            val map = HashMap<String, Float>()
            v.keys().forEach { k -> map[k] = v.optDouble(k, 0.0).toFloat() }
            return Mix(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name", "Mix"),
                icon = o.optString("icon", "rain"),
                description = o.optString("description", ""),
                volumes = map,
                thunderOn = o.optBoolean("thunderOn", false),
                thunderLevel = o.optDouble("thunderLevel", 0.7).toFloat(),
                thunderFrequency = o.optDouble("thunderFrequency", 0.4).toFloat(),
                thunderDistance = o.optDouble("thunderDistance", 0.5).toFloat(),
                indoor = o.optDouble("indoor", 0.0).toFloat(),
                liveliness = o.optDouble("liveliness", 0.5).toFloat(),
                warmth = o.optDouble("warmth", 0.0).toFloat(),
                gentle = o.optBoolean("gentle", false),
                windDown = o.optBoolean("windDown", false),
                stormPass = o.optBoolean("stormPass", false),
            )
        }

        fun listToJson(list: List<Mix>): String = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(s: String?): List<Mix> {
            if (s.isNullOrBlank()) return emptyList()
            return try {
                val a = JSONArray(s)
                List(a.length()) { fromJson(a.getJSONObject(it)) }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

data class Settings(
    val fadeInSec: Int = 3,
    val fadeOutSec: Int = 90,
    val defaultTimerMin: Int = 60,
    val closeAppOnTimerEnd: Boolean = true,
    val pauseOnNoisy: Boolean = true,
    val mixWithOthers: Boolean = false,
    val sleepClock: Boolean = true,
    val sleepDim: Boolean = true,
    val masterVolume: Float = 1f,
    val showLightning: Boolean = true,
    val breathHaptics: Boolean = true,
    /** Reminder in the evening, based on the next alarm and the sleep goal. */
    val bedtimeReminder: Boolean = false,
    val sleepGoalMin: Int = 480,
    // ---- sound (the listener's own tone, after the scene's) ----
    val soundBass: Float = 0f,
    val soundTreble: Float = 0f,
    val soundWidth: Float = 1f,
    val crossfeed: Boolean = false,
    val speakerMode: Boolean = false,
    val nightComp: Boolean = false,
    /** second, wider voice for every recording: rain all around (0…1) */
    val soundSpread: Float = 0f,
    /** soft shared room (0…1) */
    val soundRoom: Float = 0f,
    /** soft singing-bowl tone at each turn of the breath */
    val breathCue: Boolean = true,
    /** what plays during a breathing exercise: 0 sound carpet, 1 sea, 2 soft rain, 3 my current mix */
    val breathSound: Int = 0,
    /** rain on the window as a live animation (off: a still picture, saves battery) */
    val liveBackground: Boolean = true,
) {
    fun toJson(): String = JSONObject().apply {
        put("fadeInSec", fadeInSec); put("fadeOutSec", fadeOutSec); put("defaultTimerMin", defaultTimerMin)
        put("closeAppOnTimerEnd", closeAppOnTimerEnd); put("pauseOnNoisy", pauseOnNoisy)
        put("mixWithOthers", mixWithOthers); put("sleepClock", sleepClock); put("sleepDim", sleepDim)
        put("masterVolume", masterVolume.toDouble()); put("showLightning", showLightning); put("breathHaptics", breathHaptics)
        put("bedtimeReminder", bedtimeReminder); put("sleepGoalMin", sleepGoalMin)
        put("soundBass", soundBass.toDouble()); put("soundTreble", soundTreble.toDouble()); put("soundWidth", soundWidth.toDouble())
        put("crossfeed", crossfeed); put("speakerMode", speakerMode); put("nightComp", nightComp)
        put("soundSpread", soundSpread.toDouble()); put("soundRoom", soundRoom.toDouble()); put("breathCue", breathCue)
        put("breathSound", breathSound)
        put("liveBackground", liveBackground)
        put("soundRev", 2)
    }.toString()

    companion object {
        fun fromJson(s: String?): Settings {
            if (s.isNullOrBlank()) return Settings()
            return try {
                val o = JSONObject(s)
                val d = Settings()
                Settings(
                    fadeInSec = o.optInt("fadeInSec", d.fadeInSec),
                    fadeOutSec = o.optInt("fadeOutSec", d.fadeOutSec),
                    defaultTimerMin = o.optInt("defaultTimerMin", d.defaultTimerMin),
                    closeAppOnTimerEnd = o.optBoolean("closeAppOnTimerEnd", d.closeAppOnTimerEnd),
                    pauseOnNoisy = o.optBoolean("pauseOnNoisy", d.pauseOnNoisy),
                    mixWithOthers = o.optBoolean("mixWithOthers", d.mixWithOthers),
                    sleepClock = o.optBoolean("sleepClock", d.sleepClock),
                    sleepDim = o.optBoolean("sleepDim", d.sleepDim),
                    masterVolume = o.optDouble("masterVolume", 1.0).toFloat(),
                    showLightning = o.optBoolean("showLightning", true),
                    breathHaptics = o.optBoolean("breathHaptics", true),
                    bedtimeReminder = o.optBoolean("bedtimeReminder", false),
                    sleepGoalMin = o.optInt("sleepGoalMin", 480),
                    soundBass = o.optDouble("soundBass", 0.0).toFloat().coerceIn(-6f, 6f),
                    soundTreble = o.optDouble("soundTreble", 0.0).toFloat().coerceIn(-6f, 6f),
                    soundWidth = o.optDouble("soundWidth", 1.0).toFloat().coerceIn(0.4f, 1.6f),
                    crossfeed = o.optBoolean("crossfeed", false),
                    speakerMode = o.optBoolean("speakerMode", false),
                    nightComp = o.optBoolean("nightComp", false),
                    // before revision 2 these were on by default; listeners found the plain recordings nicer
                    soundSpread = if (o.optInt("soundRev", 1) < 2) 0f else o.optDouble("soundSpread", 0.0).toFloat().coerceIn(0f, 1f),
                    soundRoom = if (o.optInt("soundRev", 1) < 2) 0f else o.optDouble("soundRoom", 0.0).toFloat().coerceIn(0f, 1f),
                    breathCue = o.optBoolean("breathCue", true),
                    breathSound = o.optInt("breathSound", 0).coerceIn(0, 3),
                    liveBackground = o.optBoolean("liveBackground", true),
                )
            } catch (_: Exception) {
                Settings()
            }
        }
    }
}

/** Ready-made sound settings; "Eigene" is shown when the sliders match none of them. */
enum class SoundPreset(val label: String, val hint: String, val bass: Float, val treble: Float, val width: Float, val crossfeed: Boolean, val speaker: Boolean) {
    NEUTRAL("Neutral", "So, wie die Aufnahmen klingen.", 0f, 0f, 1f, false, false),
    WARM("Warm & weich", "Mehr Tiefe, sanfte Höhen – entspannt beim Einschlafen.", 3f, -3.5f, 1f, false, false),
    CLEAR("Klar", "Feine Tropfen stärker im Vordergrund.", -1f, 3f, 1.1f, false, false),
    HEADPHONES("Kopfhörer", "Natürlicher Raum statt Klang im Kopf, weniger ermüdend.", 1f, -1.5f, 0.9f, true, false),
    SPEAKER("Handy-Lautsprecher", "Ohne Bass, den der kleine Lautsprecher nur verzerren würde.", 0f, -1f, 1f, false, true);

    fun matches(s: Settings) = kotlin.math.abs(s.soundBass - bass) < 0.01f && kotlin.math.abs(s.soundTreble - treble) < 0.01f &&
        kotlin.math.abs(s.soundWidth - width) < 0.01f &&
        s.crossfeed == crossfeed && s.speakerMode == speaker

    fun applyTo(s: Settings) = s.copy(soundBass = bass, soundTreble = treble, soundWidth = width, crossfeed = crossfeed, speakerMode = speaker)
}

data class Session(val start: Long, val minutes: Float, val mixName: String) {
    companion object {
        fun listToJson(l: List<Session>): String = JSONArray().apply {
            l.forEach { put(JSONObject().put("s", it.start).put("m", it.minutes.toDouble()).put("n", it.mixName)) }
        }.toString()

        fun listFromJson(s: String?): List<Session> {
            if (s.isNullOrBlank()) return emptyList()
            return try {
                val a = JSONArray(s)
                List(a.length()) {
                    val o = a.getJSONObject(it)
                    Session(o.getLong("s"), o.getDouble("m").toFloat(), o.optString("n"))
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

/** Morning check-in: how was the night (1–5) after listening to [mixName]. */
data class SleepRating(val night: Long, val rating: Int, val mixName: String) {
    companion object {
        fun listToJson(l: List<SleepRating>): String = JSONArray().apply {
            l.forEach { put(JSONObject().put("n", it.night).put("r", it.rating).put("m", it.mixName)) }
        }.toString()

        fun listFromJson(s: String?): List<SleepRating> {
            if (s.isNullOrBlank()) return emptyList()
            return try {
                val a = JSONArray(s)
                List(a.length()) {
                    val o = a.getJSONObject(it)
                    SleepRating(o.getLong("n"), o.getInt("r"), o.optString("m"))
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

/** "Sorgen ablegen": a thought written down before sleeping. */
data class Worry(val id: Long, val text: String, val done: Boolean = false, val step: String = "") {
    companion object {
        fun listToJson(l: List<Worry>): String = JSONArray().apply {
            l.forEach { put(JSONObject().put("i", it.id).put("t", it.text).put("d", it.done).put("s", it.step)) }
        }.toString()

        fun listFromJson(s: String?): List<Worry> {
            if (s.isNullOrBlank()) return emptyList()
            return try {
                val a = JSONArray(s)
                List(a.length()) {
                    val o = a.getJSONObject(it)
                    Worry(o.getLong("i"), o.getString("t"), o.optBoolean("d"), o.optString("s"))
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
