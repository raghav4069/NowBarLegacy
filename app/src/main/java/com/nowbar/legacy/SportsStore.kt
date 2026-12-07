package com.nowbar.legacy

import android.content.Context

/** Manually configured teams and scores. There is no live data feed; the user updates the score. */
object SportsStore {
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("sports", Context.MODE_PRIVATE)

    fun on(c: Context) = sp(c).getBoolean("on", false)
    fun setOn(c: Context, v: Boolean) { sp(c).edit().putBoolean("on", v).apply(); publish(c) }
    fun teamA(c: Context) = sp(c).getString("a", "") ?: ""
    fun teamB(c: Context) = sp(c).getString("b", "") ?: ""
    fun status(c: Context) = sp(c).getString("status", "") ?: ""
    fun score(c: Context, side: Int) = sp(c).getInt(if (side == 0) "sa" else "sb", 0)

    fun save(c: Context, a: String, b: String, status: String) {
        sp(c).edit().putString("a", a.trim()).putString("b", b.trim()).putString("status", status.trim()).apply()
        publish(c)
    }

    fun bump(c: Context, side: Int, delta: Int) {
        val k = if (side == 0) "sa" else "sb"
        sp(c).edit().putInt(k, maxOf(0, score(c, side) + delta)).apply()
        publish(c)
    }

    fun resetScore(c: Context) { sp(c).edit().putInt("sa", 0).putInt("sb", 0).apply(); publish(c) }

    fun publish(c: Context) {
        val app = c.applicationContext
        val a = teamA(app).ifBlank { "Home" }
        val b = teamB(app).ifBlank { "Away" }
        if (!on(app)) { NowBarState.remove("sports"); return }
        NowBarState.put(Item("sports", Kind.SPORTS, "$a ${score(app, 0)} \u2013 ${score(app, 1)} $b", status(app),
            actions = listOf(
                Action("${a.take(8)} +1") { bump(app, 0, 1) },
                Action("${b.take(8)} +1") { bump(app, 1, 1) })))
    }
}
