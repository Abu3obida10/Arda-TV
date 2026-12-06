package com.uobidah.madridtv.screensearch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.designkit.CardArt
import com.uobidah.madridtv.designkit.Digits
import com.uobidah.madridtv.designkit.Gradients
import com.uobidah.madridtv.designkit.IconArt
import com.uobidah.madridtv.designkit.IconSize
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Stage
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The search screen: one place to find a match, a channel, an app or a setting, driven by the remote.
 *
 * It is not a text field with a keyboard behind it. He browses: five category tabs, a row of chips with his clubs and
 * the busiest channel, and a list of answers that the panel beside it explains as he moves down it. Typing is a second
 * step he asks for, and the keyboard it opens is a grid of Arabic letters that four arrow keys walk.
 *
 * The screen owns no data. The host reads the fixtures, the channel schedule, the installed apps and the settings rows
 * and hands them in with [bind]; a press comes back out as a [Listener] call, never as a screen opened from here.
 */
class SearchScreen @JvmOverloads constructor(
    context: Context,
    private val listener: Listener,
    initialQuery: String = "",
    private val memory: SearchMemory? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val art: SearchArt? = null,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    interface Listener {
        fun onOpenMatch(card: MatchCard)
        fun onOpenApp(app: SearchApp)
        fun onOpenSetting(key: String)
        fun onExit()
    }

    private val d = resources.displayMetrics.density
    private fun px(v: Float): Int = (v * d + 0.5f).toInt()

    private var data = SearchData()
    private var state = SearchState(query = initialQuery)
    private var surfaceW = Stage.W_DP.toInt()
    private var lastBuiltWidth = -1

    private val column: LinearLayout
    private val header: LinearLayout
    private val barRow: LinearLayout
    private val chipsRow: LinearLayout
    private val body: FrameLayout
    private val panes: LinearLayout
    private val resultsColumn: LinearLayout
    private val resultsHead: LinearLayout
    private val resultsList: LinearLayout
    private val scroll: ScrollView
    private val panel: FrameLayout
    private val statePanel: LinearLayout
    private val footer: LinearLayout

    private val barViews = ArrayList<View>()
    private val chipViews = ArrayList<View>()
    private val resultViews = ArrayList<View>()
    private val keyViews = ArrayList<ArrayList<View>>()

    private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    init {
        // This screen sets its own direction and never leaves it to a parent: Arabic, right to left, everywhere.
        layoutDirection = LAYOUT_DIRECTION_RTL
        background = Backdrop.of(context)
        isFocusable = true

        column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            setPadding(px(30f), px(14f), px(30f), px(14f))
        }
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        header = row()
        barRow = row()
        chipsRow = row()

        body = FrameLayout(context).apply { layoutDirection = LAYOUT_DIRECTION_RTL }
        panes = row().apply { gravity = Gravity.TOP }
        resultsColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        resultsHead = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        resultsList = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            tag = "list"
        }
        scroll = ScrollView(context).apply {
            layoutDirection = LAYOUT_DIRECTION_RTL
            isVerticalScrollBarEnabled = false
            tag = "scroll"
        }
        scroll.addView(resultsList, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        panel = FrameLayout(context).apply { layoutDirection = LAYOUT_DIRECTION_RTL }
        statePanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER
        }
        footer = row()

        build()
    }

    // --------------------------------------------------------------------------------------------- host contract

    /** What the host hands in when its read lands. The list is rebuilt around whatever he was already looking at. */
    fun bind(newData: SearchData) {
        data = newData
        state = SearchController.bind(state, data, clock())
        render()
    }

    /** Drawn before the first read lands, so the screen is never an empty frame while the feeds are on their way. */
    fun loading() {
        state = state.copy(loading = true)
        render()
    }

    /**
     * Puts the D-pad focus where the state says it belongs. The host calls this when the screen takes the window, and the
     * harness calls it after it has made the tree focusable.
     */
    fun takeFocus() = syncFocus()

    /** The state, for the host and for the tests. */
    val currentState: SearchState get() = state

    /**
     * One step back: the keyboard closes, then a channel filter, then the query, and only then the screen. Returns false
     * when it is time for the host to leave.
     */
    fun handleBack(): Boolean {
        val step = SearchController.back(state, data, clock()) ?: run {
            listener.onExit()
            return false
        }
        state = step.state
        render()
        return true
    }

    // --------------------------------------------------------------------------------------------- keys

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) {
            return if (event.keyCode in HANDLED) true else super.dispatchKeyEvent(event)
        }
        val now = clock()
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> state = SearchController.move(state, 0, -1).also { render() }
            KeyEvent.KEYCODE_DPAD_DOWN -> state = SearchController.move(state, 0, 1).also { render() }
            KeyEvent.KEYCODE_DPAD_LEFT -> state = SearchController.move(state, -1, 0).also { render() }
            KeyEvent.KEYCODE_DPAD_RIGHT -> state = SearchController.move(state, 1, 0).also { render() }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                val step = SearchController.select(state, data, now)
                state = step.state
                render()
                step.action?.let { fire(it) }
            }
            KeyEvent.KEYCODE_BACK -> handleBack()
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    private fun fire(action: SearchAction) {
        when (action) {
            is SearchAction.OpenMatch -> {
                rememberQuery()
                listener.onOpenMatch(action.card)
            }
            is SearchAction.OpenApp -> {
                rememberQuery()
                listener.onOpenApp(action.app)
            }
            is SearchAction.OpenSetting -> {
                rememberQuery()
                listener.onOpenSetting(action.key)
            }
            SearchAction.Exit -> listener.onExit()
        }
    }

    private fun rememberQuery() {
        val q = state.query
        if (q.isNotBlank()) memory?.remember(q)
    }

    private fun selectTab(tab: SearchTab) {
        state = SearchController.setTab(state, tab, data, clock())
        render()
    }

    private fun applyChip(text: String) {
        state = SearchController.remembered(SearchController.setQuery(state.copy(zone = SearchZone.RESULTS), text, data, clock()), text)
        render()
    }

    private fun openKeyboard() {
        // The keyboard opens on its first letter row, so the first press types rather than moves.
        state = state.copy(keyboard = true, zone = SearchZone.KEYS, keyRow = 0, keyCol = 0)
        render()
    }

    private fun pressKey(rowIndex: Int, col: Int) {
        val key = SearchKeyboard.keyAt(rowIndex, col) ?: return
        val typed = SearchKeyboard.apply(state.query, key)
        state = if (SearchKeyboard.staysOpen(key)) {
            SearchController.typed(state, typed, data, clock())
        } else {
            SearchController.doneTyping(state, typed, data, clock())
        }
        render()
    }

    // --------------------------------------------------------------------------------------------- layout

    private fun row(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_RTL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun build() {
        // The header's height comes from its text, never from a constant: a box sized by hand is a box a font can clip.
        header.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        column.addView(header)

        barRow.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(44f)).apply { topMargin = px(6f) }
        column.addView(barRow)

        chipsRow.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(44f)).apply { topMargin = px(8f) }
        column.addView(chipsRow)

        body.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = px(10f) }
        column.addView(body)

        panes.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        body.addView(panes)

        // A share of the surface, never a constant: on his 1559-unit window the column grows with the window, and no
        // rebuild is needed when the window changes size.
        resultsColumn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.44f)
        panes.addView(resultsColumn)

        resultsHead.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        resultsColumn.addView(resultsHead)

        scroll.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = px(6f) }
        resultsColumn.addView(scroll)

        panel.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.56f).apply { marginStart = px(20f) }
        panes.addView(panel)

        statePanel.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        body.addView(statePanel)

        footer.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(34f)).apply { topMargin = px(6f) }
        column.addView(footer)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val units = if (d > 0f) (w / d).toInt() else Stage.W_DP.toInt()
        if (units > 0) surfaceW = units
        // A rebuild is queued, never done inside the layout pass: children added while measuring are not measured
        // themselves until the next pass, which would leave the screen blank for one frame.
        if (units != lastBuiltWidth) {
            lastBuiltWidth = units
            post { render() }
        }
    }

    // --------------------------------------------------------------------------------------------- render

    /**
     * Rebuilds the rows from the state. It is safe to call before the first layout: every width the screen uses is a
     * share of the surface or a weight, so the rows come out right at whatever width the window turns out to be.
     */
    private fun render() {
        if (d <= 0f) return
        if (width > 0) surfaceW = (width / d).toInt()
        renderHeader()
        renderBar()
        renderChips()
        renderResults()
        renderPanel()
        renderState()
        renderFooter()
        syncFocus()
    }

    private fun renderHeader() {
        header.removeAllViews()
        val titles = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icon = ImageView(context).apply {
            setImageDrawable(IconArt.drawable(context, Icons.Icon.SEARCH, Palette.gold300, IconSize.LG))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }
        val titleRow = row().apply {
            tag = "title"
            addView(icon, LinearLayout.LayoutParams(px(40f), px(40f)).apply { marginEnd = px(10f) })
            addView(
                text(context.getString(R.string.ss_title), Type.HEADLINE, Palette.textPrimary, bold = false, lines = 1),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        titles.addView(titleRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        titles.addView(
            text(context.getString(R.string.ss_subtitle), Type.CAPTION, Palette.textMuted, bold = false, lines = 1),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val count = TextView(context).apply {
            text = Digits.toLatin(countText(state.results.size))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.CAPTION)
            setTextColor(Palette.textOnGold)
            typeface = Kufi.bold(context)
            includeFontPadding = false
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
            background = CardArt.fill(context, Gradients.goldSheen, Radius.CHIP, 0)
            setPadding(px(14f), px(6f), px(14f), px(6f))
            tag = "count"
        }
        header.addView(count, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun renderBar() {
        barRow.removeAllViews()
        barViews.clear()
        for (t in SearchTab.values()) {
            val v = pill(tabLabel(t), active = state.tab == t)
            v.tag = "tab:" + t.name
            v.setOnClickListener { selectTab(t) }
            v.isFocusable = true
            barViews += v
            barRow.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(40f)).apply { marginEnd = px(8f) })
        }
        val back = row().apply {
            isFocusable = true
            background = chipBg(active = false)
            setPadding(px(14f), 0, px(16f), 0)
            tag = "back"
            addView(ImageView(context).apply {
                setImageDrawable(IconArt.drawable(context, Icons.Icon.CHEVRON, Palette.gold300, IconSize.SM))
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                scaleX = -1f
            }, LinearLayout.LayoutParams(px(24f), px(24f)).apply { marginEnd = px(8f) })
            addView(text(context.getString(R.string.ss_back), Type.LABEL, Palette.textSecondary, bold = false, lines = 1))
            setOnClickListener { listener.onExit() }
        }
        barViews += back
        barRow.addView(back, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(40f)))
    }

    private fun renderChips() {
        chipsRow.removeAllViews()
        chipViews.clear()
        for ((i, c) in state.chips.withIndex()) {
            val v = pill(c, active = state.query == c && state.channel == null)
            v.tag = "chip:$i"
            v.setOnClickListener { applyChip(c) }
            v.isFocusable = true
            chipViews += v
            chipsRow.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(40f)).apply { marginEnd = px(8f) })
        }
        val type = row().apply {
            isFocusable = true
            background = chipBg(active = state.keyboard)
            setPadding(px(14f), 0, px(16f), 0)
            tag = "chip:type"
            addView(ImageView(context).apply {
                setImageDrawable(IconArt.drawable(context, Icons.Icon.SEARCH, if (state.keyboard) Palette.textOnGold else Palette.gold300, IconSize.SM))
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            }, LinearLayout.LayoutParams(px(24f), px(24f)).apply { marginEnd = px(8f) })
            addView(text(context.getString(R.string.ss_type), Type.LABEL, if (state.keyboard) Palette.textOnGold else Palette.gold300, bold = true, lines = 1))
            setOnClickListener { openKeyboard() }
        }
        chipViews += type
        chipsRow.addView(type, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(40f)))
    }

    private fun renderResults() {
        resultsHead.removeAllViews()
        val head = row().apply { tag = "results_head" }
        head.addView(
            text(context.getString(R.string.ss_results), Type.CAPTION, Palette.gold300, bold = true, lines = 1),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        if (state.query.isNotEmpty()) {
            head.addView(
                text(context.getString(R.string.ss_query, state.query), Type.CAPTION, Palette.textSecondary, bold = false, lines = 1),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(12f) }
            )
        } else {
            head.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        }
        resultsHead.addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (state.notice == SearchNotice.MATCHES_UNAVAILABLE) {
            resultsHead.addView(
                text(context.getString(R.string.ss_notice_matches), Type.CAPTION, Palette.liveText, bold = false, lines = 2),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(4f) }
            )
        }

        resultsList.removeAllViews()
        resultViews.clear()
        for ((i, r) in state.results.withIndex()) {
            val v = resultRow(r)
            v.tag = "result:$i"
            v.isFocusable = true
            v.setOnClickListener {
                state = state.copy(zone = SearchZone.RESULTS, resultIndex = i)
                val step = SearchController.select(state, data, clock())
                state = step.state
                render()
                step.action?.let { a -> fire(a) }
            }
            resultViews += v
            // The row grows with its two lines; a fixed height is what clips a word when the font is bigger than assumed.
            resultsList.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = px(6f) })
        }
    }

    /**
     * One answer, drawn the way the agreed designs draw a card: art on the right, the name in white, the second line in
     * cyan, the key number in gold, a status chip, and - only when the data carries a real minute - a progress bar at the
     * bottom. No crest is drawn for a club whose crest the host has not supplied.
     */
    private fun resultRow(r: SearchResult): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            background = rowBg()
            minimumHeight = px(72f)
            setPadding(px(18f), px(14f), px(18f), px(12f))
        }
        val line = row()
        val art = artFor(r)
        val lead = LinearLayout.LayoutParams(px(46f), px(46f)).apply { marginEnd = px(14f) }
        if (art != null) {
            line.addView(ImageView(context).apply {
                setImageDrawable(art)
                scaleType = ImageView.ScaleType.FIT_CENTER
                tag = "art"
            }, lead)
        } else if (r is SearchResult.App || r is SearchResult.Setting) {
            // An app or a setting has no logo to fake: the kind icon marks what the row is. A match or a channel without
            // art stays text-only, because a drawn crest on a real club is a lie the viewer can see.
            line.addView(disc(kindIcon(r), Palette.gold300, 46), lead)
        }
        val titles = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        titles.addView(text(r.title, Type.BODY, Palette.textPrimary, bold = true, lines = 2))
        secondLine(r)?.let { titles.addView(text(it, Type.CAPTION, Palette.accent200, bold = false, lines = 1)) }
        line.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        keyNumber(r)?.let {
            line.addView(
                text(it, Type.TITLE, Palette.gold300, bold = true, lines = 1),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = px(12f) }
            )
        }
        statusPill(r)?.let {
            line.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = px(10f) })
        }
        card.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        progressOf(r)?.let { frac ->
            card.addView(bar(frac), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(4f)).apply { topMargin = px(10f) })
        }
        return card
    }

    /** The host's real art for this row, or nothing at all: a drawn crest on a real club is worse than no crest. */
    private fun artFor(r: SearchResult): Drawable? {
        val source = art ?: return null
        return when (r) {
            is SearchResult.Match -> {
                val slug = r.card.homeSlug ?: r.card.awaySlug
                if (slug == null) null else source.art(SearchKind.MATCH, slug)
            }
            is SearchResult.Channel -> source.art(SearchKind.CHANNEL, r.channel.name)
            is SearchResult.App -> r.app.pkg?.let { source.art(SearchKind.APP, it) }
            is SearchResult.Setting -> null
        }
    }

    /** The second line: the competition and the channel for a match, what a channel carries, the group for a setting. */
    private fun secondLine(r: SearchResult): String? = when (r) {
        is SearchResult.Match -> buildList {
            r.card.competitionAr?.let { add(it) }
            r.card.pairs.firstOrNull()?.channel?.let { add(it) }
        }.joinToString(" · ").ifEmpty { null }
        is SearchResult.Channel -> context.getString(R.string.ss_channel_carries, countText(r.channel.matchCount))
        is SearchResult.App -> null
        is SearchResult.Setting -> r.setting.groupAr
    }

    /** The number he is looking for on this kind of row, in gold: the kick-off for a match, the count for a channel. */
    private fun keyNumber(r: SearchResult): String? = when (r) {
        is SearchResult.Match -> hhmm(r.card.kickoffUtcMs).ifEmpty { null }
        is SearchResult.Channel -> Digits.toLatin(r.channel.matchCount.toString())
        is SearchResult.App -> null
        is SearchResult.Setting -> null
    }

    /** The status chip inside the card: live or finished for a match, the kind for the rest. */
    private fun statusPill(r: SearchResult): TextView? {
        val (label, gold) = when (r) {
            is SearchResult.Match -> when (r.card.live?.status) {
                LiveStatus.LIVE -> context.getString(R.string.ss_live) to true
                LiveStatus.FINISHED -> context.getString(R.string.ss_finished) to false
                else -> return null
            }
            is SearchResult.Channel -> context.getString(R.string.ss_kind_channel) to false
            is SearchResult.App -> context.getString(R.string.ss_kind_app) to false
            is SearchResult.Setting -> context.getString(R.string.ss_kind_setting) to false
        }
        return TextView(context).apply {
            text = Digits.toLatin(label)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.CAPTION)
            setTextColor(if (gold) Palette.textOnGold else Palette.textPrimary)
            typeface = Kufi.medium(context)
            includeFontPadding = false
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
            maxLines = 1
            ellipsize = null
            background = if (gold) CardArt.fill(context, Gradients.goldSheen, Radius.PILL, 0)
            else CardArt.fill(context, Gradients.cardStrong, Radius.PILL, Palette.stroke)
            setPadding(px(12f), px(4f), px(12f), px(4f))
            tag = "status"
        }
    }

    /**
     * How far a live match has run, and only when the feed carries a real minute. A bar over invented progress would be
     * a lie told in a graphic, which is worse than no bar at all.
     */
    private fun progressOf(r: SearchResult): Float? {
        if (r !is SearchResult.Match) return null
        val live = r.card.live ?: return null
        if (live.status != LiveStatus.LIVE) return null
        val minute = live.minute?.trim()?.takeWhile { it.isDigit() }?.toIntOrNull() ?: return null
        if (minute <= 0) return null
        return (minute.toFloat() / 90f).coerceIn(0.04f, 1f)
    }

    /** A thin progress bar, gold on the theme's stroke, filling from the right because the screen reads right to left. */
    private fun bar(frac: Float): View = object : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            val r = height / 2f
            p.color = Palette.stroke
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, p)
            p.color = Palette.gold400
            val fill = width * frac
            canvas.drawRoundRect(width - fill, 0f, width.toFloat(), height.toFloat(), r, r, p)
        }
    }

    private fun renderPanel() {
        panel.removeAllViews()
        keyViews.clear()
        if (state.keyboard) {
            panel.addView(keyboardPanel(), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        } else {
            // The preview hugs what it has to say. A card stretched to the full height is a card that is mostly empty,
            // which is what makes a panel look flat.
            panel.addView(
                previewPanel(),
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.TOP }
            )
        }
    }

    /** The panel beside the list: what the focused row is, and what pressing it will do. */
    private fun previewPanel(): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            background = CardArt.fill(context, Gradients.card, Radius.CARD, Palette.stroke)
            setPadding(px(22f), px(20f), px(22f), px(20f))
            minimumHeight = px(200f)
            tag = "preview"
        }
        if (state.zone == SearchZone.BAR) {
            val tab = state.barTab
            if (tab == null) {
                card.addView(text(context.getString(R.string.ss_back), Type.TITLE, Palette.textPrimary, bold = true, lines = 1))
                card.addView(text(context.getString(R.string.ss_footer), Type.CAPTION, Palette.textMuted, bold = false, lines = 2))
                return card
            }
            card.addView(text(tabLabel(tab), Type.TITLE, Palette.textPrimary, bold = true, lines = 1))
            card.addView(text(context.getString(R.string.ss_tab_would, tabLabel(tab)), Type.BODY, Palette.textSecondary, bold = false, lines = 2))
            card.addView(text(countText(SearchEngine.results(state.query, tab, data, clock()).size), Type.BODY, Palette.gold300, bold = false, lines = 1))
            return card
        }
        if (state.zone == SearchZone.CHIPS) {
            val chip = state.chips.getOrNull(state.chipIndex)
            if (chip == null) {
                card.addView(text(context.getString(R.string.ss_type), Type.TITLE, Palette.textPrimary, bold = true, lines = 1))
                card.addView(text(context.getString(R.string.ss_keyboard_hint), Type.BODY, Palette.textSecondary, bold = false, lines = 3))
                return card
            }
            card.addView(text(context.getString(R.string.ss_type), Type.CAPTION, Palette.gold300, bold = true, lines = 1))
            card.addView(text(context.getString(R.string.ss_would_search, chip), Type.TITLE, Palette.textPrimary, bold = true, lines = 2))
            card.addView(text(countText(SearchEngine.results(chip, state.tab, data, clock()).size), Type.BODY, Palette.gold300, bold = false, lines = 1))
            return card
        }
        val r = state.focused
        if (r == null) {
            card.addView(text(context.getString(R.string.ss_results), Type.TITLE, Palette.textPrimary, bold = true, lines = 1))
            return card
        }
        val head = row()
        artFor(r)?.let { d ->
            head.addView(ImageView(context).apply {
                setImageDrawable(d)
                scaleType = ImageView.ScaleType.FIT_CENTER
                tag = "art"
            }, LinearLayout.LayoutParams(px(72f), px(72f)).apply { marginEnd = px(18f) })
        }
        val headText = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        headText.addView(text(kindLabel(r), Type.CAPTION, Palette.gold300, bold = true, lines = 1))
        headText.addView(
            text(r.title, Type.HEADLINE, Palette.textPrimary, bold = true, lines = 2),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2f) }
        )
        // The score sits directly under the title, where he looks first, and not at the end of a list of facts.
        if (r is SearchResult.Match) scoreOf(r.card)?.let { score ->
            headText.addView(
                text(score, Type.TITLE_L, Palette.gold300, bold = true, lines = 1),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(2f) }
            )
        }
        head.addView(headText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val factsBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        for (line in facts(r)) {
            val colour = if (line == context.getString(R.string.ss_live)) Palette.gold300 else Palette.accent200
            factsBox.addView(text(line, Type.BODY, colour, bold = false, lines = 2))
        }
        card.addView(View(context).apply { setBackgroundColor(Palette.stroke) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1f)).apply { topMargin = px(14f) })
        card.addView(factsBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(14f) })
        progressOf(r)?.let { frac ->
            card.addView(bar(frac), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(6f)).apply { topMargin = px(14f) })
        }
        card.addView(View(context), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(12f)))
        card.addView(text(hintFor(r), Type.CAPTION, Palette.textMuted, bold = false, lines = 2))
        return card
    }

    private fun facts(r: SearchResult): List<String> = when (r) {
        is SearchResult.Match -> {
            val c = r.card
            buildList {
                c.competitionAr?.let { add(it) }
                hhmm(c.kickoffUtcMs).takeIf { it.isNotEmpty() }?.let { add(it) }
                c.pairs.firstOrNull()?.channel?.let { add(it) }
                val live = c.live
                if (live != null) {
                    val phase = when (live.status) {
                        LiveStatus.LIVE -> context.getString(R.string.ss_live)
                        LiveStatus.FINISHED -> context.getString(R.string.ss_finished)
                        LiveStatus.NOT_STARTED -> context.getString(R.string.ss_not_started)
                        LiveStatus.DELAYED -> context.getString(R.string.ss_delayed)
                        LiveStatus.UNKNOWN -> ""
                    }
                    if (phase.isNotEmpty()) add(phase)
                }
            }
        }
        is SearchResult.Channel -> buildList {
            add(context.getString(R.string.ss_channel_carries, countText(r.channel.matchCount)))
            val next = data.matchCards
                .filter { c -> c.pairs.any { it.channel == r.channel.name } }
                .filter { c -> c.kickoffUtcMs >= clock() }
                .minByOrNull { it.kickoffUtcMs }
            next?.let { add(context.getString(R.string.ss_channel_next, SearchResult.Match(it).title)) }
        }
        is SearchResult.App -> emptyList()
        is SearchResult.Setting -> listOf(r.setting.groupAr)
    }

    /** The score as it is written on the card: the home number first, which in a right-to-left row reads on the right. */
    private fun scoreOf(card: MatchCard): String? {
        val live = card.live ?: return null
        if (live.status == LiveStatus.NOT_STARTED) return null
        val h = live.scoreHome ?: return null
        val a = live.scoreAway ?: return null
        return "$h - $a"
    }

    private fun hintFor(r: SearchResult): String = when (r) {
        is SearchResult.Match -> context.getString(R.string.ss_open_match)
        is SearchResult.Channel -> context.getString(R.string.ss_open_channel)
        is SearchResult.App -> context.getString(R.string.ss_open_app)
        is SearchResult.Setting -> context.getString(R.string.ss_open_setting)
    }

    private fun keyboardPanel(): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            background = CardArt.fill(context, Gradients.card, Radius.CARD, Palette.stroke)
            setPadding(px(18f), px(16f), px(18f), px(16f))
            tag = "keyboard"
        }
        card.addView(
            text(context.getString(R.string.ss_query, state.query), Type.BODY, Palette.gold300, bold = true, lines = 1),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        for (rowIndex in 0 until SearchKeyboard.rowCount) {
            val r = row().apply { tag = "keyrow:$rowIndex" }
            val keys = ArrayList<View>()
            for (col in 0 until SearchKeyboard.rowLength(rowIndex)) {
                val label = SearchKeyboard.keyAt(rowIndex, col) ?: continue
                val k = pill(label, active = rowIndex == SearchKeyboard.commandRow)
                // A key is as wide as its share of the row, so its padding is small: a single letter must fit its own key.
                k.setPadding(px(6f), 0, px(6f), 0)
                k.tag = "key:$rowIndex:$col"
                k.isFocusable = true
                k.setOnClickListener { pressKey(rowIndex, col) }
                keys += k
                val weight = if (rowIndex == SearchKeyboard.commandRow) (if (label == SearchKeyboard.SPACE) 3f else 2f) else 1f
                r.addView(k, LinearLayout.LayoutParams(0, px(46f), weight).apply { marginEnd = px(6f) })
            }
            keyViews += keys
            card.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(46f)).apply { topMargin = px(6f) })
        }
        card.addView(
            text(context.getString(R.string.ss_keyboard_hint), Type.CAPTION, Palette.textMuted, bold = false, lines = 2),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(8f) }
        )
        return card
    }

    private fun renderState() {
        statePanel.removeAllViews()
        val spec = stateSpec()
        panes.visibility = if (spec == null) View.VISIBLE else View.GONE
        statePanel.visibility = if (spec == null) View.GONE else View.VISIBLE
        if (spec == null) return
        statePanel.addView(disc(spec.icon, Palette.gold300, 88), LinearLayout.LayoutParams(px(88f), px(88f)))
        statePanel.addView(
            text(spec.title, Type.TITLE, Palette.textPrimary, bold = true, lines = 2),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(16f) }
        )
        statePanel.addView(
            text(spec.line, Type.BODY, Palette.textMuted, bold = false, lines = 3),
            LinearLayout.LayoutParams(px(620f), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(8f) }
        )
    }

    private class StateSpec(val icon: Icons.Icon, val title: String, val line: String)

    private fun stateSpec(): StateSpec? {
        if (state.loading) return StateSpec(Icons.Icon.SEARCH, context.getString(R.string.ss_loading_title), context.getString(R.string.ss_loading_line))
        if (state.results.isNotEmpty()) return null
        state.channel?.let { return StateSpec(Icons.Icon.TV_LIVE, context.getString(R.string.ss_none_channel_title, it), context.getString(R.string.ss_none_channel_line)) }
        if (state.query.isNotEmpty()) return StateSpec(Icons.Icon.SEARCH, context.getString(R.string.ss_none_title, state.query), context.getString(R.string.ss_none_line))
        if (data.isEmpty) return StateSpec(Icons.Icon.WIFI_OFF, context.getString(R.string.ss_empty_title), context.getString(R.string.ss_empty_line))
        return when (state.tab) {
            SearchTab.ALL, SearchTab.MATCHES -> StateSpec(Icons.Icon.FOOTBALL, context.getString(R.string.ss_empty_matches_title), context.getString(R.string.ss_empty_matches_line))
            SearchTab.CHANNELS -> StateSpec(Icons.Icon.TV_LIVE, context.getString(R.string.ss_empty_channels_title), context.getString(R.string.ss_empty_channels_line))
            SearchTab.APPS -> StateSpec(Icons.Icon.APPS, context.getString(R.string.ss_empty_apps_title), context.getString(R.string.ss_empty_apps_line))
            SearchTab.SETTINGS -> StateSpec(Icons.Icon.SETTINGS, context.getString(R.string.ss_empty_title), context.getString(R.string.ss_empty_line))
        }
    }

    private fun renderFooter() {
        footer.removeAllViews()
        footer.addView(
            text(context.getString(R.string.ss_footer), Type.CAPTION, Palette.textMuted, bold = false, lines = 1),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
    }

    /** Puts the focus where the state says it is, and scrolls the list so the focused row is on screen. */
    private fun syncFocus() {
        val v: View? = when (state.zone) {
            SearchZone.BAR -> barViews.getOrNull(state.barIndex)
            SearchZone.CHIPS -> chipViews.getOrNull(state.chipIndex)
            SearchZone.RESULTS -> resultViews.getOrNull(state.resultIndex)
            SearchZone.KEYS -> keyViews.getOrNull(state.keyRow)?.getOrNull(state.keyCol)
        }
        // An empty list leaves nothing to hold the focus, and a screen where the remote has landed on nothing looks dead.
        // The bar always has a tab, so it takes the focus when the list cannot.
        if (v != null) v.requestFocus() else barViews.getOrNull(state.barIndex)?.requestFocus()
        val focused = resultViews.getOrNull(state.resultIndex) ?: return
        if (state.zone == SearchZone.KEYS) return
        val top = focused.top - px(4f)
        val bottom = focused.bottom + px(4f)
        if (top < scroll.scrollY) scroll.scrollTo(0, top.coerceAtLeast(0))
        else if (bottom > scroll.scrollY + scroll.height) scroll.scrollTo(0, bottom - scroll.height)
    }

    // --------------------------------------------------------------------------------------------- pieces

    private fun text(s: String, sp: Float, color: Int, bold: Boolean, lines: Int): TextView =
        Txt.make(context, s, sp, color, bold, maxLines = lines, gravity = Gravity.START or Gravity.CENTER_VERTICAL)

    private fun pill(label: String, active: Boolean): TextView = TextView(context).apply {
        text = Digits.toLatin(label)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.LABEL)
        setTextColor(if (active) Palette.textOnGold else Palette.textSecondary)
        typeface = Kufi.medium(context)
        includeFontPadding = false
        gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_RTL
        maxLines = 1
        ellipsize = null
        background = chipBg(active)
        setPadding(px(16f), 0, px(16f), 0)
    }

    private fun chipBg(active: Boolean): StateListDrawable {
        val rest = if (active) CardArt.fill(context, Gradients.goldSheen, Radius.PILL, 0)
        else CardArt.fill(context, Gradients.card, Radius.PILL, Palette.stroke)
        val glow = (Palette.focus and 0x00FFFFFF) or 0x55000000
        val focused = LayerDrawable(
            arrayOf(
                CardArt.fill(context, Gradients.cardFocused, Radius.PILL, glow).apply { setStroke(px(6f), glow) },
                CardArt.fill(context, Gradients.cardFocused, Radius.PILL, Palette.focus).apply { setStroke(px(3f), Palette.focus) }
            )
        )
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(), rest)
        }
    }

    private fun rowBg(): StateListDrawable {
        val rest = CardArt.fill(context, Gradients.card, Radius.CARD, Palette.stroke)
        val glow = (Palette.focus and 0x00FFFFFF) or 0x55000000
        val focused = LayerDrawable(
            arrayOf(
                CardArt.fill(context, Gradients.cardFocused, Radius.CARD, glow).apply { setStroke(px(7f), glow) },
                CardArt.fill(context, Gradients.cardFocused, Radius.CARD, Palette.focus).apply { setStroke(px(4f), Palette.focus) }
            )
        )
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(), rest)
        }
    }

    private fun disc(icon: Icons.Icon, tint: Int, size: Int = 40): FrameLayout = FrameLayout(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Palette.cardStrong)
            setStroke(px(1f).coerceAtLeast(1), Palette.stroke)
        }
        addView(ImageView(context).apply {
            setImageDrawable(IconArt.drawable(context, icon, tint, if (size >= 80) IconSize.XL else IconSize.SM))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
    }

    private fun kindIcon(r: SearchResult): Icons.Icon = when (r) {
        is SearchResult.Match -> Icons.Icon.FOOTBALL
        is SearchResult.Channel -> Icons.Icon.TV_LIVE
        is SearchResult.App -> Icons.Icon.APPS
        is SearchResult.Setting -> Icons.Icon.SETTINGS
    }

    private fun kindLabel(r: SearchResult): String = when (r) {
        is SearchResult.Match -> context.getString(R.string.ss_kind_match)
        is SearchResult.Channel -> context.getString(R.string.ss_kind_channel)
        is SearchResult.App -> context.getString(R.string.ss_kind_app)
        is SearchResult.Setting -> context.getString(R.string.ss_kind_setting)
    }

    private fun tabLabel(t: SearchTab): String = when (t) {
        SearchTab.ALL -> context.getString(R.string.ss_tab_all)
        SearchTab.MATCHES -> context.getString(R.string.ss_tab_matches)
        SearchTab.CHANNELS -> context.getString(R.string.ss_tab_channels)
        SearchTab.APPS -> context.getString(R.string.ss_tab_apps)
        SearchTab.SETTINGS -> context.getString(R.string.ss_tab_settings)
    }

    private fun countText(n: Int): String = when {
        n == 1 -> context.getString(R.string.ss_count_one)
        n == 2 -> context.getString(R.string.ss_count_two)
        n in 3..10 -> context.getString(R.string.ss_count_few, n.toString())
        else -> context.getString(R.string.ss_count_many, n.toString())
    }

    private fun hhmm(ms: Long): String =
        if (ms <= 0) "" else timeFmt.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    private companion object {
        val HANDLED = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BACK
        )
    }
}
