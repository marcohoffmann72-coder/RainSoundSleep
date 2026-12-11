package com.rainsoundsleep.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class Stats(
    val totalMinutes: Float,
    val sessions: Int,
    val todayMinutes: Float,
    val weekMinutes: Float,
    val streakDays: Int,
    val longestMinutes: Float,
    val averageMinutes: Float,
    val topMix: String?,
    /** Minutes per day for the last 7 days, oldest first, with the weekday label. */
    val last7: List<Pair<String, Float>>,
) {
    companion object {
        private val dayNames = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

        /** A "night" belongs to the day it started; sessions after midnight until 6 am count for the evening before. */
        private fun nightOf(epochMs: Long, zone: ZoneId): LocalDate {
            val t = Instant.ofEpochMilli(epochMs).atZone(zone)
            return if (t.hour < 6) t.toLocalDate().minusDays(1) else t.toLocalDate()
        }

        fun from(sessions: List<Session>, now: Long = System.currentTimeMillis()): Stats {
            val zone = ZoneId.systemDefault()
            val today = nightOf(now, zone)
            val perDay = HashMap<LocalDate, Float>()
            sessions.forEach { s -> perDay.merge(nightOf(s.start, zone), s.minutes) { a, b -> a + b } }
            val last7 = (6 downTo 0).map { back ->
                val d = today.minusDays(back.toLong())
                dayNames[d.dayOfWeek.value - 1] to (perDay[d] ?: 0f)
            }
            var streak = 0
            var d = if ((perDay[today] ?: 0f) >= 5f) today else today.minusDays(1)
            while ((perDay[d] ?: 0f) >= 5f) {
                streak++; d = d.minusDays(1)
            }
            val total = sessions.sumOf { it.minutes.toDouble() }.toFloat()
            val top = sessions.groupBy { it.mixName }.maxByOrNull { e -> e.value.sumOf { it.minutes.toDouble() } }?.key
            return Stats(
                totalMinutes = total,
                sessions = sessions.size,
                todayMinutes = perDay[today] ?: 0f,
                weekMinutes = last7.sumOf { it.second.toDouble() }.toFloat(),
                streakDays = streak,
                longestMinutes = sessions.maxOfOrNull { it.minutes } ?: 0f,
                averageMinutes = if (sessions.isEmpty()) 0f else total / sessions.size,
                topMix = top,
                last7 = last7,
            )
        }
    }
}

fun formatMinutes(min: Float): String {
    val m = min.toInt()
    return when {
        m < 60 -> "$m min"
        m % 60 == 0 -> "${m / 60} h"
        else -> "${m / 60} h ${m % 60} min"
    }
}
