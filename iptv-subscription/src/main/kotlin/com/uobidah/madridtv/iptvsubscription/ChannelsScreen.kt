package com.uobidah.madridtv.iptvsubscription

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.contracts.IptvChannel

/**
 * The channel browser: the channels of one saved source, searched by name and cut into pages, and a press on a row
 * hands that channel to the host, which plays it.
 *
 * The list keeps the playlist's own order, because a provider orders it the way its customers watch it, and the search
 * folds Arabic the way [ArabicKey] does, so "بي ان" finds "بي إن سبورت". Nothing here opens a socket: the host reads
 * the source and calls [bind], and the screen draws only what [ChannelIndex] hands it.
 *
 * A television has no text field, so the search box is a field filled by [TvKeyboard], the same way the subscription
 * screen is filled. Text is never cut: a long channel name shrinks to fit its one line instead of losing its tail.
 */
class ChannelsScreen internal constructor(context: Context) : FrameLayout(context) {

    /** BACK at the root of the screen. */
    var onClose: (() -> Unit)? = null
    /** A channel was chosen: the host plays it. */
    var onPlay: ((IptvChannel) -> Unit)? = null

    private var index = ChannelIndex(emptyList())
    private var filtered: List<IptvChannel> = emptyList()
    private var pageIndex = 0
    private var query = ""

    private val title = text(24f, Chrome.amber, bold = true).apply { text = Text.CHANNELS_TITLE }
    private val status = text(16f, Chrome.muted)
    private val searchBox = FieldBox(context, Text.SEARCH_FIELD, secret = false)
    private val rows = LinearLayout(context)
    private val footer = text(16f, Chrome.muted).apply { gravity = Gravity.CENTER }
    private val prev = Button(context, Text.PREV, primary = false)
    private val next = Button(context, Text.NEXT, primary = false)
    private val keyboard = TvKeyboard(context)

    init {
        layoutDirection = LAYOUT_DIRECTION_LOCALE
        setBackgroundColor(Chrome.bg)
        val pad = u(40f)
        setPadding(pad, u(24f), pad, u(16f))

        rows.orientation = LinearLayout.VERTICAL
        rows.layoutDirection = LAYOUT_DIRECTION_LOCALE
        keyboard.visibility = View.GONE

        prev.setOnClickListener { turn(-1) }
        next.setOnClickListener { turn(1) }
        searchBox.onActivate = { openKeyboard() }
        searchBox.onSubmit = { q -> hideKeyboard(); apply(q); focusFirstRow() }
        keyboard.onKey = { action -> onKey(action) }

        val nav = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            addView(next, LinearLayout.LayoutParams(0, u(48f), 1f))
            addView(footer, LinearLayout.LayoutParams(0, -2, 2f))
            addView(prev, LinearLayout.LayoutParams(0, u(48f), 1f))
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_LOCALE
            addView(title, LinearLayout.LayoutParams(-1, -2))
            addView(status, LinearLayout.LayoutParams(-1, -2))
            addView(searchBox, LinearLayout.LayoutParams(-1, u(76f)).apply { topMargin = u(10f) })
            addView(rows, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = u(10f) })
            addView(nav, LinearLayout.LayoutParams(-1, -2).apply { topMargin = u(8f) })
            addView(keyboard, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = u(10f) })
        }
        addView(column, LayoutParams(-1, -1))
        render()
    }

    /** The source's channels, as the host read them. [startQuery] is the channel a match page named, so the list opens
     *  on the channels that carry that match instead of on the whole playlist. */
    fun bind(channels: List<IptvChannel>, sourceLabel: String = "", startQuery: String = "") {
        index = ChannelIndex(channels)
        title.text = if (sourceLabel.isBlank()) Text.CHANNELS_TITLE else Text.CHANNELS_TITLE + " · " + sourceLabel
        status.text = when {
            channels.isEmpty() -> Text.NO_CHANNELS
            else -> Text.channelsReady(channels.size, index.groups.size)
        }
        apply(startQuery)
    }

    /**
     * Binds the list to a match's own channel names and answers with the channel that carries it, or null when his
     * playlist carries none of them. Either way the list stays on screen filtered by that name, so a miss is a search
     * he can widen with the keyboard instead of a dead end.
     */
    fun bindForMatch(channels: List<IptvChannel>, sourceLabel: String, names: List<String>): IptvChannel? {
        index = ChannelIndex(channels)
        title.text = if (sourceLabel.isBlank()) Text.CHANNELS_TITLE else Text.CHANNELS_TITLE + " · " + sourceLabel
        val keys = names.map { ArabicKey.of(it) }.filter { it.isNotEmpty() }
        val hit = channels.firstOrNull { c ->
            val n = ArabicKey.of(c.name)
            keys.any { k -> n.contains(k) || k.contains(n) }
        }
        if (hit == null) {
            status.text = names.firstOrNull()?.let { Text.CHANNEL_NOT_IN_SUBSCRIPTION + " · " + it }
                ?: Text.CHANNEL_NOT_IN_SUBSCRIPTION
            apply(names.firstOrNull() ?: "")
        } else {
            status.text = Text.channelsReady(channels.size, index.groups.size)
            apply(hit.name)
        }
        return hit
    }

    /** The source could not be read: one sentence that says so, and the screen stays usable. */
    fun bindFailed(line: String) {
        index = ChannelIndex(emptyList())
        filtered = emptyList()
        pageIndex = 0
        rows.removeAllViews()
        footer.text = ""
        prev.visibility = View.INVISIBLE
        next.visibility = View.INVISIBLE
        status.text = line
    }

    /** The host is reading the source: said in words, never left as an empty list that reads as "no channels". */
    fun loading() {
        rows.removeAllViews()
        footer.text = ""
        status.text = Text.CHANNELS_LOADING
    }

    /** The channel on screen, for the host and for tests. */
    internal fun shownChannels(): List<IptvChannel> = filtered

    /** The rows as text, so a test can read the list the way the viewer does. */
    internal fun rowsForTest(): List<String> {
        val out = ArrayList<String>()
        for (i in 0 until rows.childCount) {
            val v = rows.getChildAt(i)
            if (v is ChannelRow) out += v.label()
        }
        return out
    }

    internal fun footerForTest(): String = footer.text?.toString() ?: ""

    internal fun searchForTest(): FieldBox = searchBox

    internal fun pressForTest(action: Key.Action) = keyboard.press(action)

    internal fun openSearchForTest() = openKeyboard()

    fun keyboardVisible(): Boolean = keyboard.visibility == View.VISIBLE

    fun hideKeyboard() { keyboard.visibility = View.GONE }

    /** BACK: the keyboard first, then the screen. True when the press was used here. */
    fun handleBack(): Boolean {
        if (keyboard.visibility == View.VISIBLE) { hideKeyboard(); return true }
        val f = onClose ?: return false
        f()
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            handleBack()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun openKeyboard() {
        keyboard.visibility = View.VISIBLE
        keyboard.focusFirstLetter()
    }

    private fun onKey(action: Key.Action) {
        when (action) {
            is Key.Action.Char -> { query += action.text; liveFilter() }
            Key.Action.Space -> { query += " "; liveFilter() }
            Key.Action.Backspace -> { if (query.isNotEmpty()) query = query.dropLast(1); liveFilter() }
            Key.Action.Clear -> { query = ""; liveFilter() }
            Key.Action.Done -> { hideKeyboard(); apply(query); focusFirstRow() }
            else -> Unit
        }
    }

    /** Filters as he types, so the list answers the keyboard instead of waiting for Done. Focus stays on the keyboard. */
    private fun liveFilter() {
        searchBox.setValue(query)
        filtered = index.filter(null, query)
        pageIndex = 0
        render()
    }

    private fun apply(q: String) {
        query = q
        searchBox.setValue(q)
        filtered = index.filter(null, q)
        pageIndex = 0
        render()
    }

    private fun turn(delta: Int) {
        pageIndex += delta
        render()
    }

    private fun focusFirstRow() {
        (rows.getChildAt(0))?.requestFocus()
    }

    /** One page of the filtered list. Every branch says something: an empty source, an empty search, and a real page. */
    private fun render() {
        rows.removeAllViews()
        val page = index.page(filtered, pageIndex)
        pageIndex = page.index
        if (page.items.isEmpty()) {
            val line = if (index.total == 0) Text.NO_CHANNELS else Text.NO_MATCH
            rows.addView(
                text(18f, Chrome.muted).apply { text = line },
                LinearLayout.LayoutParams(-1, u(40f))
            )
        }
        for (c in page.items) {
            val row = ChannelRow(context, c.name, c.group ?: "")
            row.setOnClickListener { onPlay?.invoke(c) }
            rows.addView(row, LinearLayout.LayoutParams(-1, u(46f)).apply { topMargin = u(4f) })
        }
        footer.text = if (page.of == 0) "" else Text.pageRange(page.firstShown, page.lastShown, page.of)
        prev.visibility = if (page.hasPrev) View.VISIBLE else View.INVISIBLE
        next.visibility = if (page.hasNext) View.VISIBLE else View.INVISIBLE
    }

    private fun text(sizeSp: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        textSize = IptvUnits.sp(resources, sizeSp)
        setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        layoutDirection = LAYOUT_DIRECTION_LOCALE
    }

    private fun u(v: Float): Int = IptvUnits.px(resources, v)

    companion object {
        /** The one way in from outside this module: the screen's constructor stays internal. */
        fun create(context: Context): ChannelsScreen = ChannelsScreen(context)
    }
}

/** One channel: its name, and the group the provider filed it under. Focus is the only state that matters. */
internal class ChannelRow(context: Context, private val name: String, group: String) : FrameLayout(context) {

    private val nameView = TextView(context).apply {
        text = name
        setTextColor(Chrome.text)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        layoutDirection = LAYOUT_DIRECTION_LOCALE
        fitOneLine(12f, 16f)
    }
    private val groupView = TextView(context).apply {
        text = group
        setTextColor(Chrome.muted)
        gravity = Gravity.CENTER_VERTICAL or Gravity.END
        layoutDirection = LAYOUT_DIRECTION_LOCALE
        fitOneLine(10f, 14f)
    }

    init {
        isFocusable = true
        isClickable = true
        background = GradientDrawable().apply {
            setColor(Chrome.field)
            cornerRadius = 12f * resources.displayMetrics.density
            setStroke((1f * resources.displayMetrics.density).toInt(), Chrome.stroke)
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            setPadding(u(16f), 0, u(16f), 0)
            addView(nameView, LinearLayout.LayoutParams(0, -1, 1f))
            if (group.isNotBlank()) addView(groupView, LinearLayout.LayoutParams(-2, -1).apply { marginStart = u(12f) })
        }
        addView(row, LayoutParams(-1, -1))
        setOnFocusChangeListener { _, has ->
            (background as GradientDrawable).setStroke(
                ((if (has) 2.5f else 1f) * resources.displayMetrics.density).toInt(),
                if (has) Chrome.amber else Chrome.stroke
            )
        }
    }

    fun label(): String = name

    private fun u(v: Float): Int = IptvUnits.px(resources, v)

    /** One line that shrinks to fit instead of ending in a row of dots: the name is the whole point of the row. */
    private fun TextView.fitOneLine(minSp: Float, maxSp: Float) {
        maxLines = 1
        isSingleLine = true
        setAutoSizeTextTypeUniformWithConfiguration(
            IptvUnits.sp(resources, minSp).toInt().coerceAtLeast(8),
            IptvUnits.sp(resources, maxSp).toInt().coerceAtLeast(9),
            1,
            TypedValue.COMPLEX_UNIT_SP
        )
    }
}
