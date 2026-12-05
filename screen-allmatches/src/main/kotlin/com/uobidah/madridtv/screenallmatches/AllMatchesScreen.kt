package com.uobidah.madridtv.screenallmatches

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.designkit.IconSize
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.screenallmatches.AmTheme.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * All matches: one day per tab, the whole schedule, three directions of the same rows.
 *
 * The host gives data and gets three decisions back: open a match, toggle a favourite, the chosen direction.
 * Nothing here reads a source, caches, or knows the name of a feed. Handover to the details screen is the
 * match key plus the card that came with the data.
 */
class AllMatchesScreen @JvmOverloads constructor(
    context: Context,
    private val zone: ZoneId,
    private val clock: () -> Long,
    private val crests: AmCrests? = null,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    interface Listener {
        fun onOpenMatch(matchKey: String, card: MatchCard)
        fun onToggleFavourite(slug: String)
        fun onLayoutChosen(layout: AmLayout)
        fun onExit()
    }

    private val renderers = AmRenderers(context, object : AmPieces.Host {
        override fun open(matchKey: String) {
            val card = state.days.asSequence().flatMap { it.cards.asSequence() }.firstOrNull { it.matchKey == matchKey }
            if (card != null) listener?.onOpenMatch(matchKey, card)
        }

        override fun toggleFavourite(slug: String) { listener?.onToggleFavourite(slug) }
    }, crests)

    private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    var listener: Listener? = null

    private var state = AmState()
    private var favourites: Set<String> = emptySet()
    private var notice: String? = null
    private var noticeIsError = false
    private var lastWidthDp = -1

    init {
        // D6: this screen sets its own direction and never leaves it to a parent. Arabic first, so the reading
        // order is right to left on every host, including one that forgot to declare supportsRtl.
        layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundColor(AmTheme.bg)
        isFocusable = false
    }

    /** The current state, for tests and for a host that wants to persist the chosen day and direction. */
    val currentState: AmState get() = state

    fun bind(result: DataResult<List<MatchDay>>, favouriteSlugs: Set<String>, layout: AmLayout = state.layout) {
        favourites = favouriteSlugs
        val days: List<MatchDay>
        when (result) {
            is DataResult.Ok -> {
                days = result.value
                val stamp = result.sourceUpdatedMs ?: if (result.servedFromCache && result.ageMs > 0) clock() - result.ageMs else null
                notice = if (result.servedFromCache && stamp != null) updateText(stamp) else null
                noticeIsError = false
            }
            is DataResult.Failure -> {
                val fb = result.fallback
                days = fb?.value ?: emptyList()
                val why = context.getString(reasonRes(result.reason))
                val stamp = fb?.let { it.sourceUpdatedMs ?: if (it.ageMs > 0) clock() - it.ageMs else null }
                notice = if (fb != null) listOfNotNull(why, context.getString(R.string.am_old_data), stamp?.let { updateText(it) }).joinToString(" - ") else why
                noticeIsError = true
            }
        }
        state = AmController.reduce(state.copy(layout = layout), AmEvent.DaysChanged(days, today()))
        render()
    }

    /** Handles Back. Returns false (and tells the listener) when the screen is already at its first level. */
    fun handleBack(): Boolean {
        val r = AmController.back(state)
        state = r.state
        if (r.consumed) { render(); return true }
        listener?.onExit()
        return false
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) return handleBack()
        if (event.keyCode == KeyEvent.KEYCODE_BACK) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val wDp = widthDp()
        if (wDp != lastWidthDp) { lastWidthDp = wDp; post { render() } }
    }

    private fun widthDp(): Int =
        if (width > 0) (width / resources.displayMetrics.density).toInt() else resources.configuration.screenWidthDp

    private fun narrow(): Boolean = widthDp() < 600

    private fun today(): String = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate().toString()

    private fun updateText(ms: Long): String =
        context.getString(R.string.am_last_update, timeFmt.format(Instant.ofEpochMilli(ms).atZone(zone)))

    private fun reasonRes(r: FailureReason): Int = when (r) {
        FailureReason.OFFLINE -> R.string.am_err_offline
        FailureReason.NOT_FOUND -> R.string.am_err_not_found
        FailureReason.HTTP_ERROR -> R.string.am_err_http
        FailureReason.RATE_LIMITED -> R.string.am_err_rate
        FailureReason.PARSE_ERROR -> R.string.am_err_parse
        FailureReason.STALE_CACHE -> R.string.am_err_stale
        FailureReason.NO_DATA -> R.string.am_err_no_data
    }

    /**
     * The title, the notice, the day tabs and the direction chips are fixed; only the matches scroll under them.
     * Pinning is structural: the bar is a sibling above the list, not a translated child of it, so nothing can
     * paint over it and its position does not depend on scroll events.
     */
    private fun render() {
        removeAllViews()
        val widthDp = widthDp()
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(header(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        notice?.let {
            root.addView(noticeBar(it), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val pinned = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            tag = "pinned"
            setBackgroundColor(AmTheme.bg)
            addView(tabs(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(chips(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        root.addView(pinned, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val rows = AmRows.rowsForTab(state, favourites, zone, clock())
        val body = if (rows.isEmpty()) emptyView() else renderers.render(state.layout, rows, widthDp, state.today)
        val scroll = ScrollView(context).apply {
            tag = "scroll"
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            addView(body, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(root, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    // ---- header: title, the day it shows, the count, and the way back ----

    private fun header(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(AmTheme.header)
        setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
        addView(AmTheme.fit(context, context.getString(R.string.am_title), if (narrow()) Type.BODY else Type.BODY_L, AmTheme.text, bold = true).apply {
            tag = "title"
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(AmTheme.fit(context, subtitle(), Type.CAPTION, AmTheme.secondary).apply { tag = "subtitle" },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(context, 12) })
        addView(AmTheme.fit(context, AmCount.text(context, count()), Type.CAPTION, AmTheme.gold, bold = true).apply {
            tag = "count"
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(context, 12) })
        addView(backChip(), LinearLayout.LayoutParams(dp(context, 44), dp(context, 44)).apply { marginStart = dp(context, 10) })
    }

    private fun count(): Int = AmRows.rowsForTab(state, favourites, zone, clock()).size

    /** The day the tab shows, with its weekday; the whole schedule says so instead. */
    private fun subtitle(): String {
        val date = AmController.dateFor(state.tab, state.today) ?: return context.getString(R.string.am_subtitle_schedule)
        val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
        val weekday = context.getString(WEEKDAYS[d.dayOfWeek.value - 1])
        return "$weekday ${d.dayOfMonth}/${d.monthValue}"
    }

    private fun backChip(): View = AmTheme.icon(context, Icons.Icon.CHEVRON, AmTheme.text, IconSize.MD, mirror = true).apply {
        tag = "back"
        contentDescription = context.getString(R.string.am_back)
        val pad = dp(context, 10)
        setPadding(pad, pad, pad, pad)
        isFocusable = true
        isClickable = true
        background = AmTheme.focusable(context, { AmTheme.cardBackground(context) })
        setOnClickListener { handleBack() }
    }

    // ---- the day tabs and the direction chips, pinned ----

    /** One control in the pinned bar. */
    private class Chip(val tag: String, val label: String, val chosen: Boolean, val onClick: () -> Unit)

    /**
     * The controls of the pinned bar, wrapped onto as many lines as the width needs: five tabs and four chips in one
     * line on a TV, three and two on a phone, so a label is never squeezed into an ellipsis.
     */
    private fun chipBlock(chips: List<Chip>, perRow: Int): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4))
        for (chunk in chips.chunked(perRow)) {
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            for (c in chunk) {
                line.addView(tabChip(c.label, c.chosen, c.tag, c.onClick),
                    LinearLayout.LayoutParams(0, dp(context, TAB_H_DP), 1f).apply { marginEnd = dp(context, 6) })
            }
            addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(context, 2) })
        }
    }

    private fun tabs(): View = chipBlock(AmTab.values().map { tab ->
        Chip("tab:${tab.name}", context.getString(tabName(tab)), tab == state.tab) {
            if (state.tab != tab) { state = AmController.reduce(state, AmEvent.SelectTab(tab)); render() }
        }
    }, if (narrow()) 3 else 5)

    private fun chips(): View {
        val list = AmLayout.values().map { layout ->
            Chip("dir:${layout.name}", context.getString(dirName(layout)), layout == state.layout) {
                if (state.layout != layout) {
                    state = AmController.reduce(state, AmEvent.SetLayout(layout))
                    render()
                    listener?.onLayoutChosen(layout)
                }
            }
        } + Chip("fav", context.getString(R.string.am_fav_filter), state.favouritesOnly) {
            state = AmController.reduce(state, AmEvent.ToggleFavouritesOnly)
            render()
        }
        return chipBlock(list, if (narrow()) 2 else 4)
    }

    /** One chip: a fixed height, a whole-word cut at the worst, gold when it is the chosen one. */
    private fun tabChip(text: String, chosen: Boolean, tag: String, onClick: () -> Unit): View =
        AmTheme.fit(context, text, if (narrow()) Type.CAPTION else Type.LABEL,
            if (chosen) AmTheme.onGold else AmTheme.text, bold = true).apply {
            this.tag = tag
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            setPadding(dp(context, 6), 0, dp(context, 6), 0)
            background = if (chosen) AmTheme.focusable(context, { AmTheme.solidFill(context, AmTheme.gold) })
            else AmTheme.focusable(context, { AmTheme.cardBackground(context) })
            setOnClickListener { onClick() }
        }

    private fun tabName(t: AmTab): Int = when (t) {
        AmTab.TODAY -> R.string.am_tab_today
        AmTab.TOMORROW -> R.string.am_tab_tomorrow
        AmTab.YESTERDAY -> R.string.am_tab_yesterday
        AmTab.TWO_DAYS_AGO -> R.string.am_tab_two_days_ago
        AmTab.SCHEDULE -> R.string.am_tab_schedule
    }

    private fun dirName(l: AmLayout): Int = when (l) {
        AmLayout.GRID -> R.string.am_dir_grid
        AmLayout.LIST -> R.string.am_dir_list
        AmLayout.COMPACT -> R.string.am_dir_compact
    }

    private fun noticeBar(text: String): View =
        AmTheme.fit(context, text, Type.CAPTION, AmTheme.text, bold = true).apply {
            tag = "notice"
            setBackgroundColor(if (noticeIsError) AmTheme.failBar else Palette.card)
            setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 8))
        }

    private fun emptyView(): View = AmTheme.fit(context, context.getString(
        when {
            state.days.isEmpty() -> R.string.am_no_days
            state.favouritesOnly -> R.string.am_empty_fav
            else -> R.string.am_empty_day
        }
    ), Type.LABEL, AmTheme.muted).apply {
        tag = "empty"
        gravity = Gravity.CENTER
        setPadding(dp(context, 20), dp(context, 40), dp(context, 20), dp(context, 40))
    }

    private companion object {
        const val TAB_H_DP = 40
        val WEEKDAYS = intArrayOf(
            R.string.am_wd_1, R.string.am_wd_2, R.string.am_wd_3, R.string.am_wd_4,
            R.string.am_wd_5, R.string.am_wd_6, R.string.am_wd_7
        )
    }
}
