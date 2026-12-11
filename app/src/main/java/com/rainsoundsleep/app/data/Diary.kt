package com.rainsoundsleep.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * One night in the sleep diary, modelled on the core questions of the Consensus Sleep Diary
 * (Carney et al., SLEEP 2012).
 *
 * All clock times are minutes counted from midnight at the *start* of the night's evening date:
 * 23:00 = 1380, 01:30 = 1530, 07:00 = 1860. This keeps the arithmetic across midnight trivial.
 */
data class DiaryEntry(
    /** Epoch day of the evening the night starts on. */
    val night: Long,
    val bedMin: Int = 22 * 60 + 45,
    val lightsOutMin: Int = 23 * 60,
    /** Sleep onset latency: minutes from lights out to falling asleep. */
    val solMin: Int = 15,
    val wakeCount: Int = 1,
    /** Wake after sleep onset: total minutes awake during the night. */
    val wasoMin: Int = 10,
    val finalWakeMin: Int = 24 * 60 + 6 * 60 + 45,
    val outOfBedMin: Int = 24 * 60 + 7 * 60,
    /** 1 very poor .. 5 very good; 0 = not answered. */
    val quality: Int = 0,
    /** How rested in the morning 1..5; 0 = not answered. */
    val rested: Int = 0,
    /** Tension / worry at bedtime 1 calm .. 5 very tense; 0 = not answered. */
    val tension: Int = 0,
    val napMin: Int = 0,
    val tags: Int = 0,
    /** Name of the rain mix of that night ("" = none). */
    val mix: String = "",
    /** "Drei gute Dinge" of the evening. */
    val gratitude: String = "",
    val note: String = "",
) {
    /** Time in bed. */
    val tibMin: Int get() = (outOfBedMin - bedMin).coerceAtLeast(0)

    /** Total sleep time. */
    val tstMin: Int get() = (finalWakeMin - lightsOutMin - solMin - wasoMin).coerceIn(0, tibMin.coerceAtLeast(0))

    /** Sleep efficiency 0..1. */
    val efficiency: Float get() = if (tibMin <= 0) 0f else (tstMin.toFloat() / tibMin).coerceIn(0f, 1f)

    fun has(tag: DiaryTag) = tags and tag.bit != 0

    fun toJson(): JSONObject = JSONObject()
        .put("n", night).put("b", bedMin).put("l", lightsOutMin).put("sol", solMin).put("wc", wakeCount)
        .put("waso", wasoMin).put("fw", finalWakeMin).put("ob", outOfBedMin).put("q", quality).put("r", rested)
        .put("t", tension).put("nap", napMin).put("tg", tags).put("m", mix).put("g", gratitude).put("note", note)

    companion object {
        fun fromJson(o: JSONObject) = DiaryEntry(
            night = o.getLong("n"),
            bedMin = o.optInt("b", 22 * 60 + 45),
            lightsOutMin = o.optInt("l", 23 * 60),
            solMin = o.optInt("sol", 15),
            wakeCount = o.optInt("wc", 0),
            wasoMin = o.optInt("waso", 0),
            finalWakeMin = o.optInt("fw", 30 * 60 + 45),
            outOfBedMin = o.optInt("ob", 31 * 60),
            quality = o.optInt("q", 0),
            rested = o.optInt("r", 0),
            tension = o.optInt("t", 0),
            napMin = o.optInt("nap", 0),
            tags = o.optInt("tg", 0),
            mix = o.optString("m"),
            gratitude = o.optString("g"),
            note = o.optString("note"),
        )

        fun listToJson(l: List<DiaryEntry>): String = JSONArray().apply { l.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(s: String?): List<DiaryEntry> {
            if (s.isNullOrBlank()) return emptyList()
            return try {
                val a = JSONArray(s)
                List(a.length()) { fromJson(a.getJSONObject(it)) }.sortedBy { it.night }
            } catch (_: Exception) {
                emptyList()
            }
        }

        /** Relative minutes from a wall clock time: afternoon/evening = same day, early hours = next day. */
        fun relMin(hour: Int, minute: Int): Int = (if (hour < 15) 24 * 60 else 0) + hour * 60 + minute

        /** The night a diary entry is usually written for right now: the last one that has ended. */
        fun defaultNight(now: Long = System.currentTimeMillis()): Long {
            val t = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
            val today = t.toLocalDate().toEpochDay()
            return if (t.hour >= 15) today else today - 1
        }

        /** Epoch time of a relative minute in a night. */
        fun epochOf(night: Long, rel: Int): Long =
            LocalDate.ofEpochDay(night).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + rel * 60_000L

        /** Relative minute of an epoch time in a night. */
        fun relOf(night: Long, epochMs: Long): Int = ((epochMs - epochOf(night, 0)) / 60_000L).toInt()
    }
}

/** Things that often influence a night. Bits are persisted: never reorder. */
enum class DiaryTag(val bit: Int, val label: String, val short: String) {
    CAFFEINE(1, "Koffein nach 14 Uhr", "Koffein"),
    ALCOHOL(2, "Alkohol", "Alkohol"),
    SPORT(4, "Sport am Tag", "Sport"),
    LATE_SPORT(8, "Sport am späten Abend", "Sport spät"),
    SCREEN(16, "Bildschirm im Bett", "Bildschirm"),
    STRESS(32, "Stressiger Tag", "Stress"),
    MEAL(64, "Schweres/spätes Essen", "Spätes Essen"),
    MEDICATION(128, "Schlafmittel", "Schlafmittel"),
    PAIN(256, "Schmerzen / krank", "Schmerzen"),
    NOISE(512, "Lärm / Störung", "Lärm"),
    DAYLIGHT(1024, "Tageslicht draußen", "Tageslicht"),
    WINDDOWN(2048, "Abendritual / Entspannung", "Ritual"),
}

fun clockRel(rel: Int): String {
    val m = ((rel % 1440) + 1440) % 1440
    return "%02d:%02d".format(m / 60, m % 60)
}

fun durationText(min: Int): String = when {
    min < 60 -> "$min min"
    min % 60 == 0 -> "${min / 60} h"
    else -> "${min / 60} h ${"%02d".format(min % 60)}"
}

/** Summary over a set of nights. */
data class DiarySummary(
    val count: Int,
    val tst: Int,
    val tib: Int,
    val efficiency: Float,
    val sol: Int,
    val waso: Int,
    val wakeCount: Float,
    val quality: Float?,
    val rested: Float?,
    /** Standard deviation of the final wake-up time in minutes (lower = more regular). */
    val wakeSd: Int,
    val bedSd: Int,
) {
    companion object {
        fun of(entries: List<DiaryEntry>): DiarySummary? {
            if (entries.isEmpty()) return null
            fun avg(f: (DiaryEntry) -> Int) = entries.map(f).average()
            fun sd(f: (DiaryEntry) -> Int): Int {
                if (entries.size < 2) return 0
                val m = avg(f)
                return sqrt(entries.sumOf { (f(it) - m) * (f(it) - m) } / (entries.size - 1)).roundToInt()
            }
            val q = entries.filter { it.quality > 0 }
            val r = entries.filter { it.rested > 0 }
            val tst = avg { it.tstMin }
            val tib = avg { it.tibMin }
            return DiarySummary(
                count = entries.size,
                tst = tst.roundToInt(),
                tib = tib.roundToInt(),
                efficiency = if (tib <= 0) 0f else (tst / tib).toFloat(),
                sol = avg { it.solMin }.roundToInt(),
                waso = avg { it.wasoMin }.roundToInt(),
                wakeCount = entries.map { it.wakeCount }.average().toFloat(),
                quality = q.takeIf { it.isNotEmpty() }?.map { it.quality }?.average()?.toFloat(),
                rested = r.takeIf { it.isNotEmpty() }?.map { it.rested }?.average()?.toFloat(),
                wakeSd = sd { it.finalWakeMin },
                bedSd = sd { it.lightsOutMin },
            )
        }
    }
}

/**
 * "Schlaffenster" – self-guided sleep compression after the rules of sleep restriction therapy
 * (Spielman et al. 1987; European Insomnia Guideline, Riemann et al. 2023).
 * Deliberately conservative for a self-help app: never below 6 hours in bed.
 */
data class SleepWindow(
    val bedRel: Int,
    val wakeRel: Int,
    val tibMin: Int,
    val action: Action,
    val efficiency: Float,
    val nights: Int,
) {
    enum class Action { SHORTEN, KEEP, EXTEND }

    companion object {
        const val MIN_TIB = 6 * 60
        const val NEEDED = 5

        /** [fixedWakeRel]: a wake-up time to anchor the window, e.g. from the next alarm; else the median from the diary. */
        fun recommend(all: List<DiaryEntry>, todayNight: Long, fixedWakeRel: Int?): SleepWindow? {
            val recent = all.filter { todayNight - it.night in 0..13 }.sortedByDescending { it.night }.take(7)
            if (recent.size < NEEDED) return null
            val s = DiarySummary.of(recent) ?: return null
            val wake = fixedWakeRel ?: recent.map { it.outOfBedMin }.sorted()[recent.size / 2]
            val (tib, action) = when {
                s.efficiency < 0.85f -> {
                    val target = roundUp15(maxOf(s.tst + 30, MIN_TIB))
                    if (target < s.tib) target to Action.SHORTEN else roundUp15(s.tib) to Action.KEEP
                }
                s.efficiency >= 0.90f -> roundUp15(s.tib) + 15 to Action.EXTEND
                else -> roundUp15(s.tib) to Action.KEEP
            }
            val capped = tib.coerceIn(MIN_TIB, 10 * 60)
            return SleepWindow(wake - capped, wake, capped, action, s.efficiency, recent.size)
        }

        private fun roundUp15(m: Int) = ((m + 14) / 15) * 15
    }
}

/** How a tag goes together with the nights (simple comparison, no statistics claims). */
data class TagEffect(val tag: DiaryTag, val with: Int, val without: Int, val qualityDiff: Float?, val solDiff: Int, val tstDiff: Int)

object DiaryInsights {
    fun tagEffects(entries: List<DiaryEntry>): List<TagEffect> = DiaryTag.entries.mapNotNull { tag ->
        val (w, wo) = entries.partition { it.has(tag) }
        if (w.size < 3 || wo.size < 3) return@mapNotNull null
        val qw = w.filter { it.quality > 0 }.map { it.quality }
        val qwo = wo.filter { it.quality > 0 }.map { it.quality }
        val qd = if (qw.size >= 2 && qwo.size >= 2) (qw.average() - qwo.average()).toFloat() else null
        TagEffect(
            tag, w.size, wo.size, qd,
            (w.map { it.solMin }.average() - wo.map { it.solMin }.average()).roundToInt(),
            (w.map { it.tstMin }.average() - wo.map { it.tstMin }.average()).roundToInt(),
        )
    }.filter { (it.qualityDiff != null && abs(it.qualityDiff) >= 0.4f) || abs(it.solDiff) >= 10 || abs(it.tstDiff) >= 30 }
        .sortedByDescending { abs(it.qualityDiff ?: 0f) * 30 + abs(it.solDiff) + abs(it.tstDiff) / 3f }

    /** Rain vs. no rain, if both happened often enough. */
    fun rainEffect(entries: List<DiaryEntry>): Pair<DiarySummary, DiarySummary>? {
        val (r, n) = entries.partition { it.mix.isNotBlank() && it.mix != "Ohne Regen" }
        if (r.size < 3 || n.size < 3) return null
        return DiarySummary.of(r)!! to DiarySummary.of(n)!!
    }

    fun nightLabel(night: Long, withWeekday: Boolean = true): String {
        val d = LocalDate.ofEpochDay(night)
        val wd = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")[d.dayOfWeek.value - 1]
        val e = d.plusDays(1)
        return (if (withWeekday) "$wd " else "") + "%02d.%02d. → %02d.%02d.".format(d.dayOfMonth, d.monthValue, e.dayOfMonth, e.monthValue)
    }
}
