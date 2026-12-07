package com.nowbar.legacy

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/** The pill (collapsed) and its expanded card. Pure framework views; no layouts or libraries. */
class NowBarView(context: Context, private val onOpen: (Item) -> Unit) : FrameLayout(context) {
    private var items: List<Item> = emptyList()
    private var index = 0
    var expanded = false
        private set

    private val gray = 0xFFB4B4B4.toInt()
    private val bg = GradientDrawable().apply { setColor(0xE8000000.toInt()) }   // translucent black
    private val card = LinearLayout(context)

    init {
        clipChildren = false
        clipToPadding = false
        setPadding(dp(14), dp(10), dp(14), dp(20))      // room for the shadow
        card.orientation = LinearLayout.VERTICAL
        card.background = bg
        card.elevation = dp(8).toFloat()
        addView(card, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    fun bind(newItems: List<Item>) {
        val key = items.getOrNull(index)?.key
        items = newItems
        val i = newItems.indexOfFirst { it.key == key }
        index = if (i >= 0) i else 0
        render()
    }

    fun collapse() { if (expanded) { expanded = false; render() } }

    private fun render() {
        TransitionManager.beginDelayedTransition(this, AutoTransition().setDuration(220))
        card.removeAllViews()
        val item = items.getOrNull(index) ?: return
        bg.cornerRadius = dp(if (expanded) 28 else 22).toFloat()
        if (expanded) buildExpanded(item) else buildCollapsed(item)
    }

    private fun buildCollapsed(item: Item) {
        card.setPadding(dp(14), dp(10), dp(14), dp(10))
        card.minimumWidth = dp(140)
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(tv(item.kind.glyph, 15f, Color.WHITE, false).apply { setPadding(0, 0, dp(8), 0) })
        row.addView(tv(item.title, 14f, Color.WHITE, true).apply {
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(170)
        })
        if (item.chronoBase != null) row.addView(chrono(item, 14f).apply { setPadding(dp(10), 0, 0, 0) })
        if (items.size > 1) row.addView(tv("+${items.size - 1}", 12f, gray, false).apply { setPadding(dp(10), 0, 0, 0) })
        card.addView(row)
        card.setOnClickListener { expanded = true; render() }
    }

    private fun buildExpanded(item: Item) {
        card.setOnClickListener(null); card.isClickable = false
        card.setPadding(dp(16), dp(14), dp(16), dp(16))
        card.minimumWidth = dp(300)

        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(tv("${item.kind.glyph}  ${item.kind.label}", 12f, gray, false))
        header.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        if (items.size > 1) {
            header.addView(chip("\u2039") { index = (index - 1 + items.size) % items.size; render() })
            header.addView(tv(" ${index + 1}/${items.size} ", 12f, gray, false))
            header.addView(chip("\u203A") { index = (index + 1) % items.size; render() })
        }
        if (item.open != null) header.addView(chip("Open") { onOpen(item) }, margin(6))
        header.addView(chip("\u25BE") { expanded = false; render() }, margin(6))
        card.addView(header)

        card.addView(tv(item.title, 18f, Color.WHITE, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(10), 0, 0) })
        if (item.subtitle.isNotBlank()) card.addView(tv(item.subtitle, 14f, gray, false).apply { maxLines = 3; ellipsize = TextUtils.TruncateAt.END })
        if (item.chronoBase != null) card.addView(chrono(item, 30f).apply { setPadding(0, dp(6), 0, 0) })
        if (item.progress in 0..100) {
            val pb = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100; progress = item.progress
                progressTintList = ColorStateList.valueOf(Color.WHITE)
                progressBackgroundTintList = ColorStateList.valueOf(0x33FFFFFF)
            }
            card.addView(pb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)).apply { topMargin = dp(10) })
        }
        if (item.actions.isNotEmpty()) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            item.actions.forEach { a ->
                row.addView(chip(a.label) { a.run() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
            }
            card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        }
    }

    private fun margin(startDp: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(startDp) }

    private fun tv(text: String, sp: Float, color: Int, bold: Boolean) = TextView(context).apply {
        this.text = text; textSize = sp; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun chip(label: String, onClick: () -> Unit) = TextView(context).apply {
        text = label; textSize = 13f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        setPadding(dp(12), dp(7), dp(12), dp(7))
        background = GradientDrawable().apply { setColor(0x33FFFFFF); cornerRadius = dp(16).toFloat() }
        setOnClickListener { onClick() }
    }

    private fun chrono(item: Item, sp: Float) = Chronometer(context).apply {
        base = item.chronoBase ?: 0L
        isCountDown = item.chronoDown
        setTextColor(Color.WHITE); textSize = sp
        start()                    // ticks only while attached/visible, so it costs nothing when the screen is off
    }
}
