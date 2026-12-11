package com.rainsoundsleep.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.rainsoundsleep.app.MainActivity
import com.rainsoundsleep.app.RainApp
import com.rainsoundsleep.app.data.Alarm
import kotlinx.coroutines.flow.first

/**
 * Registers the alarms with the system. Only the next one is registered at a time (plus a snooze, the
 * wake-up check and the bedtime reminder); after every change or ringing everything is re-planned.
 * [AlarmManager.setAlarmClock] is used: it is exact, works in Doze, shows the alarm icon in the status
 * bar and lets the app start its alarm service from the background.
 */
object AlarmScheduler {
    private const val REQ_ALARM = 100
    private const val REQ_SNOOZE = 101
    private const val REQ_CHECK = 102
    private const val REQ_RERING = 103
    private const val REQ_BEDTIME = 104

    const val EXTRA_ALARM_ID = "alarm_id"

    suspend fun reschedule(context: Context) {
        val app = context.applicationContext as RainApp
        val repo = app.repository
        val alarms = repo.alarms.first()
        val snooze = repo.snooze.first()
        val settings = repo.settings.first()
        val am = context.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()

        val next = nextAlarm(alarms, now)
        val firePi = broadcast(context, AlarmReceiver.ACTION_FIRE, REQ_ALARM, next?.first?.id)
        if (next == null) am.cancel(firePi) else setClock(context, am, next.second, firePi)

        val snoozePi = broadcast(context, AlarmReceiver.ACTION_SNOOZE_FIRE, REQ_SNOOZE, snooze?.alarmId)
        if (snooze == null || snooze.at < now - 60_000) am.cancel(snoozePi) else setClock(context, am, snooze.at, snoozePi)

        // bedtime reminder: sleep goal + 15 min to fall asleep + 30 min to get ready before the next alarm
        val bedPi = broadcast(context, AlarmReceiver.ACTION_BEDTIME, REQ_BEDTIME, null)
        val remindAt = next?.second?.let { it - (settings.sleepGoalMin + 45) * 60_000L }
        if (!settings.bedtimeReminder || remindAt == null || remindAt < now + 60_000) am.cancel(bedPi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, remindAt, bedPi)
    }

    fun nextAlarm(alarms: List<Alarm>, now: Long): Pair<Alarm, Long>? =
        alarms.mapNotNull { a -> a.nextTrigger(now)?.let { a to it } }.minByOrNull { it.second }

    fun canExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Snooze or re-ring (after a missed wake-up check). */
    fun scheduleRing(context: Context, alarmId: Int, at: Long, rering: Boolean) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = if (rering) broadcast(context, AlarmReceiver.ACTION_RERING, REQ_RERING, alarmId)
        else broadcast(context, AlarmReceiver.ACTION_SNOOZE_FIRE, REQ_SNOOZE, alarmId)
        setClock(context, am, at, pi)
    }

    fun cancelRering(context: Context) {
        context.getSystemService(AlarmManager::class.java)
            .cancel(broadcast(context, AlarmReceiver.ACTION_RERING, REQ_RERING, null))
    }

    /** "Bist du wach?" a few minutes after the alarm was switched off. */
    fun scheduleCheck(context: Context, alarmId: Int, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = broadcast(context, AlarmReceiver.ACTION_CHECK, REQ_CHECK, alarmId)
        if (canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun setClock(context: Context, am: AlarmManager, at: Long, pi: PendingIntent) {
        if (canExact(context)) {
            val show = PendingIntent.getActivity(
                context, 5, Intent(context, MainActivity::class.java).putExtra("tab", "alarm"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
        } else {
            // without the permission for exact alarms: as close as Android allows
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun broadcast(context: Context, action: String, req: Int, alarmId: Int?): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(action)
        if (alarmId != null) i.putExtra(EXTRA_ALARM_ID, alarmId)
        return PendingIntent.getBroadcast(context, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
