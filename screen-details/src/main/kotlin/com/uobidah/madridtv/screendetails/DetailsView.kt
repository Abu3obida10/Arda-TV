package com.uobidah.madridtv.screendetails

import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.designkit.CardShape
import com.uobidah.madridtv.designkit.CardView
import com.uobidah.madridtv.designkit.FocusFrame
import com.uobidah.madridtv.designkit.Gradients
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Stage
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp

/**
 * The match details page: a scrolling column of focusable cards, Arabic RTL, nothing ellipsized.
 * Every colour, size and gap is a design-kit token; text comes from Txt (shrinks to the floor, then wraps).
 * On a wide screen the page is dense: goals in two columns, stats in two columns, head to head beside team info,
 * lineups in grids. On a narrow screen everything stacks.
 */
class DetailsView(context: Context) : FrameLayout(context) {
    /**
     * The page's answer to "how wide are you": the kit's 1280-unit surface, in pixels.
     *
     * A host may ask instead of assign - PageFit measures its content with an UNSPECIFIED width and scales that answer
     * to the window. This page used to answer with its own collapsed width, the width its weighted header row falls to
     * when nothing says how much room there is, about 240 dp whatever the window; the host then drew that sliver at
     * five times the size, which put the club names one letter per line down the edge and the crests and score past the
     * bottom of the screen. The answer is now the same 1280 units TvStage gives every other screen, so a host's scale
     * is the scale the rest of the app is drawn at, and a host that assigns a width still gets its own width back.
     */
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = if (MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED)
            MeasureSpec.makeMeasureSpec((Stage.W_DP * resources.displayMetrics.density).toInt(), MeasureSpec.EXACTLY) else wSpec
        // The width and height this pass is laying the page out at, and the ones every build reads. The rows used to be
        // built in onSizeChanged, which runs during layout, so they did not exist when they were measured and the page
        // arrived a traversal late - an empty card on the first frame. Building here, before super measures the children,
        // is what makes the first traversal whole. A host that assigns a width still gets its own width back, and a host
        // that asks still gets the design width: both arrive here as a spec, and both are read the same way.
        val passW = MeasureSpec.getSize(w)
        val passH = MeasureSpec.getSize(hSpec)
        if (passW > 0 && (passW != pageW || passH != pageH)) {
            pageW = passW
            pageH = passH
            if (ui != null) rebuild()
        }
        super.onMeasure(w, hSpec)
    }

    /** Scroll margin: when focus scrolls a card into view, keep it clear of the pinned strip and tab chips. */
    internal inner class PageScroll : ScrollView(context) {
        var edgePx = 0
        override fun getVerticalFadingEdgeLength(): Int = edgePx
        override fun getTopFadingEdgeStrength(): Float = 0f      // the length is only a scroll margin, nothing is faded
        override fun getBottomFadingEdgeStrength(): Float = 0f
    }
    internal val scroll = PageScroll()
    private val overlay = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Palette.bgDeep) }
    private var strip: View? = null
    private var headerFrame: View? = null
    private var restY = 0
    private var pinned = false
    /** The scrolling page column, for tests and hosts that need to measure it. */
    val content: ViewGroup get() = column

    /**
     * The width and height the page is being laid out at, known on the measure pass. [width] and [height] stay 0 until
     * the first layout, so a build that reads them builds from a zero and is measured a pass late.
     */
    private var pageW = 0
    private var pageH = 0

    private var ui: DetailsUi? = null
    private var images: DetailsImages = DetailsImages.None
    private var wide: Boolean? = null
    private var tab = 0
    private val tabHolder = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
    private var tabs: List<Pair<String, List<SectionUi>>> = emptyList()
    private var extraOpen = false
    private var tabRowView: LinearLayout? = null
    private val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        // The agreed design's ground: deep navy that falls away toward the bottom, never a flat black field.
        background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(GROUND_TOP, GROUND_BOTTOM)
        )
        clipChildren = false
        scroll.isFillViewport = true
        scroll.clipToPadding = false
        scroll.clipChildren = false
        column.clipChildren = false
        scroll.addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(overlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP))
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> updatePin() }
    }

    /** The status as a pill: gold for live, a quiet bordered pill otherwise. Every status in the design is a pill. */
    private fun statusChip(t: String): TextView {
        val live = t.startsWith(Ar.LIVE)
        val v = text(t, Type.LABEL, if (live) Palette.textOnGold else Palette.textSecondary, bold = true)
        v.setPadding(context.dp(Space.M), context.dp(Space.XS), context.dp(Space.M), context.dp(Space.XS))
        v.background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = context.dp(999f).toFloat()
            if (live) setColor(Palette.gold400) else { setColor(Palette.card); setStroke(context.dp(1f), Palette.stroke) }
        }
        return v
    }

    /** The full page for a picture: the column plus the tab row at its resting place. */
    fun drawFullPage(canvas: Canvas) {
        column.draw(canvas)
        if (overlay.visibility == View.VISIBLE) {
            canvas.save(); canvas.translate(0f, restY.toFloat()); overlay.draw(canvas); canvas.restore()
        }
    }
    val overlayView: ViewGroup get() = overlay
    fun scrollPageTo(y: Int) { scroll.scrollTo(0, y); updatePin() }

    private var stripH = 0

    /** Scroll offset at which the strip and tab row are pinned and the tab's content starts right below them. */
    private fun pinOffset() = (restY - stripH).coerceAtLeast(0)

    /** Scroll so the tab content fills the screen under the pinned strip and tab row. */
    fun pinToContent(smooth: Boolean = false) {
        if (smooth) scroll.smoothScrollTo(0, pinOffset()) else scrollPageTo(pinOffset())
    }

    /**
     * Once the full header has mostly scrolled away, a one-line strip (crests, score, minute) stays pinned above the tab row.
     * The chips do not jump when the strip appears: they sit at the same height just before and just after.
     */
    private fun updatePin() {
        val h = headerFrame ?: return
        restY = h.bottom
        val sy = scroll.scrollY
        pinned = strip != null && restY - sy <= stripH
        strip?.visibility = if (pinned) View.VISIBLE else View.GONE
        overlay.translationY = maxOf(0, restY - sy - (if (pinned) stripH else 0)).toFloat()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        updatePin()
    }

    /** Call again with the same model when a picture arrives late. */
    fun bind(model: DetailsUi, pictures: DetailsImages = DetailsImages.None) {
        ui = model
        images = pictures
        wide = null
        if (pageW > 0) rebuild()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (ui != null && wide != isWide()) rebuild()
    }

    /**
     * Wide is a room fact, and the room is measured in design units. It was width/density >= 700dp, which sent a 1080p
     * TV down the narrow branch because that window reports 640dp across; the answer then was to compare pixels, and that
     * is the same bug the other way round. A 1080x2336 phone is 1080 pixels, so it took the wide header on a window 411
     * units across, where the two crests and the score leave each club name a 45px cell for text that needs 247px - and
     * the fit ladder bottomed out at its 16sp floor still 2px too wide on every line.
     *
     * Design units are what the page is drawn in: pageW divided by density. His TV is 1558 units and stays wide, a 1280
     * unit window stays wide, and a 411 unit window does not.
     */
    private fun isWide(): Boolean = pageW / resources.displayMetrics.density >= 960f

    private fun rebuild() {
        val m = ui ?: return
        val w = isWide()
        wide = w
        column.removeAllViews()
        overlay.removeAllViews(); tabRowView = null; strip = null; headerFrame = null
        // FocusFrame reserves its own outset around each card (that is the gap between cards), so the page padding stays small.
        // Capped against the window's own width, so a hostile density cannot turn the page margin into a third of the
        // screen: the page uses the width it has.
        val side = minOf(context.dp(if (w) Space.XL else Space.XS), (pageW * 0.04f).toInt())
        column.setPadding(side, context.dp(Space.XS), side, context.dp(Space.S))

        m.banner?.let { column.addView(text(it, Type.LABEL, Palette.gold300, bold = true), wrapW(bottom = Space.XS)) }
        // Clubs, then each club's goals under it, then the reference block: the channel at the far edge and the
        // venue facts under it. The goals sit directly under the clubs they belong to rather than below the reference
        // paragraph, which used to push them apart.
        val hf = framed(headerCard(m.header, w).also {
            referenceBlock(it, m.header, w)
        })
        headerFrame = hf
        column.addView(hf, wrapW())
        if (m.loading) { loadingCards(side); return }
        if (m.emptyState != null) {
            column.addView(framed(card().also { it.addView(text(m.emptyState, Type.BODY_L, Palette.textPrimary)) }), wrapW())
            return
        }
        // One column, no chips: every block in the order the model built it, the header above them, and the compact
        // strip pinned over them once they scroll under it. Nothing is behind a tab, so nothing can be missed by a
        // remote press that never happens.
        tabs = emptyList()
        tab = 0
        overlay.setPaddingRelative(side, 0, side, 0)
        val st = compactStrip(m.header)
        strip = st
        st.measure(MeasureSpec.makeMeasureSpec((pageW - 2 * side).coerceAtLeast(1), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        stripH = st.measuredHeight
        st.visibility = View.GONE
        overlay.addView(st, wrapW())
        // Tall enough that the content can always be scrolled up under the pinned strip.
        tabHolder.minimumHeight = (pageH - stripH).coerceAtLeast(0)
        scroll.edgePx = stripH
        (tabHolder.parent as? ViewGroup)?.removeView(tabHolder)
        column.addView(tabHolder, wrapW())
        fillTab()
    }

    /** Show one tab (0 = summary). Safe to call before or after the first layout. */
    fun selectTab(index: Int) {
        if (index == tab || index !in tabs.indices) return
        tab = index
        tabRowView?.let { restyle(it) }
        fillTab()
    }

    val tabCount: Int get() = tabs.size

    /** Open or close the bench and absent lists on the lineups tab. */
    fun setExtraOpen(open: Boolean) { extraOpen = open; fillTab() }

    /** A block that has nothing to draw: it keeps its place and its heading, and stops taking a tall panel of the page. */
    private fun isQuiet(s: SectionUi): Boolean = when (s) {
        is SectionUi.Awaiting -> true
        is SectionUi.Goals -> s.rows.isEmpty()
        is SectionUi.Stats -> s.rows.isEmpty()
        is SectionUi.H2h -> s.rows.isEmpty()
        is SectionUi.Teams -> s.rows.isEmpty()
        is SectionUi.Cards -> s.rows.isEmpty()
        is SectionUi.Subs -> s.rows.isEmpty()
        else -> false
    }

    private fun fillTab() {
        tabHolder.removeAllViews()
        val w = wide ?: isWide()
        val m = ui ?: return
        // No chips: every block, in the model's order. A bench toggle or a tab press redraws the same one column.
        val blocks = if (tabs.isEmpty()) m.sections else tabs.getOrNull(tab)?.second.orEmpty()
        blocks.forEach { tabHolder.addView(framed(sectionCard(it, w), quiet = isQuiet(it)), wrapW()) }
        tabHolder.requestLayout()
    }

    /** One focusable chip per tab; moving focus onto a chip shows its tab, so one remote press changes tab. */
    private fun tabRow(): View {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false }
        tabs.forEachIndexed { i, (name, _) ->
            val cv = CardView(context, strong = i == tab, focusableCard = true)
            cv.art(CardShape.PANEL, if (i == tab) Gradients.cardStrong else Gradients.card)
            val p = context.dp(Space.S)
            cv.setPadding(p, p / 2, p, p / 2)
            cv.addView(text(name, Type.BODY_L, if (i == tab) Palette.gold400 else Palette.textSecondary, bold = true, center = true),
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val f = FocusFrame(context)
            f.addView(cv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val kit = cv.onFocusChangeListener
            cv.setOnFocusChangeListener { v, has -> kit?.onFocusChange(v, has); if (has) pick(i, row) }
            cv.setOnClickListener { pick(i, row) }
            row.addView(f, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        tabRowView = row
        // Style the chips here as well as on a tab change. Restyling only on selection left the chip the page opens on
        // wearing whatever the creation loop happened to set, so the first thing he sees was the one chip never drawn
        // in the chosen state, and nothing he could press would make it right until he moved away and back.
        restyle(row)
        return row
    }

    private fun restyle(row: LinearLayout) {
        for (k in 0 until row.childCount) {
            val cv = (row.getChildAt(k) as FrameLayout).getChildAt(0) as CardView
            val sel = k == tab
            // The agreed design's segmented control: the chosen chip is a solid gold pill with dark type on it, not a
            // blue card with gold type.
            cv.art(CardShape.PANEL, if (sel) Gradients.goldSheen else Gradients.card)
            (cv.getChildAt(0) as TextView).setTextColor(if (sel) Palette.textOnGold else Palette.textSecondary)
        }
    }

    /** Switch tab and restyle the chips in place, so the focused chip keeps focus. */
    private fun pick(i: Int, row: LinearLayout) {
        if (i == tab) return
        tab = i
        restyle(row)
        fillTab()
        post { pinToContent(smooth = true) }
    }

    /** Crests, score and minute on one line: what stays on screen once the header has scrolled away. */
    private fun compactStrip(h: HeaderUi): View {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val crestDp = Type.TITLE * Type.LINE * 1.2f
        row.addView(text(h.homeName, Type.TITLE, Palette.textPrimary, bold = true, center = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(crestSlot(h, Side.HOME, h.homeName, crestDp))
        val score = if (h.homeScore != null && h.awayScore != null) "${h.homeScore} - ${h.awayScore}" else null
        score?.let { row.addView(text(it, Type.TITLE, Palette.gold400, bold = true, center = true).apply { setPadding(context.dp(Space.S), 0, context.dp(Space.S), 0) }) }
        row.addView(crestSlot(h, Side.AWAY, h.awayName, crestDp))
        row.addView(text(h.awayName, Type.TITLE, Palette.textPrimary, bold = true, center = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        h.status?.let { row.addView(text(it, Type.LABEL, if (it.startsWith(Ar.LIVE)) Palette.liveText else Palette.textSecondary, bold = true).apply { setPaddingRelative(context.dp(Space.M), 0, 0, 0) }) }
        return row.apply { setPadding(0, context.dp(Space.XS), 0, context.dp(Space.XS)) }
    }

    // ---- loading

    /** Placeholder cards: real section titles, grey bars where text will land, and one line saying it is loading. */
    private fun loadingCards(@Suppress("UNUSED_PARAMETER") side: Int) {
        val first = card()
        first.addView(text(Ar.LOADING, Type.BODY_L, Palette.textSecondary, bold = true), wrapW(bottom = Space.S))
        skeleton(first, listOf(0.9f, 0.7f, 0.8f))
        column.addView(framed(first), wrapW())
        for (title in listOf(Ar.SEC_STATS, Ar.SEC_LINEUPS)) {
            val c = card()
            c.addView(text(title, Type.TITLE, Palette.gold400, bold = true), wrapW(bottom = Space.S))
            skeleton(c, listOf(0.95f, 0.6f, 0.85f, 0.5f))
            column.addView(framed(c), wrapW())
        }
    }

    private fun skeleton(into: LinearLayout, widths: List<Float>) {
        for (f in widths) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val bar = View(context).apply {
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = context.dp(Space.S).toFloat(); setColor(Palette.accent800) }
            }
            row.addView(bar, LinearLayout.LayoutParams(0, context.dp(Space.M), f))
            row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f - f))
            into.addView(row, wrapW(bottom = Space.S))
        }
    }

    // ---- header

    private fun headerCard(h: HeaderUi, w: Boolean): LinearLayout {
        val c = card().apply { tag = "headerCard" }
        h.competition?.let { c.addView(text(it, Type.CAPTION, Palette.textMuted, center = true), wrapW(bottom = Space.XS)) }
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val nameSp = if (w) Type.HEADLINE else Type.TITLE
        // A crest is sized off the club-name line height: about 1.7 lines tall.
        val crestDp = nameSp * Type.LINE * 1.7f
        // A club name is one line at every window (maxLines = 1), so it cannot wrap and the token is the whole name: at
        // the kit's floor "أتلتيك بلباو" measured 2px too wide at 411 units across and laid out two lines deep, and a
        // name set small is better than a name broken in two. This is the one place on the page where an unbreakable
        // string is more than one word, so it gets its own floor rather than the token floor.
        fun clubName(n: String): TextView = text(n, nameSp, Palette.textPrimary, bold = true, center = true).also {
            // One line is the promise the crest beside it is sized for, and setting maxLines alone does not keep it: the
            // kit's measure raises a single-line view to two lines when the floor still overflows. Saying it to the
            // measure is what makes the line a line; the floor below is what makes it fit at every window.
            (it as com.uobidah.madridtv.designkit.ArdaText).wantedLines = 1
            it.maxLines = 1
            Txt.fit(it, floorSp = CLUB_NAME_FLOOR)
        }
        row.addView(clubName(h.homeName), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(crestSlot(h, Side.HOME, h.homeName, crestDp))
        if (h.homeScore != null && h.awayScore != null) {
            val scoreSp = if (w) Type.DISPLAY else Type.HEADLINE
            val sc = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(context.dp(Space.M), 0, context.dp(Space.M), 0) }
            sc.addView(digitCell(Txt.display(context, h.homeScore, scoreSp, Palette.gold400)))
            sc.addView(Txt.display(context, "-", scoreSp, Palette.textMuted).also { it.gravity = Gravity.CENTER }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(context.dp(Space.M), 0, context.dp(Space.M), 0) })
            sc.addView(digitCell(Txt.display(context, h.awayScore, scoreSp, Palette.gold400)))
            row.addView(sc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        } else {
            // No score published yet, so nothing sits between the two names. On a narrow window they then read as one
            // string of text; the spacer takes the room the score would have had, so the pair stays two names.
            row.addView(View(context), LinearLayout.LayoutParams(context.dp(if (w) Space.XL else Space.XL * 3), 1))
        }
        row.addView(crestSlot(h, Side.AWAY, h.awayName, crestDp))
        row.addView(clubName(h.awayName), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        c.addView(row, wrapW())
        val sub = listOfNotNull(h.status, h.kickoff)
        if (sub.isNotEmpty()) {
            // The live minute is a centre element, between the two clubs and under the score, never a corner chip.
            val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_HORIZONTAL; tag = "centreRow" }
            h.status?.let { line.addView(statusChip(it)) }
            h.kickoff?.let { line.addView(text(it, Type.CAPTION, Palette.textMuted).apply { setPaddingRelative(context.dp(Space.M), 0, 0, 0) }) }
            c.addView(line, wrapW(top = Space.XS))
        }
        return c
    }

    /**
     * The crest box. A crest when one arrived; otherwise a monogram, not the club's short name: the name is already
     * beside the score, and drawing it twice in one header is duplication he has complained about. Two letters of one
     * word, the first letter of each of two words.
     */
    private fun crestSlot(h: HeaderUi, side: Side, name: String?, dp: Float): View {
        images.crest(side, h)?.let { return crest(it, dp) }
        // Two letters floating on the card read as stray text beside the club name, not as a badge standing in for a
        // crest. A dim disc holds them: the same square the crest takes, a step lighter than the card.
        val t = text(monogram(name), Type.LABEL, Palette.textSecondary, center = true)
        t.gravity = Gravity.CENTER
        t.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(Palette.cardStrong)
        }
        t.layoutParams = LinearLayout.LayoutParams(context.dp(dp), context.dp(dp))
        t.tag = "crestSlot:${side.name}"
        return t
    }

    /**
     * One score digit in a cell two digits wide, centred. A 1 and a 2 then hold the same cell, so the two gaps either
     * side of the score are equal to the pixel, and a 10 still fits: the cell is never one character wide.
     */
    private fun digitCell(tv: TextView): View {
        tv.tag = "scoreCell"
        tv.gravity = Gravity.CENTER
        tv.layoutParams = LinearLayout.LayoutParams(tv.paint.measureText("00").toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        return tv
    }

    /**
     * Two letters that stand for a name: one per word when there are two words, the first two letters when there is one.
     * A single Arabic letter would be ambiguous between several clubs, so it is never one.
     */
    private fun monogram(name: String?): String {
        val parts = (name ?: "").trim().split(" ").filter { it.isNotEmpty() }
        return when {
            parts.size >= 2 -> parts.take(2).mapNotNull { it.firstOrNull() }.joinToString("")
            parts.size == 1 -> parts[0].take(2)
            else -> Ar.ABSENT
        }
    }

    /**
     * The reference block: the channel and the commentator together at the far edge of the card, then the venue, the
     * referee and the studio under them. This is reference material, not headline, so it is the smallest type on the
     * card and it is the first thing that yields when there is no room.
     */
    private fun referenceBlock(c: LinearLayout, h: HeaderUi, w: Boolean) {
        if (h.broadcast.isNotEmpty()) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                tag = "broadcastRow"
            }
            val block = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.START
                tag = "broadcast"
            }
            for (line in h.broadcast) block.addView(text(line, Type.CAPTION, Palette.textMuted))
            row.addView(block, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            c.addView(row, wrapW(top = Space.XS))
        }
        if (h.infoLines.isNotEmpty()) {
            // One flowing paragraph: each fact on its own line when narrow, joined when there is room.
            val joined = if (w) h.infoLines.joinToString("      ") else h.infoLines.joinToString("\n")
            c.addView(text(joined, Type.CAPTION, Palette.textSecondary, center = true), wrapW(top = Space.XS))
        }
    }

    /** Goals sit under the score in the header card: two columns, home on the right, away on the left. */
    private fun goalsInHeader(c: LinearLayout, s: SectionUi.Goals, w: Boolean, h: HeaderUi) {
        val inner = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        goals(inner, s, w, h.homeScore, h.awayScore)
        if (inner.childCount > 0) c.addView(inner, wrapW(top = Space.S))
    }

    private fun crest(d: android.graphics.drawable.Drawable, sizeDp: Float): View = ImageView(context).apply {
        setImageDrawable(d)
        scaleType = ImageView.ScaleType.FIT_CENTER
        layoutParams = LinearLayout.LayoutParams(context.dp(sizeDp), context.dp(sizeDp)).apply { setMargins(context.dp(Space.S), 0, context.dp(Space.S), 0) }
    }

    /**
     * التشكيل المتوقع. A projection and a confirmed sheet are the same block: the title and the badge say which one this
     * is, and the empty state keeps the block's place with the words that say what is coming and when, so the swap an
     * hour before kickoff changes names and nothing else on the page.
     */
    private fun lineupSection(c: LinearLayout, s: SectionUi.Lineup, w: Boolean) {
        if (s.home.starters.isEmpty() && s.away.starters.isEmpty()) {
            c.addView(text(Ar.EXPECTED_WAITING, Type.BODY_L, Palette.textMuted), wrapW())
            return
        }
        val home = xiSide(s.homeName, s.home, s.probable)
        val away = xiSide(s.awayName, s.away, s.probable)
        if (w) twoUp(c, true, home, away) else { c.addView(home, wrapW(bottom = Space.M)); c.addView(away, wrapW()) }
    }

    /** One side: who it is, the shape, the grid, then the eleven by name. Nothing here implies where they stood. */
    private fun xiSide(name: String, side: XiSide, probable: Boolean): View {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val head = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(text(name, Type.LABEL, Palette.textPrimary, bold = true))
        side.formation?.let {
            head.addView(text(it, Type.CAPTION, Palette.textSecondary).apply { setPaddingRelative(context.dp(Space.S), 0, 0, 0) })
        }
        if (probable) head.addView(probableBadge(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMarginStart(context.dp(Space.S)) })
        col.addView(head, wrapW(bottom = Space.S))
        if (side.starters.any { it.x != null && it.y != null }) {
            col.addView(PitchGrid(context, side.starters, probable), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(190f)).apply { bottomMargin = context.dp(Space.S) })
        }
        col.addView(xiNames(side.starters), wrapW())
        return col
    }

    /** A projection says so in one word, beside its own side's shape, so it is never read as the confirmed sheet. */
    private fun probableBadge(): View {
        val v = text(Ar.PROBABLE_BADGE, Type.CAPTION, Palette.textOnGold, bold = true)
        v.setPadding(context.dp(Space.S), context.dp(2f), context.dp(Space.S), context.dp(2f))
        v.background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = context.dp(999f).toFloat()
            setColor(Palette.gold400)
        }
        return v
    }

    /**
     * The eleven as a list, two columns, shirt number then name. The name field carries its own LTR direction so a Latin
     * name is never reordered by the Arabic paragraph around it, which is where "Alexander-Arnold" comes out backwards.
     */
    private fun xiNames(players: List<XiPlayer>): View {
        val grid = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val halves = listOf(players.take((players.size + 1) / 2), players.drop((players.size + 1) / 2))
        for (half in halves) {
            val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            for (p in half) {
                val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                p.number?.let {
                    row.addView(text(it, Type.CAPTION, Palette.textMuted).apply {
                        textDirection = View.TEXT_DIRECTION_LTR
                        setPaddingRelative(0, 0, context.dp(Space.S), 0)
                    }, wrapW())
                }
                row.addView(
                    text(p.name, Type.CAPTION, Palette.textPrimary).apply { textDirection = View.TEXT_DIRECTION_LTR },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
                col.addView(row, wrapW(bottom = Space.XS))
            }
            grid.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        return grid
    }

    // ---- sections

    private fun sectionCard(s: SectionUi, w: Boolean): LinearLayout {
        val c = card()
        // A block is named in both states. The heading is what tells him what the numbers under it are, and an unlabelled
        // grid of percentages sitting between two labelled blocks reads as a missing title, not as a continuation of the
        // block above. The team card is the one block that names itself: it draws both club names as its own head.
        // التشكيل is the projection; the published sheet is a different thing and gets its own heading, so the two never
        // read as one block repeated.
        if (s !is SectionUi.TeamStats) c.addView(text(s.title, Type.TITLE, Palette.gold400, bold = true), wrapW(bottom = Space.XS))
        when (s) {
            is SectionUi.Goals -> goals(c, s, w)   // only reached if Goals is not the first section
            is SectionUi.Cards -> { s.note?.let { c.addView(text(it, Type.LABEL, Palette.textMuted), wrapW()) }; eventRows(c, s.rows.filter { it.side == Side.HOME }.map { cardLine(it) }, s.rows.filter { it.side == Side.AWAY }.map { cardLine(it) }) }
            is SectionUi.Subs -> { s.note?.let { c.addView(text(it, Type.LABEL, Palette.textMuted), wrapW()) }; eventRows(c, s.rows.filter { it.side == Side.HOME }.map { subLine(it) }, s.rows.filter { it.side == Side.AWAY }.map { subLine(it) }) }
            is SectionUi.Lineups -> lineups(c, s, w)
            is SectionUi.Awaiting -> c.addView(text(s.note, Type.BODY_L, Palette.textMuted), wrapW())
            is SectionUi.Lineup -> lineupSection(c, s, w)
            is SectionUi.Stats -> stats(c, s, w)
            is SectionUi.H2h -> {
                s.absentNote?.let { c.addView(text(it, Type.LABEL, Palette.textMuted)) }
                columns(c, if (w) 2 else 1, s.rows.map { h2hRow(it) })
            }
            is SectionUi.Teams -> teams(c, s)
            is SectionUi.TeamStats -> teamStats(c, s, w)
        }
        return c
    }

    /** Two columns side by side on a wide screen, stacked on a narrow one. Home first, so it sits on the right. */
    private fun twoUp(into: LinearLayout, w: Boolean, a: View, b: View) {
        val l = LinearLayout(context).apply { orientation = if (w) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL }
        if (w) {
            l.addView(a, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = context.dp(Space.L) })
            l.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        } else {
            l.addView(a, wrapW(bottom = Space.S))
            l.addView(b, wrapW())
        }
        into.addView(l, wrapW())
    }

    private fun goals(c: LinearLayout, s: SectionUi.Goals, w: Boolean, homeScore: String? = null, awayScore: String? = null) {
        s.absentNote?.let { c.addView(text(it, Type.LABEL, Palette.textMuted)) }
        val home = s.rows.filter { it.side == Side.HOME }
        val away = s.rows.filter { it.side == Side.AWAY }
        val unknown = s.rows.filter { it.side == Side.UNKNOWN }
        val hCount = homeScore?.trim()?.toIntOrNull()
        val aCount = awayScore?.trim()?.toIntOrNull()
        if (home.isNotEmpty() || away.isNotEmpty() || (hCount ?: 0) > 0 || (aCount ?: 0) > 0) {
            val h = goalColumn(home, hCount)
            // The two halves mirror each other: the home column aligns to the card's right edge and the away column to
            // its left, so each side hugs the outside of the card and the score sits between them. Both columns used to
            // inherit the RTL leading edge, which put the away side's names against the centre of the card and left the
            // left third of it empty.
            val a = goalColumn(away, aCount, away = true)
            if (w) twoUp(c, true, h, a) else { c.addView(h, wrapW(bottom = Space.XS)); c.addView(a, wrapW()) }
        }
        if (unknown.isNotEmpty()) c.addView(goalColumn(unknown), wrapW(top = Space.XS))
    }

    private fun goalColumn(rows: List<GoalRowUi>, score: Int? = null, away: Boolean = false): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        // Leading for the home half, trailing for the away half: in RTL that is right and left, so the two halves mirror
        // each other instead of both stacking against the centre.
        val edge = if (away) Gravity.END else Gravity.START
        // A side that scored with nobody named: the count, with the minutes the feed did publish and the count alone
        // when it published none. Never a column of "غير متاح" where the club did score, and never a silence that
        // reads as if it had not.
        if (rows.none { it.player != Ar.ABSENT }) {
            if (score != null && score > 0) col.addView(text(countLine(score, rows), Type.BODY, Palette.textPrimary, bold = true).also { it.gravity = edge })
            return col
        }
        for (g in rows) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            // The scorer's face sits at the leading edge. No photo, no circle: nothing stands in for it.
            // The face sits at the outer edge of its own half, so the away column's faces run down its left side.
            val face = g.photoUrl?.let { u -> images.playerPhoto(g.playerId, g.player, u) }?.let { photo(it) }
            if (!away) face?.let { row.addView(it) }
            val cell = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            // An annulled goal is subordinate to the real ones: muted, regular weight, no strike-through, said in words once.
            val line = text("${g.minute}  ${g.player}", Type.BODY, if (g.struck) Palette.textSecondary else Palette.textPrimary, bold = !g.struck)
            cell.addView(line)
            g.note?.let { cell.addView(text(it, Type.CAPTION, Palette.textMuted)) }
            line.gravity = edge
            for (i in 0 until cell.childCount) (cell.getChildAt(i) as? TextView)?.gravity = edge
            row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (away) face?.let { row.addView(it) }
            col.addView(row, wrapW(bottom = Space.XS))
        }
        return col
    }

    /** The goals a side scored whose scorer the page cannot name: the count, then the minutes it did publish. */
    private fun countLine(score: Int, rows: List<GoalRowUi>): String {
        val count = Ar.goals(score)
        val minutes = rows.map { it.minute }.distinct().take(score)
        return if (minutes.isEmpty()) count else count + " " + minutes.joinToString(Ar.SEP) { "$it'" }
    }

    /**
     * A player row's face: the published photo when the file gave one, otherwise his initial on a disc. Never a
     * silhouette, never a blank, and never someone else's face - the image is looked up by the published id.
     */
    private fun playerFace(p: PlayerLineUi): View? {
        val d = p.photoUrl?.let { u -> images.playerPhoto(p.playerId, p.name, u) }
        if (d != null) {
            return ImageView(context).apply {
                setImageDrawable(d)
                scaleType = ImageView.ScaleType.CENTER_CROP
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) { outline.setOval(0, 0, view.width, view.height) }
                }
                clipToOutline = true
            }
        }
        val initial = p.name.trim().firstOrNull()?.toString() ?: return null
        // The letter is drawn at the type floor, so the square has to hold it: an Arabic line box is about 1.87x its
        // font size, and a 16sp letter measures 40px at tvdpi and 92px at density 3, which a 28dp square (37px and
        // 84px) clipped at every size. The harness audit found that on its first run. [FACE_DP] is sized from the
        // letter, not the letter shrunk to the square.
        return text(initial, Type.CAPTION, Palette.textMuted, center = true).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Palette.cardStrong)
            }
        }
    }

    private fun photo(d: android.graphics.drawable.Drawable): View = ImageView(context).apply {
        setImageDrawable(d)
        scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) { outline.setOval(0, 0, view.width, view.height) }
        }
        clipToOutline = true
        layoutParams = LinearLayout.LayoutParams(context.dp(PHOTO_DP), context.dp(PHOTO_DP)).apply { marginEnd = context.dp(Space.S) }
    }

    private fun stats(c: LinearLayout, s: SectionUi.Stats, w: Boolean) {
        s.behindNote?.let { c.addView(text(it, Type.LABEL, Palette.gold300, bold = true), wrapW(bottom = Space.XS)) }
        s.absentNote?.let { c.addView(text(it, Type.LABEL, Palette.textMuted)) }
        // The column count comes from what a column has to hold, not from a guess at the window: two value cells and a
        // label a person can read. At 640dp across the old rule gave two columns, each column gave 300 of its 304 units
        // to the two value cells, and every label wrapped to one character per line - which is the 18098px tab he
        // photographed and the sliver of a label the non-overlap audit could not see.
        columns(c, if (!w) 1 else statColumns(), s.rows.map { statRow(it) })
    }

    /** Items filled column by column into [n] equal columns (first column is on the right in RTL). */
    private fun columns(into: LinearLayout, n: Int, items: List<View>) {
        if (n <= 1 || items.size < 2) { items.forEach { into.addView(it, wrapW(bottom = Space.XS)) }; return }
        val per = (items.size + n - 1) / n
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false }
        for (k in 0 until n) {
            val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            items.drop(k * per).take(per).forEach { col.addView(it, wrapW(bottom = Space.XS)) }
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (k < n - 1) marginEnd = context.dp(Space.L) })
        }
        into.addView(row, wrapW())
    }

    /** The team table: label, home value, away value. A side with no value says so. */
    private fun teams(c: LinearLayout, s: SectionUi.Teams) {
        teamHead(c, s.homeName, s.awayName)
        val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        for (r in s.rows) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(text(r.label, Type.CAPTION, Palette.textMuted), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f))
            for ((v, noteSide) in listOf(r.home to s.homeNote, r.away to s.awayNote)) {
                // A side with nothing at all says so once, under its name; its cells stay empty rather than repeat it.
                val shown = if (v == null && noteSide != null) "" else v ?: Ar.ABSENT
                row.addView(text(shown, Type.LABEL, if (v == null) Palette.textMuted else Palette.textPrimary), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            body.addView(row, wrapW(bottom = Space.XS))
        }
        if (s.homeNote == null && s.awayNote == null) { c.addView(body, wrapW()); return }
        // A side with nothing at all: its note sits once, centred on the height of the rows in that side's column.
        val frame = android.widget.FrameLayout(context)
        frame.addView(body, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val over = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        over.addView(View(context), LinearLayout.LayoutParams(0, 1, 1.1f))
        for (n in listOf(s.homeNote, s.awayNote)) {
            val cell = android.widget.FrameLayout(context)
            n?.let { cell.addView(text(it, Type.LABEL, Palette.textMuted).also { t -> t.gravity = Gravity.CENTER_VERTICAL or Gravity.START }, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }
            over.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        frame.addView(over, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        c.addView(frame, wrapW())
    }

    /**
     * The team card: team_stats.json's season view of both sides, block by block. The numeric rows are this page's own
     * stat row and the grid is this page's own column count, so a value, a bar and a label are drawn exactly once and
     * in one shape across the page. A block arrives only when it holds a value, so no section is ever drawn empty.
     *
     * It is one card, drawn the way every other card on this page is drawn: the kit's panel on the card gradient inside
     * a FocusFrame, so the D-pad gets the 4dp gold ring and the small scale rather than a bare column of rows. The rows
     * themselves are unchanged.
     */
    private fun teamStats(c: LinearLayout, s: SectionUi.TeamStats, w: Boolean) {
        c.addView(text(s.title, Type.TITLE, Palette.gold400, bold = true), wrapW(bottom = Space.XS))
        val body = card()
        teamLegend(body, s.homeName, s.awayName)
        for (b in s.blocks) {
            val head = text(b.title, Type.CAPTION, Palette.gold400, bold = true)
            head.setPadding(0, context.dp(Space.M), 0, context.dp(Space.S))
            body.addView(head, wrapW())
            (b as? TeamBlockUi.Compare)?.note?.let { note -> body.addView(text(note, Type.CAPTION, Palette.textMuted), wrapW(bottom = Space.XS)) }
            when (b) {
                is TeamBlockUi.Compare -> for (r in b.rows) body.addView(statRow(r, absentWord = false), wrapW(bottom = Space.S))
                is TeamBlockUi.Text -> teamTextRows(body, b.rows)
                is TeamBlockUi.Note -> body.addView(text(b.line, Type.LABEL, Palette.accent200), wrapW(bottom = Space.S))
                is TeamBlockUi.Cards -> eventRows(
                    body,
                    b.home.map { cardLine(it) },
                    b.away.map { cardLine(it) }
                )
                is TeamBlockUi.Subs -> eventRows(
                    body,
                    b.home.map { subLine(it) },
                    b.away.map { subLine(it) }
                )
                is TeamBlockUi.Form -> teamForm(body, b, w)
                is TeamBlockUi.Players -> teamPlayers(body, b, w)
            }
        }
        c.addView(framed(body), wrapW())
    }

    /** The two club names over the two value columns: every row under them reads as a comparison. */
    private fun teamHead(c: LinearLayout, homeName: String, awayName: String) {
        val head = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        head.addView(View(context), LinearLayout.LayoutParams(0, 1, 1.1f))
        head.addView(text(homeName, Type.BODY_L, Palette.textPrimary, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(text(awayName, Type.BODY_L, Palette.textPrimary, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        c.addView(head, wrapW(bottom = Space.XS))
    }

    /**
     * The two club names over the whole card, one centred on each half. The rows below are read home on the right and
     * away on the left, and they sit in one to three columns, so a head that followed a single column would point at
     * the wrong place as soon as the window fits two.
     */
    private fun teamLegend(c: LinearLayout, homeName: String, awayName: String) {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(text(homeName, Type.BODY_L, Palette.textPrimary, bold = true, center = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(text(awayName, Type.BODY_L, Palette.textPrimary, bold = true, center = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        c.addView(row, wrapW(bottom = Space.XS))
    }

    /**
     * label, home, away on the team grid: the same two value cells the comparison rows use, so every number in the card
     * starts on the same line. A side with no value draws nothing in its cell: no dash and no absent word.
     */
    private fun teamTextRows(c: LinearLayout, rows: List<TeamRowUi>) {
        val side = valueCellPx(context)
        fun cell(v: String?, home: Boolean) = text(v ?: "", Type.LABEL, Palette.textPrimary).also {
            it.gravity = innerGravity(home) or Gravity.CENTER_VERTICAL
            Txt.fit(it, floorSp = floorFor(it.text.toString()))
        }
        for (r in rows) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(cell(r.home, home = true), LinearLayout.LayoutParams(side, ViewGroup.LayoutParams.WRAP_CONTENT))
            // A label is read at the size it is drawn, not at the size a crop is inspected at: at CAPTION and in the
            // muted ink the dot under a ب and the body of a ي are the same few pixels, and "لاعبون" reads as "لاعيون".
            // One step up in size and the brighter secondary ink keep the letters apart without making the label shout.
            val label = text(r.label, Type.LABEL, Palette.textSecondary, bold = true, center = true)
            Txt.fit(label, floorSp = floorFor(label.text.toString()))
            row.addView(label,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(context.dp(Space.XS), 0, context.dp(Space.XS), 0) })
            row.addView(cell(r.away, home = false), LinearLayout.LayoutParams(side, ViewGroup.LayoutParams.WRAP_CONTENT))
            c.addView(row, wrapW(bottom = Space.XS))
        }
    }

    /** The last results of each side, one strip per side, home on the right. */
    private fun teamForm(c: LinearLayout, b: TeamBlockUi.Form, w: Boolean) {
        if (!w) {
            if (b.home.isNotEmpty()) c.addView(pillStrip(b.home), wrapW(bottom = Space.XS))
            if (b.away.isNotEmpty()) c.addView(pillStrip(b.away), wrapW(bottom = Space.XS))
            return
        }
        // One strip per half, flush with the same two edges the numbers use, so the card reads as one grid.
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (pills in listOf(b.home, b.away)) {
            row.addView(pillStrip(pills), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = context.dp(Space.XS) })
        }
        c.addView(row, wrapW(bottom = Space.XS))
    }

    /** Equal-width pills so five of them fit any window; an empty side keeps its column by drawing a blank cell. */
    private fun pillStrip(pills: List<FormPillUi>): View {
        val strip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false }
        if (pills.isEmpty()) {
            strip.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            return strip
        }
        for (p in pills) {
            strip.addView(pill(p), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = context.dp(Space.XS) })
        }
        return strip
    }

    /** One result: the outcome and the score on top, the opponent under it. Colour is the outcome, position is the side. */
    private fun pill(p: FormPillUi): View {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        // The agreed chip: a real radius, an edge that is drawn, and enough padding that the word is not tight to it.
        col.background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = context.dp(Radius.CHIP).toFloat()
            setColor(Palette.accent800)
            setStroke(context.dp(1f), CARD_EDGE)
        }
        val pad = context.dp(Space.S)
        col.setPadding(pad, pad, pad, pad)
        val word = when (p.result) { "W" -> Ar.WIN; "D" -> Ar.DRAW; "L" -> Ar.LOSS; else -> null }
        val top = listOfNotNull(word, p.score).joinToString(" ")
        val tone = when (p.result) { "W" -> Palette.accent200; "D" -> Palette.gold300; else -> Palette.textSecondary }
        val first = text(top, Type.CAPTION, tone, bold = true, center = true)
        Txt.fit(first, floorSp = floorFor(first.text.toString()))
        col.addView(first, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        p.opponent?.let {
            val second = text(it, Type.CAPTION, Palette.textMuted, center = true)
            Txt.fit(second, floorSp = floorFor(second.text.toString()))
            col.addView(second, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        return col
    }

    /**
     * Scorer or assist lines: home on the right half, away on the left half, one line per player, and the longer side
     * sets the row count. Each row is one self-contained unit on its own side and the value sits at that side's outer
     * edge, so a number is always next to its own name and never next to the other side's: the two value columns are
     * the two edges of the card, and the rank and the name fill inward from there.
     */
    private fun teamPlayers(c: LinearLayout, b: TeamBlockUi.Players, w: Boolean) {
        // The penalties row is one number per side, so its number is drawn in the gold block the kickoff card uses for a
        // single number. The cell is the same measured width every other value in the card uses, so the column still holds.
        val gold = b.title == Ar.BLOCK_PENALTIES
        if (!w) {
            for (p in b.home) c.addView(playerLine(p, false, gold), wrapW(bottom = Space.XS))
            for (p in b.away) c.addView(playerLine(p, true, gold), wrapW(bottom = Space.XS))
            return
        }
        val n = maxOf(b.home.size, b.away.size)
        for (i in 0 until n) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(playerLine(b.home.getOrNull(i), false, gold), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = context.dp(Space.L) })
            row.addView(playerLine(b.away.getOrNull(i), true, gold), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            c.addView(row, wrapW(bottom = Space.XS))
        }
    }

    /**
     * One player line: rank, name and value, with the value in the same cell every other number of the card uses, so the
     * column holds across blocks, with one clear gap between the number and the name it belongs to, so a number never
     * lands beside the other side's and never reads as part of the name.
     * The name is capped at a third of the window and shrinks inside that cap, so a long name cannot push the value inward.
     */
    private fun playerLine(p: PlayerLineUi?, away: Boolean, gold: Boolean = false): View {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        if (p == null) return row
        val side = valueCellPx(context)
        // The rank is an annotation on the number, not a second score, so it is bound to the value it qualifies: smaller
        // and dimmer than it, and laid immediately inside it. Pinning it to the inner edge of the name field instead is
        // what let it float a quarter of the page away from its own name, because that field takes the row's spare
        // width. Order from the card's edge inward is value, rank, face, name, the same on both sides.
        val rank = p.rank?.let { rk ->
            text(rk, Type.CAPTION, Palette.textMuted).also { v ->
                // Air on the side that faces the number, so the two never read as one token.
                if (away) v.setPadding(context.dp(Space.S), 0, 0, 0) else v.setPadding(0, 0, context.dp(Space.S), 0)
            }
        }
        val name = text(p.name, Type.LABEL, Palette.textPrimary).also {
            it.gravity = (if (away) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            // A narrow window (1920x1080 at density 3 is 640dp across) leaves this column about 68dp once the value
            // cell, the face and the rank have theirs, and an 8sp floor still measured wider than the box. A name set
            // smaller is readable; a name clipped is the defect he reports first.
            Txt.fit(it, floorSp = floorFor(it.text.toString()))
        }
        val face = playerFace(p)
        // The face keeps its own square. A wrap_content slot would give a real photo its bitmap's own size and a letter
        // its text's size: the one a head taller than the row, the other a sliver. [playerFace] builds the view, this is
        // what gives it the slot.
        fun faceSlot() = LinearLayout.LayoutParams(context.dp(FACE_DP), context.dp(FACE_DP)).apply {
            marginStart = context.dp(Space.XS)
            marginEnd = context.dp(Space.XS)
        }

        val value = text(p.value ?: "", Type.LABEL, if (gold) Palette.textOnGold else Palette.gold400, bold = true)
            .also {
                it.gravity = innerGravity(!away) or Gravity.CENTER_VERTICAL
                if (gold) {
                    // One number, one block: the same gold the kickoff card holds a single number in.
                    it.background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                        cornerRadius = context.dp(Radius.CHIP).toFloat()
                        setColor(Palette.gold400)
                    }
                    it.setPadding(context.dp(Space.S), context.dp(Space.XS), context.dp(Space.S), context.dp(Space.XS))
                }
            }
        val wrap = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT) }
        val nameLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val valueLp = LinearLayout.LayoutParams(side, ViewGroup.LayoutParams.WRAP_CONTENT)
        // First child is the rightmost in this RTL page, so the away line is laid from its name outward to its value.
        if (away) {
            row.addView(name, nameLp)
            face?.let { row.addView(it, faceSlot()) }
            rank?.let { row.addView(it, wrap()) }
            row.addView(value, valueLp)
        } else {
            row.addView(value, valueLp)
            rank?.let { row.addView(it, wrap()) }
            face?.let { row.addView(it, faceSlot()) }
            row.addView(name, nameLp)
        }
        return row
    }

    /** How many stat columns this window can hold: two value cells and a label a person can read, the same rule as the stats tab. */
    private fun statColumns(): Int {
        val dp = pageW / resources.displayMetrics.density
        val perColumn = STAT_VALUE_MAX_DP * 2f + STAT_LABEL_MIN_DP
        return (dp / perColumn).toInt().coerceIn(1, 3)
    }

    /** Starters always; bench and absent behind one focusable row that carries the count. */
    private fun lineups(c: LinearLayout, s: SectionUi.Lineups, w: Boolean) {
        segmentsTwoUp(c, w, teamSegments(s.home, w, false), teamSegments(s.away, w, false))
        val count = listOf(s.home, s.away).sumOf { it.bench.size + it.out.size }
        if (count == 0) return
        val extra = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; visibility = if (extraOpen) View.VISIBLE else View.GONE }
        segmentsTwoUp(extra, w, teamSegments(s.home, w, true), teamSegments(s.away, w, true))
        val cv = CardView(context, strong = true, focusableCard = true)
        cv.art(CardShape.PANEL, Gradients.cardStrong)
        val p = context.dp(Space.S)
        cv.setPadding(p, p / 2, p, p / 2)
        fun label() = (if (extraOpen) Ar.HIDE_EXTRA else Ar.SHOW_EXTRA) + " (" + count + ")"
        val tv = text(label(), Type.BODY_L, Palette.gold400, bold = true, center = true)
        cv.addView(tv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        cv.setOnClickListener {
            extraOpen = !extraOpen
            tv.text = label()
            extra.visibility = if (extraOpen) View.VISIBLE else View.GONE
        }
        val f = FocusFrame(context)
        f.addView(cv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        c.addView(f, wrapW(top = Space.XS))
        c.addView(extra, wrapW())
    }

    /**
     * Wide: both teams on a shared row grid. Segment by segment (name, formation, starters, bench, absent) each pair of rows
     * is one horizontal row, so a header or a name is level across the two sides and the shorter column simply stays empty.
     * Narrow: home segments, then away segments, stacked.
     */
    private fun segmentsTwoUp(into: LinearLayout, w: Boolean, home: List<List<View>>, away: List<List<View>>) {
        if (!w) {
            home.flatten().forEach { into.addView(it, wrapW()) }
            away.flatten().forEach { into.addView(it, wrapW(top = Space.S)) }
            return
        }
        val gap = context.dp(Space.L)
        val n = maxOf(home.size, away.size)
        for (k in 0 until n) {
            val a = home.getOrNull(k).orEmpty(); val b = away.getOrNull(k).orEmpty()
            for (i in 0 until maxOf(a.size, b.size)) {
                val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(a.getOrNull(i) ?: View(context), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = gap })
                row.addView(b.getOrNull(i) ?: View(context), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                into.addView(row, wrapW())
            }
        }
    }

    /** A team's lineup as segments of rows: [name], [formation and coach], [starters], [bench], [absent]. */
    private fun teamSegments(l: LineupUi, w: Boolean, extra: Boolean): List<List<View>> {
        val out = ArrayList<List<View>>()
        if (!extra) out += listOf(text(l.teamName, Type.BODY_L, Palette.textPrimary, bold = true).also { it.setPadding(0, 0, 0, context.dp(Space.XS)) })
        if (l.absentNote != null) { if (!extra) out += listOf(text(l.absentNote, Type.LABEL, Palette.textMuted)); return out }
        val meta = listOfNotNull(l.formation?.let { "${Ar.FORMATION} $it" }, l.coach?.let { "${Ar.COACH} $it" })
        val cols = if (w) 4 else 2
        fun seg(title: String, names: List<String>, n: Int) = listOf<View>(text(title, Type.CAPTION, Palette.accent200, bold = true).also { it.setPadding(0, context.dp(Space.XS), 0, 0) }) + gridRows(names, n)
        if (!extra && meta.isNotEmpty()) out += listOf(text(meta.joinToString("     "), Type.CAPTION, Palette.textSecondary).also { it.setPadding(0, 0, 0, context.dp(Space.XS)) })
        if (!extra && l.starters.isNotEmpty()) out += seg(Ar.STARTERS, l.starters, cols)   // feed order, as published: no guessed rows
        if (extra && l.bench.isNotEmpty()) out += seg(Ar.BENCH, l.bench, cols)
        if (extra && l.out.isNotEmpty()) out += seg(Ar.OUT, l.out, if (w) 2 else 1)
        return out
    }

    private fun gridRows(names: List<String>, cols: Int): List<View> = names.chunked(cols).map { rowNames ->
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0 until cols) {
            val n = rowNames.getOrNull(i)
            val cell: View = if (n == null) View(context) else if (!n.contains('\n')) text(n, Type.LABEL, Palette.textPrimary) else
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(text(n.substringBefore('\n'), Type.LABEL, Palette.textPrimary))
                    addView(text(n.substringAfter('\n'), Type.CAPTION, Palette.textMuted))   // why he is absent, under his name
                }
            // A name with no space in it cannot wrap, so the kit's 16sp floor left it wider than its cell on a window that
            // reports 640dp across 1920 pixels: the audit caught it as "line 0 wider than box" on his density only. The floor
            // is lowered for these cells so the word shrinks until it fits; nothing is ever cut.
            (cell as? TextView)?.let { Txt.fit(it, floorSp = floorFor(it.text.toString())) }
            row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = context.dp(Space.XS) })
        }
        row.apply { setPadding(0, 0, 0, context.dp(Space.XS)) }
    }

    private fun statRow(r: StatUi, absentWord: Boolean = true): View {
        // Both values keep a cell of their own at the ends, sized for the widest reading the feed prints - "(85%) 379" and
        // its like. They used to be wrap_content with only a minimum, so a long value took room from the middle cell, the
        // label was squeezed to less than its own text, and the label and the value drew over each other at the row ends.
        val side = valueCellPx(context)
        // The team card draws nothing at all in a cell with no value, so it asks for no absent word here.
        fun value(t: String?, home: Boolean) = text(
            t ?: if (absentWord) Ar.ABSENT else "",
            Type.LABEL,
            if (t == null) Palette.textMuted else Palette.textPrimary,
            bold = t != null
        ).also { it.gravity = innerGravity(home) or Gravity.CENTER_VERTICAL }
        // Values sit beside a two-line middle (label over bar), so a row is as tall as one label plus one bar.
        val middle = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val label = text(r.label, Type.CAPTION, Palette.textSecondary, center = true)
        // A label wider than its cell shrinks rather than drawing outside it: nothing is cut and nothing overlaps.
        Txt.fit(label, floorSp = floorFor(label.text.toString()))
        middle.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Air between the caption and its bar. With the bar sitting straight on the caption's descenders the label read
        // as struck through by the bar line in the dense blocks, so the bar keeps one small step of the card's rhythm
        // above it. The bar itself is one step thicker than that air: it is read from across a room, and a hairline
        // carries the proportion too weakly to compare two rows without reading the numbers.
        middle.addView(
            BarView(context, r.homeFrac, r.awayFrac, r.lead),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(Space.M)).apply { topMargin = context.dp(Space.S) }
        )
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(value(r.homeText, home = true), LinearLayout.LayoutParams(side, ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(middle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(context.dp(Space.XS), 0, context.dp(Space.XS), 0) })
        row.addView(value(r.awayText, home = false), LinearLayout.LayoutParams(side, ViewGroup.LayoutParams.WRAP_CONTENT))
        return row
    }

    /**
     * Where a side's number sits inside its cell: hard against the middle of the card. Every block of the team card puts
     * its values in cells of this width on these two edges, so the eye never jumps sideways from one block to the next.
     */
    private fun innerGravity(home: Boolean): Int =
        if (home == (layoutDirection == LAYOUT_DIRECTION_RTL)) Gravity.LEFT else Gravity.RIGHT

    private fun h2hRow(r: H2hRowUi): View {
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        r.competition?.let { box.addView(text(it, Type.CAPTION, Palette.textMuted)) }
        val line = listOfNotNull(r.date, r.home, r.score ?: Ar.ABSENT, r.away).joinToString("   ")
        box.addView(text(line, Type.LABEL, Palette.textPrimary, bold = true))
        return box
    }

    // ---- bits

    private fun card(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
    }

    /** A card: design-kit art inside a FocusFrame, so D-pad focus draws the kit ring and glow. */
    /**
     * The shrink floor for one string. The kit's floor is Type.MIN and the kit's rule is: shrink to the floor, then wrap,
     * then never clip. So a string that can wrap takes the floor and wraps. A single unbreakable token cannot wrap - at
     * the floor it draws wider than its cell and is cut - so only that token may go under, and only as far as it needs:
     * the ladder still stops the moment it fits. The exception is per string, never per cell.
     */
    private fun floorFor(s: String): Float = if (s.trim().contains(' ')) Type.MIN else UNBREAKABLE_TOKEN_FLOOR

    private fun framed(content: LinearLayout, quiet: Boolean = false): View {
        val cv = CardView(context, strong = false, focusableCard = true)
        // The agreed card: a large radius, a fill that lifts off the ground, and an edge drawn rather than implied.
        cv.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(CARD_TOP, CARD_BOTTOM)
        ).apply {
            cornerRadius = context.dp(Radius.PANEL).toFloat()
            setStroke(context.dp(1f), CARD_EDGE)
        }
        // Generous padding, as the agreed cards have: the panel breathes instead of hugging its rows. A block with
        // nothing to draw keeps the same width and the same place but not the same height: seven tall panels holding one
        // line each is a page of dead space, which he complains about as much as clipping.
        val p = context.dp(Space.XL)
        val v = if (quiet) context.dp(Space.S) else p
        cv.setPadding(p, v, p, v)
        cv.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val f = FocusFrame(context)
        f.addView(cv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return f
    }


    /**
     * One line per event, the home side on the right and the away side on the left, in the same two columns every other
     * row of the card uses, so a card and a substitution read as part of the same block rather than as a separate list.
     */
    private fun eventRows(c: LinearLayout, home: List<View>, away: List<View>) {
        val n = maxOf(home.size, away.size)
        for (i in 0 until n) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val h = home.getOrNull(i)
            if (h != null) row.addView(h, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            else row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            val a = away.getOrNull(i)
            if (a != null) row.addView(a, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            else row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            c.addView(row, wrapW(bottom = Space.S))
        }
    }

    /** A card event: the minute, the kind as a coloured word, and the name when the payload confirmed one. */
    private fun cardLine(e: CardEvent): View {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val kind = when (e.kind) {
            CardKind.YELLOW -> Ar.YELLOW
            CardKind.RED -> Ar.RED
            CardKind.SECOND_YELLOW -> Ar.SECOND_YELLOW
        }
        val tone = if (e.kind == CardKind.YELLOW) Palette.gold400 else Palette.textPrimary
        row.addView(text(e.minute, Type.CAPTION, Palette.textMuted).also { it.setPaddingRelative(0, 0, context.dp(Space.XS), 0) })
        row.addView(text(kind, Type.CAPTION, tone, bold = true))
        // A pending name draws nothing: the event is still shown by its minute and its kind.
        e.name?.let { row.addView(text(it, Type.LABEL, Palette.textPrimary).also { t -> t.setPaddingRelative(context.dp(Space.XS), 0, context.dp(Space.XS), 0) }) }
        return row
    }

    /** A substitution: the minute, who came on, and who went off. Either name is absent while the payload is pending. */
    private fun subLine(e: SubEvent): View {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(text(e.minute, Type.CAPTION, Palette.textMuted).also { it.setPaddingRelative(0, 0, context.dp(Space.XS), 0) })
        row.addView(text(Ar.SUB_ON, Type.CAPTION, Palette.gold400, bold = true))
        e.inName?.let {
            row.addView(text(it, Type.LABEL, Palette.textPrimary).also { t ->
                t.setPaddingRelative(context.dp(Space.XS), 0, context.dp(Space.S), 0)
            })
        }
        e.outName?.let {
            row.addView(text(Ar.SUB_OFF, Type.CAPTION, Palette.textMuted).also { t -> t.setPaddingRelative(0, 0, context.dp(Space.XS), 0) })
            row.addView(text(it, Type.LABEL, Palette.textMuted))
        }
        return row
    }

    private fun text(t: String, sp: Float, color: Int, bold: Boolean = false, center: Boolean = false): TextView =
        Txt.make(context, t, sp, color, bold, maxLines = 99, gravity = if (center) Gravity.CENTER_HORIZONTAL else Gravity.START)

    private fun wrapW(top: Float = 0f, bottom: Float = 0f) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, context.dp(top), 0, context.dp(bottom)) }

    /** Two bars, one colour, growing inward from each end; drawn only when both values exist. Absent data draws nothing. */
    /**
     * The formation grid, drawn from the published coordinates: [XiPlayer.x] is depth with 0 at this side's own goal and
     * 100 at the opponent's, [XiPlayer.y] is across the pitch. This is a layout, not tracking, and the block's own words
     * say so; nothing here draws a run, a heat map or a line between players.
     */
    private class PitchGrid(context: Context, private val players: List<XiPlayer>, private val probable: Boolean) : View(context) {
        private val ink = Paint().apply { color = Palette.stroke; style = Paint.Style.STROKE; strokeWidth = 2f }
        private val dot = Paint().apply { color = if (probable) Palette.gold400 else Palette.textPrimary; isAntiAlias = true }
        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val pad = h * 0.06f
            canvas.drawRoundRect(RectF(pad, pad, w - pad, h - pad), pad, pad, ink)
            canvas.drawLine(pad, h / 2f, w - pad, h / 2f, ink)
            val r = Math.min(w, h) * 0.035f
            for (p in players) {
                val x = p.x ?: continue
                val y = p.y ?: continue
                val cx = pad + (y / 100f) * (w - 2 * pad)
                val cy = (h - pad) - (x / 100f) * (h - 2 * pad)
                canvas.drawCircle(cx, cy, r, dot)
            }
        }
    }

    private class BarView(context: Context, private val home: Float?, private val away: Float?, private val lead: Int? = null) : View(context) {
        // One rule for every row: the leading side is gold, the trailing side is the muted edge colour, and a level
        // row is muted on both sides so a draw reads as a draw. Position still says which side is which; the colour
        // says which one is ahead, which is the thing he needs from three metres without reading a digit.
        private val track = Paint().apply { color = Palette.accent800 }
        private val homePaint = Paint().apply { color = if (lead == 0) Palette.gold400 else Palette.stroke }
        private val awayPaint = Paint().apply { color = if (lead == 1) Palette.gold400 else Palette.stroke }
        override fun onDraw(canvas: Canvas) {
            if (home == null || away == null) return
            val w = width.toFloat(); val h = height.toFloat()
            val r = h / 2
            canvas.drawRoundRect(RectF(0f, 0f, w, h), r, r, track)
            val half = w / 2f - context.dp(2f)
            val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
            val homeLen = half * home.coerceIn(0f, 1f)
            val awayLen = half * away.coerceIn(0f, 1f)
            val (homeRect, awayRect) =
                if (rtl) RectF(w - homeLen, 0f, w, h) to RectF(0f, 0f, awayLen, h)
                else RectF(0f, 0f, homeLen, h) to RectF(w - awayLen, 0f, w, h)
            if (homeLen > 0f) canvas.drawRoundRect(homeRect, r, r, homePaint)
            if (awayLen > 0f) canvas.drawRoundRect(awayRect, r, r, awayPaint)
        }
    }

    companion object {
        const val PHOTO_DP = 40f
        /** The agreed ground, top to bottom. */
        val GROUND_TOP = 0xFF1B2C43.toInt()
        val GROUND_BOTTOM = 0xFF0E1729.toInt()
        /** The agreed card fill and its drawn edge. */
        /**
         * The only floor below the kit's own, and it exists for one reason: an unbreakable token cannot wrap, so at
         * Type.MIN it would be drawn wider than its cell and cut. Nothing else on the page may use it.
         */
        val UNBREAKABLE_TOKEN_FLOOR = 8f

        /** A club name is the one multi-word string that may not wrap: it is drawn on one line by design. */
        val CLUB_NAME_FLOOR = 6f

        val CARD_TOP = 0xFF1C2A45.toInt()
        val CARD_BOTTOM = 0xFF16203A.toInt()
        val CARD_EDGE = 0xFF2E476C.toInt()
        /** The widest value readings the feed prints, measured to size the value cell. */
        val VALUE_SAMPLES = listOf("(85%) 379", "100%", "15", "14", "#2")

        /**
         * The value cell's width in pixels, measured from the widest readings the card prints - a percentage with a
         * count, a bare percentage, a rank, a goal count - so every value column in the card is the same width and every
         * number starts on the same line, without reserving room no value ever uses. 150dp was wider than any of them.
         */
        fun valueCellPx(context: Context): Int {
            var widest = 0
            for (v in VALUE_SAMPLES) {
                val tv = Txt.make(context, v, Type.LABEL, Palette.textPrimary, bold = true)
                tv.measure(
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                )
                if (tv.measuredWidth > widest) widest = tv.measuredWidth
            }
            return (widest + context.dp(Space.S))
                .coerceIn(context.dp(STAT_VALUE_MIN_DP), context.dp(STAT_VALUE_MAX_DP))
        }

        /**
         * A player row's face: smaller than a goal's photo, so the row keeps its height and the name keeps its room,
         * and large enough to hold the initial drawn in it at the 16sp type floor without clipping the letter.
         */
        const val FACE_DP = 32f
        /**
         * The two value cells at each end of a stat row, sized from the widest reading the feed actually prints rather
         * than a constant. 150dp was wider than any value needs: it held a two-digit number and a percent sign with room
         * to spare, and took that room from the name beside it.
         */
        const val STAT_VALUE_MAX_DP = 90f
        /** Below this the cell cannot hold "100%" at the label size, so it is a floor, not a target. */
        const val STAT_VALUE_MIN_DP = 56f
        /** The least width a stat row may leave its label. Narrower and the label wraps to one character per line. */
        const val STAT_LABEL_MIN_DP = 140f
    }
}
