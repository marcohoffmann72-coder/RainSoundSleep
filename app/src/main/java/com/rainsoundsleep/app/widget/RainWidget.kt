package com.rainsoundsleep.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.rainsoundsleep.app.MainActivity
import com.rainsoundsleep.app.R
import com.rainsoundsleep.app.RainApp
import com.rainsoundsleep.app.playback.PlayerState
import com.rainsoundsleep.app.ui.artKeyFor
import com.rainsoundsleep.app.ui.artRes
import kotlinx.coroutines.launch

/** Home screen widget: the picture of the current mix and a play/pause button. */
class RainWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext as RainApp
        push(context, app.controller.state.value)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TOGGLE) {
            // a tap on a widget allows starting the playback service from the background
            val app = context.applicationContext as RainApp
            val pending = goAsync()
            app.appScope.launch {
                try {
                    app.controller.awaitReady()
                    app.controller.toggle()
                } finally {
                    pending.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        private const val ACTION_TOGGLE = "com.rainsoundsleep.app.WIDGET_TOGGLE"

        fun push(context: Context, state: PlayerState) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RainWidget::class.java))
            if (ids.isEmpty()) return
            val views = RemoteViews(context.packageName, R.layout.widget_rain).apply {
                setImageViewResource(R.id.widget_art, artRes(artKeyFor(state.mix)))
                setTextViewText(R.id.widget_title, state.mix.name)
                setTextViewText(
                    R.id.widget_status,
                    when {
                        state.isPlaying && state.timerRemainingMs != null -> "Läuft · Timer aktiv"
                        state.isPlaying -> "Läuft gerade"
                        else -> "Tippen zum Starten"
                    }
                )
                setImageViewResource(R.id.widget_play, if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
                val toggle = Intent(context, RainWidget::class.java).setAction(ACTION_TOGGLE)
                setOnClickPendingIntent(
                    R.id.widget_play,
                    PendingIntent.getBroadcast(context, 1, toggle, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                )
                val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(context, 2, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                )
            }
            manager.updateAppWidget(ids, views)
        }
    }
}
