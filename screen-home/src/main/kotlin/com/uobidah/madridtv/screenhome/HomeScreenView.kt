package com.uobidah.madridtv.screenhome

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.uobidah.madridtv.designkit.DockWindow
import com.uobidah.madridtv.designkit.dp

/**
 * The home screen on the 1280x720 dp stage (the host puts it in the kit's TvStage). It reads one HomeModel and one
 * skin. Rows by y: bar 0..64, cards 74..372, weather and prayer 378..484, dock 494..566, verse slot, ticker slot.
 * The verse band is [verseSlot], drawn by [VerseBandView]; on by default. The ticker band is drawn here ([ticker]).
 * The middle 40% of the bar is empty on purpose, the dynamic island lives there.
 */
class HomeScreenView(context: Context) : FrameLayout(context) {
    val verseSlot = FrameLayout(context)
    /** The ayah band's own view: it turns his lines itself, so a rebind is not needed for each turn. */
    internal val verseBand = VerseBandView(context)
    val tickerSlot = FrameLayout(context)
    val ticker = TickerView(context)
    val cardViews = ArrayList<MatchCardView>()
    val dockViews = ArrayList<View>()
    /** The app tiles only, in the same order as the model's dock list. */
    val dockAppViews = ArrayList<View>()
    /** The all-apps tile. */
    var dockAllAppsView: View? = null
    /** The dock's band: a clip box exactly the band's width, so a tile sliding in or out is cut at the band's edge. */
    internal val dockBand = FrameLayout(context).apply { clipChildren = true }
    /** Every app tile of the current build, by index. Only the window's are children of the band. */
    private val dockTiles = HashMap<Int, View>()
    /** The window over the app list: what fits, how wide a tile is, and which run of the list is drawn. */
    internal var dockWindow: DockWindow? = null
        private set
    /** The first index drawn, kept across a rebuild so a resize does not send the row back to the start. */
    internal var dockFirst = 0
        private set
    /** The band's own geometry in whole pixels, so a rounded edge can never land outside it. */
    private class DockGeometry(val bandPx: Int, val allPx: Int, val gapPx: Int, val tilePx: Int, val topPx: Int, val heightPx: Int)
    private var dockGeo: DockGeometry? = null
    /** One focus stop per chip, built by [HomeChips] so both bars agree on what a chip is. */
    private fun chip(h: Float, skin: HomeSkin, inner: View): View = HomeChips.build(context, h, skin, null, inner)

    /** A row of [icon] and [text] drawn left to right, centred in the chip. */
    private fun iconText(iconName: String?, s: String, sp: Float, skin: HomeSkin, ink: Int = skin.ink, iconDp: Float = 14f): LinearLayout {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; layoutDirection = LAYOUT_DIRECTION_LTR }
        val t = HV.text(context, s, sp, ink, bold = true)
        val ic = iconName?.let { HV.icon(context, it, skin.accentSoft) }
        // Icon on the right of the text, as the board does (RTL reading).
        row.addView(t, LinearLayout.LayoutParams(-2, -2))
        ic?.let { row.addView(it, LinearLayout.LayoutParams(context.dp(iconDp), context.dp(iconDp)).apply { marginStart = context.dp(4f) }) }
        return row
    }

    /** Hide the prayer chip while the island announces the same prayer. */
    var prayerChipVisible = true
    /** The weather chip in the bar duplicates the weather panel; false removes it. */
    var weatherChipVisible = false
    /** The verse band is drawn and reserved only when the verse module fills it. Empty, the dock moves into the space. */
    var showVerseSlot = true

    /** How many columns the card row drew. Three on this home even with one club; the extra columns are not cards. */
    internal var cardSlots: Int = 0

    /**
     * What the held place of a club that is not configured does when it is pressed. Null means the host has no picker to
     * open, and then the slot takes no focus: a control that does nothing is worse than a place that invites nothing.
     */
    var onEmptySlot: (() -> Unit)? = null
    /** A card press opens the match it draws. Without it the card takes focus and its press does nothing. */
    var onOpenCard: ((CardModel) -> Unit)? = null
    /** Each bar control is drawn only when the host gives it a handler: no control is drawn that does nothing. Set before or after bind. */
    var onSearch: (() -> Unit)? = null
        set(v) { field = v; build() }
    var onSettings: (() -> Unit)? = null
        set(v) { field = v; build() }
    var onMenu: (() -> Unit)? = null

    /**
     * The dock's actions, supplied by the host and attached here, inside the build that draws the tiles. The host used to
     * wire them after bind against the lists this class clears on every rebuild, so a size change (onMeasure recomputes
     * the design size and rebuilds) drew fresh tiles with no listeners: drawn and dead from the first measure until the
     * next bind. A listener set where the view is drawn cannot be orphaned by a rebuild, and no future layout can forget
     * to wire it.
     */
    var onApp: ((DockTile) -> Unit)? = null
    var onAllApps: (() -> Unit)? = null
        set(v) { field = v; build() }
    var onRadio: (() -> Unit)? = null
        set(v) { field = v; build() }
    /** Called with 1 or 2. Without it the HDMI chips are not drawn. */
    var onHdmi: ((Int) -> Unit)? = null
    /** Which inputs the host can switch to. A port it cannot honour gets no chip, so no control is drawn dead. */
    var canSwitchInput: ((Int) -> Boolean)? = null
    internal val hdmiChips = ArrayList<View>()
    internal var radioChip: View? = null
    internal var settingsChip: View? = null
    internal var menuChip: View? = null
    internal var clockNum: android.widget.TextView? = null
    /** The bar's meridiem, date and hijri date: they change with the clock, not only with a bind. */
    internal var clockMer: android.widget.TextView? = null
    private var dateView: android.widget.TextView? = null
    private var hijriView: android.widget.TextView? = null
    private val countdownCells = ArrayList<android.widget.TextView>()
    internal fun countdownShown(): String = countdownCells.joinToString("") { it.text }
    internal var searchChip: View? = null
    private var countdownView: android.widget.TextView? = null

    /** The design surface, in dp: 720 high and as wide as the window's aspect asks (1280 at 16:9), or 1280 wide and taller for narrower windows. */
    internal val stage = FrameLayout(context)
    internal var designW = 1280f
        private set
    internal var designH = 720f
        private set
    private var scale = 1f
    /** Bands pinned from the bottom of the surface, so the card row above them takes what is left. */
    private var panelTopY = 378f
    private var dockTopY = 528f
    private var tickerTopY = 644f
    private var edgeR = 1248f
    private var model: HomeModel? = null
    private var skin: HomeSkin? = null
    private var crestOf: (CrestKeys) -> Drawable? = { null }

    init { layoutDirection = LAYOUT_DIRECTION_LTR; HV.clip(this); HV.clip(stage); addView(stage, LayoutParams(-2, -2)) }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        if (w <= 0 || h <= 0) return
        val d = resources.displayMetrics.density
        // Cover the window, never letterbox it. The surface is 720 units high and as wide as the window's aspect asks,
        // and the one scale is h/720, so the drawn surface is exactly the window in both axes: no min(), no centring and
        // no margin around the layout. A wider window hands the extra width to the cards and the gaps; nothing is left
        // as empty band on the sides. He filmed the old fit: a 16:9 box centred with dark margins, which is what
        // "the screen is not full" meant all along.
        val s = h / (720f * d)
        val hd = 720f
        val wd = Math.round((w / (s * d)) * 2f) / 2f
        scale = s
        if (wd != designW || hd != designH) { designW = wd; designH = hd; build() }
        stage.measure(MeasureSpec.makeMeasureSpec(context.dp(designW), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(context.dp(designH), MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        stage.layout(0, 0, context.dp(designW), context.dp(designH))
        stage.pivotX = 0f; stage.pivotY = 0f
        stage.scaleX = scale; stage.scaleY = scale
    }

    /** [crest] gives a club's crest from the ids its card carries, or null when the host has none. */
    fun bind(m: HomeModel, skin: HomeSkin, crest: (CrestKeys) -> Drawable? = { null }) {
        model = m; this.skin = skin; crestOf = crest
        build()
    }

    private var lastCardW = 0f
    private var lastCardH = 0f

    /**
     * A live read that changed a score but not the card set. Every card view keeps its instance, its listener and its
     * place in the focus order, and only its content is rebound. This is the path a live match takes, so that a tick
     * can never take the D-pad off what he was on and a press can never land on a view that has been thrown away.
     */
    fun refreshLive(m: HomeModel) {
        val skin = skin ?: return
        val crestOf = crestOf
        model = m
        cardViews.forEachIndexed { i, v ->
            val card = m.cards.getOrNull(i) ?: return@forEachIndexed
            v.bind(
                card, skin,
                crestOf(CrestKeys(card.clubSlug, card.clubFotmobId, card.clubYsId, card.clubCrestUrl)),
                crestOf(CrestKeys(card.oppSlug, card.oppFotmobId, card.oppYsId, card.oppCrestUrl)),
                lastCardW, lastCardH
            )
        }
        tickCountdown(m)
    }

    /** Lays the screen out for the current design size. Edge things pin to the edges; the cards take what is left between. */
    private fun build() {
        val m = model ?: return
        val skin = skin ?: return
        stage.removeAllViews(); cardViews.clear(); dockViews.clear(); dockAppViews.clear(); dockAllAppsView = null; countdownView = null; countdownCells.clear(); hdmiChips.clear(); clockNum = null; searchChip = null; radioChip = null; settingsChip = null; menuChip = null
        clockNum = null; clockMer = null; dateView = null; hijriView = null
        edgeR = designW - 32f
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(skin.bgTop, skin.bgBottom))
        bar(m, skin)
        val span = edgeR - 30f
        // Vertical distribution, bottom up: the ticker, the dock and the prayer/weather row are pinned to the bottom of
        // the surface, and the card row takes everything between the bar and that row. The card height is therefore
        // measured from the layout, not a constant: a constant left a band of empty navy under the cards that grew with
        // the window, which reads as a broken screen. Clamped so a card is never crushed below 240 and never taller than
        // the 298 it was designed at.
        val tickerH = 38f
        tickerTopY = designH - 26f - tickerH
        val verseH = if (showVerseSlot) verseBand.requiredHeight(m.verse, span) else VerseBandView.ONE_LINE
        val verseTop = tickerTopY - 8f - verseH
        val dockH = 66f
        val panelH = 106f
        val cardsTop = 74f
        // First pass with the base gaps, to see what the card row could take.
        val roomForCards = (if (showVerseSlot) verseTop - 8f else tickerTopY - 14f) - dockH - 14f - panelH - 12f - cardsTop
        // 256 is the floor the card's own content sets: at 240 a card with four scorers hides two of them, and it only
        // stops hiding them at 256. One guard, measured, rather than a floor plus a second rule for the same failure.
        val ch = roomForCards.coerceIn(256f, 298f)
        // Whatever the card row could not take (because of the 298 ceiling) is spread evenly into the three gaps below
        // it. Without that the leftover collects in one band under the cards, which is the empty navy he saw.
        val spread = ((roomForCards - ch) / 3f).coerceAtLeast(0f)
        dockTopY = (if (showVerseSlot) verseTop - 8f else tickerTopY - 14f - spread) - dockH
        panelTopY = dockTopY - 14f - spread - panelH
        // The row is sized by the cards he actually has, never padded to a fixed column count. His three clubs are a
        // deliberate row of three: they keep their own width and their own row, and are never reflowed into a four-column
        // grid with an empty slot. Four across happens only when a fourth card exists to fill it.
        // The home always lays out three columns. His three clubs keep their places whether or not they have a fixture,
        // so a club with no match draws its own empty state in its own column rather than collapsing the row to two or
        // one and widening the survivors. His words: three cards, not one. A fourth card, if one ever exists, keeps the
        // four-column row it had.
        val slots = maxOf(3, m.cards.size.coerceAtMost(4))
        val n = slots
        cardSlots = slots
        // A card is never wider than it is in a row of three on this surface: one favourite on a 1558-wide surface used
        // to stretch to 1496 with its score floating in the middle of an empty field, and one card or two is the normal
        // state of his home rather than the rare one. The row lays from the right edge, so a short row reads as a row.
        val threeCol = (span - 15f * 2f) / 3f
        // The three-column width is the only card width on the home: three columns always, so no card ever widens
        // because its neighbours are missing.
        val cw = minOf((span - 15f * (n - 1)) / n, threeCol)
        lastCardW = cw; lastCardH = ch
        for (i in 0 until slots) {
            val card = m.cards.getOrNull(i)
            if (card != null) {
                val v = MatchCardView(context)
                v.bind(
                    card, skin,
                    crestOf(CrestKeys(card.clubSlug, card.clubFotmobId, card.clubYsId, card.clubCrestUrl)),
                    crestOf(CrestKeys(card.oppSlug, card.oppFotmobId, card.oppYsId, card.oppCrestUrl)),
                    cw, ch
                )
                v.setOnClickListener { onOpenCard?.invoke(card) }
                HV.put(stage, v, edgeR - cw - i * (cw + 15f), cardsTop, cw, ch)
                cardViews.add(v)
            } else {
                // A slot with no match in it is not a card. It keeps its column, because the home always lays out three,
                // and it draws its own invitation; it is not added to cardViews, so a count of the cards on this home is
                // a count of the matches, which is what the crest test and the first-frame test both expect.
                val v = EmptySlotView(context)
                v.bind(skin, cw, ch, onEmptySlot)
                HV.put(stage, v, edgeR - cw - i * (cw + 15f), cardsTop, cw, ch)
            }
        }
        weatherPanel(m, skin)
        prayerPanel(m, skin)
        dock(m, skin)
        if (showVerseSlot) { verseBand.bind(m.verse, skin, span); HV.put(stage, verseBand, 30f, verseTop, span, verseH); HV.put(stage, verseSlot, 30f, verseTop, span, verseH) }
        HV.put(stage, tickerSlot, 30f, tickerTopY, span, tickerH)
        ticker.bind(m.ticker, skin, span, m.newsBand.stale, m.newsBand.lastRefreshAgeMs, if (showVerseSlot) emptyList() else Religious.LINES)
        HV.put(stage, ticker, 30f, tickerTopY, span, tickerH)
    }


    private fun leftRow(m: HomeModel, skin: HomeSkin) {
        val c = context
        val d = c.resources.displayMetrics.density
        val y = 18f; val h = 28f; val gap = 6f
        // The left cluster may use the whole free bar, not half of it: the island pill is ~192 wide and floats over
        // the bar, so it needs its own half-width clear at the centre, not 240 on each side. The rest is the radio
        // chip's, which is what lets the station name be drawn whole instead of trading it against the other chips.
        val avail = designW / 2f - 100f - 8f - 30f
        // A measured width, not an estimate: the cap is wide enough that no string the bar can hold is ever measured
        // short, because a width cut at the cap made the box 4 units wider than the name and the name was then cut.
        fun wOf(str: String, sp: Float, bold: Boolean) = HV.widthOf(HV.text(c, str, sp, skin.ink, bold), (2000f * d).toInt()) / d
        val settingsW = if (onSettings != null) 32f else 0f
        val searchW = if (onSearch != null) 32f else 0f
        val hdmi = onHdmi
        // Only the ports the host can really switch get a chip: the bar never draws one that opens nothing.
        // Both ports get a chip whenever the app can attempt a switch. Hiding a port the TV did not resolve is what made
        // HDMI 1 and HDMI 2 disappear on a set that cannot answer, so the chip stays and the press explains itself.
        // Only the ports this device can actually switch to. A chip that presses and changes nothing is worse than no
        // chip: the host answers canSwitchInput for each port, and a port it cannot honour is not declared at all.
        val hdmiPorts = if (hdmi != null) listOf(1, 2).filter { canSwitchInput?.invoke(it) ?: true } else emptyList()
        val radioOn = onRadio != null
        val p = m.prayer as? PrayerModel.Ready
        val next = p?.cells?.firstOrNull { it.next }
        val stripOn = prayerChipVisible && p != null && next != null
        val fixedCount = listOf(settingsW > 0, searchW > 0, hdmiPorts.isNotEmpty(), hdmiPorts.isNotEmpty(), radioOn, stripOn).count { it }
        val gaps = (fixedCount - 1).coerceAtLeast(0) * gap
        val dig = ('0'..'9').maxOf { wOf(it.toString(), 13f, true) }
        val colW = wOf(":", 13f, true)
        val cdW = p?.countdown?.let { cd -> cd.sumOf { (if (it == ':') colW else dig).toDouble() }.toFloat() } ?: 0f
        val nameW = p?.let { wOf(it.nextName, 11f, true) } ?: 0f
        val timeW = next?.let { wOf(it.timeText, 10f, false) } ?: 0f
        // The countdown is a number with no unit, so on its own it reads as the time of day. It says what it is.
        val remW = wOf(HomeText.PRAYER_REMAINING, 10f, false)
        fun stripNeed(withTime: Boolean) = 10f + cdW + 6f + remW + 10f + nameW + (if (withTime) 8f + timeW else 0f) + 8f
        // The radio's word chip is measured, not a constant, so the bar is chosen on real numbers.
        val radioWordW = 8f + 14f + 4f + wOf(HomeText.RADIO, 10f, false) + 12f
        // The station's name, whole. A name that does not fit whole is never cut, so it is a form of its own.
        val radioName = m.radio?.stationName
        val radioNameW = if (radioName != null) 8f + 14f + 4f + wOf(radioName, 10f, true) + 12f else 0f
        val hdmiFull = 78f; val hdmiNarrow = 44f; val hdmiTight = 36f; val radioGlyph = 30f
        val base = settingsW + searchW + gaps
        fun hdmiW(w: Float) = hdmiPorts.size * w
        val stripFullW = if (stripOn) stripNeed(true) else 0f
        val stripNoTimeW = if (stripOn) stripNeed(false) else 0f
        val radioF = if (radioOn) radioWordW else 0f; val radioG = if (radioOn) radioGlyph else 0f
        // The first form that fits. The station's name is offered first, and only in the form that costs nothing else:
        // the whole name with the HDMI words and the strip's clock time all still in place. When it does not fit there,
        // the bar falls back to exactly the ladder it had before, so the name is never bought with someone else's room.
        // Then the radio's word outranks the HDMI chips' digits, and the strip keeps its name and countdown in every
        // form; only its time drops, and only before the radio gives up its word.
        val hdmiForm: Float
        val radioForm: Int      // 2 = the station name, 1 = the word, 0 = the glyph
        val stripTime: Boolean
        val radioN = if (radioOn && m.radio?.playing == true) radioNameW else 0f
        when {
            radioN > 0f && base + hdmiW(hdmiFull) + radioN + stripFullW <= avail -> { hdmiForm = hdmiFull; radioForm = 2; stripTime = true }
            base + hdmiW(hdmiFull) + radioF + stripFullW <= avail -> { hdmiForm = hdmiFull; radioForm = 1; stripTime = true }
            base + hdmiW(hdmiFull) + radioF + stripNoTimeW <= avail -> { hdmiForm = hdmiFull; radioForm = 1; stripTime = false }
            base + hdmiW(hdmiNarrow) + radioF + stripNoTimeW <= avail -> { hdmiForm = hdmiNarrow; radioForm = 1; stripTime = false }
            base + hdmiW(hdmiTight) + radioF + stripNoTimeW <= avail -> { hdmiForm = hdmiTight; radioForm = 1; stripTime = false }
            base + hdmiW(hdmiNarrow) + radioG + stripNoTimeW <= avail -> { hdmiForm = hdmiNarrow; radioForm = 0; stripTime = false }
            else -> { hdmiForm = hdmiTight; radioForm = 0; stripTime = false }
        }
        // The target's container: one rounded box holding the tiles that have a handler, icon above label, in the
        // target's own order (settings, search, HDMI 2, HDMI 1). Built from what is set, so one item looks like one
        // item and not like a box with a hole in it. The radio is not in it: he asked for a separate radio button.
        val tileW = 46f; val tileGap = 6f; val boxPad = 8f; val boxH = 48f
        val tiles = ArrayList<Pair<String, () -> Unit>>()
        onSettings?.let { tiles.add(HomeText.SETTINGS to it) }
        onSearch?.let { tiles.add(HomeText.SEARCH to it) }
        // The same port list the standalone chips use, in the target's order (2 then 1), so a port the device cannot
        // switch is absent from the container as well as from the row.
        if (hdmi != null) hdmiPorts.sortedDescending().forEach { port -> tiles.add("HDMI " + port to { hdmi(port) }) }
        val boxW = boxPad * 2 + tiles.size * tileW + (tiles.size - 1).coerceAtLeast(0) * tileGap
        val radioNeed = if (radioOn) (if (radioForm == 2 && radioName != null) radioNameW else if (radioForm > 0) radioWordW else radioGlyph) + gap else 0f
        val stripNeed = if (stripOn) (if (stripTime) stripFullW else stripNoTimeW) + gap else 0f
        val useContainer = tiles.isNotEmpty() && 30f + boxW + radioNeed + stripNeed <= avail + 30f
        var x = 30f
        if (useContainer) {
            val box = FrameLayout(c).apply {
                background = HV.round(HV.withAlpha(skin.ink, 0.07f), 16f, c, HV.withAlpha(skin.cardStroke, 0.55f))
            }
            tiles.forEachIndexed { i, (label, action) ->
                // The tile is a chip like every other: an inert inner frame carrying the name, the stop around it. It
                // takes the container's fill rather than its own, which is the only thing that differs.
                val inner = FrameLayout(c)
                val icon = when {
                    label == HomeText.SETTINGS -> "dk_ic_settings"
                    label == HomeText.SEARCH -> "dk_ic_search"
                    else -> "dk_ic_hdmi"
                }
                HV.icon(c, icon, skin.ink)?.let { HV.put(inner, it, 14f, 6f, 18f, 18f) }
                val lab = HV.text(c, label, 8.5f, skin.inkSoft, false, Gravity.CENTER)
                val lh = HV.heightAt(lab, c.dp(tileW)) / d
                HV.put(inner, lab, 0f, 26f, tileW, lh)
                val t = HomeChips.build(c, boxH, skin, label, inner, filled = false, radius = 12f, action = action)
                HV.put(box, t, boxPad + i * (tileW + tileGap), 0f, tileW, boxH)
                when {
                    label == HomeText.SETTINGS -> settingsChip = t
                    label == HomeText.SEARCH -> searchChip = t
                    else -> hdmiChips.add(t)
                }
            }
            HV.put(stage, box, 30f, 8f, boxW, boxH)
            x = 30f + boxW + gap
        } else {
        onSettings?.let { go ->
            val f = FrameLayout(c).apply { contentDescription = HomeText.SETTINGS }
            HV.icon(c, "dk_ic_settings", skin.ink)?.let { f.addView(it, FrameLayout.LayoutParams(c.dp(15f), c.dp(15f), Gravity.CENTER)) }
            val ch = chip(h, skin, f); ch.setOnClickListener { go() }
            HV.put(stage, ch, x, y, 32f, h); settingsChip = ch; x += 32f + gap
        }
        onSearch?.let { go ->
            val f = FrameLayout(c).apply { contentDescription = HomeText.SEARCH }
            HV.icon(c, "dk_ic_search", skin.ink)?.let { f.addView(it, FrameLayout.LayoutParams(c.dp(15f), c.dp(15f), Gravity.CENTER)) }
            val ch = chip(h, skin, f); ch.setOnClickListener { go() }
            HV.put(stage, ch, x, y, 32f, h); searchChip = ch; x += 32f + gap
        }
        for (n in hdmiPorts) {
            val w = hdmiForm
            val full = w >= hdmiFull - 0.01f
            val label = if (full) "HDMI $n" else "$n"
            val ch = chip(h, skin, iconText("dk_ic_hdmi", label, 12f, skin, iconDp = if (full) 13f else if (w >= hdmiNarrow - 0.01f) 18f else 15f))
            ch.contentDescription = "HDMI $n"
            ch.setOnClickListener { hdmi?.invoke(n) }
            HV.put(stage, ch, x, y, w, h); hdmiChips.add(ch); x += w + gap
        }
        }
        onRadio?.let { go ->
            val playing = m.radio?.playing == true
            val w = when (radioForm) {
                2 -> radioNameW
                1 -> radioWordW
                else -> radioGlyph
            }
            val r = FrameLayout(c)
            r.contentDescription = HomeText.RADIO
            // Idle: glass outline, play glyph, muted word. Playing: filled royal, gold ring, speaker glyph, station name bold.
            r.background = if (playing) HV.round(skin.badge, 15f, c, skin.accent, 2f) else HV.round(HV.withAlpha(skin.ink, 0.10f), 15f, c, HV.withAlpha(skin.cardStroke, 0.5f))
            HV.focusable(r, skin, 15f)
            val icon = HV.icon(c, if (playing) "dk_ic_volume" else "dk_ic_play", if (playing) skin.accentSoft else skin.inkSoft)
            if (radioForm > 0) {
                val box = w - 8f - 14f - 12f
                // The name whole when the bar has room for it. Past the bar's ceiling it is cut with an ellipsis rather
                // than drawn in a box narrower than itself: the form above measures the real string, so this is the one
                // case left where the box can be short.
                val label = if (radioForm == 2 && radioName != null) radioName else HomeText.RADIO
                val tv = HV.text(c, label, 10f, if (playing) skin.ink else skin.inkSoft, playing, Gravity.RIGHT or Gravity.CENTER_VERTICAL)
                if (HV.widthOf(tv, context.dp(box)) / d > box) tv.ellipsize = android.text.TextUtils.TruncateAt.END
                icon?.let { HV.put(r, it, w - 8f - 14f, 8f, 14f, 14f) }
                HV.put(r, tv, 8f, 0f, box, h)
            } else icon?.let { HV.put(r, it, (w - 14f) / 2f, 8f, 14f, 14f) }
            r.setOnClickListener { go() }
            HV.put(stage, r, x, y, w, h); radioChip = r; x += w + gap
        }
        if (!stripOn || p == null || next == null) return
        val w = if (stripTime) stripFullW else stripNoTimeW
        // The strip takes up to 222dp when the room is there, never less than it needs.
        val sw = maxOf(w, minOf(222f, 30f + avail - x))
        val f = FrameLayout(c)
        f.contentDescription = p.nextName
        // The strip reads the next prayer and its countdown. There is no prayer-times screen to open, so it is a
        // readout: focusable would mean a D-pad stop whose press does nothing.
        // Measured on the target at full resolution: the pill's fill is dark navy (10,20,56 at its middle) with a GOLD
        // line along its bottom edge, and its text is light. Not a gold block with a dark line.
        f.background = HV.round(skin.card, 15f, c, HV.withAlpha(skin.accent, 0.45f), 1f)
        f.isFocusable = false
        f.isClickable = false
        // The gold carries the prayer and the white carries the time left: on the target «العصر» and its time are both
        // gold, the name bright and the time a touch softer, and only «متبقي» and its digits are light.
        HV.put(f, HV.text(c, p.nextName, 11f, skin.accent, true, Gravity.RIGHT or Gravity.CENTER_VERTICAL), sw - 8f - nameW, 0f, nameW, h)
        if (stripTime) HV.put(f, HV.digits(c, next.timeText, 10f, skin.accentSoft, false, Gravity.RIGHT or Gravity.CENTER_VERTICAL, arabicIndic = false), sw - 8f - nameW - 8f - timeW, 0f, timeW, h)
        val cd = p.countdown
        if (cd != null) {
            // hh:mm:ss in cells as wide as the widest digit's real advance, so nothing moves as the seconds change.
            var cx = 10f
            for (ch in cd) {
                val cw = if (ch == ':') colW else dig
                val t = HV.digits(c, ch.toString(), 13f, skin.ink, true)
                HV.put(f, t, cx, 0f, cw, h); countdownCells.add(t); cx += cw
            }
            // "متبقي" sits right after the digits, so the number is read as time left, not as the clock.
            HV.put(f, HV.text(c, HomeText.PRAYER_REMAINING, 10f, skin.inkSoft, false, Gravity.CENTER), cx + 6f, 0f, remW, h)
            // The progress line runs along the pill's bottom edge, the way the target draws it: between two numbers it
            // read as a third number. Its track is the whole interval and the filled part is what has passed.
            val lineL = 10f
            val lineR = sw - 10f
            val lineW = lineR - lineL
            if (lineW >= 26f) {
                val ly = h - 4.5f
                HV.put(f, View(c).apply { background = HV.round(HV.withAlpha(skin.ink, 0.20f), 1.5f, c) }, lineL, ly, lineW, 3f)
                // What has passed of the interval, so the line grows towards the prayer rather than away from it.
                val fillW = (lineW * (1f - (p.remaining ?: 0f)).coerceIn(0f, 1f))
                if (fillW >= 2f) HV.put(f, View(c).apply { background = HV.round(skin.accent, 1.5f, c) }, lineL, ly, fillW, 3f)
            }
        }
        HV.put(stage, f, x, y, sw, h)
    }

    /** A filled eight-point star, the shape of the badge on his bar. Drawn here: the kit's star is a shared asset. */
    private fun eightPointStar(c: android.content.Context, color: Int): View = object : View(c) {
        private val path = android.graphics.Path()
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = android.graphics.Paint.Style.FILL
        }
        override fun onDraw(canvas: android.graphics.Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val cx = w / 2f; val cy = h / 2f
            val outer = minOf(w, h) / 2f
            val inner = outer * 0.44f
            path.reset()
            for (i in 0 until 16) {
                val r = if (i % 2 == 0) outer else inner
                val a = Math.toRadians(-90.0 + i * 22.5)
                val px = cx + (r * Math.cos(a)).toFloat()
                val py = cy + (r * Math.sin(a)).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            canvas.drawPath(path, paint)
        }
    }

    /**
     * The bar's clock: twelve-hour with its meridiem, seconds kept.
     *
     * The approved bar reads "3:50" - a twelve-hour reading - and carries no marker only because it is a still frame.
     * A twelve-hour clock with no marker leaves the reader guessing which half of the day it is, so the meridiem is
     * drawn, small, beside the digits. The seconds are his own request and the reference has none; that divergence is
     * his, not ours.
     */
    private fun barClock(m: HomeModel): String =
        // D-026: every clock in the app is twelve-hour with its meridiem, and the bar is a clock. The prayer strip on the
        // same screen reads "5:04 ص", so a 24-hour bar beside it is two systems on one screen. d4e5f13 moved this to the
        // 24-hour form because the RTL bar test could not find the clock it rendered; that is a defect in the test, and
        // a test that cannot find an element is fixed by making the test find it, not by changing what is drawn.
        m.status.clockText.trim().ifEmpty { m.status.clock24Text.trim() }

    private fun bar(m: HomeModel, skin: HomeSkin) {
        val c = context
        leftRow(m, skin)
        // Right side: menu, clock, date. The band x 400..880 stays empty.
        // The name goes on the inner frame, which stays inert; the chip around it is the stop the D-pad lands on. The
        // target draws the menu as a rounded square with a border, 40 units, not a circle.
        onMenu?.let { go ->
            val inner = FrameLayout(c)
            HV.icon(c, "hm_ic_menu", skin.ink)?.let { HV.put(inner, it, 11f, 11f, 18f, 18f) }
            val mc = HomeChips.build(c, 40f, skin, HomeText.MENU, inner, radius = 12f, action = go)
            HV.put(stage, mc, edgeR - 40f, 12f, 40f, 40f); menuChip = mc
        }
        // The bar's clock carries no meridiem: his approved bar reads 09:45 and nothing else. The seconds stay, because
        // he asked for seconds on this bar and the picture has none only because it is a still.
        // 24-hour and no meridiem: the approved bar prints "09:45" and nothing else, and a 24-hour clock leaves
        // nothing ambiguous at 03:50 either. The seconds stay - he asked for them on this bar.
        val barClockText = barClock(m)
        val clockParts = barClockText.split(" ")
        val clockDigits = clockParts.firstOrNull().orEmpty()
        val num = HV.text(c, clockDigits, 34f, skin.ink, display = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        val d = c.resources.displayMetrics.density
        val widest = HV.text(c, clockDigits.map { if (it.isDigit()) '0' else it }.joinToString(""), 34f, skin.ink, display = true)
        val nw = maxOf(HV.widthOf(num, c.dp(200f)), HV.widthOf(widest, c.dp(200f))); val nh = HV.heightAt(num, nw)
        clockNum = num
        // The meridiem is a smaller run beside the digits, the way the card draws its kickoff time. At the clock's own
        // size it fights the number, and the reference gives us no picture of how it should sit.
        val mer = clockParts.getOrNull(1)?.let {
            HV.text(c, it, 14f, skin.inkSoft, bold = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        }
        val merW = mer?.let { HV.widthOf(it, c.dp(60f)) } ?: 0
        val merH = mer?.let { HV.heightAt(it, maxOf(merW, 1)) } ?: 0
        clockMer = mer
        val clockR = edgeR - 44f
        val numLeft = clockR - nw / d
        HV.put(stage, num, numLeft, 26f - nh / d / 2f, nw / d, nh / d)
        if (mer != null) HV.put(stage, mer, numLeft - 3f - merW / d, 26f + nh / d / 2f - merH / d - 3f, merW / d, merH / d)
        // His badge and wordmark sit between the date block and the clock: a 26-unit gold ring with the star in it, then
        // «مدريد TV», the pair ending 14 units short of the clock. Measured from the target at 1559.
        val mark = HV.text(c, HomeText.WORDMARK, 15f, skin.ink, bold = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        val markW = HV.widthOf(mark, c.dp(200f)) / d
        val markH = HV.heightAt(mark, c.dp(200f)) / d
        // The wordmark ends short of whatever the clock's left edge is, and the clock's left edge is the meridiem when
        // there is one: measuring from the digits alone put the wordmark on top of the meridiem.
        val clockLeft = if (mer != null) numLeft - 3f - merW / d else numLeft
        val markRight = clockLeft - 14f
        // The centre band stays empty. On a window narrow enough that the wordmark would reach into it, the wordmark is
        // not drawn at all: a badge crowding the clock island is worse than no badge, and the date block keeps its room.
        val bandEdge = designW / 2f + 244f
        val showMark = markRight - markW - 6f - 26f >= bandEdge + 8f
        if (showMark) {
            HV.put(stage, mark, markRight - markW, 26f - markH / 2f, markW, markH)
            val badge = FrameLayout(c).apply {
                background = HV.round(HV.withAlpha(skin.accent, 0.16f), 13f, c, skin.accent, 1.5f)
            }
            HV.put(badge, eightPointStar(c, skin.accent), 6f, 6f, 14f, 14f)
            HV.put(stage, badge, markRight - markW - 6f - 26f, 13f, 26f, 26f)
        }
        val dateRight = if (showMark) markRight - markW - 6f - 26f - 14f else numLeft - 14f
        // The band 400..880 stays empty on a 1280 design, but on a 4:3 window the same reservation leaves the date
        // column about 30 units wide - narrower than one word. The column keeps at least 120 units; only a window too
        // narrow for both gives the band its width back.
        val bandR = minOf(designW / 2f + 244f, dateRight - 120f)
        val dateW = dateRight - bandR
        // The bar is 64 units tall and the date block is centred on 26. On a 4:3 window the design surface is only 960
        // units wide, the date column is thin, the date wraps to more lines than the band holds, and the block was drawn
        // from y=-7 - above the top of the screen - with the hijri line crossing into the reserved band. The block is
        // measured at a smaller size until it fits, and its top is clamped inside the band whatever it measures.
        var dateSize = 12f
        fun dated(text: String, size: Float): android.widget.TextView =
            HV.digits(c, text, size, skin.ink, bold = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        fun hijred(text: String): android.widget.TextView =
            HV.digits(c, text, 10f, skin.accentSoft, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        var date: android.widget.TextView? = dated(m.status.dateText, dateSize)
        var dh = HV.heightAt(date!!, c.dp(dateW))
        var hij: android.widget.TextView? = m.status.hijriText?.let { hijred(it) }
        var hh = hij?.let { HV.heightAt(it, c.dp(dateW)) } ?: 0
        val fits = { (dh + hh) / d <= 58f }
        while (dateSize > 8f && !fits()) {
            dateSize -= 1f
            date = dated(m.status.dateText, dateSize)
            dh = HV.heightAt(date, c.dp(dateW))
            hij = m.status.hijriText?.let { hijred(it) }
            hh = hij?.let { HV.heightAt(it, c.dp(dateW)) } ?: 0
        }
        // Below that, drop what the column cannot hold, in order of what he needs least: the weekday, then the hijri
        // line, then the date itself. A block drawn clipped is worse than a block not drawn.
        if (!fits()) {
            date = dated(m.status.dateText.substringAfter(' ', m.status.dateText), dateSize)
            dh = HV.heightAt(date, c.dp(dateW))
        }
        if (!fits()) { hij = null; hh = 0 }
        if (!fits()) { date = null; dh = 0 }
        val blockH = (dh + hh) / d
        val top = (26f - blockH / 2f).coerceIn(2f, (62f - blockH).coerceAtLeast(2f))
        date?.let { HV.put(stage, it, bandR, top, dateW, dh / d) }
        hij?.let { HV.put(stage, it, bandR, top + dh / d, dateW, hh / d) }
        dateView = date
        hijriView = hij
    }

    /**
     * Moves the clock and the countdown in place, once a second, without rebuilding anything. The bar's seconds, its
     * meridiem, the date (which rolls at midnight) and the hijri date all come from the same reading of the model, so
     * a still clock cannot happen while this is called.
     */
    fun tickCountdown(m: HomeModel) {
        val parts = barClock(m).split(" ")
        clockNum?.text = parts.firstOrNull().orEmpty()
        // The meridiem moves with the clock: it flips at noon and at midnight, and a tick that only moved the digits
        // would leave 11:59 م sitting beside 12:00.
        clockMer?.text = parts.getOrNull(1)
        dateView?.text = m.status.dateText
        hijriView?.text = m.status.hijriText ?: ""
        val p = m.prayer as? PrayerModel.Ready ?: return
        val cd = p.countdown ?: return
        // The model keeps Latin digits and the draw path keeps them too, so a tick writes the same form the draw wrote.
        countdownView?.text = HomeText.PRAYER_REMAINING + " " + cd
        if (cd.length == countdownCells.size) cd.forEachIndexed { i, ch -> countdownCells[i].text = ch.toString() }
    }

    private fun iconRes(i: WeatherIcon) = when (i) {
        WeatherIcon.SUN -> "dk_ic_sun"
        WeatherIcon.CLOUD -> "dk_ic_cloud"
        WeatherIcon.PARTLY -> "hm_ic_partly"
        WeatherIcon.FOG -> "hm_ic_fog"
        WeatherIcon.RAIN -> "hm_ic_rain"
        WeatherIcon.SNOW -> "hm_ic_snow"
        WeatherIcon.STORM -> "hm_ic_storm"
    }

    private fun panel(x: Float, w: Float, title: String, sub: String?, skin: HomeSkin, titleSp: Float = PANEL_TITLE_SP): FrameLayout {
        val c = context
        val p = FrameLayout(c)
        p.background = HV.round(HV.withAlpha(skin.card, 0.85f), 14f, c, HV.withAlpha(skin.cardStroke, 0.5f))
        HV.clip(p)
        HV.put(stage, p, x, panelTopY, w, 106f)
        val t = HV.text(c, title, titleSp, skin.accentSoft, bold = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        // A title at the panel floor is a 30 dp line box, so it starts at the panel's own top edge and the cells under it
        // begin two dp lower; the panel's 106 dp already had that room.
        HV.put(p, t, w - 12f - 200f, if (titleSp > PANEL_TITLE_SP) 0f else 4f, 200f, null)
        sub?.let { HV.put(p, HV.text(c, it, 9f, skin.inkDim, gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL), 12f, 4f, 200f, null) }
        return p
    }

    /**
     * A weather or prayer readout: lines stacked, centred, each as tall as its text. It is not a control: it has nothing to open, so it takes no focus and the D-pad
     * passes over the row instead of stopping six times on tiles that do nothing.
     */
    private fun tile(lines: List<View>, fill: Int, stroke: Int?): LinearLayout {
        val c = context
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; layoutDirection = LAYOUT_DIRECTION_LTR }
        col.background = HV.round(fill, 12f, c, stroke)
        col.isFocusable = false
        col.isClickable = false
        lines.forEach { col.addView(it, LinearLayout.LayoutParams(-1, -2)) }
        return col
    }

    /** Weather and prayer widths: 516 and 690 at 16:9, sharing any extra width in that proportion. */
    private fun panelW(): Pair<Float, Float> {
        val room = edgeR - 30f - 12f
        val w = room * 516f / 1206f
        return Pair(w, room - w)
    }

    private fun weatherPanel(m: HomeModel, skin: HomeSkin) {
        val c = context
        val pw = panelW()
        val p = panel(30f, pw.first, "الطقس", m.placeName, skin)
        val w = m.weather
        if (w !is WeatherModel.Ready) {
            HV.put(p, HV.text(c, HomeText.WEATHER_UNAVAILABLE, 12f, skin.inkSoft), 12f, 32f, panelW().first - 24f, 56f)
            return
        }
        val tiles = ArrayList<List<View>>()
        fun mk(day: String, icon: WeatherIcon?, temp: String): List<View> {
            val head = FrameLayout(c)
            head.addView(HV.text(c, day, 11f, skin.inkSoft, bold = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL), FrameLayout.LayoutParams(-1, -2, Gravity.RIGHT or Gravity.CENTER_VERTICAL).apply { rightMargin = c.dp(8f) })
            icon?.let { HV.icon(c, iconRes(it), skin.accentSoft)?.let { v -> head.addView(v, FrameLayout.LayoutParams(c.dp(14f), c.dp(14f), Gravity.LEFT or Gravity.CENTER_VERTICAL).apply { leftMargin = c.dp(8f) }) } }
            return arrayListOf<View>(head, HV.text(c, temp, 22f, skin.accentSoft, display = true))
        }
        tiles.add(mk("الآن", w.icon, w.tempText))
        m.forecast.take(5).forEach { tiles.add(mk(it.label, it.icon, it.maxText)) }
        val n = tiles.size
        val tw = (pw.first - 24f - (n - 1) * 8f) / n
        tiles.forEachIndexed { i, ls ->
            // First tile (now) on the right, reading right to left.
            val x = 12f + (n - 1 - i) * (tw + 8f)
            HV.put(p, tile(ls, HV.withAlpha(skin.ink, 0.07f), HV.withAlpha(skin.cardStroke, 0.45f)), x, 28f, tw, 72f)
        }
    }

    private fun prayerPanel(m: HomeModel, skin: HomeSkin) {
        val c = context
        val pw = panelW()
        val p = panel(30f + pw.first + 12f, pw.second, HomeText.PRAYER_TITLE, null, skin, titleSp = PANEL_FLOOR_SP)
        val pr = m.prayer
        if (pr !is PrayerModel.Ready) {
            HV.put(p, HV.text(c, HomeText.PRAYER_UNAVAILABLE, PANEL_FLOOR_SP, skin.inkSoft), 12f, PANEL_CELL_TOP, panelW().second - 24f, 56f)
            return
        }
        val tw = (pw.second - 24f - 4 * 8f) / 5f
        pr.cells.take(5).forEachIndexed { i, cell ->
            val ink = if (cell.next) skin.onAccent else skin.ink
            val timeInk = if (cell.next) skin.onAccent else skin.accentSoft
            // Every line the panel draws is at the floor, and the lit cell draws two of them: the prayer with its time,
            // then the countdown. The time is not dropped from the lit cell - it would then be the only cell in the row
            // that does not say when its prayer is, which reads as an omission rather than as a decision. Measured at
            // his window: the widest prayer with its time is 112 dp of the cell's 158, the countdown 115, and the two
            // lines stack to 60 dp of the cell's 72.
            val ls = arrayListOf<View>()
            // The times go through the digits path: the kit prints every string in Latin digits, and every time on this
            // home but the big clock is Arabic-Indic in the approved pictures.
            if (cell.next && pr.countdown != null) {
                ls.add(HV.digits(c, cell.name + " " + cell.timeText, PANEL_FLOOR_SP, ink, true, arabicIndic = false))
                ls.add(HV.digits(c, HomeText.PRAYER_REMAINING + " " + pr.countdown, PANEL_FLOOR_SP, skin.onAccent).also { countdownView = it })
            } else {
                ls.add(HV.text(c, cell.name, PANEL_FLOOR_SP, ink, bold = true))
                ls.add(HV.digits(c, cell.timeText, PANEL_FLOOR_SP, timeInk, true, arabicIndic = false))
            }
            val x = 12f + (4 - i) * (tw + 8f)
            val fill = if (cell.next) skin.accent else HV.withAlpha(skin.ink, 0.07f)
            HV.put(p, tile(ls, fill, if (cell.next) null else HV.withAlpha(skin.cardStroke, 0.45f)), x, PANEL_CELL_TOP, tw, 72f)
        }
    }

    /**
     * The dock, on the kit's arithmetic: what fits in the band is drawn at the band's own width, and a list longer than
     * that scrolls rather than shrinking a tile below legibility or drawing past the band's edge. See [DockWindow].
     *
     * The band is its own clip box. Every drawn tile is inside it by construction, and the box is what makes a tile in
     * flight - sliding in or out of the window - disappear at the band's edge instead of being drawn over the screen
     * beside it.
     */
    private fun dock(m: HomeModel, skin: HomeSkin) {
        val tileH = 66f
        val allW = 158f
        val gap = 12f
        val left = 32f
        val bandW = edgeR - left
        val win = DockWindow.fit(bandW, allW, gap, DOCK_MIN_W, DOCK_MAX_W, m.dock.size).reveal(dockFirst)
        // The widths in whole pixels, taken from the band itself: `allW + visible * (tile + gap)` is what the row draws,
        // so the tile is the band's own width divided by the count, floored. A dp width rounded up is how a row that
        // fitted in design units crosses its parent by a pixel or two on a denser window.
        val bandPx = context.dp(bandW)
        val allPx = context.dp(allW)
        val gapPx = context.dp(gap)
        val heightPx = context.dp(tileH)
        val tilePx = if (win.visible == 0) 0
                     else minOf(context.dp(win.tileW), (bandPx - allPx - win.visible * gapPx) / win.visible)
        val tileW = if (tilePx <= 0) win.tileW else tilePx / resources.displayMetrics.density
        dockWindow = win.copy(tileW = tileW)
        dockFirst = win.first
        dockGeo = DockGeometry(bandPx, allPx, gapPx, tilePx, context.dp(dockTopY), heightPx)
        dockTiles.clear()
        dockBand.removeAllViews()
        HV.put(stage, dockBand, left, dockTopY, bandW, tileH)
        val openApp = onApp
        val openAll = onAllApps
        // A tile is built for every app, but only the window's are children of the band: a tile that is not drawn cannot
        // take focus, cannot be pressed, and cannot sit outside the band. Moving the window attaches one tile and
        // detaches another; it never rebuilds the dock, so a move cannot lose the handlers the host gave it.
        m.dock.forEachIndexed { i, t ->
            dockTiles[i] = dockTile(t.label, t.iconRes, t.icon, skin, tileW, openApp?.let { go -> { go(t) } })
                .apply { setOnKeyListener { _, kc, ev -> dockKey(i, kc, ev) } }
        }
        val all = dockTile(HomeText.ALL_APPS, "dk_ic_apps", null, skin, allW, openAll)
        dockAllAppsView = all
        placeDock(animate = false)
    }

    /**
     * Draws the window: the all-apps tile where the row's arithmetic puts it, then the window's tiles, and nothing else.
     *
     * [from] is the slide a shift starts from, in tiles: every tile that stays begins that far the other way and eases
     * into its place, and the tile that leaves the window slides out the same distance and then stops being drawn. Its
     * layout never moves, so even mid-slide it is inside the band, and the band's own clip is what cuts it at the edge.
     */
    private fun placeDock(animate: Boolean, from: Float = 0f) {
        val win = dockWindow ?: return
        val g = dockGeo ?: return
        val stepPx = g.tilePx + g.gapPx
        val rowPx = g.allPx + win.visible * stepPx
        val offsetPx = when {
            win.visible == 0 -> g.bandPx - g.allPx
            win.scrolls -> 0
            else -> ((g.bandPx - rowPx) / 2).coerceAtLeast(0)
        }
        dockViews.clear()
        dockAppViews.clear()
        dockAllAppsView?.let { all ->
            all.animate().cancel()
            all.translationX = 0f
            if (all.parent == null) putPx(dockBand, all, offsetPx, 0, g.allPx, g.heightPx) else movePx(all, offsetPx)
            dockViews.add(all)
        }
        for (i in 0 until win.count) {
            val t = dockTiles[i] ?: continue
            if (win.holds(i)) {
                val x = offsetPx + g.allPx + g.gapPx + (win.last - i) * stepPx
                if (t.parent == null) putPx(dockBand, t, x, 0, g.tilePx, g.heightPx) else movePx(t, x)
                if (animate) {
                    t.animate().cancel()
                    t.translationX = from * stepPx
                    t.animate().translationX(0f).setDuration(DOCK_SLIDE_MS)
                        .setInterpolator(DecelerateInterpolator()).start()
                } else {
                    t.animate().cancel()
                    t.translationX = 0f
                }
                dockAppViews.add(t)
                dockViews.add(t)
            } else if (t.parent != null) {
                if (animate) {
                    t.animate().cancel()
                    t.animate().translationX(-from * stepPx).setDuration(DOCK_SLIDE_MS)
                        .setInterpolator(DecelerateInterpolator())
                        .withEndAction { detachDockTile(t, i) }.start()
                } else detachDockTile(t, i)
            }
        }
    }

    /** Puts [v] in [p] at a pixel position with a pixel size, so no rounded dp edge can land outside its parent. */
    private fun putPx(p: FrameLayout, v: View, left: Int, top: Int, w: Int, h: Int) {
        p.addView(v, FrameLayout.LayoutParams(w, h).apply { leftMargin = left; topMargin = top; gravity = Gravity.LEFT or Gravity.TOP })
    }

    private fun movePx(v: View, left: Int) {
        val lp = v.layoutParams as? FrameLayout.LayoutParams ?: return
        if (lp.leftMargin != left) { lp.leftMargin = left; v.layoutParams = lp }
    }

    /**
     * Takes a tile out of the band once its slide is done. It stays in [dockTiles], so the window can bring it back.
     * A second shift may have brought it back before the slide finished, and a tile the window holds now stays.
     */
    private fun detachDockTile(t: View, index: Int) {
        t.animate().cancel()
        t.translationX = 0f
        if (dockWindow?.holds(index) == true) return
        if (t.parent === dockBand) dockBand.removeView(t)
    }

    /**
     * Moves the dock one tile, the way the D-pad asks for it: press left on the leftmost drawn tile and the row slides
     * one tile, with the tile it revealed taking the focus. Returns false when there is nothing further to draw.
     */
    internal fun shiftDock(delta: Int, animate: Boolean = true): Boolean {
        val win = dockWindow ?: return false
        val next = win.reveal(if (delta > 0) win.last + 1 else win.first - 1)
        if (next.first == win.first) return false
        dockWindow = next
        dockFirst = next.first
        placeDock(animate, from = -delta.toFloat())
        dockTiles[if (delta > 0) next.last else next.first]?.requestFocus()
        return true
    }

    /**
     * The key that moves the row: the D-pad on the edge tile the press came from, and only while there is more of the
     * list on that side. At the ends of the list it returns false and the D-pad goes where it always went - on the left,
     * to the all-apps tile, which sits outside the scrolling window and never moves.
     */
    private fun dockKey(index: Int, keyCode: Int, ev: KeyEvent): Boolean {
        if (ev.action != KeyEvent.ACTION_DOWN) return false
        val win = dockWindow ?: return false
        return when {
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT && index == win.last && win.last < win.count - 1 -> shiftDock(1)
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && index == win.first && win.first > 0 -> shiftDock(-1)
            else -> false
        }
    }

    /** Icon centre at tile top + 26, label centre at + 55, label 10.5sp in its own full-line-box row. */
    private fun dockTile(
        label: String, iconName: String, icon: android.graphics.drawable.Drawable?, skin: HomeSkin, w: Float,
        press: (() -> Unit)?
    ): View {
        val c = context
        val f = FrameLayout(c)
        f.contentDescription = label
        f.background = HV.round(HV.withAlpha(skin.ink, 0.07f), 18f, c, HV.withAlpha(skin.cardStroke, 0.5f))
        // A press handler is what makes a tile a control. Without one it is drawn and read, never focused and never
        // pressed, so the D-pad can never land on a tile that answers nothing.
        if (press != null) {
            HV.focusable(f, skin, 18f)
            f.isClickable = true
            f.setOnClickListener { press() }
        }
        if (icon != null) {
            // An installed app's own icon, drawn as it is (not tinted).
            val iv = android.widget.ImageView(c)
            iv.setImageDrawable(icon.constantState?.newDrawable()?.mutate() ?: icon)
            iv.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            HV.put(f, iv, w / 2f - 15f, 24f - 15f, 30f, 30f)
        } else HV.icon(c, iconName, skin.accentSoft)?.let { HV.put(f, it, w / 2f - 13f, 24f - 13f, 26f, 26f) }
        val lab = HV.text(c, label, 10f, skin.ink)
        val d = c.resources.displayMetrics.density
        val lh = HV.heightAt(lab, c.dp(w - 8f)) / d
        HV.put(f, lab, 4f, 51f - lh / 2f, w - 8f, lh)
        return f
    }
}

/** The narrowest a dock tile is drawn. Under this the label is narrower than its own line, so the row scrolls instead. */
private const val DOCK_MIN_W = 160f
/** The widest a dock tile grows: past this a row of two or three tiles reads as panels rather than as an app row. */
private const val DOCK_MAX_W = 300f
/** How long a dock shift takes: short enough to read as one move, long enough not to flicker on a television. */
private const val DOCK_SLIDE_MS = 130L

/** The panel title's own size, the one every panel but the prayer panel still draws at. */
private const val PANEL_TITLE_SP = 11f

/** The floor every text the prayer panel draws is held to: nothing on that panel may be set below it. */
private const val PANEL_FLOOR_SP = 18f

/** Where the prayer cells start: under an 18 sp title, which is a 34 dp line box, in a 106 dp panel with 72 dp cells. */
private const val PANEL_CELL_TOP = 34f
