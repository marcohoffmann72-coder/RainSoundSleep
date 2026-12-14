package com.rainsoundsleep.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** A wake-up sound: which layers play (and whether the storm is on) – or the phone's own alarm tone. */
data class AlarmSound(val id: String, val name: String, val art: String, val volumes: Map<String, Float>, val thunder: Boolean = false)

object AlarmSounds {
    val all = listOf(
        AlarmSound("bowl_birds", "Klangschale & Vögel", "breath", mapOf("synth_bowl" to 0.7f, "birds" to 0.65f)),
        AlarmSound("birds", "Morgenvögel", "night", mapOf("birds" to 0.8f, "rain_soft" to 0.3f)),
        AlarmSound("bowl", "Klangschalen", "moon", mapOf("synth_bowl" to 0.85f, "rain_soft" to 0.2f)),
        AlarmSound("stream", "Bach im Wald", "umbrella", mapOf("stream" to 0.6f, "birds" to 0.55f)),
        AlarmSound("waves", "Meer am Morgen", "sea", mapOf("waves" to 0.7f, "birds" to 0.35f)),
        AlarmSound("rain", "Sanfter Regen", "rain", mapOf("rain_spring" to 0.65f, "rain_roof" to 0.4f)),
        AlarmSound("storm", "Gewitter (für Tiefschläfer)", "bolt", mapOf("rain_storm" to 0.8f, "rain_heavy" to 0.5f), thunder = true),
        AlarmSound("system", "Wecker-Ton des Handys", "cloud", emptyMap()),
    )
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
}

/**
 * One alarm. [days]: bit 0 = Monday … bit 6 = Sunday; 0 = once (switches itself off after ringing).
 * [challenge]: 0 none, 1 easy sums, 2 hard sums, 3 press and hold.
 * [vibrate]: 0 off, 1 gentle, 2 strong.
 */
data class Alarm(
    val id: Int,
    val hour: Int = 6,
    val minute: Int = 30,
    val days: Int = 0b0011111,
    val enabled: Boolean = true,
    val label: String = "",
    val sound: String = "bowl_birds",
    val crescendoMin: Int = 3,
    val volume: Float = 0.7f,
    val sunrise: Boolean = true,
    val vibrate: Int = 1,
    val snoozeMin: Int = 9,
    val maxSnoozes: Int = 3,
    val challenge: Int = 0,
    val wakeCheck: Boolean = false,
    val autoStopMin: Int = 15,
    /** Do not ring before this time (epoch ms) – "skip the next one". */
    val skipUntil: Long = 0,
) {
    val repeating: Boolean get() = days != 0

    fun ringsOn(day: DayOfWeek): Boolean = days and (1 shl (day.value - 1)) != 0

    /** The next time this alarm rings after [now] (epoch ms), or null if it is off. */
    fun nextTrigger(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (!enabled) return null
        val from = maxOf(now, skipUntil)
        val start = Instant.ofEpochMilli(from).atZone(zone)
        var date: LocalDate = start.toLocalDate()
        repeat(8) {
            val t = ZonedDateTime.of(date, LocalTime.of(hour, minute), zone)
            if (t.toInstant().toEpochMilli() > from && (!repeating || ringsOn(date.dayOfWeek))) return t.toInstant().toEpochMilli()
            date = date.plusDays(1)
        }
        return null
    }

    fun daysText(): String = when (days) {
        0 -> "Einmalig"
        0b1111111 -> "Täglich"
        0b0011111 -> "Werktags"
        0b1100000 -> "Wochenende"
        else -> DayOfWeek.entries.filter { ringsOn(it) }.joinToString(" ") { DAY_SHORT[it.value - 1] }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("h", hour); put("m", minute); put("d", days); put("on", enabled); put("label", label)
        put("sound", sound); put("cres", crescendoMin); put("vol", volume.toDouble()); put("sun", sunrise)
        put("vib", vibrate); put("snz", snoozeMin); put("maxSnz", maxSnoozes); put("ch", challenge)
        put("check", wakeCheck); put("auto", autoStopMin); put("skip", skipUntil)
    }

    companion object {
        val DAY_SHORT = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

        fun fromJson(o: JSONObject): Alarm {
            val d = Alarm(0)
            return Alarm(
                id = o.optInt("id"), hour = o.optInt("h", d.hour), minute = o.optInt("m", d.minute),
                days = o.optInt("d", d.days), enabled = o.optBoolean("on", true), label = o.optString("label", ""),
                sound = o.optString("sound", d.sound), crescendoMin = o.optInt("cres", d.crescendoMin),
                volume = o.optDouble("vol", d.volume.toDouble()).toFloat(), sunrise = o.optBoolean("sun", d.sunrise),
                vibrate = o.optInt("vib", d.vibrate), snoozeMin = o.optInt("snz", d.snoozeMin),
                maxSnoozes = o.optInt("maxSnz", d.maxSnoozes), challenge = o.optInt("ch", 0),
                wakeCheck = o.optBoolean("check", false), autoStopMin = o.optInt("auto", d.autoStopMin),
                skipUntil = o.optLong("skip", 0L),
            )
        }

        fun listToJson(l: List<Alarm>): String = JSONArray().apply { l.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(s: String?): List<Alarm> {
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

/** A snoozed alarm: rings again at [at]; [count] snoozes so far. */
data class Snooze(val alarmId: Int, val at: Long, val count: Int) {
    fun toJson(): String = JSONObject().put("id", alarmId).put("at", at).put("n", count).toString()

    companion object {
        fun fromJson(s: String?): Snooze? = try {
            if (s.isNullOrBlank()) null else JSONObject(s).let { Snooze(it.getInt("id"), it.getLong("at"), it.getInt("n")) }
        } catch (_: Exception) {
            null
        }
    }
}

/** "Wann ins Bett?": sleep cycles of ~90 min plus ~15 min to fall asleep. */
object SleepCalc {
    const val FALL_ASLEEP_MIN = 15
    const val CYCLE_MIN = 90

    /** Bedtimes (epoch ms) for 6, 5 and 4 full cycles before [wake]. */
    fun bedtimes(wake: Long): List<Pair<Int, Long>> =
        listOf(6, 5, 4).map { c -> c to wake - (c * CYCLE_MIN + FALL_ASLEEP_MIN) * 60_000L }

    /** Wake-up times (epoch ms) after 4, 5 and 6 cycles when going to bed at [now]. */
    fun wakeTimes(now: Long): List<Pair<Int, Long>> =
        listOf(4, 5, 6).map { c -> c to now + (c * CYCLE_MIN + FALL_ASLEEP_MIN) * 60_000L }
}
