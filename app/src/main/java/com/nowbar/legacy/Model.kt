package com.nowbar.legacy

import android.app.PendingIntent
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList

/** Declaration order = display priority (first = most important). */
enum class Kind(val label: String, val glyph: String) {
    CALL("Call", "\u260E"),
    NAV("Navigation", "\u27A4"),
    MUSIC("Music", "\u266A"),
    TIMER("Timer", "\u23F1"),
    SPORTS("Sports", "\u26BD"),
    CHARGING("Charging", "\u26A1"),
    OTHER("Activity", "\u25CF")
}

class Action(val label: String, val run: () -> Unit)

data class Item(
    val key: String,
    val kind: Kind,
    val title: String,
    val subtitle: String = "",
    /** SystemClock.elapsedRealtime() base for a Chronometer, or null for none. */
    val chronoBase: Long? = null,
    val chronoDown: Boolean = false,
    /** 0..100, or -1 for none. */
    val progress: Int = -1,
    val actions: List<Action> = emptyList(),
    val open: PendingIntent? = null,
    /** True when the content was read from another app's notification. */
    val fromOtherApp: Boolean = false,
    val appLabel: String = ""
)

object NowBarState {
    private val items = LinkedHashMap<String, Item>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    fun put(item: Item) {
        val changed = synchronized(items) {
            val old = items.put(item.key, item)
            old == null || !sameContent(old, item)
        }
        if (changed) poke()
    }

    fun remove(key: String) {
        val had = synchronized(items) { items.remove(key) != null }
        if (had) poke()
    }

    fun clear() {
        val had = synchronized(items) { val h = items.isNotEmpty(); items.clear(); h }
        if (had) poke()
    }

    fun poke() { main.post { listeners.forEach { it() } } }
    fun addListener(l: () -> Unit) { if (!listeners.contains(l)) listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    private fun sameContent(a: Item, b: Item) =
        a.kind == b.kind && a.title == b.title && a.subtitle == b.subtitle &&
            a.chronoBase == b.chronoBase && a.chronoDown == b.chronoDown &&
            a.progress == b.progress && a.appLabel == b.appLabel &&
            a.actions.map { it.label } == b.actions.map { it.label }

    /** Items the user has enabled, sorted by priority, with privacy rules applied. Single choke point for all UI. */
    fun visible(c: Context): List<Item> {
        val show = Prefs.showContents(c)
        val raw = synchronized(items) { items.values.toList() }
        return raw
            .filter { Prefs.kindOn(c, it.kind) }
            .sortedWith(compareBy({ it.kind.ordinal }, { it.key }))
            .map {
                if (it.fromOtherApp && !show)
                    it.copy(title = it.appLabel.ifEmpty { "Ongoing activity" }, subtitle = "", actions = emptyList())
                else it
            }
    }
}

object Prefs {
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("nowbar", Context.MODE_PRIVATE)

    fun enabled(c: Context) = sp(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    fun pill(c: Context) = sp(c).getBoolean("pill", true)
    fun setPill(c: Context, v: Boolean) = sp(c).edit().putBoolean("pill", v).apply()

    /** Whether text read from other apps' notifications may be shown on the lock screen. Default: no. */
    fun showContents(c: Context) = sp(c).getBoolean("contents", false)
    fun setShowContents(c: Context, v: Boolean) { sp(c).edit().putBoolean("contents", v).apply(); NowBarState.poke() }

    fun bottomDp(c: Context) = sp(c).getInt("bottom", 36)
    fun setBottomDp(c: Context, v: Int) = sp(c).edit().putInt("bottom", v).apply()

    fun kindOn(c: Context, k: Kind) = sp(c).getBoolean("kind_" + k.name, true)
    fun setKindOn(c: Context, k: Kind, v: Boolean) { sp(c).edit().putBoolean("kind_" + k.name, v).apply(); NowBarState.poke() }

    fun allowed(c: Context): Set<String> = (sp(c).getStringSet("allowed", emptySet()) ?: emptySet()).toSet()
    fun setAllowed(c: Context, pkg: String, on: Boolean) {
        val s = allowed(c).toMutableSet()
        if (on) s.add(pkg) else s.remove(pkg)
        sp(c).edit().putStringSet("allowed", s).apply()
    }
}
