package com.nowbar.legacy

import android.app.Activity
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Toast

/**
 * A small, non-focusable, bottom-centre window that is allowed to show above the keyguard (showWhenLocked).
 * Security properties:
 *  - It never dismisses the keyguard by itself. "Open" goes through KeyguardManager.requestDismissKeyguard, i.e. the
 *    system's own PIN/pattern/fingerprint UI, and only then fires the target PendingIntent.
 *  - It is never focusable and never asks for credentials.
 *  - Any touch outside the pill hides it for the rest of this screen-on session, so it can never trap the unlock gesture.
 */
class LockPillActivity : Activity() {
    companion object { @Volatile var alive = false }

    private lateinit var bar: NowBarView
    private val listener: () -> Unit = { refresh() }
    private val closer = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { finish() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        alive = true
        setShowWhenLocked(true)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        )
        bar = NowBarView(this) { openItem(it) }
        setContentView(bar)
        window.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        val lp = window.attributes
        lp.y = (Prefs.bottomDp(this) * resources.displayMetrics.density).toInt()
        window.attributes = lp

        registerReceiver(closer, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT)
        })
        refresh()
        bar.alpha = 0f
        bar.translationY = 24f * resources.displayMetrics.density
        bar.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator()).start()
    }

    override fun onStart() { super.onStart(); NowBarState.addListener(listener); refresh() }
    override fun onStop() { NowBarState.removeListener(listener); super.onStop() }

    override fun onDestroy() {
        alive = false
        try { unregisterReceiver(closer) } catch (e: IllegalArgumentException) {}
        super.onDestroy()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_OUTSIDE) {
            if (bar.expanded) bar.collapse() else finish()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun refresh() {
        val v = NowBarState.visible(this)
        if (v.isEmpty()) finish() else bar.bind(v)
    }

    private fun openItem(item: Item) {
        val pi = item.open ?: return
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                try { pi.send() } catch (e: PendingIntent.CanceledException) {}
                finish()
            }
            override fun onDismissError() { Toast.makeText(applicationContext, "Unlock your phone to open this", Toast.LENGTH_SHORT).show() }
        })
    }
}
