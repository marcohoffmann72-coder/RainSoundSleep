package com.rainsoundsleep.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Small sleep journal: morning ratings and what they tell about the sounds. */
object SleepJournal {
    /** Key of the night an instant belongs to (the date of the evening), shifted by 12 h. */
    fun nightKey(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(epochMs - 12 * 3_600_000L).atZone(zone).toLocalDate().toEpochDay()

    /**
     * In the morning, after at least 10 minutes of rain in the night: the mix to ask about.
     * Null if there is nothing to ask or the night was already rated.
     */
    fun pendingRating(sessions: List<Session>, ratings: List<SleepRating>, now: Long = System.currentTimeMillis()): String? {
        val zone = ZoneId.systemDefault()
        val hour = Instant.ofEpochMilli(now).atZone(zone).hour
        if (hour !in 5..13) return null
        val night = nightKey(now, zone)
        if (ratings.any { it.night == night }) return null
        val tonight = sessions.filter { nightKey(it.start, zone) == night && now - it.start < 18 * 3_600_000L }
        if (tonight.sumOf { it.minutes.toDouble() } < 10.0) return null
        return tonight.maxByOrNull { it.minutes }?.mixName
    }

    data class Insight(val average7: Float?, val bestMix: String?, val bestAverage: Float, val count: Int)

    fun insight(ratings: List<SleepRating>, now: Long = System.currentTimeMillis()): Insight {
        val night = nightKey(now)
        val recent = ratings.filter { night - it.night < 7 }
        val best = ratings.groupBy { it.mixName }.filter { it.value.size >= 2 && it.key.isNotBlank() }
            .mapValues { e -> e.value.map { it.rating }.average().toFloat() }
            .maxByOrNull { it.value }
        return Insight(
            average7 = recent.takeIf { it.isNotEmpty() }?.map { it.rating }?.average()?.toFloat(),
            bestMix = best?.key, bestAverage = best?.value ?: 0f, count = ratings.size,
        )
    }

    fun nightLabel(key: Long): String {
        val d = LocalDate.ofEpochDay(key)
        return "%02d.%02d.".format(d.dayOfMonth, d.monthValue)
    }
}
