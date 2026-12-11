package com.rainsoundsleep.app.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.rainsoundsleep.app.MainActivity
import com.rainsoundsleep.app.R
import com.rainsoundsleep.app.RainApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps the rain running with the screen off: foreground service + media session + notification. */
class PlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var session: MediaSessionCompat
    private val controller get() = (application as RainApp).controller
    private var noisyRegistered = false
    private var inForeground = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && controller.settings.pauseOnNoisy) {
                controller.pause()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        controller.service = this
        session = MediaSessionCompat(this, "RainSoundSleep").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = this@PlaybackService.controller.play()
                override fun onPause() = this@PlaybackService.controller.pause()
                override fun onStop() = this@PlaybackService.controller.stopAll()
            })
            setSessionActivity(contentIntent())
            isActive = true
        }
        scope.launch {
            // update the notification when something visible changes (timer text per minute)
            controller.state.map { s ->
                listOf(s.isPlaying, s.mix.name, s.timerRemainingMs?.let { (it + 59_999) / 60_000 }, s.wakeAt)
            }.distinctUntilChanged().collect { updateNotification() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // must call startForeground quickly after startForegroundService()
        goForeground()
        when (intent?.action) {
            ACTION_TOGGLE -> controller.toggle()
            ACTION_ADD_15 -> controller.addTime(15)
            ACTION_STOP -> controller.stopAll(closeApp = false)
        }
        return START_NOT_STICKY
    }

    private fun goForeground() {
        val n = buildNotification()
        if (!inForeground) {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, n,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            )
            inForeground = true
        }
        if (!noisyRegistered) {
            ContextCompat.registerReceiver(
                this, noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyRegistered = true
        }
    }

    /** Called by the controller when playback ends for good. */
    fun shutdown() {
        session.isActive = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        inForeground = false
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        if (noisyRegistered) unregisterReceiver(noisyReceiver)
        session.release()
        if (controller.service === this) controller.service = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        // swiping the app away while paused ends everything; while playing the rain continues
        if (!controller.state.value.isPlaying) controller.stopAll()
        super.onTaskRemoved(rootIntent)
    }

    // ------------------------------------------------------------------ notification

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Wiedergabe", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Steuerung des Regens und des Schlaf-Timers"
                    setShowBadge(false)
                }
            )
        }
    }

    private fun contentIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun action(action: String, req: Int): PendingIntent = PendingIntent.getService(
        this, req, Intent(this, PlaybackService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildNotification(): Notification {
        val s = controller.state.value
        val wake = s.wakeAt?.let { com.rainsoundsleep.app.ui.clockOf(it) }
        val timerText = if (wake != null) "Sanft wecken um $wake Uhr" else s.timerRemainingMs?.let { ms ->
            val min = ((ms + 59_999) / 60_000).toInt()
            if (s.isPlaying) "Schlaf-Timer: noch $min min" else "Pausiert · Timer: noch $min min"
        } ?: if (s.isPlaying) "Kein Timer – läuft, bis du stoppst" else "Pausiert"

        session.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, s.mix.name)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, "RainSoundSleep")
                .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, timerText)
                .build()
        )
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_STOP
                )
                .setState(
                    if (s.isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                    PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1f
                )
                .build()
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(s.mix.name)
            .setContentText(timerText)
            .setContentIntent(contentIntent())
            .setDeleteIntent(action(ACTION_STOP, 3))
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setOngoing(s.isPlaying)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(0xFF6FA8FF.toInt())
            .addAction(
                if (s.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                if (s.isPlaying) "Pause" else "Weiter", action(ACTION_TOGGLE, 1)
            )
            .addAction(R.drawable.ic_timer_add, if (wake != null) "Schlummern" else "+15 min", action(ACTION_ADD_15, 2))
            .addAction(R.drawable.ic_close, "Beenden", action(ACTION_STOP, 3))
            .setStyle(
                androidx.media.app.NotificationCompat.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    private fun updateNotification() {
        if (!inForeground) return
        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification())
        } catch (_: SecurityException) {
            // notifications not permitted – playback works anyway
        }
    }

    companion object {
        const val CHANNEL_ID = "playback"
        const val NOTIFICATION_ID = 42
        const val ACTION_TOGGLE = "com.rainsoundsleep.TOGGLE"
        const val ACTION_ADD_15 = "com.rainsoundsleep.ADD15"
        const val ACTION_STOP = "com.rainsoundsleep.STOP"
    }
}
