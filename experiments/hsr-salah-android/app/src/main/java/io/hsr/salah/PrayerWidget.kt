package io.hsr.salah

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Privacy-friendly home widget; uses only saved local timetable values. */
class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_DATE_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED) updateAll(context)
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, PrayerWidget::class.java)
            manager.getAppWidgetIds(component).forEach { render(context, manager, it) }
        }

        private fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val now = ZonedDateTime.now(Times.zone)
            var upcoming: String? = null
            var timeLabel = "Tap to open HSR Salah"
            for (offset in 0L..1L) {
                val date: LocalDate = now.toLocalDate().plusDays(offset)
                val cached = Times.cached(context, date) ?: continue
                for (prayer in Times.prayers) {
                    val time = try { LocalTime.parse(cached.optString(prayer)) } catch (_: Exception) { continue }
                    val start = ZonedDateTime.of(date, time, Times.zone)
                    if (start.isAfter(now)) {
                        upcoming = prayer
                        val hours = Duration.between(now, start).toHours()
                        val clock = time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
                        timeLabel = "$clock · " + if (hours > 0) "in $hours h" else "soon"
                        break
                    }
                }
                if (upcoming != null) break
            }
            val views = RemoteViews(context.packageName, R.layout.prayer_widget)
            views.setTextViewText(R.id.widget_prayer, upcoming ?: "No timetable")
            views.setTextViewText(R.id.widget_time, timeLabel)
            val intent = Intent(context, MainActivity::class.java)
            val pending = PendingIntent.getActivity(context, 1002, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_container, pending)
            manager.updateAppWidget(widgetId, views)
        }
    }
}
