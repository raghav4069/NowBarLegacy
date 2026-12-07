package com.nowbar.legacy

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NowBarListenerService : NotificationListenerService() {
    companion object { @Volatile var instance: NowBarListenerService? = null }

    override fun onListenerConnected() {
        instance = this
        if (Prefs.enabled(this)) NowBarService.start(this)
        MediaSource.start(applicationContext)
        NotificationSource.rescan(this)
    }

    override fun onListenerDisconnected() {
        instance = null
        NotificationSource.clear()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return   // avoid feedback loop with our own status notification
        NotificationSource.rescan(this)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        NotificationSource.rescan(this)
    }
}
