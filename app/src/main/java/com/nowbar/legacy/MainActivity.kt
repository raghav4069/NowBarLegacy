package com.nowbar.legacy

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private var etA: EditText? = null
    private var etB: EditText? = null
    private var etStatus: EditText? = null
    private var etMin: EditText? = null

    class Btn(val label: String, val fn: () -> Unit)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTitle(R.string.app_name)
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.enabled(this)) NowBarService.start(this)
        NowBarService.instance?.startSources()
        rebuild()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        NowBarService.instance?.startSources()
        rebuild()
    }

    private fun rebuild() { setContentView(build()) }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    // ---- tiny view helpers ----
    private fun LinearLayout.h(t: String) = addView(TextView(this@MainActivity).apply {
        text = t; textSize = 18f; setTypeface(null, Typeface.BOLD); setPadding(0, dp(22), 0, dp(6))
    })

    private fun LinearLayout.p(t: String) = addView(TextView(this@MainActivity).apply { text = t; textSize = 13f; setPadding(0, dp(2), 0, dp(4)) })

    private fun LinearLayout.sw(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = addView(Switch(this@MainActivity).apply {
        text = label; isChecked = checked; setPadding(0, dp(8), 0, dp(8))
        setOnCheckedChangeListener { _, v -> onChange(v) }
    })

    private fun LinearLayout.btn(label: String, fn: () -> Unit) = addView(Button(this@MainActivity).apply {
        text = label; isAllCaps = false; setOnClickListener { fn() }
    })

    private fun LinearLayout.buttons(vararg bs: Btn) {
        val r = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        bs.forEach { b ->
            r.addView(Button(this@MainActivity).apply { text = b.label; isAllCaps = false; setOnClickListener { b.fn() } },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        addView(r)
    }

    private fun LinearLayout.field(hint: String, value: String, number: Boolean = false): EditText {
        val e = EditText(this@MainActivity).apply {
            this.hint = hint; setText(value); setSingleLine()
            if (number) inputType = InputType.TYPE_CLASS_NUMBER
        }
        addView(e)
        return e
    }

    private fun saveSports() {
        SportsStore.save(this, etA?.text.toString(), etB?.text.toString(), etStatus?.text.toString())
    }

    private fun build(): View {
        val a = this
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(40)) }

        root.h("Now Bar")
        root.sw("Enable Now Bar", Prefs.enabled(a)) { on ->
            Prefs.setEnabled(a, on)
            if (on) NowBarService.start(a) else NowBarService.stop(a)
        }
        root.sw("Lock-screen pill window (experimental, see limitations)", Prefs.pill(a)) { Prefs.setPill(a, it) }
        root.sw("Show other apps' notification text on the lock screen", Prefs.showContents(a)) { Prefs.setShowContents(a, it) }
        root.p("Off (default): navigation and other-app activities show only the app name, and their action buttons are hidden.")

        val bottomLabel = TextView(a).apply { text = "Pill distance from bottom: ${Prefs.bottomDp(a)} dp"; textSize = 13f }
        root.addView(bottomLabel)
        root.addView(SeekBar(a).apply {
            max = 200; progress = Prefs.bottomDp(a)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, fromUser: Boolean) { bottomLabel.text = "Pill distance from bottom: $v dp" }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { Prefs.setBottomDp(a, s.progress) }
            })
        })
        root.btn("Preview pill now (uses live activities only)") {
            if (NowBarState.visible(a).isEmpty()) Toast.makeText(a, "Nothing live yet \u2013 start the stopwatch, music, a call, etc.", Toast.LENGTH_LONG).show()
            else startActivity(Intent(a, LockPillActivity::class.java))
        }

        // ---- permissions ----
        root.h("Permissions")
        val listenerOk = getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(a, NowBarListenerService::class.java))
        root.p("Notification access: " + (if (listenerOk) "granted" else "NOT granted") + " \u2013 needed for music, navigation and other apps' ongoing notifications.")
        if (!listenerOk) root.btn("Grant notification access") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }

        val overlayOk = Settings.canDrawOverlays(a)
        root.p("Display over other apps: " + (if (overlayOk) "granted" else "NOT granted") +
            " \u2013 used only because Android 10 then lets the app start the pill window while the phone is locked. No overlay is drawn.")
        if (!overlayOk) root.btn("Grant display-over-apps") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }

        val phoneOk = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val answerOk = checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
        root.p("Phone state: " + (if (phoneOk) "granted" else "NOT granted") + " (call status/timer). Call control: " +
            (if (answerOk) "granted" else "NOT granted") + " (Answer/Decline/End buttons).")
        if (!phoneOk || !answerOk) root.btn("Grant phone permissions") {
            requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS), 1)
        }

        val battOk = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        root.p("Battery optimisation exemption: " + (if (battOk) "granted" else "not granted") +
            " \u2013 recommended on Samsung so the service is not killed. Also remove the app from \"Sleeping apps\" in Device care.")
        if (!battOk) root.btn("Request battery exemption") {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }

        // ---- sources ----
        root.h("Activities to show")
        Kind.values().filter { it != Kind.OTHER }.forEach { k ->
            root.sw(k.label, Prefs.kindOn(a, k)) { Prefs.setKindOn(a, k, it) }
        }

        // ---- stopwatch / timer ----
        root.h("Stopwatch")
        root.buttons(Btn("Start") { TimerEngine.swStart(a) }, Btn("Pause") { TimerEngine.swPause(a) }, Btn("Reset") { TimerEngine.swReset(a) })
        root.h("Countdown timer")
        etMin = root.field("Minutes", "", number = true)
        root.buttons(
            Btn("Start") {
                val m = etMin?.text.toString().toLongOrNull()
                if (m == null || m <= 0L) Toast.makeText(a, "Enter minutes", Toast.LENGTH_SHORT).show()
                else TimerEngine.tmStartNew(a, m * 60_000L)
            },
            Btn("Pause") { TimerEngine.tmPause(a) },
            Btn("Cancel") { TimerEngine.tmCancel(a) })

        // ---- sports ----
        root.h("Sports score (manual)")
        root.p("There is no live feed: you enter the teams and update the score yourself (here or from the pill).")
        root.sw("Show sports score", SportsStore.on(a)) { SportsStore.setOn(a, it) }
        etA = root.field("Team A", SportsStore.teamA(a))
        etB = root.field("Team B", SportsStore.teamB(a))
        etStatus = root.field("Status (e.g. 2nd half 67')", SportsStore.status(a))
        root.p("Score: ${SportsStore.teamA(a).ifBlank { "Home" }} ${SportsStore.score(a, 0)} \u2013 ${SportsStore.score(a, 1)} ${SportsStore.teamB(a).ifBlank { "Away" }}")
        root.buttons(
            Btn("Save") { saveSports(); rebuild() },
            Btn("A +1") { saveSports(); SportsStore.bump(a, 0, 1); rebuild() },
            Btn("A \u22121") { saveSports(); SportsStore.bump(a, 0, -1); rebuild() })
        root.buttons(
            Btn("Reset") { saveSports(); SportsStore.resetScore(a); rebuild() },
            Btn("B +1") { saveSports(); SportsStore.bump(a, 1, 1); rebuild() },
            Btn("B \u22121") { saveSports(); SportsStore.bump(a, 1, -1); rebuild() })

        // ---- other apps ----
        root.h("Other ongoing activities")
        root.p("Tick the apps whose ongoing notifications (downloads, recorders, rides, etc.) should appear. Nothing is shown from apps you do not tick, other than navigation apps.")
        val svc = NowBarListenerService.instance
        if (svc == null) {
            root.p("Grant notification access (above) to list apps.")
        } else {
            val pkgs = LinkedHashSet<String>()
            try { svc.activeNotifications?.forEach { if (it.isOngoing && it.packageName != packageName) pkgs.add(it.packageName) } } catch (e: Exception) {}
            pkgs.addAll(Prefs.allowed(a))
            if (pkgs.isEmpty()) root.p("No other app has an ongoing notification right now.")
            pkgs.forEach { pkg ->
                root.sw(NotificationSource.label(a, pkg), pkg in Prefs.allowed(a)) { on ->
                    Prefs.setAllowed(a, pkg, on)
                    NowBarListenerService.instance?.let { NotificationSource.rescan(it) }
                }
            }
            root.btn("Refresh list") { rebuild() }
        }

        // ---- limitations ----
        root.h("Limitations (Android 10 / One UI 2)")
        root.p("\u2022 Android 10 does not draw TYPE_APPLICATION_OVERLAY windows above the secure keyguard, so a true always-on overlay on the lock screen is impossible without root or replacing the lock screen (which this app refuses to do).")
        root.p("\u2022 Closest permitted alternative: a small showWhenLocked window at the bottom-centre, plus a lock-screen ongoing notification that always works. Tapping \"Open\" asks the system to unlock first.")
        root.p("\u2022 Call timer starts at off-hook (dialling for outgoing calls). Navigation text depends on what the navigation app puts in its notification. Sports scores are manual.")

        return ScrollView(a).apply { addView(root) }
    }
}
