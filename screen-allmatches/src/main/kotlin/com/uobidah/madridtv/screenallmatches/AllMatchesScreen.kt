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
import com.uobidah.madridtv.designkit.CardArt
import com.uobidah.madridtv.designkit.Gradients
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

    /** False until the host has bound once: before that the screen knows nothing, and "no days" would be a false claim. */
    private var bound = false

    /** How many listed days the schedule tab has built so far; it grows a day at a time as he scrolls. */
    private var scheduleShown = 0

    /**
     * When the days the screen is holding last arrived, so a failed read can say how old what he is looking at is.
     * The source's own stamp when it has one, otherwise the moment the read landed.
     */
    private var heldStamp: Long? = null

    /** What the last render drew, so a bind that would draw the same thing leaves the tree alone. */
    private var drawn: Drawn? = null

    /** True while a posted draw is waiting for the next frame, so a second bind in that frame replaces it. */
    private var drawPosted = false

    /**
     * What the drawn tree is made of: the days, the matches in their order, the tab, the layout, the filter and the
     * notice. Two binds with the same keys draw the same tree, so the tree stays - even when a live minute has moved,
     * because a minute is a value inside a card and not a reason to rebuild the list.
     */
    private var drawnKeys: List<String>? = null

    private fun keysOf(st: AmState): List<String> = buildList {
        add("tab:" + st.tab.name); add("layout:" + st.layout.name); add("today:" + st.today)
        add("fav:" + st.favouritesOnly); add("notice:" + (notice ?: "")); add("err:" + noticeIsError)
        add("slugs:" + favourites.sorted().joinToString(","))
        for (d in st.days) {
            add("day:" + d.date)
            for (c in d.cards) add("card:" + d.date + "/" + c.matchKey)
        }
    }

    /** The list, and the view inside it that should hold focus when the screen is shown. */
    private var list: ScrollView? = null
    private var landing: View? = null
    private data class Drawn(val state: AmState, val favourites: Set<String>, val notice: String?, val isError: Boolean, val minute: Long)

    init {
        // D6: this screen sets its own direction and never leaves it to a parent. Arabic first, so the reading
        // order is right to left on every host, including one that forgot to declare supportsRtl.
        layoutDirection = LAYOUT_DIRECTION_RTL
        background = AmTheme.pageGround(context)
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
                val stamp = result.sourceUpdatedMs ?: if (result.servedFromCache && result.ageMs > 0) clock() - result.ageMs else clock()
                heldStamp = stamp
                notice = if (result.servedFromCache) updateText(stamp) else null
                noticeIsError = false
            }
            is DataResult.Failure -> {
                val fb = result.fallback
                // A failed read never throws away the days already on screen. An empty screen is a claim that there are
                // no matches, and a read that failed cannot make that claim: what he was looking at stays, and the bar
                // says why it is old and how old it is. Nothing is drawn from a guess.
                days = fb?.value ?: state.days
                if (fb != null) heldStamp = fb.sourceUpdatedMs ?: if (fb.ageMs > 0) clock() - fb.ageMs else clock()
                val why = context.getString(reasonRes(result.reason))
                notice = if (days.isEmpty()) why else
                    listOfNotNull(why, context.getString(R.string.am_old_data), heldStamp?.let { updateText(it) }).joinToString(" - ")
                noticeIsError = true
            }
        }
        val next = AmController.reduce(state.copy(layout = layout), AmEvent.DaysChanged(days, today()))
        val first = !bound
        bound = true
        // One bind per change, not per call: the same days, favourites, notice and minute draw the same screen, so the
        // tree stays and only what can differ without a rebuild is refreshed in place.
        val same = !first && drawnKeys == keysOf(next)
        state = next
        if (same) {
            refreshCrests()
            // The tree is the same tree: the only thing that can have moved is a live minute, and that is set on the
            // card it belongs to rather than paid for with a teardown. If the tree does not match the rows, rebuild.
            if (refreshPills()) return
        }
        // One draw per frame, not one per bind. The host can hand the same read twice - a fresh read, then the crest
        // post-pass a few lines later - and two full rebuilds in a row is what he sees as the list emptying and the
        // count jumping before it settles. While the screen is attached the draw is posted, so a second bind inside the
        // same frame replaces the first instead of tearing the tree down; the draw reads the latest state when it runs.
        val keepScroll = !first && drawn?.state?.let { it.tab == next.tab && it.layout == next.layout } == true
        if (isAttachedToWindow) {
            if (!drawPosted) {
                drawPosted = true
                post {
                    drawPosted = false
                    render(keepScroll = keepScroll)
                }
            }
        } else render(keepScroll = keepScroll)
    }

    /**
     * Sets the minute and phase of every drawn card's pill from the rows the screen now holds, in place. False when the
     * drawn tree and the rows do not line up, which is the one case that needs a real rebuild.
     */
    private fun refreshPills(): Boolean {
        val rows = AmRows.rowsForTab(state, favourites, zone, clock()).associateBy { it.matchKey }
        var matched = true
        fun walk(v: View) {
            val t = v.tag as? String
            if (t != null && t.startsWith("card:")) {
                val row = rows[t.removePrefix("card:")]
                val centre = findTagged(v, "centre") as? android.view.ViewGroup
                if (row == null || centre == null) matched = false else renderers.pillInto(centre, row, state.today)
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(this)
        return matched
    }

    private fun findTagged(root: View, tagName: String): View? {
        var found: View? = null
        fun walk(v: View) {
            if (found == null && v.tag == tagName) found = v
            if (found == null && v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return found
    }

    /**
     * Puts every crest the host now has into its slot, in place. A crest that arrives after the schedule is on screen
     * never costs a rebuild: no view is added or removed, no scroll or focus is lost.
     */
    fun refreshCrests() {
        val source = crests ?: return
        var changed = false
        fun walk(v: View) {
            val t = v.tag as? String
            if (t != null && t.startsWith("crest:") && v is android.widget.ImageView) {
                val d = source.crest(t.removePrefix("crest:"))
                val want = if (d == null) View.GONE else View.VISIBLE
                if (v.drawable !== d) { v.setImageDrawable(d); changed = true }
                if (v.visibility != want) { v.visibility = want; changed = true }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(this)
        if (changed) requestLayout()
    }

    /** Handles Back. Returns false (and tells the listener) when the screen is already at its first level. */
    fun handleBack(): Boolean {
        val r = AmController.back(state)
        state = r.state
        if (r.consumed) { scheduleShown = 0; render(); return true }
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
    private fun render(keepScroll: Boolean = false) {
        // Nothing is drawn before the first bind: an empty state is not the same as a feed that has no days.
        if (!bound) return
        // The day is read when the screen is drawn, not only when the data was bound, so a screen that has been open past
        // midnight, or a clock the TV corrected, shows the right today and the right header date.
        val nowToday = today()
        if (state.today != nowToday) state = state.copy(today = nowToday)
        val keepY = if (keepScroll) (findViewWithTag<View>("scroll") as? ScrollView)?.scrollY ?: 0 else 0
        // A press on this screen is dropped by the window until something on it holds focus, and the tree is rebuilt
        // whenever the day, the filter or the layout changes: the card he was on is carried across the rebuild.
        val keepFocusKey = (findFocus()?.tag as? String)?.takeIf { it.startsWith("card:") }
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
            background = AmTheme.pageGround(context)
            addView(tabs(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(chips(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        root.addView(pinned, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val rows = AmRows.rowsForTab(state, favourites, zone, clock())
        var more: (() -> Boolean)? = null
        val body = when {
            rows.isEmpty() -> emptyView()
            state.tab == AmTab.SCHEDULE -> scheduleBody(rows, widthDp).also { more = it.second }.first
            else -> renderers.render(state.layout, rows, widthDp, state.today)
        }
        val scroll = KeepScroll(context).apply {
            tag = "scroll"
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            addView(body, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(root, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        drawn = Drawn(state, favourites, notice, noticeIsError, clock() / 60_000L)
        drawnKeys = keysOf(state)
        scroll.pendingY = keepY
        scroll.more = more
        // A television drops every press until a view on the screen holds focus, and a freshly drawn tree has none:
        // that is why the remote did nothing here. The list is the only place a press can usefully land, so the
        // landing goes on the card he was on, or on the first one, and the top bar gets an explicit way down into it.
        list = scroll
        landing = focusLanding(scroll, keepFocusKey)
        val back = findViewWithTag<View>("back")
        val target = landing
        if (back != null && target != null) {
            target.id = View.generateViewId()
            back.nextFocusDownId = target.id
        }
        land()
    }

    /** The card that should hold focus: the one that held it before a rebuild, else the first the list drew. */
    private fun focusLanding(scroll: ScrollView, key: String?): View? {
        val cards = ArrayList<View>()
        fun walk(v: View) {
            if ((v.tag as? String)?.startsWith("card:") == true && v.isFocusable) cards += v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(scroll)
        return cards.firstOrNull { it.tag == key } ?: cards.firstOrNull()
    }

    /** Puts focus on the landing view, once, and only when nothing on the screen holds it. */
    private fun land() {
        if (findFocus() != null) return
        landing?.requestFocus()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // The tree is drawn before the host attaches it, so the landing is taken here as well as at the end of a render.
        land()
    }

    // ---- header: title, the day it shows, the count, and the way back ----

    private fun header(): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(AmTheme.header)
        setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
        addView(AmTheme.fit(context, context.getString(R.string.am_title), if (narrow()) Type.BODY else Type.BODY_L, AmTheme.gold, bold = true).apply {
            tag = "title"
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(AmTheme.plainIndic(context, arabicDigits(subtitle()), Type.CAPTION, AmTheme.secondary).apply { tag = "subtitle" },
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
        return dayLabel(date)
    }

    /** A day as the header writes it: the weekday and day/month. */
    private fun dayLabel(date: String): String {
        val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
        val weekday = context.getString(WEEKDAYS[d.dayOfWeek.value - 1])
        return "$weekday ${d.dayOfMonth}/${d.monthValue}"
    }

    /**
     * The schedule: every listed day under its own day heading, built a day at a time. A television box cannot carry
     * a whole season as thousands of views, so the first days are built now and [KeepScroll] asks for the next day as he
     * nears the end of what exists. The count in the header is still the whole schedule's. The second value is the
     * loader: true when it added a day.
     */
    private fun scheduleBody(rows: List<AmRow>, widthDp: Int): Pair<View, () -> Boolean> {
        val groups = rows.groupBy { it.date }
        val dates = groups.keys.toList()
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; tag = "schedule" }
        fun addDay(i: Int) {
            val date = dates[i]
            box.addView(AmTheme.plainIndic(context, arabicDigits(dayLabel(date)), Type.LABEL, AmTheme.gold).apply {
                tag = "day:$date"
                setPadding(dp(context, 14), dp(context, 14), dp(context, 14), dp(context, 2))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            box.addView(renderers.render(state.layout, groups.getValue(date), widthDp, state.today, dated = true),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        var built = 0
        var rowsBuilt = 0
        val want = maxOf(scheduleShown, 1)
        while (built < dates.size && (built < want || rowsBuilt < FIRST_ROWS)) {
            addDay(built); rowsBuilt += groups.getValue(dates[built]).size; built++
        }
        scheduleShown = built
        return box to {
            if (scheduleShown < dates.size) { addDay(scheduleShown); scheduleShown++; true } else false
        }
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
                // A chip is the size of its own word. Stretched across the row they read as a segmented bar, which is a
                // different app from the one the references draw.
                line.addView(tabChip(c.label, c.chosen, c.tag, c.onClick),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, TAB_H_DP)).apply { marginEnd = dp(context, 6) })
            }
            addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(context, 2) })
        }
    }

    private fun tabs(): View = chipBlock(AmTab.values().map { tab ->
        Chip("tab:${tab.name}", context.getString(tabName(tab)), tab == state.tab) {
            if (state.tab != tab) { scheduleShown = 0; state = AmController.reduce(state, AmEvent.SelectTab(tab)); render() }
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
            setPadding(dp(context, 14), 0, dp(context, 14), 0)
            background = if (chosen) AmTheme.focusable(context, { AmTheme.solidFill(context, AmTheme.gold) },
                focused = { CardArt.fill(context, Gradients.goldFocus, Radius.CHIP, Palette.gold600) })
            else AmTheme.focusable(context, { AmTheme.cardBackground(context) },
                focused = { CardArt.fill(context, Gradients.cardFocused, Radius.CHIP, Palette.gold600) })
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

    /** A scroller that puts a remembered position back once it has been laid out, so a rebuild does not throw him to the top. */
    private class KeepScroll(ctx: Context) : ScrollView(ctx) {
        var pendingY = 0

        /** Asks the schedule for its next day; true when one was added. Null on every tab that builds everything at once. */
        var more: (() -> Boolean)? = null

        /** True while the next day is being added, so a layout pass cannot ask for it twice. */
        private var loading = false

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            if (pendingY > 0) { val y = pendingY; pendingY = 0; scrollTo(0, y) }
            loadWhileNear()
        }

        override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
            super.onScrollChanged(l, t, oldl, oldt)
            loadWhileNear()
        }

        /**
         * Adds days while the end of what is built is within a screen and a half of the bottom of the window.
         * Called straight from the scroll and layout callbacks rather than from a posted task: a view that is not
         * attached to a window holds its posted work until it attaches, so a posted load would never run in a harness
         * that lays the screen out by hand, and the test would then be proving something the box does not do.
         */
        private fun loadWhileNear() {
            val load = more ?: return
            if (loading) return
            val body = getChildAt(0) ?: return
            if (height <= 0 || body.height <= 0) return
            if (body.height - (scrollY + height) < height * 3 / 2) {
                loading = true
                try {
                    if (load()) requestLayout()
                } finally {
                    loading = false
                }
            }
        }
    }

    private companion object {
        const val TAB_H_DP = 40
        const val FIRST_ROWS = 24
        val WEEKDAYS = intArrayOf(
            R.string.am_wd_1, R.string.am_wd_2, R.string.am_wd_3, R.string.am_wd_4,
            R.string.am_wd_5, R.string.am_wd_6, R.string.am_wd_7
        )
    }
}
