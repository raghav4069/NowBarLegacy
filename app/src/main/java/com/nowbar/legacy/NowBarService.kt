package com.nowbar.legacy

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings

/** Foreground service: keeps the sources alive, mirrors the top item into an ongoing notification (the always-available
 *  lock-screen fallback) and launches the pill window when the screen turns on while locked. */
class NowBarService : Service() {
    companion object {
        const val CHANNEL = "nowbar_status"
        const val NOTIF_ID = 1
        @Volatile var instance: NowBarService? = null
        fun start(c: Context) {
            val app = c.applicationContext
            app.startForegroundService(Intent(app, NowBarService::class.java))
        }
        fun stop(c: Context) {
            val app = c.applicationContext
            app.stopService(Intent(app, NowBarService::class.java))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { updateNotification(); maybeShowPill() }
    private val stateListener: () -> Unit = { handler.removeCallbacks(refresh); handler.postDelayed(refresh, 250) }
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.postDelayed({ maybeShowPill() }, 400)   // let the keyguard state settle
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        val ch = NotificationChannel(CHANNEL, "Now Bar status", NotificationManager.IMPORTANCE_LOW)
        ch.setShowBadge(false)
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        startForeground(NOTIF_ID, buildNotification())
        registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_ON))
        NowBarState.addListener(stateListener)
        startSources()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        instance = null
        handler.removeCallbacksAndMessages(null)
        NowBarState.removeListener(stateListener)
        try { unregisterReceiver(screenReceiver) } catch (e: IllegalArgumentException) {}
        CallSource.stop(this); ChargingSource.stop(this); MediaSource.stop()
        NotificationSource.clear()
        NowBarState.clear()
        super.onDestroy()
    }

    /** Idempotent; also called after permissions change. */
    fun startSources() {
        val app = applicationContext
        ChargingSource.start(app)
        CallSource.start(app)
        MediaSource.start(app)
        TimerEngine.republish(app)
        SportsStore.publish(app)
        NowBarListenerService.instance?.let { NotificationSource.rescan(it) }
    }

    private fun buildNotification(): Notification {
        val top = NowBarState.visible(this).firstOrNull()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT)
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_nowbar).setOngoing(true).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_STATUS)
            .setContentIntent(open)
        if (top == null) {
            b.setContentTitle("Now Bar is running").setContentText("No live activity")
        } else {
            b.setContentTitle(top.title).setContentText(top.subtitle.ifBlank { top.kind.label })
            top.chronoBase?.let { base ->
                val now = System.currentTimeMillis()
                val el = SystemClock.elapsedRealtime()
                val whenMs = if (top.chronoDown) now + (base - el) else now - (el - base)
                b.setWhen(whenMs).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(top.chronoDown)
            }
        }
        return b.build()
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification())
    }

    private fun maybeShowPill() {
        if (!Prefs.enabled(this) || !Prefs.pill(this)) return
        if (!Settings.canDrawOverlays(this)) return          // needed for Android 10's background-activity-start exemption
        val interactive = getSystemService(PowerManager::class.java).isInteractive
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if (!interactive || !locked) return
        if (NowBarState.visible(this).isEmpty() || LockPillActivity.alive) return
        startActivity(Intent(this, LockPillActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }
}
