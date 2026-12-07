package com.nowbar.legacy

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager

/**
 * Call state via PhoneStateListener (needs READ_PHONE_STATE). Android does not expose the moment a call is
 * *answered* to normal apps, so the timer starts when the line goes off-hook (for outgoing calls: when dialling).
 */
object CallSource {
    private var started = false
    private var listener: PhoneStateListener? = null
    private var base: Long? = null

    fun start(c: Context) {
        if (started) return
        if (c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return
        val app = c.applicationContext
        val tm = app.getSystemService(TelephonyManager::class.java)
        val l = object : PhoneStateListener() {
            @Deprecated("Deprecated in API 31; correct for API 29")
            override fun onCallStateChanged(state: Int, phoneNumber: String?) { handle(app, state) }
        }
        tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE)
        listener = l
        started = true
    }

    fun stop(c: Context) {
        val l = listener ?: return
        c.applicationContext.getSystemService(TelephonyManager::class.java).listen(l, PhoneStateListener.LISTEN_NONE)
        listener = null; started = false; base = null
        NowBarState.remove("call")
    }

    private fun canControl(c: Context) =
        c.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED

    private fun handle(c: Context, state: Int) {
        val tc = c.getSystemService(TelecomManager::class.java)
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                base = null
                val acts = if (canControl(c)) listOf(
                    Action("Answer") { try { tc.acceptRingingCall() } catch (e: SecurityException) {} },
                    Action("Decline") { try { tc.endCall() } catch (e: SecurityException) {} }
                ) else emptyList()
                NowBarState.put(Item("call", Kind.CALL, "Incoming call", actions = acts))
            }
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                val b = base ?: SystemClock.elapsedRealtime().also { base = it }
                val acts = if (canControl(c)) listOf(
                    Action("End call") { try { tc.endCall() } catch (e: SecurityException) {} }
                ) else emptyList()
                NowBarState.put(Item("call", Kind.CALL, "Call in progress", chronoBase = b, actions = acts))
            }
            else -> { base = null; NowBarState.remove("call") }
        }
    }
}
