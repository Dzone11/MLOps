package io.hsr.salah

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

object Scheduler {
    private const val CHANNEL = "salah_reminders_v1"
    private const val REFRESH_ID = 700000

    fun channels(ctx: Context) {
        val manager = ctx.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL, "Prayer reminders", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Reminder ahead of calculated prayer times in HSR Layout"
        channel.enableVibration(true)
        manager.createNotificationChannel(channel)
    }

    fun canNotify(ctx: Context): Boolean = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun canExact(ctx: Context): Boolean = Build.VERSION.SDK_INT < 31 ||
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    private fun alarmId(day: LocalDate, index: Int): Int =
        ((day.toEpochDay() % 100000) * 10 + index).toInt()

    private fun prayerPending(ctx: Context, day: LocalDate, index: Int): PendingIntent {
        val intent = Intent(ctx, PrayerAlarmReceiver::class.java).apply {
            action = "io.hsr.salah.NOTIFY"
            data = Uri.parse("hsrsalah://prayer/$day/$index")
            putExtra("prayer", Times.prayers[index]); putExtra("date", day.toString())
            putExtra("lead", Times.lead(ctx))
        }
        return PendingIntent.getBroadcast(ctx, alarmId(day, index), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun refreshPending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(ctx, REFRESH_ID,
        Intent(ctx, RefreshReceiver::class.java).apply { action = "io.hsr.salah.REFRESH" },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun scheduleAll(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val today = LocalDate.now(Times.zone)
        for (delta in -1L..14L) for (i in Times.prayers.indices) {
            am.cancel(prayerPending(ctx, today.plusDays(delta), i))
        }
        am.cancel(refreshPending(ctx))
        if (!Times.enabled(ctx)) { SyncWorker.cancel(ctx); return }
        scheduleDailyRefresh(ctx)
        SyncWorker.ensurePeriodic(ctx)
        if (!canNotify(ctx)) return
        val now = System.currentTimeMillis()
        for (delta in 0L..13L) {
            val day = today.plusDays(delta)
            val cached = Times.cached(ctx, day) ?: continue
            for (i in Times.prayers.indices) {
                if (!Times.prefs(ctx).getBoolean("notify_${Times.prayers[i]}", true)) continue
                val text = cached.optString(Times.prayers[i])
                val time = try { LocalTime.parse(text) } catch (_: Exception) { continue }
                val alarmTime = ZonedDateTime.of(day, time, Times.zone).minusMinutes(Times.lead(ctx).toLong()).toInstant().toEpochMilli()
                if (alarmTime <= now + 5000L) continue
                val pi = prayerPending(ctx, day, i)
                if (canExact(ctx)) {
                    try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmTime, pi) }
                    catch (_: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmTime, pi) }
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmTime, pi)
                }
            }
        }
    }

    fun scheduleDailyRefresh(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = ZonedDateTime.now(Times.zone)
        val tomorrow = now.toLocalDate().plusDays(1)
        val at = ZonedDateTime.of(tomorrow, LocalTime.of(0, 10), Times.zone).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, refreshPending(ctx))
    }

    fun notify(ctx: Context, title: String, message: String, id: Int) {
        if (!canNotify(ctx)) return
        channels(ctx)
        val open = PendingIntent.getActivity(ctx, 0,
            Intent(ctx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title).setContentText(message)
            .setAutoCancel(true).setContentIntent(open)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(id, n)
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Times.enabled(context) || !Scheduler.canNotify(context)) return
        val day = intent.getStringExtra("date") ?: return
        if (day != LocalDate.now(Times.zone).toString()) return
        val prayer = intent.getStringExtra("prayer") ?: return
        val lead = intent.getIntExtra("lead", 10)
        if (lead != Times.lead(context)) return
        if (!Times.prefs(context).getBoolean("notify_$prayer", true)) return
        Scheduler.notify(context, "$prayer in $lead minutes",
            "HSR Layout • calculated prayer start, not mosque-confirmed Adhan", (day + prayer).hashCode())
    }
}

class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (!Times.enabled(context)) return
        Scheduler.scheduleDailyRefresh(context)
        SyncWorker.refreshSoon(context)
    }
}

class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (!Times.enabled(context)) return
        Scheduler.scheduleAll(context)
        SyncWorker.refreshSoon(context)
    }
}
