package com.nowbar.legacy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

object ChargingSource {
    private var receiver: BroadcastReceiver? = null

    fun start(c: Context) {
        if (receiver != null) return
        val app = c.applicationContext
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { update(app, intent) }
        }
        receiver = r
        val sticky = app.registerReceiver(r, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (sticky != null) update(app, sticky)
    }

    fun stop(c: Context) {
        receiver?.let { c.applicationContext.unregisterReceiver(it) }
        receiver = null
        NowBarState.remove("charging")
    }

    private fun update(c: Context, i: Intent) {
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        if (plugged == 0) { NowBarState.remove("charging"); return }
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val full = status == BatteryManager.BATTERY_STATUS_FULL || pct == 100
        val src = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Plugged in"
        }
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val bm = c.getSystemService(BatteryManager::class.java)
        val parts = ArrayList<String>()
        parts.add(src)
        if (temp != Int.MIN_VALUE) parts.add("%.1f\u00B0C".format(temp / 10f))
        val ua = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (ua != 0 && ua != Int.MIN_VALUE) parts.add("${Math.abs(ua) / 1000} mA")
        if (!full) {
            val rem = bm.computeChargeTimeRemaining()
            if (rem > 0) {
                val min = rem / 60000
                parts.add(if (min >= 60) "${min / 60} h ${min % 60} min left" else "$min min left")
            }
        }
        NowBarState.put(Item("charging", Kind.CHARGING,
            if (full) "Fully charged" else "Charging \u00B7 $pct%", parts.joinToString(" \u00B7 "), progress = pct))
    }
}
