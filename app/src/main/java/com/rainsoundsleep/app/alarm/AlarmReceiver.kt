package com.rainsoundsleep.app.alarm

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rainsoundsleep.app.MainActivity
import com.rainsoundsleep.app.R
import com.rainsoundsleep.app.RainApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Everything the alarm manager delivers: ringing, snooze, wake-up check, bedtime reminder. */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as RainApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                handle(context, app, intent)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, app: RainApp, intent: Intent) {
        val repo = app.repository
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
        when (intent.action) {
            ACTION_FIRE -> {
                val alarm = repo.alarms.first().firstOrNull { it.id == id }
                if (alarm != null && alarm.enabled) {
                    AlarmService.ring(context, alarm, snoozes = 0)
                    // one-time alarms switch themselves off; "skip" is used up
                    repo.updateAlarms { l ->
                        l.map { if (it.id == id) it.copy(enabled = it.repeating, skipUntil = 0) else it }
                    }
                }
                AlarmScheduler.reschedule(context)
            }
            ACTION_SNOOZE_FIRE -> {
                val snooze = repo.snooze.first()
                val alarm = repo.alarms.first().firstOrNull { it.id == (snooze?.alarmId ?: id) }
                repo.setSnooze(null)
                if (alarm != null) AlarmService.ring(context, alarm, snoozes = snooze?.count ?: 1)
                AlarmScheduler.reschedule(context)
            }
            ACTION_RERING -> {
                NotificationManagerCompat.from(context).cancel(CHECK_NOTIFICATION)
                val alarm = repo.alarms.first().firstOrNull { it.id == id }
                if (alarm != null) AlarmService.ring(context, alarm.copy(wakeCheck = false), snoozes = alarm.maxSnoozes)
            }
            ACTION_CHECK -> {
                // not confirmed within 2 minutes: ring again
                AlarmScheduler.scheduleRing(context, id, System.currentTimeMillis() + 2 * 60_000L, rering = true)
                notifyCheck(context)
            }
            ACTION_ACK -> {
                AlarmScheduler.cancelRering(context)
                NotificationManagerCompat.from(context).cancel(CHECK_NOTIFICATION)
            }
            ACTION_BEDTIME -> notifyBedtime(context, app)
            ACTION_START_RAIN -> {
                NotificationManagerCompat.from(context).cancel(BEDTIME_NOTIFICATION)
                app.controller.awaitReady()
                app.controller.play()
            }
            ACTION_CANCEL_SNOOZE -> {
                repo.setSnooze(null)
                AlarmScheduler.reschedule(context)
            }
        }
    }

    private fun notifyCheck(context: Context) {
        AlarmService.createChannels(context)
        val ack = PendingIntent.getBroadcast(
            context, 7, Intent(context, AlarmReceiver::class.java).setAction(ACTION_ACK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, AlarmService.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Bist du wach?")
            .setContentText("Tippe auf „Ich bin wach“ – sonst klingelt der Wecker in 2 Minuten noch einmal.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(ack)
            .setAutoCancel(true)
            .addAction(R.drawable.ic_play, "Ich bin wach", ack)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(CHECK_NOTIFICATION, n)
        } catch (_: SecurityException) {
        }
    }

    private suspend fun notifyBedtime(context: Context, app: RainApp) {
        AlarmService.createChannels(context)
        val alarms = app.repository.alarms.first()
        val next = AlarmScheduler.nextAlarm(alarms, System.currentTimeMillis()) ?: return
        val goal = app.repository.settings.first().sleepGoalMin
        val start = PendingIntent.getBroadcast(
            context, 8, Intent(context, AlarmReceiver::class.java).setAction(ACTION_START_RAIN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            context, 9, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val h = goal / 60
        val m = goal % 60
        val n = NotificationCompat.Builder(context, AlarmService.CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("In 30 Minuten ist Schlafenszeit")
            .setContentText(
                "Dein Wecker klingelt um ${com.rainsoundsleep.app.ui.clockOf(next.second)} Uhr – für ${h} h" +
                    (if (m > 0) " $m min" else "") + " Schlaf. Handy weglegen, Licht dimmen, Regen an?"
            )
            .setStyle(NotificationCompat.BigTextStyle())
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(R.drawable.ic_play, "Regen starten", start)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(BEDTIME_NOTIFICATION, n)
        } catch (_: SecurityException) {
        }
    }

    companion object {
        const val ACTION_FIRE = "com.rainsoundsleep.app.ALARM_FIRE"
        const val ACTION_SNOOZE_FIRE = "com.rainsoundsleep.app.ALARM_SNOOZE_FIRE"
        const val ACTION_RERING = "com.rainsoundsleep.app.ALARM_RERING"
        const val ACTION_CHECK = "com.rainsoundsleep.app.ALARM_CHECK"
        const val ACTION_ACK = "com.rainsoundsleep.app.ALARM_ACK"
        const val ACTION_BEDTIME = "com.rainsoundsleep.app.BEDTIME"
        const val ACTION_START_RAIN = "com.rainsoundsleep.app.START_RAIN"
        const val ACTION_CANCEL_SNOOZE = "com.rainsoundsleep.app.CANCEL_SNOOZE"
        private const val CHECK_NOTIFICATION = 31
        private const val BEDTIME_NOTIFICATION = 32
    }
}

/** After a restart, an update or a change of time / time zone the alarms must be registered again. */
class AlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as RainApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                AlarmScheduler.reschedule(context)
            } finally {
                pending.finish()
            }
        }
    }
}
