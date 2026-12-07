package com.nowbar.legacy

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Turns other apps' ongoing notifications into Now Bar items:
 *  - Navigation: Google Maps / Waze / anything flagged CATEGORY_NAVIGATION (best effort: text depends on the app).
 *  - Other: only apps the user explicitly ticked in the app.
 */
object NotificationSource {
    private val NAV_PKGS = setOf("com.google.android.apps.maps", "com.waze")
    private var last: Set<String> = emptySet()

    fun clear() {
        last.forEach { NowBarState.remove(it) }
        last = emptySet()
    }

    fun label(c: Context, pkg: String): String = try {
        c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }

    fun rescan(svc: NotificationListenerService) {
        val ctx = svc.applicationContext
        if (!Prefs.enabled(ctx)) { clear(); return }
        val allowed = Prefs.allowed(ctx)
        var active: Array<StatusBarNotification>? = null
        try { active = svc.activeNotifications } catch (e: Exception) { /* listener not bound */ }
        if (active == null) return

        val seen = HashSet<String>()
        for (sbn in active) {
            val n = sbn.notification ?: continue
            if (sbn.packageName == ctx.packageName) continue
            if (n.visibility == Notification.VISIBILITY_SECRET) continue
            if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue
            if (!sbn.isOngoing) continue
            val cat = n.category
            if (cat == Notification.CATEGORY_CALL || cat == Notification.CATEGORY_TRANSPORT) continue // handled natively
            val nav = cat == Notification.CATEGORY_NAVIGATION || sbn.packageName in NAV_PKGS
            if (!nav && sbn.packageName !in allowed) continue

            val x = n.extras
            val app = label(ctx, sbn.packageName)
            val title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = listOf(Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT)
                .mapNotNull { x.getCharSequence(it)?.toString() }.filter { it.isNotBlank() }.joinToString(" \u00B7 ")
            val max = x.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
            val prog = if (max > 0 && !x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false))
                x.getInt(Notification.EXTRA_PROGRESS, 0) * 100 / max else -1
            val chrono = if (x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false) && n.`when` > 0)
                SystemClock.elapsedRealtime() - (System.currentTimeMillis() - n.`when`) else null

            val acts = (n.actions ?: emptyArray()).filter { it.remoteInputs == null && it.actionIntent != null && !it.title.isNullOrBlank() }
                .take(3).map { a -> Action(a.title.toString()) { try { a.actionIntent.send() } catch (e: PendingIntent.CanceledException) {} } }

            val key = "n:" + sbn.key
            seen.add(key)
            NowBarState.put(Item(key, if (nav) Kind.NAV else Kind.OTHER,
                title.ifBlank { if (nav) "Navigation active" else app }, text,
                chronoBase = chrono, progress = prog, actions = acts, open = n.contentIntent,
                fromOtherApp = true, appLabel = app))
        }
        last.filter { it !in seen }.forEach { NowBarState.remove(it) }
        last = seen
    }
}
