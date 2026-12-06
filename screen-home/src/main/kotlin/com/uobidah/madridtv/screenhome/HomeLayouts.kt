package com.uobidah.madridtv.screenhome

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.RowFit
import com.uobidah.madridtv.designkit.dp
import kotlin.math.roundToInt

/**
 * Candidate home layouts for the user to choose from. They read the same HomeModel and HomeSkin as [HomeScreenView] and
 * fill any aspect the same way (720dp high, as wide as the window asks, uniform scale). They differ in structure, not colour.
 */
abstract class AltHomeView(context: Context) : FrameLayout(context) {
    internal val stage = FrameLayout(context)
    internal var designW = 1280f
        private set
    internal var designH = 720f
        private set
    private var scale = 1f
    protected var model: HomeModel? = null
    protected var skin: HomeSkin? = null
    protected var crestOf: (CrestKeys) -> Drawable? = { null }
    val dockViews = ArrayList<View>()
    /** What a dock tile opens. Null means the host wired nothing, and then no tile is drawn: never a dead focus stop. */
    var onApp: ((DockTile) -> Unit)? = null
    var onAllApps: (() -> Unit)? = null
    val ticker = TickerView(context)
    protected val edgeR get() = designW - 32f

    init { layoutDirection = LAYOUT_DIRECTION_LTR; HV.clip(this); HV.clip(stage); addView(stage, LayoutParams(-2, -2)) }

    fun bind(m: HomeModel, skin: HomeSkin, crest: (CrestKeys) -> Drawable? = { null }) { model = m; this.skin = skin; crestOf = crest; rebuild() }

    protected abstract fun build(m: HomeModel, s: HomeSkin)

    private fun rebuild() {
        val m = model ?: return; val s = skin ?: return
        stage.removeAllViews(); dockViews.clear()
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(s.bgTop, s.bgBottom))
        build(m, s)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec); val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        if (w <= 0 || h <= 0) return
        val d = resources.displayMetrics.density
        val s = minOf(h / (720f * d), w / (1280f * d))
        val wd = Math.round(w / (s * d) * 2f) / 2f; val hd = Math.round(h / (s * d) * 2f) / 2f
        scale = s
        if (wd != designW || hd != designH) { designW = wd; designH = hd; rebuild() }
        stage.measure(MeasureSpec.makeMeasureSpec(context.dp(designW), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(context.dp(designH), MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        stage.layout(0, 0, context.dp(designW), context.dp(designH))
        stage.pivotX = 0f; stage.pivotY = 0f; stage.scaleX = scale; stage.scaleY = scale
    }

    // ---- shared pieces ----

    protected fun glass(p: FrameLayout, x: Float, y: Float, w: Float, h: Float, s: HomeSkin, r: Float = 14f, fill: Int = HV.withAlpha(s.card, 0.85f)): FrameLayout {
        val f = FrameLayout(context)
        f.background = HV.round(fill, r, context, HV.withAlpha(s.cardStroke, 0.5f)); HV.clip(f)
        HV.put(p, f, x, y, w, h); return f
    }

    /** Lines stacked and centred, each as tall as its text. */
    protected fun col(lines: List<View>): LinearLayout {
        val c = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; layoutDirection = LAYOUT_DIRECTION_LTR }
        lines.forEach { c.addView(it, LinearLayout.LayoutParams(-1, -2)) }; return c
    }

    protected fun txt(s: String, sp: Float, color: Int, bold: Boolean = false, g: Int = Gravity.CENTER, display: Boolean = false) = HV.text(context, s, sp, color, bold, g, display = display)

    protected fun iconRes(i: WeatherIcon) = when (i) {
        WeatherIcon.SUN -> "dk_ic_sun"; WeatherIcon.CLOUD -> "dk_ic_cloud"; WeatherIcon.PARTLY -> "hm_ic_partly"
        WeatherIcon.FOG -> "hm_ic_fog"; WeatherIcon.RAIN -> "hm_ic_rain"; WeatherIcon.SNOW -> "hm_ic_snow"; WeatherIcon.STORM -> "hm_ic_storm"
    }

    /** The candidate layouts' bar draws its chips through the same builder the home uses. */
    private fun chip(h: Float, s: HomeSkin, inner: View): View = HomeChips.build(context, h, s, null, inner)

    /** Top bar: settings and HDMI on the left, menu, clock and date on the right. The middle band stays empty. */
    protected fun bar(m: HomeModel, s: HomeSkin) {
        val c = context
        val st = FrameLayout(c).apply { contentDescription = HomeText.SETTINGS }
        HV.icon(c, "dk_ic_settings", s.ink)?.let { st.addView(it, LayoutParams(c.dp(16f), c.dp(16f), Gravity.CENTER)) }
        HV.put(stage, chip(32f, s, st), 30f, 16f, 38f, 32f)
        listOf("HDMI 1", "HDMI 2").forEachIndexed { i, t ->
            val row = LinearLayout(c).apply { gravity = Gravity.CENTER; layoutDirection = LAYOUT_DIRECTION_LTR }
            row.addView(txt(t, 13f, s.ink, true)); HV.icon(c, "dk_ic_hdmi", s.accentSoft)?.let { row.addView(it, LinearLayout.LayoutParams(c.dp(14f), c.dp(14f)).apply { marginStart = c.dp(4f) }) }
            HV.put(stage, chip(32f, s, row), 76f + i * 88f, 16f, 82f, 32f)
        }
        val menu = FrameLayout(c).apply { contentDescription = HomeText.MENU }
        HV.icon(c, "hm_ic_menu", s.ink)?.let { menu.addView(it, LayoutParams(c.dp(18f), c.dp(18f), Gravity.CENTER)) }
        HV.put(stage, chip(34f, s, menu), edgeR - 34f, 15f, 34f, 34f)
        val parts = m.status.clockText.split(" ")
        val num = HV.text(c, parts[0], 42f, s.ink, display = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        val mer = HV.text(c, parts.getOrNull(1).orEmpty(), 16f, s.accentSoft, bold = true, gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL)
        val d = c.resources.displayMetrics.density
        val nw = HV.widthOf(num, c.dp(160f)); val nh = HV.heightAt(num, nw)
        val mw = if (parts.size > 1) HV.widthOf(mer, c.dp(40f)) else 0; val mh = HV.heightAt(mer, maxOf(mw, 1))
        val numLeft = edgeR - 44f - nw / d
        HV.put(stage, num, numLeft, 32f - nh / d / 2f, nw / d, nh / d)
        if (mw > 0) HV.put(stage, mer, numLeft - 4f - mw / d, 32f + nh / d / 2f - mh / d - 6f, mw / d, mh / d)
        val dateRight = numLeft - 4f - mw / d - 14f
        val bandR = designW / 2f + 244f
        val dateW = dateRight - bandR
        val date = HV.text(c, m.status.dateText, 14f, s.ink, bold = true, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        val dh = HV.heightAt(date, c.dp(dateW))
        val hij = m.status.hijriText?.let { HV.text(c, it, 11f, s.inkSoft, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL) }
        val hh = hij?.let { HV.heightAt(it, c.dp(dateW)) } ?: 0
        val top = 32f - (dh + hh) / d / 2f
        HV.put(stage, date, bandR, top, dateW, dh / d)
        hij?.let { HV.put(stage, it, bandR, top + dh / d, dateW, hh / d) }
    }

    /** Apps only: a contiguous run from the right edge, then all-apps. Compact horizontal tiles, 44dp high. */
    protected fun dockRow(m: HomeModel, s: HomeSkin, y: Float, rightEdge: Float, room: Float) {
        val gap = 10f; val allW = 150f
        val maxN = ((room - allW) / (132f + gap)).toInt().coerceAtLeast(0)
        val apps = m.dock.take(maxN)
        // The tiles fill the band, up to a 300 ceiling each, and the leftover centres when the ceiling bites. 132 is the
        // floor, so a tile never shrinks below the width this row has always drawn.
        val tw = if (apps.isEmpty()) 132f else ((room - allW - apps.size * gap) / apps.size).coerceIn(132f, 300f)
        fun tile(label: String, icon: Drawable?, name: String, w: Float, x: Float, press: (() -> Unit)?) {
            val f = FrameLayout(context); f.contentDescription = label
            f.background = HV.round(HV.withAlpha(s.ink, 0.07f), 14f, context, HV.withAlpha(s.cardStroke, 0.5f))
            // Drawn always, a focus stop only when it has something to do: the same rule the default dock follows.
            if (press != null) {
                HV.focusable(f, s, 14f)
                f.isClickable = true
                f.setOnClickListener { press() }
            }
            if (icon != null) {
                val iv = ImageView(context).apply { setImageDrawable(icon.constantState?.newDrawable()?.mutate() ?: icon); scaleType = ImageView.ScaleType.FIT_CENTER }
                HV.put(f, iv, w - 36f, 8f, 28f, 28f)
            } else HV.icon(context, name, s.accentSoft)?.let { HV.put(f, it, w - 34f, 10f, 24f, 24f) }
            val t = HV.text(context, label, 11f, s.ink, gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
            val th = HV.heightAt(t, context.dp(w - 50f)) / context.resources.displayMetrics.density
            HV.put(f, t, 8f, 22f - th / 2f, w - 46f, th)
            HV.put(stage, f, x, y, w, 44f); dockViews.add(f)
        }
        val openApp = onApp
        val openAll = onAllApps
        // The run is centred in its band rather than pinned to the right edge: pinned, a five-app dock and the all-apps
        // tile use 860 of the 1497 band at his window and leave one wide empty strip beside them.
        val runW = apps.size * (tw + gap) + allW
        val runLeft = rightEdge - room + (room - runW) / 2f
        apps.forEachIndexed { i, a ->
            tile(a.label, a.icon, a.iconRes, tw, runLeft + allW + gap + (apps.size - 1 - i) * (tw + gap), openApp?.let { go -> { go(a) } })
        }
        tile(HomeText.ALL_APPS, null, "dk_ic_apps", allW, runLeft, openAll)
    }

    protected fun tickerBand(m: HomeModel, s: HomeSkin, y: Float) {
        val span = edgeR - 30f
        ticker.bind(m.ticker, s, span); HV.put(stage, ticker, 30f, y, span, 50f)
    }

    /** The match to lead with: a live one, else the first upcoming, else the first card. */
    protected fun lead(m: HomeModel): CardModel? = m.cards.firstOrNull { it.state == CardState.LIVE } ?: m.cards.firstOrNull { it.state == CardState.UPCOMING } ?: m.cards.firstOrNull()
}

/**
 * Layout 1, "matches first": the three match cards are the screen, tall and wide. Weather and prayer times are one
 * compact rail under them. Apps and the ticker are one line each below. No panels, no tiles.
 */
class MatchesFirstHomeView(context: Context) : AltHomeView(context) {
    val cardViews = ArrayList<MatchCardView>()

    override fun build(m: HomeModel, s: HomeSkin) {
        cardViews.clear()
        bar(m, s)
        // The row is always three club cards: a club without a fixture keeps its place and draws its own empty state,
        // so the column count cannot move. RowFit gives the width and the gaps, and the gaps take the remainder, so the
        // row reaches the edge exactly. What gives on a surface too narrow for three cards is the card's own content,
        // not a column.
        val span = edgeR - 30f
        val row = RowFit.fit(span.roundToInt(), 3, 15)
        val cw = row.card.toFloat()
        var cardRight = edgeR
        m.cards.take(3).forEachIndexed { i, card ->
            val v = MatchCardView(context)
            v.bind(card, s, crestOf(CrestKeys(card.clubSlug, card.clubFotmobId, card.clubYsId, card.clubCrestUrl)), crestOf(CrestKeys(card.oppSlug, card.oppFotmobId, card.oppYsId, card.oppCrestUrl)), cw, 380f)
            HV.put(stage, v, cardRight - cw, 72f, cw, 380f); cardViews.add(v)
            cardRight -= cw + (row.gaps.getOrNull(i) ?: 0)
        }
        rail(m, s, 464f)
        dockRow(m, s, 570f, edgeR, span)
        tickerBand(m, s, 644f)
    }

    /** One strip: now and the next three days on the right, five prayers on the left. */
    private fun rail(m: HomeModel, s: HomeSkin, y: Float) {
        val span = edgeR - 30f; val h = 92f
        val box = glass(stage, 30f, y, span, h, s)
        var x = span - 12f
        val w = m.weather
        if (w is WeatherModel.Ready) {
            val cells = ArrayList<Triple<String, WeatherIcon?, String>>()
            cells.add(Triple(m.placeName ?: "الآن", w.icon, w.tempText))
            m.forecast.take(3).forEach { cells.add(Triple(it.label, it.icon, it.maxText)) }
            cells.forEachIndexed { i, (label, icon, temp) ->
                val cwid = if (i == 0) 110f else 84f
                val l = ArrayList<View>()
                l.add(txt(label, 10f, s.inkSoft))
                val row = LinearLayout(context).apply { gravity = Gravity.CENTER; layoutDirection = LAYOUT_DIRECTION_LTR }
                row.addView(txt(temp, 18f, s.accentSoft, display = true))
                icon?.let { ic -> HV.icon(context, iconRes(ic), s.accentSoft)?.let { row.addView(it, LinearLayout.LayoutParams(context.dp(16f), context.dp(16f)).apply { marginStart = context.dp(4f) }) } }
                l.add(row)
                HV.put(box, col(l), x - cwid, 6f, cwid, h - 12f); x -= cwid
            }
        } else {
            HV.put(box, txt(HomeText.WEATHER_UNAVAILABLE, 13f, s.inkSoft), x - 300f, 6f, 300f, h - 12f); x -= 300f
        }
        // Divider
        val dv = View(context).apply { setBackgroundColor(HV.withAlpha(s.cardStroke, 0.5f)) }
        HV.put(box, dv, x - 8f, 12f, 1f, h - 24f); x -= 20f
        val p = m.prayer
        if (p is PrayerModel.Ready) {
            val n = p.cells.take(5).size
            val gap = 6f; val tw = (x - 12f - gap * (n - 1)) / n
            p.cells.take(5).forEachIndexed { i, cell ->
                val ink = if (cell.next) s.onAccent else s.ink
                val tcol = if (cell.next) s.onAccent else s.accentSoft
                val ls = arrayListOf<View>(txt(cell.name, 12f, ink, true), txt(cell.timeText, 17f, tcol, true))
                // The countdown is a time, so it is printed in the same digits as the prayer times beside it: the chip and the
                // number under it may not disagree on their numeral system.
                if (cell.next && p.countdown != null) ls.add(HV.digits(context, HomeText.PRAYER_REMAINING + " " + p.countdown, 10f, ink))
                val t = col(ls)
                t.background = HV.round(if (cell.next) s.accent else HV.withAlpha(s.ink, 0.07f), 12f, context)
                HV.focusable(t, s, 12f)
                HV.put(box, t, x - tw - i * (tw + gap), 6f, tw, h - 12f)
            }
        } else HV.put(box, txt(HomeText.PRAYER_UNAVAILABLE, 13f, s.inkSoft), 12f, 6f, x - 12f, h - 12f)
    }
}

/**
 * A score as three views in a left-to-right row: the opponent's digit, the dash, the club's digit.
 *
 * The kit's text is an RTL paragraph, so a single "1 - 4" string reorders to "4 - 1" and the digit nearest the club
 * stops being the club's. Separate views cannot be reordered, which is the rule [MatchCardView]'s score already keeps.
 */
internal class ScoreRow(c: Context, sp: Float, ink: Int) : LinearLayout(c) {
    val opp: TextView = HV.text(c, "", sp, ink, display = true)
    val dash: TextView = HV.text(c, "-", sp, ink, display = true)
    val club: TextView = HV.text(c, "", sp, ink, display = true)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_LTR
        addView(opp, LinearLayout.LayoutParams(-2, -2))
        addView(dash, LinearLayout.LayoutParams(-2, -2).apply { marginStart = c.dp(3f) })
        addView(club, LinearLayout.LayoutParams(-2, -2).apply { marginStart = c.dp(3f) })
    }

    fun show(oppScore: Int, clubScore: Int) {
        opp.text = oppScore.toString()
        club.text = clubScore.toString()
    }
}

/** One strip's score with the match it belongs to, so a test can hold the strip and the card to the same answer. */
internal class StripScore(val card: CardModel, val row: ScoreRow)

/**
 * Layout 2, "next match hero": a vertical stack. The next match is one large block, the other matches are a row of
 * slim strips under it, and weather and prayer times are a column beside the hero. Apps and the ticker sit below.
 */
class HeroHomeView(context: Context) : AltHomeView(context) {
    val cardViews = ArrayList<MatchCardView>()
    internal val stripScores = ArrayList<StripScore>()

    override fun build(m: HomeModel, s: HomeSkin) {
        cardViews.clear()
        stripScores.clear()
        bar(m, s)
        val span = edgeR - 30f
        val sideW = 410f
        val heroW = span - sideW - 14f
        val heroX = edgeR - heroW
        val hero = lead(m)
        if (hero != null) {
            val v = MatchCardView(context)
            v.bind(hero, s, crestOf(CrestKeys(hero.clubSlug, hero.clubFotmobId, hero.clubYsId, hero.clubCrestUrl)), crestOf(CrestKeys(hero.oppSlug, hero.oppFotmobId, hero.oppYsId, hero.oppCrestUrl)), heroW, 346f)
            HV.put(stage, v, heroX, 72f, heroW, 346f); cardViews.add(v)
        }
        val others = m.cards.filter { it !== hero }.take(3)
        val mw = (heroW - 10f * (others.size - 1).coerceAtLeast(0)) / others.size.coerceAtLeast(1)
        others.forEachIndexed { i, c -> mini(c, s, heroX + heroW - mw - i * (mw + 10f), 428f, mw, 124f) }
        side(m, s, 30f, 72f, sideW, 456f)
        dockRow(m, s, 584f, edgeR, span)
        tickerBand(m, s, 644f)
    }

    private fun crestView(card: CardModel, club: Boolean): View? {
        val d = (if (club) crestOf(CrestKeys(card.clubSlug, card.clubFotmobId, card.clubYsId, card.clubCrestUrl)) else crestOf(CrestKeys(card.oppSlug, card.oppFotmobId, card.oppYsId, card.oppCrestUrl))) ?: return null
        return ImageView(context).apply { setImageDrawable(d); scaleType = ImageView.ScaleType.FIT_CENTER }
    }

    /** A slim match strip: club on the right, opponent on the left, score or kickoff between. */
    private fun mini(card: CardModel, s: HomeSkin, x: Float, y: Float, w: Float, h: Float) {
        val b = glass(stage, x, y, w, h, s, 14f)
        HV.focusable(b, s, 14f)
        fun side(name: String?, club: Boolean, right: Boolean) {
            val cx = if (right) w - 12f - 104f else 12f
            crestView(card, club)?.let { HV.put(b, it, cx + 34f, 10f, 36f, 36f) }
            // A side the feed does not name draws no name: the slot stays empty rather than carrying a word of ours.
            val t = name?.let { HV.text(context, it, 13f, s.ink, true) } ?: return
            val th = HV.heightAt(t, context.dp(104f)) / context.resources.displayMetrics.density
            HV.put(b, t, cx, 52f, 104f, th)
        }
        side(card.clubName, true, true); side(card.oppName, false, false)
        // The club's scorers in their own band under the names: as many as fit whole, the rest as +N. Never a cut name,
        // and never over the score, which is why the strip is taller than its names need.
        val sc = card.clubScorers
        if (sc.isNotEmpty()) {
            val d = context.resources.displayMetrics.density
            val avail = w - 24f
            val band = h - 28f
            fun nameH(n: String?) = n?.let { HV.heightAt(HV.text(context, it, 13f, s.ink, true), context.dp(104f)) / d } ?: 0f
            val namesEnd = 52f + maxOf(nameH(card.clubName), nameH(card.oppName))
            if (namesEnd <= band - 2f) {
                fun line(list: List<ScorerModel>, extra: String) = list.joinToString(" \u00B7 ") { it.name + " " + it.minute + "'" } + extra
                var label: String? = null
                for (n in sc.size downTo 1) {
                    val cand = line(sc.take(n), if (n < sc.size) "  +" + (sc.size - n) else "")
                    if (HV.widthOf(txt(cand, 11f, s.inkSoft), context.dp(avail)) / d <= avail) { label = cand; break }
                }
                // A scorer line that no full form fits is still a line: the count alone is drawn rather than dropped, and
                // the box is the height the type asks for, so a form that wraps keeps its second line.
                val v = txt(label ?: ("+" + sc.size), 11f, s.inkSoft, g = Gravity.RIGHT or Gravity.CENTER_VERTICAL)
                HV.put(b, v, 12f, band, avail, maxOf(24f, HV.heightAt(v, context.dp(avail)) / d))
            }
        }
        val cw = w - 2 * 120f
        val mid = ArrayList<View>()
        card.pill?.let { p -> mid.add(txt(p, 10f, if (card.state == CardState.LIVE) s.live else s.accentSoft, true)) }
        when {
            card.clubScore != null && card.oppScore != null -> {
                val row = ScoreRow(context, 24f, s.ink).apply { show(card.oppScore, card.clubScore) }
                mid.add(row)
                stripScores.add(StripScore(card, row))
            }
            card.kickoffText != null -> mid.add(txt(card.kickoffText, 20f, s.accentSoft, display = true))
            // No score and no kickoff time: the middle stays empty. A word here would be ours, not the feed's.
        }
        HV.put(b, col(mid), 120f, 6f, cw, h - 12f)
    }

    /** Weather on top, prayer times as a column of rows beneath. */
    private fun side(m: HomeModel, s: HomeSkin, x: Float, y: Float, w: Float, h: Float) {
        val wh = 132f
        val wb = glass(stage, x, y, w, wh, s)
        HV.put(wb, txt(m.placeName ?: "", 11f, s.inkDim, g = Gravity.LEFT or Gravity.CENTER_VERTICAL), 12f, 6f, 150f, null)
        HV.put(wb, txt("الطقس", 12f, s.accentSoft, true, Gravity.RIGHT or Gravity.CENTER_VERTICAL), w - 12f - 120f, 6f, 120f, null)
        val wt = m.weather
        if (wt is WeatherModel.Ready) {
            val big = LinearLayout(context).apply { gravity = Gravity.CENTER; layoutDirection = LAYOUT_DIRECTION_LTR }
            big.addView(txt(wt.tempText, 36f, s.ink, display = true))
            wt.icon?.let { ic -> HV.icon(context, iconRes(ic), s.accentSoft)?.let { big.addView(it, LinearLayout.LayoutParams(context.dp(26f), context.dp(26f)).apply { marginStart = context.dp(6f) }) } }
            val lines = arrayListOf<View>(big); wt.word?.let { lines.add(txt(it, 12f, s.inkSoft)) }
            HV.put(wb, col(lines), w - 12f - 130f, 30f, 130f, wh - 38f)
            val fw = (w - 24f - 130f - 8f - 2 * 6f) / 3f
            m.forecast.take(3).forEachIndexed { i, f ->
                val ls = arrayListOf<View>(txt(f.label, 10f, s.inkSoft), txt(f.maxText, 16f, s.accentSoft, display = true))
                f.word?.let { ls.add(txt(it, 10f, s.inkSoft)) }
                val t = col(ls)
                t.background = HV.round(HV.withAlpha(s.ink, 0.07f), 10f, context, HV.withAlpha(s.cardStroke, 0.4f)); HV.focusable(t, s, 10f)
                HV.put(wb, t, w - 12f - 130f - 8f - fw - i * (fw + 6f), 30f, fw, wh - 38f)
            }
        } else HV.put(wb, txt(HomeText.WEATHER_UNAVAILABLE, 13f, s.inkSoft), 12f, 30f, w - 24f, 60f)
        val py = y + wh + 10f; val ph = h - wh - 10f
        val pb = glass(stage, x, py, w, ph, s)
        HV.put(pb, txt(HomeText.PRAYER_TITLE, 12f, s.accentSoft, true, Gravity.RIGHT or Gravity.CENTER_VERTICAL), w - 12f - 120f, 4f, 120f, null)
        val p = m.prayer
        if (p is PrayerModel.Ready) {
            val rows = p.cells.take(5)
            val rh = (ph - 32f - 6f * (rows.size - 1)) / rows.size
            rows.forEachIndexed { i, cell ->
                val ink = if (cell.next) s.onAccent else s.ink
                val tcol = if (cell.next) s.onAccent else s.accentSoft
                val r = FrameLayout(context)
                r.background = HV.round(if (cell.next) s.accent else HV.withAlpha(s.ink, 0.07f), 10f, context); HV.focusable(r, s, 10f)
                val nm = HV.text(context, cell.name, 14f, ink, true, Gravity.RIGHT or Gravity.CENTER_VERTICAL)
                HV.put(r, nm, w - 24f - 110f - 6f, 0f, 110f, rh)
                val tm = HV.text(context, cell.timeText, 16f, tcol, true, Gravity.LEFT or Gravity.CENTER_VERTICAL)
                HV.put(r, tm, 10f, 0f, 90f, rh)
                if (cell.next && p.countdown != null) HV.put(r, HV.digits(context, HomeText.PRAYER_REMAINING + " " + p.countdown, 10f, ink, gravity = Gravity.CENTER), 100f, 0f, w - 24f - 110f - 100f - 10f, rh)
                HV.put(pb, r, 12f, 28f + i * (rh + 6f), w - 24f, rh)
            }
        } else HV.put(pb, txt(HomeText.PRAYER_UNAVAILABLE, 13f, s.inkSoft), 12f, 40f, w - 24f, 60f)
    }
}
