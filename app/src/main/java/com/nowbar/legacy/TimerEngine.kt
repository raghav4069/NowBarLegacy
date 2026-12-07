package com.nowbar.legacy

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.text.format.DateUtils

/** Stopwatch + countdown timer. State is stored with wall-clock times so it survives process death and reboot. */
object TimerEngine {
    private const val ACTION_DONE = "com.nowbar.legacy.TIMER_DONE"
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("timer_engine", Context.MODE_PRIVATE)

    private fun fmt(ms: Long) = DateUtils.formatElapsedTime(ms / 1000)

    // ---------- stopwatch ----------
    private fun swElapsed(c: Context): Long {
        val s = sp(c)
        val acc = s.getLong("sw_acc", 0L)
        return if (s.getBoolean("sw_run", false)) acc + (System.currentTimeMillis() - s.getLong("sw_start", 0L)) else acc
    }

    fun swStart(c: Context) {
        val s = sp(c)
        if (!s.getBoolean("sw_run", false)) s.edit().putBoolean("sw_run", true).putLong("sw_start", System.currentTimeMillis()).apply()
        republish(c)
    }

    fun swPause(c: Context) {
        val s = sp(c)
        if (s.getBoolean("sw_run", false)) {
            val el = swElapsed(c)
            s.edit().putBoolean("sw_run", false).putLong("sw_acc", el).apply()
        }
        republish(c)
    }

    fun swReset(c: Context) {
        sp(c).edit().remove("sw_run").remove("sw_start").remove("sw_acc").apply()
        republish(c)
    }

    // ---------- timer ----------
    fun tmStartNew(c: Context, ms: Long) {
        if (ms <= 0L) return
        sp(c).edit().putBoolean("tm_set", true).putBoolean("tm_run", true)
            .putLong("tm_left", ms).putLong("tm_end", System.currentTimeMillis() + ms).apply()
        republish(c)
    }

    fun tmPause(c: Context) {
        val s = sp(c)
        if (s.getBoolean("tm_run", false)) {
            val left = maxOf(0L, s.getLong("tm_end", 0L) - System.currentTimeMillis())
            s.edit().putBoolean("tm_run", false).putLong("tm_left", left).apply()
            cancelAlarm(c)
        }
        republish(c)
    }

    fun tmResume(c: Context) {
        val s = sp(c)
        if (s.getBoolean("tm_set", false) && !s.getBoolean("tm_run", false)) {
            s.edit().putBoolean("tm_run", true).putLong("tm_end", System.currentTimeMillis() + s.getLong("tm_left", 0L)).apply()
        }
        republish(c)
    }

    fun tmCancel(c: Context) {
        sp(c).edit().remove("tm_set").remove("tm_run").remove("tm_left").remove("tm_end").apply()
        cancelAlarm(c)
        republish(c)
    }

    /** Called by the alarm receiver (and by republish if the end time already passed, e.g. after reboot). */
    fun onFinished(c: Context) {
        val app = c.applicationContext
        val s = sp(app)
        if (!(s.getBoolean("tm_set", false) && s.getBoolean("tm_run", false))) return
        tmCancel(app)
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("nowbar_alerts", "Timer alerts", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(2, Notification.Builder(app, "nowbar_alerts")
            .setSmallIcon(R.drawable.ic_nowbar).setContentTitle("Timer finished")
            .setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true).setContentIntent(open).build())
    }

    // ---------- publish to Now Bar ----------
    fun republish(c: Context) {
        val app = c.applicationContext
        val s = sp(app)
        val nowElapsed = SystemClock.elapsedRealtime()

        val swRun = s.getBoolean("sw_run", false)
        if (!swRun && s.getLong("sw_acc", 0L) == 0L) {
            NowBarState.remove("stopwatch")
        } else {
            val el = swElapsed(app)
            NowBarState.put(
                if (swRun) Item("stopwatch", Kind.TIMER, "Stopwatch", chronoBase = nowElapsed - el,
                    actions = listOf(Action("Pause") { swPause(app) }, Action("Reset") { swReset(app) }))
                else Item("stopwatch", Kind.TIMER, "Stopwatch paused", fmt(el),
                    actions = listOf(Action("Resume") { swStart(app) }, Action("Reset") { swReset(app) }))
            )
        }

        if (!s.getBoolean("tm_set", false)) {
            NowBarState.remove("timer")
        } else if (s.getBoolean("tm_run", false)) {
            val end = s.getLong("tm_end", 0L)
            val left = end - System.currentTimeMillis()
            if (left <= 0L) { onFinished(app); return }
            schedule(app, end)
            NowBarState.put(Item("timer", Kind.TIMER, "Timer", chronoBase = nowElapsed + left, chronoDown = true,
                actions = listOf(Action("Pause") { tmPause(app) }, Action("Cancel") { tmCancel(app) })))
        } else {
            NowBarState.put(Item("timer", Kind.TIMER, "Timer paused", fmt(s.getLong("tm_left", 0L)),
                actions = listOf(Action("Resume") { tmResume(app) }, Action("Cancel") { tmCancel(app) })))
        }
    }

    private fun alarmIntent(c: Context) = PendingIntent.getBroadcast(
        c, 1, Intent(c, TimerReceiver::class.java).setAction(ACTION_DONE), PendingIntent.FLAG_UPDATE_CURRENT)

    private fun schedule(c: Context, endWall: Long) {
        c.getSystemService(AlarmManager::class.java)
            .setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endWall, alarmIntent(c))
    }

    private fun cancelAlarm(c: Context) {
        c.getSystemService(AlarmManager::class.java).cancel(alarmIntent(c))
    }
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { TimerEngine.onFinished(context) }
}
