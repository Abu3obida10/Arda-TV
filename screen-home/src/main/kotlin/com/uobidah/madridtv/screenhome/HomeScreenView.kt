package com.uobidah.madridtv.screenhome

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.uobidah.madridtv.designkit.dp

/**
 * The home screen on the 1280x720 dp stage (the host puts it in the kit's TvStage). It reads one HomeModel and one
 * skin. Rows by y: bar 0..64, cards 74..372, weather and prayer 378..484, dock 494..566, verse slot, ticker slot.
 * The verse is another module: its slot is [verseSlot] and stays empty. The ticker band is drawn here ([ticker]).
 * The middle 40% of the bar is empty on purpose, the dynamic island lives there.
 */
class HomeScreenView(context: Context) : FrameLayout(context) {
    val verseSlot = FrameLayout(context)
    val tickerSlot = FrameLayout(context)
    val ticker = TickerView(context)
    val cardViews = ArrayList<MatchCardView>()
    val dockViews = ArrayList<View>()
    /** The app tiles only, in the same order as the model's dock list. */
    val dockAppViews = ArrayList<View>()
    /** The all-apps tile. */
    var dockAllAppsView: View? = null
    /** Hide the prayer chip while the island announces the same prayer. */
    var prayerChipVisible = true
    /** The weather chip in the bar duplicates the weather panel; false removes it. */
    var weatherChipVisible = false
    /** The verse band is drawn and reserved only when the verse module fills it. Empty, the dock moves into the space. */
    var showVerseSlot = false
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
        set(v) { field = v; build() }
    internal val hdmiChips = ArrayList<View>()
    internal var radioChip: View? = null
    internal var settingsChip: View? = null
    internal var menuChip: View? = null
    private var clockNum: android.widget.TextView? = null
    /** The bar's meridiem, date and hijri date: they change with the clock, not only with a bind. */
    private var clockMer: android.widget.TextView? = null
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
        val tickerH = 50f
        tickerTopY = designH - 26f - tickerH
        val verseH = 46f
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
        val shown = m.cards.take(4)
        val n = shown.size.coerceAtLeast(1)
        val cw = (span - 15f * (n - 1)) / n
        shown.forEachIndexed { i, card ->
            val v = MatchCardView(context)
            v.bind(
                card, skin,
                crestOf(CrestKeys(card.clubSlug, card.clubFotmobId, card.clubYsId)),
                crestOf(CrestKeys(card.oppSlug, card.oppFotmobId, card.oppYsId)),
                cw, ch
            )
            HV.put(stage, v, edgeR - cw - i * (cw + 15f), cardsTop, cw, ch)
            cardViews.add(v)
        }
        weatherPanel(m, skin)
        prayerPanel(m, skin)
        dock(m, skin)
        if (showVerseSlot) HV.put(stage, verseSlot, 30f, verseTop, span, verseH)
        HV.put(stage, tickerSlot, 30f, tickerTopY, span, tickerH)
        ticker.bind(m.ticker, skin, span, m.newsBand.stale, m.newsBand.lastRefreshAgeMs)
        HV.put(stage, ticker, 30f, tickerTopY, span, tickerH)
    }

    /** One focus stop per chip: the frame takes focus and the click; whatever is inside it is inert. */
    private fun chip(h: Float, skin: HomeSkin, inner: View): View {
        inner.isFocusable = false
        inner.isClickable = false
        val f = FrameLayout(context)
        f.background = HV.round(HV.withAlpha(skin.ink, 0.10f), h / 2f, context, HV.withAlpha(skin.cardStroke, 0.5f))
        f.addView(inner, FrameLayout.LayoutParams(-1, -1))
        HV.focusable(f, skin, h / 2f)
        return f
    }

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

    private fun leftRow(m: HomeModel, skin: HomeSkin) {
        val c = context
        val d = c.resources.displayMetrics.density
        val y = 18f; val h = 28f; val gap = 6f
        // The left cluster may use the whole free bar, not half of it: the island pill is ~192 wide and floats over
        // the bar, so it needs its own half-width clear at the centre, not 240 on each side. The rest is the radio
        // chip's, which is what lets the station name be drawn whole instead of trading it against the other chips.
        val avail = designW / 2f - 100f - 8f - 30f
        fun wOf(str: String, sp: Float, bold: Boolean) = HV.widthOf(HV.text(c, str, sp, skin.ink, bold), (300f * d).toInt()) / d
        val settingsW = if (onSettings != null) 32f else 0f
        val searchW = if (onSearch != null) 32f else 0f
        val hdmi = onHdmi
        val radioOn = onRadio != null
        val p = m.prayer as? PrayerModel.Ready
        val next = p?.cells?.firstOrNull { it.next }
        val stripOn = prayerChipVisible && p != null && next != null
        val fixedCount = listOf(settingsW > 0, searchW > 0, hdmi != null, hdmi != null, radioOn, stripOn).count { it }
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
        fun hdmiW(w: Float) = if (hdmi != null) 2 * w else 0f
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
        var x = 30f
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
        if (hdmi != null) for (n in 1..2) {
            val w = hdmiForm
            val full = w >= hdmiFull - 0.01f
            val label = if (full) "HDMI $n" else "$n"
            val ch = chip(h, skin, iconText("dk_ic_hdmi", label, 12f, skin, iconDp = if (full) 13f else if (w >= hdmiNarrow - 0.01f) 18f else 15f))
            ch.contentDescription = "HDMI $n"
            ch.setOnClickListener { hdmi(n) }
            HV.put(stage, ch, x, y, w, h); hdmiChips.add(ch); x += w + gap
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
                // The name whole or not at all: the form above already decided that it fits.
                val label = if (radioForm == 2 && radioName != null) radioName else HomeText.RADIO
                icon?.let { HV.put(r, it, w - 8f - 14f, 8f, 14f, 14f) }
                HV.put(r, HV.text(c, label, 10f, if (playing) skin.ink else skin.inkSoft, playing, Gravity.RIGHT or Gravity.CENTER_VERTICAL), 8f, 0f, box, h)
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
        f.background = HV.round(skin.accent, 15f, c)
        f.isFocusable = false
        f.isClickable = false
        HV.put(f, HV.text(c, p.nextName, 11f, skin.onAccent, true, Gravity.RIGHT or Gravity.CENTER_VERTICAL), sw - 8f - nameW, 0f, nameW, h)
        if (stripTime) HV.put(f, HV.text(c, next.timeText, 10f, skin.onAccent, false, Gravity.RIGHT or Gravity.CENTER_VERTICAL), sw - 8f - nameW - 8f - timeW, 0f, timeW, h)
        val cd = p.countdown
        if (cd != null) {
            // hh:mm:ss in cells as wide as the widest digit's real advance, so nothing moves as the seconds change.
            var cx = 10f
            for (ch in cd) {
                val cw = if (ch == ':') colW else dig
                val t = HV.text(c, ch.toString(), 13f, skin.onAccent, true)
                HV.put(f, t, cx, 0f, cw, h); countdownCells.add(t); cx += cw
            }
            // "متبقي" sits right after the digits, so the number is read as time left, not as the clock.
            HV.put(f, HV.text(c, HomeText.PRAYER_REMAINING, 10f, skin.onAccent, false, Gravity.CENTER), cx + 6f, 0f, remW, h)
        }
        HV.put(stage, f, x, y, sw, h)
    }

    private fun bar(m: HomeModel, skin: HomeSkin) {
        val c = context
        leftRow(m, skin)
        // Right side: menu, clock, date. The band x 400..880 stays empty.
        // The description goes on the chip itself: chip() is the view HV.focusable makes focusable and clickable, so it
        // is the one the D-pad OK lands on. A description on the icon inside it names a child nothing can press.
        val menu = FrameLayout(c).apply { contentDescription = HomeText.MENU }
        HV.icon(c, "hm_ic_menu", skin.ink)?.let { menu.addView(it, FrameLayout.LayoutParams(c.dp(17f), c.dp(17f), Gravity.CENTER)) }
        onMenu?.let { go -> val mc = chip(32f, skin, menu); mc.setOnClickListener { go() }; HV.put(stage, mc, edgeR - 32f, 16f, 32f, 32f); menuChip = mc }
        val parts = m.status.clockText.split(" ")
        val num = HV.text(c, parts[0], 34f, skin.ink, display = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        val mer = HV.text(c, parts.getOrNull(1).orEmpty(), 13f, skin.accentSoft, bold = true, gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL)
        val d = c.resources.displayMetrics.density
        val widest = HV.text(c, parts[0].map { if (it.isDigit()) '0' else it }.joinToString(""), 34f, skin.ink, display = true)
        val nw = maxOf(HV.widthOf(num, c.dp(200f)), HV.widthOf(widest, c.dp(200f))); val nh = HV.heightAt(num, nw)
        clockNum = num
        val mw = if (parts.size > 1) HV.widthOf(mer, c.dp(40f)) else 0; val mh = HV.heightAt(mer, maxOf(mw, 1))
        clockMer = if (mw > 0) mer else null
        val clockR = edgeR - 44f
        val numLeft = clockR - nw / d
        HV.put(stage, num, numLeft, 26f - nh / d / 2f, nw / d, nh / d)
        if (mw > 0) HV.put(stage, mer, numLeft - 4f - mw / d, 26f + nh / d / 2f - mh / d - 5f, mw / d, mh / d)
        val dateRight = numLeft - 4f - mw / d - 14f
        val bandR = designW / 2f + 244f
        val dateW = dateRight - bandR
        // The bar is 64 units tall and the date block is centred on 26. On a 4:3 window the design surface is only 960
        // units wide, the date column is thin, the date wraps to more lines than the band holds, and the block was drawn
        // from y=-7 - above the top of the screen - with the hijri line crossing into the reserved band. The block is
        // measured at a smaller size until it fits, and its top is clamped inside the band whatever it measures.
        var dateSize = 12f
        var date = HV.text(c, m.status.dateText, dateSize, skin.ink, bold = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        var dh = HV.heightAt(date, c.dp(dateW))
        var hij = m.status.hijriText?.let { HV.text(c, it, 10f, skin.inkSoft, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL) }
        var hh = hij?.let { HV.heightAt(it, c.dp(dateW)) } ?: 0
        while (dateSize > 8f && (dh + hh) / d > 58f) {
            dateSize -= 1f
            date = HV.text(c, m.status.dateText, dateSize, skin.ink, bold = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
            dh = HV.heightAt(date, c.dp(dateW))
            hij = m.status.hijriText?.let { HV.text(c, it, 10f, skin.inkSoft, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL) }
            hh = hij?.let { HV.heightAt(it, c.dp(dateW)) } ?: 0
        }
        val blockH = (dh + hh) / d
        val top = (26f - blockH / 2f).coerceIn(2f, (62f - blockH).coerceAtLeast(2f))
        HV.put(stage, date, bandR, top, dateW, dh / d)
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
        val parts = m.status.clockText.split(" ")
        clockNum?.text = parts[0]
        clockMer?.text = parts.getOrNull(1).orEmpty()
        dateView?.text = m.status.dateText
        hijriView?.text = m.status.hijriText ?: ""
        val p = m.prayer as? PrayerModel.Ready ?: return
        val cd = p.countdown ?: return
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

    private fun panel(x: Float, w: Float, title: String, sub: String?, skin: HomeSkin): FrameLayout {
        val c = context
        val p = FrameLayout(c)
        p.background = HV.round(HV.withAlpha(skin.card, 0.85f), 14f, c, HV.withAlpha(skin.cardStroke, 0.5f))
        HV.clip(p)
        HV.put(stage, p, x, panelTopY, w, 106f)
        val t = HV.text(c, title, 11f, skin.accentSoft, bold = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        HV.put(p, t, w - 12f - 200f, 4f, 200f, null)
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
        val p = panel(30f + pw.first + 12f, pw.second, HomeText.PRAYER_TITLE, null, skin)
        val pr = m.prayer
        if (pr !is PrayerModel.Ready) {
            HV.put(p, HV.text(c, HomeText.PRAYER_UNAVAILABLE, 12f, skin.inkSoft), 12f, 32f, panelW().second - 24f, 56f)
            return
        }
        val tw = (pw.second - 24f - 4 * 8f) / 5f
        pr.cells.take(5).forEachIndexed { i, cell ->
            val ink = if (cell.next) skin.onAccent else skin.ink
            val timeInk = if (cell.next) skin.onAccent else skin.accentSoft
            val ls = arrayListOf<View>(
                HV.text(c, cell.name, 11f, ink, bold = true),
                HV.text(c, cell.timeText, 14f, timeInk, bold = true)
            )
            if (cell.next && pr.countdown != null) ls.add(HV.text(c, HomeText.PRAYER_REMAINING + " " + pr.countdown, 9f, skin.onAccent).also { countdownView = it })
            val x = 12f + (4 - i) * (tw + 8f)
            val fill = if (cell.next) skin.accent else HV.withAlpha(skin.ink, 0.07f)
            HV.put(p, tile(ls, fill, if (cell.next) null else HV.withAlpha(skin.cardStroke, 0.45f)), x, 28f, tw, 72f)
        }
    }

    private fun dock(m: HomeModel, skin: HomeSkin) {
        val top = dockTopY
        val tileH = 66f
        val allW = 158f
        val gap = 12f
        val left = 32f
        val room = edgeR - left - allW - gap // what the app tiles may use
        // Tiles are 120dp wide while they fit, shrink to 84dp, and past that the row stops: all-apps holds the rest.
        val maxN = ((room + gap) / (84f + gap)).toInt().coerceAtLeast(0)
        val apps = m.dock.take(maxN)
        val n = apps.size
        // Few apps stretch up to 160 wide rather than leaving a run of empty band beside one 120 tile; with a full row
        // they stay at 120.
        val tileW = if (n == 0) 120f else minOf(160f, (room - gap * (n - 1)) / n)
        // One contiguous run from the right edge: the app tiles, then all-apps right after the last one.
        apps.forEachIndexed { i, t ->
            val tile = dockTile(t.label, t.iconRes, t.icon, skin, tileW).apply {
                isClickable = true
                setOnClickListener { onApp?.invoke(t) }
            }
            HV.put(stage, tile, edgeR - tileW - i * (tileW + gap), top, tileW, tileH)
            dockAppViews.add(tile)
        }
        val allX = edgeR - n * (tileW + gap) - allW
        val all = dockTile(HomeText.ALL_APPS, "dk_ic_apps", null, skin, allW).apply {
            isClickable = true
            setOnClickListener { onAllApps?.invoke() }
        }
        dockAllAppsView = all
        HV.put(stage, all, allX, top, allW, tileH)
    }

    /** Icon centre at tile top + 26, label centre at + 55, label 10.5sp in its own full-line-box row. */
    private fun dockTile(label: String, iconName: String, icon: android.graphics.drawable.Drawable?, skin: HomeSkin, w: Float): View {
        val c = context
        val f = FrameLayout(c)
        f.contentDescription = label
        f.background = HV.round(HV.withAlpha(skin.ink, 0.07f), 18f, c, HV.withAlpha(skin.cardStroke, 0.5f))
        HV.focusable(f, skin, 18f)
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
        dockViews.add(f)
        return f
    }
}
