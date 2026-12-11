package com.rainsoundsleep.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.rainsoundsleep.app.MainActivity
import com.rainsoundsleep.app.R
import com.rainsoundsleep.app.RainApp
import com.rainsoundsleep.app.alarm.AlarmScheduler
import com.rainsoundsleep.app.data.Alarm
import com.rainsoundsleep.app.data.Mix
import com.rainsoundsleep.app.data.Presets
import com.rainsoundsleep.app.data.Settings
import com.rainsoundsleep.app.data.SleepCalc
import com.rainsoundsleep.app.playback.PlayerState
import com.rainsoundsleep.app.ui.artKeyFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Small copies of the scene pictures (432×540) – the full ones are far too big for a launcher. */
fun widgetArt(key: String): Int = when (key) {
    "storm" -> R.drawable.wart_storm
    "window" -> R.drawable.wart_window
    "tent" -> R.drawable.wart_tent
    "fire" -> R.drawable.wart_fire
    "bolt" -> R.drawable.wart_bolt
    "home" -> R.drawable.wart_home
    "moon" -> R.drawable.wart_moon
    "umbrella" -> R.drawable.wart_umbrella
    "cloud" -> R.drawable.wart_cloud
    "sea" -> R.drawable.wart_sea
    "night" -> R.drawable.wart_night
    "breath", "harbor" -> R.drawable.wart_breath
    else -> R.drawable.wart_rain
}

/** The four home screen widgets. Each only asks for a refresh; [Widgets] draws them all. */
open class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle?) =
        Widgets.refresh(context)
}

/** "Regen-Player" (the original widget: keeps its class name so placed widgets survive updates). */
class RainWidget : BaseWidget()
class CompactWidget : BaseWidget()
class ScenesWidget : BaseWidget()
class ClockWidget : BaseWidget()

/** Taps on widget buttons. A tap on a widget lets the app start its playback service from the background. */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as RainApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                val c = app.controller
                c.awaitReady()
                when (intent.action) {
                    Widgets.ACTION_TOGGLE -> c.toggle()
                    Widgets.ACTION_TIMER -> {
                        if (!c.state.value.isPlaying) c.play()
                        c.setTimer(intent.getIntExtra(Widgets.EXTRA_MINUTES, 30))
                    }
                    Widgets.ACTION_PLAY -> {
                        val id = intent.getStringExtra(Widgets.EXTRA_MIX)
                        val s = c.state.value
                        if (s.isPlaying && s.mix.id == id) c.pause()
                        else Widgets.findMix(app, id)?.let { c.play(it) } ?: c.play()
                    }
                }
            } catch (e: Exception) {
                Log.e("Widget", "action ${intent.action} failed", e)
            } finally {
                Widgets.refresh(context)
                pending.finish()
            }
        }
    }
}

object Widgets {
    const val ACTION_TOGGLE = "com.rainsoundsleep.app.WIDGET_TOGGLE"
    const val ACTION_TIMER = "com.rainsoundsleep.app.WIDGET_TIMER"
    const val ACTION_PLAY = "com.rainsoundsleep.app.WIDGET_PLAY"
    const val EXTRA_MINUTES = "minutes"
    const val EXTRA_MIX = "mix"

    private val weekdays = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

    /** Redraws every placed widget with the current state (cheap; called on every relevant change). */
    fun refresh(context: Context) {
        val app = context.applicationContext as RainApp
        app.appScope.launch {
            try {
                val repo = app.repository
                draw(context, app.controller.state.value, repo.favorites.first(), repo.alarms.first(), repo.settings.first())
            } catch (e: Exception) {
                Log.e("Widget", "refresh failed", e)
            }
        }
    }

    suspend fun findMix(app: RainApp, id: String?): Mix? {
        if (id == null) return null
        return app.repository.favorites.first().firstOrNull { it.id == id } ?: Presets.all.firstOrNull { it.id == id }
    }

    fun draw(context: Context, state: PlayerState, favorites: List<Mix>, alarms: List<Alarm>, settings: Settings) {
        val m = AppWidgetManager.getInstance(context)
        fun ids(c: Class<*>) = m.getAppWidgetIds(ComponentName(context, c))
        ids(RainWidget::class.java).takeIf { it.isNotEmpty() }?.let { m.updateAppWidget(it, player(context, state)) }
        ids(CompactWidget::class.java).takeIf { it.isNotEmpty() }?.let { m.updateAppWidget(it, compact(context, state)) }
        ids(ScenesWidget::class.java).takeIf { it.isNotEmpty() }?.let { m.updateAppWidget(it, scenes(context, state, favorites)) }
        ids(ClockWidget::class.java).takeIf { it.isNotEmpty() }?.let { m.updateAppWidget(it, clock(context, state, alarms, settings)) }
    }

    // ------------------------------------------------------------------ intents

    private fun action(context: Context, action: String, req: Int, extras: Intent.() -> Unit = {}): PendingIntent {
        val i = Intent(context, WidgetActionReceiver::class.java).setAction(action)
            .setData(Uri.parse("rainsoundsleep://widget/$action/$req")) // distinct per button
            .apply(extras)
        return PendingIntent.getBroadcast(context, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun open(context: Context, req: Int, tab: String? = null): PendingIntent {
        val i = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .setData(Uri.parse("rainsoundsleep://open/$req"))
        if (tab != null) i.putExtra("tab", tab)
        return PendingIntent.getActivity(context, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun status(s: PlayerState): String = when {
        s.wakeAt != null -> "Sanft wecken um ${clock(s.wakeAt)}"
        s.isPlaying && s.timerRemainingMs != null -> "Läuft · Timer ${(s.timerRemainingMs + 59_999) / 60_000} min"
        s.isPlaying -> "Läuft gerade"
        else -> "Tippen zum Starten"
    }

    private fun clock(ms: Long): String {
        val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        return "%02d:%02d".format(t.hour, t.minute)
    }

    private fun playIcon(s: PlayerState) = if (s.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play

    // ------------------------------------------------------------------ layouts

    private fun player(context: Context, s: PlayerState) = RemoteViews(context.packageName, R.layout.widget_rain).apply {
        setImageViewResource(R.id.widget_art, widgetArt(artKeyFor(s.mix)))
        setTextViewText(R.id.widget_title, s.mix.name)
        setTextViewText(R.id.widget_status, status(s))
        setImageViewResource(R.id.widget_play, playIcon(s))
        setOnClickPendingIntent(R.id.widget_play, action(context, ACTION_TOGGLE, 10))
        setOnClickPendingIntent(R.id.widget_t30, action(context, ACTION_TIMER, 11) { putExtra(EXTRA_MINUTES, 30) })
        setOnClickPendingIntent(R.id.widget_t60, action(context, ACTION_TIMER, 12) { putExtra(EXTRA_MINUTES, 60) })
        setOnClickPendingIntent(R.id.widget_sleep, open(context, 13, "sleep"))
        setOnClickPendingIntent(R.id.widget_root, open(context, 14))
    }

    private fun compact(context: Context, s: PlayerState) = RemoteViews(context.packageName, R.layout.widget_compact).apply {
        setImageViewResource(R.id.widget_art, widgetArt(artKeyFor(s.mix)))
        setTextViewText(R.id.widget_title, s.mix.name)
        setTextViewText(R.id.widget_status, status(s))
        setImageViewResource(R.id.widget_play, playIcon(s))
        setOnClickPendingIntent(R.id.widget_play, action(context, ACTION_TOGGLE, 20))
        setOnClickPendingIntent(R.id.widget_root, open(context, 21))
    }

    private val tileIds = listOf(
        intArrayOf(R.id.tile0, R.id.tile0_art, R.id.tile0_ring, R.id.tile0_name),
        intArrayOf(R.id.tile1, R.id.tile1_art, R.id.tile1_ring, R.id.tile1_name),
        intArrayOf(R.id.tile2, R.id.tile2_art, R.id.tile2_ring, R.id.tile2_name),
        intArrayOf(R.id.tile3, R.id.tile3_art, R.id.tile3_ring, R.id.tile3_name),
    )

    /** Favourites first, filled up with the scenes. */
    private fun sceneList(favorites: List<Mix>): List<Mix> {
        val out = ArrayList<Mix>()
        favorites.forEach { f -> if (out.none { it.sameSoundAs(f) }) out += f }
        listOf("preset_landregen", "preset_gewitternacht", "preset_fenster", "preset_tiefschlaf").mapNotNull { id ->
            Presets.all.firstOrNull { it.id == id }
        }.plus(Presets.all).forEach { p -> if (out.size < 4 && out.none { it.id == p.id || it.sameSoundAs(p) }) out += p }
        return out.take(4)
    }

    private fun scenes(context: Context, s: PlayerState, favorites: List<Mix>) =
        RemoteViews(context.packageName, R.layout.widget_scenes).apply {
            setTextViewText(R.id.widget_title, if (s.isPlaying) "♪ ${s.mix.name}" else "Regen-Szenen")
            setImageViewResource(R.id.widget_play, playIcon(s))
            setOnClickPendingIntent(R.id.widget_play, action(context, ACTION_TOGGLE, 30))
            setOnClickPendingIntent(R.id.widget_title, open(context, 31))
            sceneList(favorites).forEachIndexed { i, mix ->
                val (frame, art, ring, name) = tileIds[i].let { listOf(it[0], it[1], it[2], it[3]) }
                val active = s.isPlaying && (s.mix.id == mix.id || s.mix.sameSoundAs(mix))
                setImageViewResource(art, widgetArt(artKeyFor(mix)))
                setTextViewText(name, mix.name)
                setViewVisibility(ring, if (active) View.VISIBLE else View.GONE)
                setOnClickPendingIntent(frame, action(context, ACTION_PLAY, 40 + i) { putExtra(EXTRA_MIX, mix.id) })
            }
        }

    private fun clock(context: Context, s: PlayerState, alarms: List<Alarm>, settings: Settings) =
        RemoteViews(context.packageName, R.layout.widget_clock).apply {
            val next = AlarmScheduler.nextAlarm(alarms, System.currentTimeMillis())
            if (next != null) {
                val t = Instant.ofEpochMilli(next.second).atZone(ZoneId.systemDefault())
                setTextViewText(R.id.widget_alarm, "${weekdays[t.dayOfWeek.value - 1]} %02d:%02d".format(t.hour, t.minute))
                val bed = next.second - (settings.sleepGoalMin + SleepCalc.FALL_ASLEEP_MIN) * 60_000L
                setTextViewText(R.id.widget_bed, "Bett ${clock(bed)}")
            } else {
                setTextViewText(R.id.widget_alarm, "Wecker stellen")
                setTextViewText(R.id.widget_bed, "Einschlafen")
            }
            setImageViewResource(R.id.widget_art, widgetArt(if (s.isPlaying) artKeyFor(s.mix) else "night"))
            setImageViewResource(R.id.widget_play, playIcon(s))
            setOnClickPendingIntent(R.id.widget_play, action(context, ACTION_TOGGLE, 50))
            setOnClickPendingIntent(R.id.widget_clock_area, open(context, 51))
            setOnClickPendingIntent(R.id.widget_alarm_area, open(context, 52, "alarm"))
            setOnClickPendingIntent(R.id.widget_bed_area, open(context, 53, "sleep"))
        }
}
