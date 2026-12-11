package com.rainsoundsleep.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.rainsoundsleep.app.R
import com.rainsoundsleep.app.RainApp
import com.rainsoundsleep.app.audio.dbToGain
import com.rainsoundsleep.app.data.Alarm
import com.rainsoundsleep.app.data.Snooze
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.ceil

/** The alarm while it rings: sound with crescendo, vibration, notification with full-screen activity. */
class AlarmService : Service() {

    /** What the ringing screen shows. */
    data class Ringing(
        val alarm: Alarm,
        val snoozes: Int,
        val test: Boolean,
        val startedAt: Long,
        val dismissed: Boolean = false,
        val snoozedUntil: Long? = null,
    ) {
        val canSnooze: Boolean get() = snoozes < alarm.maxSnoozes
        /** 0..1 progress of the crescendo / sunrise. */
        fun progress(now: Long = SystemClock.elapsedRealtime()): Float {
            val total = alarm.crescendoMin * 60_000L
            return if (total <= 0) 1f else ((now - startedAt).toFloat() / total).coerceIn(0f, 1f)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: AlarmPlayer? = null
    private var tick: Job? = null
    private var vibrating = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var prevAlarmVolume = -1
    private var focus: AudioFocusRequest? = null
    private val audio by lazy { getSystemService(AudioManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> {
                val alarm = Alarm.fromJson(JSONObject(intent.getStringExtra(EXTRA_ALARM) ?: "{}"))
                val r = Ringing(
                    alarm, intent.getIntExtra(EXTRA_SNOOZES, 0), intent.getBooleanExtra(EXTRA_TEST, false),
                    SystemClock.elapsedRealtime(),
                )
                startForegroundCompat(buildNotification(r))
                startRinging(r)
                openRingingScreen()
            }
            ACTION_SNOOZE -> snooze()
            ACTION_DISMISS -> dismiss()
            else -> if (_ringing.value == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    /**
     * The full-screen notification is the official way, but several vendors (Xiaomi/MIUI, ...) swallow it.
     * With the "draw over other apps" permission (or the vendor's pop-up permission) Android lets the
     * service open the alarm screen itself, so try that as well; the activity is singleInstance, so a
     * second start only brings the existing one forward.
     */
    private fun openRingingScreen() {
        try {
            startActivity(
                Intent(this, AlarmActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            )
        } catch (e: Exception) {
            android.util.Log.w("AlarmService", "direct start of the alarm screen refused", e)
        }
    }

    private fun startForegroundCompat(n: Notification) {
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, n,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        )
    }

    private fun startRinging(r: Ringing) {
        stopSound()
        // the rain fades out (and does not come back when the alarm takes the audio focus)
        val controller = (application as RainApp).controller
        if (controller.state.value.isPlaying) controller.pause()

        _ringing.value = r
        acquireWakeLock(r.alarm.autoStopMin + 2)
        requestFocus()
        raiseAlarmVolume(r.alarm.volume)
        val startGain = if (r.alarm.crescendoMin > 0) dbToGain(-35f) else 1f
        player = AlarmPlayer(this, alarmStream = true).also { it.start(r.alarm.sound, startGain) }
        vibrating = false

        tick?.cancel()
        tick = scope.launch {
            while (isActive) {
                val cur = _ringing.value ?: break
                if (cur.dismissed || cur.snoozedUntil != null) break
                val p = cur.progress()
                // crescendo in dB: from -35 dB to full volume, sounds even to the ear
                player?.setGain(dbToGain(-35f * (1f - p)))
                if (!vibrating && r.alarm.vibrate > 0 && p >= 0.5f) startVibration(r.alarm.vibrate)
                val ringingMs = SystemClock.elapsedRealtime() - cur.startedAt
                if (ringingMs > r.alarm.autoStopMin * 60_000L) {
                    missed(cur)
                    break
                }
                delay(200)
            }
        }
    }

    private fun snooze() {
        val r = _ringing.value ?: run { stopSelf(); return }
        if (r.dismissed || r.snoozedUntil != null) return
        val at = System.currentTimeMillis() + r.alarm.snoozeMin * 60_000L
        stopSound()
        _ringing.value = r.copy(snoozedUntil = at)
        if (!r.test) {
            val app = application as RainApp
            app.appScope.launch {
                app.repository.setSnooze(Snooze(r.alarm.id, at, r.snoozes + 1))
                AlarmScheduler.reschedule(applicationContext)
            }
        }
        finish()
    }

    private fun dismiss() {
        val r = _ringing.value ?: run { stopSelf(); return }
        if (r.dismissed) return
        stopSound()
        _ringing.value = r.copy(dismissed = true)
        if (!r.test) {
            val app = application as RainApp
            val now = System.currentTimeMillis()
            app.appScope.launch {
                app.repository.setSnooze(null)
                app.repository.setLastWake(now) // pre-fills "aufgewacht" in the sleep diary
                AlarmScheduler.reschedule(applicationContext)
            }
            if (r.alarm.wakeCheck) {
                AlarmScheduler.scheduleCheck(this, r.alarm.id, System.currentTimeMillis() + 3 * 60_000L)
            }
        }
        finish()
    }

    /** Nobody reacted for [Alarm.autoStopMin] minutes. */
    private fun missed(r: Ringing) {
        stopSound()
        _ringing.value = null
        createChannels(this)
        val n = NotificationCompat.Builder(this, CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Wecker verpasst")
            .setContentText("Der Wecker um %02d:%02d hat %d Minuten geklingelt und wurde ausgeschaltet.".format(r.alarm.hour, r.alarm.minute, r.alarm.autoStopMin))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(MISSED_NOTIFICATION, n)
        } catch (_: SecurityException) {
        }
        if (!r.test) (application as RainApp).appScope.launch { AlarmScheduler.reschedule(applicationContext) }
        finish()
    }

    private fun finish() {
        tick?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopSound() {
        player?.stop()
        player = null
        stopVibration()
        restoreAlarmVolume()
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        stopSound()
        scope.cancel()
        // the ringing screen closes itself when nothing rings any more
        _ringing.value?.let { if (!it.dismissed && it.snoozedUntil == null) _ringing.value = null }
        super.onDestroy()
    }

    // ------------------------------------------------------------------ audio, volume, vibration

    private fun requestFocus() {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            ).build()
        audio.requestAudioFocus(req)
        focus = req
    }

    /** The alarm volume chosen for this alarm (the phone's alarm volume is restored afterwards). */
    private fun raiseAlarmVolume(volume: Float) {
        try {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            prevAlarmVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            val target = ceil(volume.coerceIn(0.05f, 1f) * max).toInt().coerceIn(1, max)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
        } catch (_: Exception) {
            prevAlarmVolume = -1
        }
    }

    private fun restoreAlarmVolume() {
        if (prevAlarmVolume < 0) return
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, prevAlarmVolume, 0)
        } catch (_: Exception) {
        }
        prevAlarmVolume = -1
    }

    private fun vibrator(): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator
        else getSystemService(Vibrator::class.java)
    } catch (_: Exception) {
        null
    }

    private fun startVibration(level: Int) {
        val v = vibrator() ?: return
        vibrating = true
        val effect = if (level >= 2) VibrationEffect.createWaveform(longArrayOf(0, 900, 500), 0)
        else VibrationEffect.createWaveform(longArrayOf(0, 250, 180, 250, 2200), 0)
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        @Suppress("DEPRECATION")
        v.vibrate(effect, attrs)
    }

    private fun stopVibration() {
        if (vibrating) vibrator()?.cancel()
        vibrating = false
    }

    private fun acquireWakeLock(minutes: Int) {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RainSoundSleep:alarm").apply {
            setReferenceCounted(false)
            acquire(minutes * 60_000L)
        }
    }

    // ------------------------------------------------------------------ notification

    private fun buildNotification(r: Ringing): Notification {
        createChannels(this)
        val full = PendingIntent.getActivity(
            this, 20, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val time = "%02d:%02d".format(r.alarm.hour, r.alarm.minute)
        val b = NotificationCompat.Builder(this, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(r.alarm.label.ifBlank { "Guten Morgen" })
            .setContentText("Wecker $time")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setSilent(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
        if (r.canSnooze) {
            b.addAction(R.drawable.ic_timer_add, "Schlummern ${r.alarm.snoozeMin} min", service(ACTION_SNOOZE, 21))
        }
        // with a wake-up task the alarm can only be switched off on the ringing screen
        if (r.alarm.challenge == 0) b.addAction(R.drawable.ic_close, "Ausschalten", service(ACTION_DISMISS, 22))
        else b.addAction(R.drawable.ic_close, "Aufgabe lösen", full)
        return b.build()
    }

    private fun service(action: String, req: Int) = PendingIntent.getService(
        this, req, Intent(this, AlarmService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val CHANNEL_ALARM = "alarm"
        const val CHANNEL_REMINDER = "reminder"
        private const val NOTIFICATION_ID = 30
        private const val MISSED_NOTIFICATION = 33
        private const val ACTION_RING = "com.rainsoundsleep.app.RING"
        private const val ACTION_SNOOZE = "com.rainsoundsleep.app.SNOOZE"
        private const val ACTION_DISMISS = "com.rainsoundsleep.app.DISMISS"
        private const val EXTRA_ALARM = "alarm"
        private const val EXTRA_SNOOZES = "snoozes"
        private const val EXTRA_TEST = "test"

        private val _ringing = MutableStateFlow<Ringing?>(null)
        val ringing: StateFlow<Ringing?> = _ringing.asStateFlow()

        fun ring(context: Context, alarm: Alarm, snoozes: Int, test: Boolean = false) {
            val i = Intent(context, AlarmService::class.java).setAction(ACTION_RING)
                .putExtra(EXTRA_ALARM, alarm.toJson().toString())
                .putExtra(EXTRA_SNOOZES, snoozes)
                .putExtra(EXTRA_TEST, test)
            ContextCompat.startForegroundService(context, i)
        }

        fun snooze(context: Context) = context.startService(Intent(context, AlarmService::class.java).setAction(ACTION_SNOOZE))
        fun dismiss(context: Context) = context.startService(Intent(context, AlarmService::class.java).setAction(ACTION_DISMISS))

        /** The ringing screen is done (morning screen closed). */
        fun clear() {
            _ringing.value = null
        }

        fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ALARM) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ALARM, "Wecker", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Klingelnder Wecker und Wach-Check"
                        setSound(null, null) // the app plays the sound itself
                        enableVibration(false)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                )
            }
            if (nm.getNotificationChannel(CHANNEL_REMINDER) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_REMINDER, "Erinnerungen", NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "Schlafenszeit-Erinnerung und verpasste Wecker"
                    }
                )
            }
        }
    }
}
