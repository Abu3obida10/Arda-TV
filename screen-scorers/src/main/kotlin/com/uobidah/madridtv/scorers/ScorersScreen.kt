package com.uobidah.madridtv.scorers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.uobidah.madridtv.designkit.FocusFrame
import com.uobidah.madridtv.designkit.Glyphs
import com.uobidah.madridtv.designkit.Motion
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp

/**
 * The one place this module touches the design kit. Everything below is a kit token or a kit call: the palette slot,
 * the type step, the spacing grid, the radius, the focus ring and the text factory. No raw colour, size or radius
 * lives in this screen, so a theme change or a kit change is a change here and nowhere else.
 */
/**
 * Names go on screen through the kit's fold: it changes only the letters the TV font cannot draw (Joao, Koln) and
 * returns every other name, Arabic included, unchanged. The published string stays the model's own, so search,
 * matching and sorting still use exactly what the feed published.
 */
object ScNames {
    fun of(name: String): String = Glyphs.foldForDisplay(name)
}

object ScUi {
    /** The kit's own floor: nothing renders below 16sp on a 720p panel. */
    const val MIN_SP = Type.MIN

    fun dp(context: Context, value: Float): Int = context.dp(value)

    /** Kit text: Kufi, RTL, Latin digits, no ellipsis, shrinks to the floor and then wraps. */
    fun text(
        context: Context, sp: Float, bold: Boolean, color: Int, maxLines: Int = 1,
        gravity: Int = Gravity.START or Gravity.CENTER_VERTICAL
    ): TextView = Txt.make(context, "", sp, color, bold, maxLines, gravity)
}

typealias ScCrestSource = (fotmobTeamId: String?) -> Drawable?

/** Palette slots by the role they play here. A club colour from a crest is the only colour not from the kit. */
object ScP {
    val BG_TOP = Palette.accent700
    val BG_MID = Palette.accent800
    val BG_BOTTOM = Palette.bgDeep
    val ROW_BG = Palette.card
    val ROW_FOC = Palette.accent700
    val BORDER = Palette.stroke
    val GOLD = Palette.gold400
    val GOLD_INK = Palette.textOnGold
    val RAIL_BG = Palette.bgRaise
    val RAIL_SEL = Palette.cardStrong
    val TEXT = Palette.textPrimary
    val TEXT_SOFT = Palette.textSecondary
    val TEXT_DIM = Palette.textMuted

    fun rect(color: Int, r: Float) = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; cornerRadius = r; setColor(color) }
    fun stroke(color: Int, r: Float, sc: Int, sw: Int) = rect(color, r).apply { setStroke(sw, sc) }
    fun circle(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
    fun screenBg() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(BG_TOP, BG_MID, BG_BOTTOM))

    /** A panel washed with the club colour from the start edge into [base]. The colour comes from the crest itself. */
    fun wash(club: Int, r: Float, base: Int = ROW_BG, alpha: Int = 0x4D): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, intArrayOf((club and 0x00FFFFFF) or (alpha shl 24), base)).apply { cornerRadius = r }

    /** The same wash with a border, for a card that has to read as raised. */
    fun washStroke(club: Int, r: Float, strokeColor: Int, sw: Int, base: Int = ROW_BG, alpha: Int = 0x4D): GradientDrawable =
        wash(club, r, base, alpha).apply { setStroke(sw, strokeColor) }

    /** The kit's focus look: a gold ring, the focus scale and the focused card fill. */
    fun focus(v: View, cornerDp: Float, fill: Int, idleStroke: Int, idleStrokeDp: Float, focusedFill: Int? = null, extra: ((Boolean) -> Unit)? = null) {
        val ctx = v.context
        val r = ctx.dp(cornerDp).toFloat()
        fun apply(f: Boolean) {
            if (f) {
                v.background = rect(focusedFill ?: Palette.accent700, r)
                val glow = stroke(0, r, (Palette.gold500 and 0x00FFFFFF) or (0x44 shl 24), ctx.dp(3f))
                val frame = stroke(0, r, Palette.gold400, ctx.dp(FocusFrame.RING_DP))
                val layers = LayerDrawable(arrayOf(glow, frame)).apply { val i = ctx.dp(3f); setLayerInset(1, i, i, i, i) }
                (v as? FrameLayout)?.foreground = layers
                (v as? LinearLayout)?.foreground = layers
                v.scaleX = Motion.FOCUS_SCALE; v.scaleY = Motion.FOCUS_SCALE
                v.elevation = ctx.dp(Space.S).toFloat()
            } else {
                v.background = stroke(fill, r, idleStroke, ctx.dp(idleStrokeDp))
                (v as? FrameLayout)?.foreground = null
                (v as? LinearLayout)?.foreground = null
                v.scaleX = 1f; v.scaleY = 1f; v.elevation = 0f
            }
        }
        v.setOnFocusChangeListener { _, f -> apply(f); extra?.invoke(f) }
        apply(false)
    }
}

/**
 * هدافو البطولات: two layouts the owner picked between, المنصة and البطاقات, switched from the settings screen and
 * stored in one preference. Both show the top fifteen rows the published bundle carries, split penalties on the
 * scorers tab only, and say "مش متاح" for a competition with no source. No number is ever filled in.
 *
 * The screen itself is the host: it reads the layout choice, builds that layout, and keeps the load-failed state.
 */
class ScorersScreen(context: Context) : FrameLayout(context) {

    var crests: ScCrestSource = { null }

    /** Player photos by FotMob player id. Null draws the initial on a disc, never a blank. */
    var photos: ScCrestSource = { null }
    var onRetry: (() -> Unit)? = null

    /** Called when the viewer asks to leave (D-pad BACK). The host owns what leaving means. */
    var onExit: (() -> Unit)? = null

    /** The app's preference store. Until it is set the default layout is used; nothing is guessed. */
    var store: ScPrefStore? = null

    private var design: ScDesign = ScorersPrefs.DEFAULT
    private var last: List<ScEntry> = emptyList()
    private var lastStale = false
    private var bound = false

    /** The layout on screen right now. */
    val layout: ScDesign get() = design

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
            val exit = onExit
            if (exit != null) { exit.invoke(); return true }
        }
        return super.dispatchKeyEvent(event)
    }

    /** Re-reads the stored layout, for when the settings screen closes. */
    fun refreshLayout() {
        val next = ScorersPrefs.read(store ?: NoStore)
        if (next == design) return
        design = next
        if (bound) render()
    }

    fun bind(list: List<ScEntry>, stale: Boolean = false) {
        design = ScorersPrefs.read(store ?: NoStore)
        last = list
        lastStale = stale
        bound = true
        render()
    }

    /** Shows a given layout without touching the store. For the harness and for the host's own wiring. */
    fun showLayout(next: ScDesign) {
        if (next == design) return
        design = next
        if (bound) render()
    }

    private fun render() {
        val v: ScDesignBase = when (design) {
            ScDesign.PODIUM -> ScorersPodiumScreen(context)
            ScDesign.BARS -> ScorersBarsScreen(context)
            ScDesign.CARDS -> ScorersCardsScreen(context)
        }
        v.crests = crests
        v.photos = photos
        v.stale = lastStale
        v.bind(last)
        removeAllViews()
        addView(v, LayoutParams(-1, -1))
    }

    fun showFailure() {
        bound = false
        removeAllViews()
        val ctx = context
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        col.addView(ScUi.text(ctx, 34f, true, ScP.GOLD, 1).apply { text = ScorersText.LOAD_FAILED }, LinearLayout.LayoutParams(-2, -2))
        val retry = FrameLayout(ctx).apply {
            isFocusable = true; isClickable = true
            tag = "sc-retry"
            setPadding(ScUi.dp(ctx, 32f), ScUi.dp(ctx, 12f), ScUi.dp(ctx, 32f), ScUi.dp(ctx, 12f))
            setOnClickListener { onRetry?.invoke() }
        }
        retry.addView(ScUi.text(ctx, 24f, true, ScP.GOLD_INK, 1).apply { text = ScorersText.RETRY })
        ScP.focus(retry, 26f, ScP.GOLD, ScP.GOLD, 2f)
        col.addView(retry, LinearLayout.LayoutParams(-2, -2).apply { topMargin = ScUi.dp(ctx, 24f) })
        addView(col, LayoutParams(-1, -1))
        retry.requestFocus()
    }

    private object NoStore : ScPrefStore {
        override fun readString(key: String): String? = null
        override fun writeString(key: String, value: String) = Unit
    }
}

/**
 * Shared state of the two layouts the owner picked: which competition, which tab, and the common pieces. Each layout
 * decides the structure; neither changes the data, the RTL direction or the Latin digits.
 */
/** A player photo cut to a circle. Null drawable draws the initial on a disc, never a blank. */
/**
 * A circular avatar. With a drawable it is clipped to the circle, so nothing square can ever show through. Without
 * one it draws the neutral disc and the initial, centred, in a readable colour: never a blank shape.
 */
class RoundPhoto(
    context: Context,
    private val d: Drawable?,
    private val initial: String,
    private val backing: Int = 0,
    private val initialColor: Int = Palette.textPrimary
) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (backing != 0) {
            paint.color = backing
            c.drawCircle(w / 2, h / 2, minOf(w, h) / 2, paint)
        }
        paint.color = ScP.RAIL_SEL
        c.drawCircle(w / 2, h / 2, minOf(w, h) / 2, paint)
        if (d != null) {
            val save = c.save()
            val path = Path().apply { addCircle(w / 2, h / 2, minOf(w, h) / 2, Path.Direction.CW) }
            c.clipPath(path)
            val iw = d.intrinsicWidth.takeIf { it > 0 } ?: width
            val ih = d.intrinsicHeight.takeIf { it > 0 } ?: height
            val sc = maxOf(w / iw, h / ih)
            val dw = (iw * sc).toInt(); val dh = (ih * sc).toInt()
            d.setBounds(((w - dw) / 2).toInt(), 0, ((w - dw) / 2).toInt() + dw, dh)
            d.draw(c)
            c.restoreToCount(save)
        } else {
            paint.color = initialColor; paint.textSize = h * 0.46f; paint.textAlign = android.graphics.Paint.Align.CENTER
            c.drawText(initial, w / 2, h / 2 + paint.textSize * 0.35f, paint)
        }
    }
}

/**
 * A vertical scroller that only ever shows whole rows: its height is rounded down to a multiple of [stridePx], and every
 * scroll (D-pad focus included) lands on a multiple of it. So a row is never cut in half by the panel edge, top or bottom.
 */
class WholeRowScroll(context: Context, private val stridePx: Int) : ScrollView(context) {
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val h = MeasureSpec.getSize(heightSpec)
        val snapped = if (h > stridePx) (h / stridePx) * stridePx else h
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(snapped, MeasureSpec.getMode(heightSpec).let { if (it == MeasureSpec.UNSPECIFIED) it else MeasureSpec.EXACTLY }))
    }

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: android.graphics.Rect): Int {
        val d = super.computeScrollDeltaToGetChildRectOnScreen(rect)
        if (d == 0) return 0
        val target = scrollY + d
        val snapped = if (d > 0) ((target + stridePx - 1) / stridePx) * stridePx else (target / stridePx) * stridePx
        val maxY = ((getChildAt(0)?.height ?: 0) - height).coerceAtLeast(0)
        return minOf(snapped, maxY).coerceAtLeast(0) - scrollY
    }
}

/**
 * The club's own colour, read from the crest the app already draws: the most common strong hue in the image, lifted to
 * a brightness that reads on the dark panel. Nothing is looked up in a colour table and nothing is invented; a crest
 * with no usable colour (no image, a flat white disc) falls back to the app's gold.
 */
object ScAccent {
    fun of(d: Drawable?, fallback: Int = ScP.GOLD): Int {
        val src = (d as? BitmapDrawable)?.bitmap ?: return fallback
        val small = Bitmap.createScaledBitmap(src, 24, 24, true)
        val hsv = FloatArray(3)
        val count = HashMap<Int, Int>()
        val hueSum = HashMap<Int, Float>()
        for (y in 0 until small.height) for (x in 0 until small.width) {
            val px = small.getPixel(x, y)
            if (Color.alpha(px) < 200) continue
            Color.colorToHSV(px, hsv)
            if (hsv[1] < 0.35f || hsv[2] < 0.25f) continue
            val b = (hsv[0] / 15f).toInt().coerceIn(0, 23)
            count[b] = (count[b] ?: 0) + 1
            hueSum[b] = (hueSum[b] ?: 0f) + hsv[0]
        }
        val win = count.maxByOrNull { it.value } ?: return fallback
        if (win.value < 6) return fallback
        val hue = (hueSum[win.key] ?: 0f) / win.value
        return Color.HSVToColor(floatArrayOf(hue, 0.78f, 0.92f))
    }
}

/**
 * Shared state of the two layouts the owner picked: which competition, which tab, and the common pieces. Each layout
 * decides the structure; neither changes the data, the RTL direction or the Latin digits.
 */

abstract class ScDesignBase(context: Context) : FrameLayout(context) {
    var crests: ScCrestSource = { null }
    var photos: ScCrestSource = { null }

    /** True when the screen is showing the saved copy because the last load failed. */
    var stale: Boolean = false
        set(v) { field = v; if (bound) rebuild() }

    protected var entries: List<ScEntry> = emptyList()
    protected var selected = 0
    protected var tab = ScTab.SCORERS
    private var bound = false
    private val accents = HashMap<String, Int>()

    init { layoutDirection = LAYOUT_DIRECTION_RTL; background = ScP.screenBg() }

    fun bind(list: List<ScEntry>, startAt: Int = 0, startTab: ScTab = ScTab.SCORERS) {
        entries = list; selected = startAt.coerceIn(0, (list.size - 1).coerceAtLeast(0)); tab = startTab; bound = true; rebuild()
    }
    protected fun select(i: Int) { if (i != selected) { selected = i; rebuild() } }
    protected fun selectTab(t: ScTab) { if (t != tab) { tab = t; rebuild() } }
    protected abstract fun rebuild()

    protected fun tv(text: String, sp: Float, bold: Boolean = true, color: Int = ScP.TEXT, grav: Int = Gravity.START or Gravity.CENTER_VERTICAL, ltr: Boolean = false): TextView =
        ScUi.text(context, sp, bold, color, 1, gravity = grav).apply {
            this.text = text
            textAlignment = if ((grav and Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.CENTER_HORIZONTAL) TEXT_ALIGNMENT_CENTER else TEXT_ALIGNMENT_VIEW_START
            if (ltr) textDirection = TEXT_DIRECTION_LTR
        }

    protected fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

    protected fun titleBar(): View {
        val ctx = context
        val bar = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bar.addView(View(ctx).apply { background = ScP.rect(ScP.GOLD, ScUi.dp(ctx, 4f).toFloat()) }, lp(ScUi.dp(ctx, 8f), ScUi.dp(ctx, 30f)))
        bar.addView(tv(ScorersText.TITLE, Type.TITLE, true, ScP.GOLD), lp(-2, -2).apply { marginStart = ScUi.dp(ctx, 12f) })
        listOf(ScTab.SCORERS to ScorersText.TAB_SCORERS, ScTab.ASSISTS to ScorersText.TAB_ASSISTS).forEach { (t, label) ->
            val v = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(ScUi.dp(ctx, 28f), 0, ScUi.dp(ctx, 28f), 0); isFocusable = true; isClickable = true; tag = "sc-tab"; setOnClickListener { selectTab(t) } }
            val on = t == tab
            v.addView(tv(label, 22f, true, if (on) ScP.GOLD_INK else ScP.TEXT_SOFT, Gravity.CENTER), lp(-2, -2))
            ScP.focus(v, 24f, if (on) ScP.GOLD else Palette.accent800, if (on) ScP.GOLD else ScP.BORDER, 2f)
            bar.addView(v, lp(-2, ScUi.dp(ctx, 46f)).apply { marginStart = ScUi.dp(ctx, if (t == ScTab.SCORERS) 28f else 10f) })
        }
        bar.addView(View(ctx), lp(0, 1, 1f))
        if (stale) bar.addView(tv(ScorersText.STALE, 18f, false, ScP.TEXT_DIM), lp(-2, -1))
        return bar
    }

    /** The club colour of this row, from its own crest. Cached per team id so a rebuild does not rescan an image. */
    protected fun accent(p: ScPlayer): Int = p.teamId?.let { id -> accents.getOrPut(id) { ScAccent.of(crests(id)) } } ?: ScP.GOLD

    /** Matches played and the value per match, from the published row only. Null when the source gave no matches count. */
    protected fun statsLine(p: ScPlayer): String? {
        val m = p.matches ?: return null
        val per = ScorersFormat.perMatchText(p) ?: return "$m ${ScorersText.MATCH_WORD}"
        return "$m ${ScorersText.MATCH_WORD}  ،  $per"
    }

    @Suppress("UNUSED_PARAMETER")
    protected fun crestView(p: ScPlayer, size: Float): View =
        RoundPhoto(
            context, crests(p.teamId), ScNames.of(p.teamLabel).firstOrNull()?.toString() ?: "",
            backing = Palette.textPrimary, initialColor = Palette.accent900
        )

    protected fun photoView(p: ScPlayer): View = RoundPhoto(context, photos(p.playerId), p.name.firstOrNull()?.toString() ?: "")

    /** The "n penalty goals" text, only on the scorers tab, only when the published row carries the count and it is above zero. */
    protected fun penText(p: ScPlayer): String? = ScorersFormat.penaltyText(p, tab)

    protected fun currentList(): List<ScPlayer> = entries.getOrNull(selected)?.list(tab) ?: emptyList()

    protected fun naPanel(e: ScEntry): View {
        val c = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = ScP.stroke(0x990A1344.toInt(), ScUi.dp(context, 18f).toFloat(), ScP.BORDER, ScUi.dp(context, 1f)) }
        c.addView(tv(ScNames.of(e.name), 30f, true, ScP.GOLD, Gravity.CENTER), lp(-2, -2))
        c.addView(tv(ScorersText.NA, 44f, true, ScP.TEXT_SOFT, Gravity.CENTER), lp(-2, -2).apply { topMargin = ScUi.dp(context, 14f) })
        c.addView(tv(ScorersText.NA_REASON, 22f, false, ScP.TEXT_DIM, Gravity.CENTER), lp(-2, -2).apply { topMargin = ScUi.dp(context, 10f) })
        return c
    }

    protected fun season(e: ScEntry): String? = e.competition.seasonLabel?.takeIf { e.available }?.let { ScorersFormat.latinDigits(it) }
}

/**
 * Layout one, "المنصة": competitions as a strip of chips on top, the top three on a podium with their club colour and
 * their season numbers, ranks four to fifteen in two columns.
 */
class ScorersPodiumScreen(context: Context) : ScDesignBase(context) {
    override fun rebuild() {
        removeAllViews()
        val ctx = context
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ScUi.dp(ctx, 24f), ScUi.dp(ctx, 14f), ScUi.dp(ctx, 24f), ScUi.dp(ctx, 14f)) }
        col.addView(titleBar(), lp(-1, -2))
        val strip = HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; isFocusable = false; layoutDirection = LAYOUT_DIRECTION_RTL }
        val chips = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(ScUi.dp(ctx, 4f), ScUi.dp(ctx, 4f), ScUi.dp(ctx, 4f), ScUi.dp(ctx, 4f)) }
        entries.forEachIndexed { i, e ->
            val v = LinearLayout(ctx).apply { gravity = Gravity.CENTER; setPadding(ScUi.dp(ctx, 20f), 0, ScUi.dp(ctx, 20f), 0); isFocusable = true; isClickable = true; tag = "sc-comp"; setOnClickListener { select(i) } }
            val on = i == selected
            v.addView(tv(ScNames.of(e.name), 20f, true, if (on) ScP.GOLD_INK else if (e.available) ScP.TEXT_SOFT else ScP.TEXT_DIM, Gravity.CENTER), lp(-2, -2))
            ScP.focus(v, 22f, if (on) ScP.GOLD else Palette.accent800, if (on) ScP.GOLD else ScP.BORDER, 2f, ScP.ROW_FOC) { f -> if (f) select(i) }
            chips.addView(v, lp(-2, ScUi.dp(ctx, 44f)).apply { marginEnd = ScUi.dp(ctx, 10f) })
        }
        strip.addView(chips)
        col.addView(strip, lp(-1, ScUi.dp(ctx, 52f)).apply { topMargin = ScUi.dp(ctx, 2f) })
        val e = entries.getOrNull(selected)
        val list = currentList()
        if (e == null) return addView(col, LayoutParams(-1, -1))
        if (list.isEmpty()) {
            col.addView(naPanel(e), lp(-1, 0, 1f).apply { topMargin = ScUi.dp(ctx, 10f) })
        } else {
            val head = LinearLayout(ctx).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = ScP.stroke(0x990A1344.toInt(), ScUi.dp(ctx, 12f).toFloat(), ScP.BORDER, ScUi.dp(ctx, 1f))
                setPadding(ScUi.dp(ctx, 14f), 0, ScUi.dp(ctx, 14f), 0)
            }
            head.addView(tv(ScNames.of(e.name), 26f, true, ScP.TEXT, Gravity.START or Gravity.CENTER_VERTICAL), lp(0, -2, 1f))
            // Who leads, and how deep the list goes: both are the file's own facts.
            list.firstOrNull()?.let { head.addView(tv("${ScorersText.LEADER}  ${ScNames.of(it.name)}", 18f, false, ScP.GOLD), lp(-2, -1).apply { marginEnd = ScUi.dp(ctx, 18f) }) }
            head.addView(tv("${ScorersText.TOP_PREFIX} ${list.size}", 18f, false, ScP.TEXT_DIM), lp(-2, -1).apply { marginEnd = ScUi.dp(ctx, 18f) })
            season(e)?.let { head.addView(tv(it, 20f, false, ScP.TEXT_DIM, ltr = true), lp(-2, -1)) }
            col.addView(head, lp(-1, -2))
            val podium = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
            // RTL: first child is on the right. Order 2nd, 1st, 3rd puts the leader in the middle of the screen.
            val order = listOf(list.getOrNull(1), list.getOrNull(0), list.getOrNull(2))
            order.forEachIndexed { k, p ->
                if (p != null) podium.addView(podiumCard(p, k == 1), lp(0, -1, 1f).apply { marginStart = ScUi.dp(ctx, if (k == 0) 0f else 14f) })
            }
            col.addView(podium, lp(-1, -2).apply { topMargin = ScUi.dp(ctx, 2f) })
            val rest = list.drop(3)
            val grid = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            val perCol = 6
            for (c in 0 until 2) {
                val colV = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                rest.drop(c * perCol).take(perCol).forEach { colV.addView(compactRow(it), lp(-1, 0, 1f).apply { topMargin = ScUi.dp(ctx, 3f) }) }
                grid.addView(colV, lp(0, -1, 1f).apply { if (c == 1) marginEnd = ScUi.dp(ctx, 16f) })
            }
            col.addView(grid, lp(-1, 0, 1f).apply { topMargin = ScUi.dp(ctx, 4f) })
        }
        addView(col, LayoutParams(-1, -1))
    }

    private fun podiumCard(p: ScPlayer, first: Boolean): View {
        val ctx = context
        val c = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL; setPadding(ScUi.dp(ctx, 12f), ScUi.dp(ctx, 8f), ScUi.dp(ctx, 12f), ScUi.dp(ctx, 8f)); isFocusable = true; isClickable = true; tag = "sc-row" }
        // The leader carries a gold ribbon; the other two a bar in their own club colour, read from the crest.
        if (first) {
            val ribbon = FrameLayout(ctx).apply { background = ScP.rect(ScP.GOLD, ScUi.dp(ctx, 6f).toFloat()) }
            ribbon.addView(tv(ScorersText.LEADER, Type.CAPTION, true, ScP.GOLD_INK, Gravity.CENTER), LayoutParams(-2, -2, Gravity.CENTER))
            c.addView(ribbon, lp(-1, -2))
        } else {
            c.addView(View(ctx).apply { background = ScP.rect(accent(p), ScUi.dp(ctx, 3f).toFloat()) }, lp(-1, ScUi.dp(ctx, 5f)))
        }
        val ph = ScUi.dp(ctx, if (first) 52f else 44f)
        val top = FrameLayout(ctx)
        top.addView(photoView(p), LayoutParams(ph, ph, Gravity.CENTER))
        c.addView(top, lp(ph + ScUi.dp(ctx, 16f), ph).apply { topMargin = ScUi.dp(ctx, Space.XS) })
        c.addView(tv(ScNames.of(p.name), if (first) Type.BODY else Type.LABEL, true, ScP.TEXT, Gravity.CENTER, ltr = true), lp(-1, -2))
        c.addView(tv(ScNames.of(p.teamLabel), Type.CAPTION, false, ScP.TEXT_SOFT, Gravity.CENTER), lp(-1, -2))
        val nums = LinearLayout(ctx).apply { gravity = Gravity.CENTER }
        nums.addView(tv(p.value.toString(), if (first) Type.TITLE_L else Type.TITLE, true, ScP.GOLD, Gravity.CENTER), lp(-2, -2))
        penText(p)?.let { nums.addView(tv(it, Type.CAPTION, false, ScP.TEXT_SOFT, Gravity.CENTER), lp(-2, -1).apply { marginStart = ScUi.dp(ctx, 8f) }) }
        statsLine(p)?.let { nums.addView(tv(it, Type.CAPTION, false, ScP.TEXT_DIM, Gravity.CENTER), lp(-2, -1).apply { marginStart = ScUi.dp(ctx, 8f) }) }
        c.addView(nums, lp(-1, -2))
        val idle = ScP.washStroke(accent(p), ScUi.dp(ctx, 18f).toFloat(), if (first) ScP.GOLD else Palette.stroke,
            ScUi.dp(ctx, if (first) 3f else 1f), if (first) Palette.accent600 else ScP.ROW_BG, if (first) 0x66 else 0x4D)
        ScP.focus(c, 18f, if (first) Palette.accent600 else ScP.ROW_BG, if (first) ScP.GOLD else Palette.stroke, if (first) 3f else 1f, ScP.ROW_FOC) { f -> if (!f) c.background = idle }
        c.background = idle
        return c.also { it.contentDescription = p.rank.toString() }
    }

    private fun compactRow(p: ScPlayer): View {
        val ctx = context
        val r = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(ScUi.dp(ctx, 10f), 0, ScUi.dp(ctx, 12f), 0); isFocusable = true; isClickable = true; tag = "sc-row" }
        r.addView(View(ctx).apply { background = ScP.rect(accent(p), ScUi.dp(ctx, 2f).toFloat()) }, lp(ScUi.dp(ctx, 4f), -1).apply { marginEnd = ScUi.dp(ctx, 6f) })
        r.addView(tv(p.rank.toString(), Type.LABEL, true, ScP.GOLD, Gravity.CENTER), lp(ScUi.dp(ctx, 34f), -2))
        // One line per compact row: rank, crest, name, value. Twelve of these share half the panel, so the row
        // cannot hold a second line at Kufi's height; the club is carried by its crest and its colour instead.
        r.addView(tv(ScNames.of(p.name), Type.LABEL, true, ScP.TEXT, ltr = true).also { Txt.fit(it, COMPACT_FLOOR) }, lp(0, -2, 1f))
        r.addView(tv(p.value.toString(), Type.BODY, true, ScP.GOLD, Gravity.CENTER), lp(ScUi.dp(ctx, 54f), -2))
        val idle = ScP.washStroke(accent(p), ScUi.dp(ctx, 12f).toFloat(), Palette.stroke, ScUi.dp(ctx, 1f), ScP.ROW_BG, 0x40)
        ScP.focus(r, 12f, ScP.ROW_BG, Palette.stroke, 1f, ScP.ROW_FOC) { f -> if (!f) r.background = idle }
        r.background = idle
        return r
    }
}

/**
 * Layout two, "البطاقات": a competition switcher with arrows on top and a three by five grid of player cards. The top
 * three carry a gold frame; every card carries its club colour on the edge and the player's season numbers.
 */
class ScorersCardsScreen(context: Context) : ScDesignBase(context) {
    override fun rebuild() {
        removeAllViews()
        val ctx = context
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ScUi.dp(ctx, 24f), ScUi.dp(ctx, 14f), ScUi.dp(ctx, 24f), ScUi.dp(ctx, 14f)) }
        col.addView(titleBar(), lp(-1, -2))
        val e = entries.getOrNull(selected)
        col.addView(switcher(e), lp(-1, -2).apply { topMargin = ScUi.dp(ctx, 8f) })
        if (e != null) {
            val list = currentList()
            if (list.isEmpty()) col.addView(naPanel(e), lp(-1, 0, 1f).apply { topMargin = ScUi.dp(ctx, 10f) })
            else {
                val grid = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                val columns = (0 until 3).map { LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL } }
                list.forEachIndexed { i, p -> columns[i % 3].addView(card(p, top = i < 3), lp(-1, 0, 1f).apply { topMargin = ScUi.dp(ctx, 8f) }) }
                columns.forEachIndexed { c, v -> grid.addView(v, lp(0, -1, 1f).apply { if (c > 0) marginStart = ScUi.dp(ctx, 12f) }) }
                col.addView(grid, lp(-1, 0, 1f))
            }
        }
        addView(col, LayoutParams(-1, -1))
    }

    private fun arrow(label: String, to: Int): View {
        val ctx = context
        val v = LinearLayout(ctx).apply { gravity = Gravity.CENTER; isFocusable = true; isClickable = true; tag = "sc-comp"; setOnClickListener { select(to.coerceIn(0, entries.size - 1)) } }
        v.addView(tv(label, 30f, true, ScP.GOLD, Gravity.CENTER), lp(-2, -2))
        ScP.focus(v, 28f, Palette.accent800, ScP.BORDER, 2f)
        return v
    }

    private fun switcher(e: ScEntry?): View {
        val ctx = context
        val r = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; background = ScP.stroke(ScP.RAIL_BG, ScUi.dp(ctx, 18f).toFloat(), ScP.BORDER, ScUi.dp(ctx, 1f)); setPadding(ScUi.dp(ctx, 10f), ScUi.dp(ctx, 6f), ScUi.dp(ctx, 10f), ScUi.dp(ctx, 6f)) }
        r.addView(arrow(">", selected - 1), lp(ScUi.dp(ctx, 56f), -1))
        val mid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        mid.addView(tv(ScNames.of(e?.name ?: ""), Type.TITLE, true, ScP.GOLD, Gravity.CENTER), lp(-1, -2))
        mid.addView(tv(listOfNotNull(e?.let { season(it) }, "${selected + 1} / ${entries.size}").joinToString("   "), Type.CAPTION, false, ScP.TEXT_DIM, Gravity.CENTER, ltr = true), lp(-1, -2))
        r.addView(mid, lp(0, -1, 1f))
        r.addView(arrow("<", selected + 1), lp(ScUi.dp(ctx, 56f), -1))
        return r
    }

    private fun card(p: ScPlayer, top: Boolean): View {
        val ctx = context
        val c = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(ScUi.dp(ctx, 0f), ScUi.dp(ctx, 4f), ScUi.dp(ctx, 10f), ScUi.dp(ctx, 4f)); isFocusable = true; isClickable = true; tag = "sc-row" }
        c.addView(View(ctx).apply { background = ScP.rect(accent(p), ScUi.dp(ctx, 2f).toFloat()) }, lp(ScUi.dp(ctx, 5f), -1).apply { marginEnd = ScUi.dp(ctx, 10f) })
        val ph = FrameLayout(ctx)
        ph.addView(photoView(p), LayoutParams(ScUi.dp(ctx, 58f), ScUi.dp(ctx, 58f), Gravity.CENTER))
        c.addView(ph, lp(ScUi.dp(ctx, 68f), ScUi.dp(ctx, 72f)))
        val mid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        mid.addView(tv(ScNames.of(p.name), Type.LABEL, true, ScP.TEXT, ltr = true).also { Txt.fit(it, COMPACT_FLOOR) }, lp(-1, -2))
        // One secondary line, so the card holds its height at Kufi's line height.
        // One secondary line: club, then the penalty count when the file publishes one. The season numbers live in
        // the podium and the bars layouts, where the row has the height for them.
        mid.addView(tv(ScNames.of(p.teamLabel), Type.CAPTION, false, ScP.TEXT_SOFT), lp(-1, -2))
        c.addView(mid, lp(0, -1, 1f).apply { marginStart = ScUi.dp(ctx, 6f) })
        val num = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        num.addView(tv(p.value.toString(), if (top) Type.TITLE_L else Type.TITLE, true, ScP.GOLD, Gravity.CENTER), lp(-2, -2))
        if (top) {
            // The number column is narrow, so the chip carries the rank for every top row; the leader is already
            // marked by the gold frame around the whole card.
            val chip = LinearLayout(ctx).apply { gravity = Gravity.CENTER; setPadding(ScUi.dp(ctx, 6f), 0, ScUi.dp(ctx, 6f), 0); background = ScP.rect(ScP.GOLD, ScUi.dp(ctx, 9f).toFloat()) }
            chip.addView(tv("#${p.rank}", Type.CAPTION, true, ScP.GOLD_INK, Gravity.CENTER, ltr = true), lp(-2, -2))
            num.addView(chip, lp(-1, -2))
        } else {
            num.addView(tv("#${p.rank}", Type.CAPTION, false, ScP.TEXT_DIM, Gravity.CENTER, ltr = true), lp(-2, -2))
        }
        c.addView(num, lp(ScUi.dp(ctx, 56f), -1).apply { marginEnd = ScUi.dp(ctx, Space.S) })
        val idle = ScP.washStroke(accent(p), ScUi.dp(ctx, 16f).toFloat(), if (top) ScP.GOLD else Palette.stroke,
            ScUi.dp(ctx, if (top) 2f else 1f), if (top) Palette.accent600 else ScP.ROW_BG, if (top) 0x66 else 0x40)
        ScP.focus(c, 16f, if (top) Palette.accent600 else ScP.ROW_BG, if (top) ScP.GOLD else Palette.stroke, if (top) 2f else 1f, ScP.ROW_FOC) { f -> if (!f) c.background = idle }
        c.background = idle
        return c
    }
}

/**
 * Layout three, "الأعمدة": a competition rail on the right and fifteen bars. Bar length is the count, the gold tail is
 * the penalty goals and the penalty count has its own column. Every row carries its club colour and the season numbers.
 */
/** One rail row, and the scroll stride, so the rail always stops on a whole row. */
private const val RAIL_ROW_DP = 76f

/** Compact rows and bar rows share a panel between many rows, so those two surfaces lower the floor rather than wrap. */
private const val COMPACT_FLOOR = 14f

/** The one surface that lowers the kit's 16sp floor: fifteen rows share a single panel, and no TV can scroll it. */
private const val BARS_FLOOR = 12f

class ScorersBarsScreen(context: Context) : ScDesignBase(context) {
    override fun rebuild() {
        removeAllViews()
        val ctx = context
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ScUi.dp(ctx, 24f), ScUi.dp(ctx, 14f), ScUi.dp(ctx, 24f), ScUi.dp(ctx, 14f)) }
        col.addView(titleBar(), lp(-1, -2))
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(rail(), lp(ScUi.dp(ctx, 290f), -1))
        val e = entries.getOrNull(selected)
        val body = FrameLayout(ctx)
        if (e != null) body.addView(if (currentList().isEmpty()) naPanel(e) else chart(e), LayoutParams(-1, -1))
        row.addView(body, lp(0, -1, 1f).apply { marginStart = ScUi.dp(ctx, 16f) })
        col.addView(row, lp(-1, 0, 1f).apply { topMargin = ScUi.dp(ctx, 10f) })
        addView(col, LayoutParams(-1, -1))
    }

    private fun rail(): View {
        val ctx = context
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; background = ScP.stroke(ScP.RAIL_BG, ScUi.dp(ctx, 18f).toFloat(), ScP.BORDER, ScUi.dp(ctx, 1f)); setPadding(ScUi.dp(ctx, 8f), ScUi.dp(ctx, 8f), ScUi.dp(ctx, 8f), ScUi.dp(ctx, 8f)) }
        val sv = WholeRowScroll(ctx, ScUi.dp(ctx, RAIL_ROW_DP)).apply { isVerticalScrollBarEnabled = false; isFocusable = false }
        val items = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        entries.forEachIndexed { i, e ->
            val v = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(ScUi.dp(ctx, 14f), 0, ScUi.dp(ctx, 14f), 0); isFocusable = true; isClickable = true; tag = "sc-comp"; setOnClickListener { select(i) } }
            v.addView(tv(ScNames.of(e.name), if (e.available) Type.BODY else Type.LABEL, true, if (e.available) ScP.TEXT else ScP.TEXT_DIM).also { Txt.fit(it, COMPACT_FLOOR) }, lp(-1, -2))
            val sel = i == selected
            ScP.focus(v, 14f, if (sel) ScP.RAIL_SEL else 0, if (sel) ScP.GOLD else 0, 2f, ScP.ROW_FOC) { f -> if (f) select(i) }
            items.addView(v, lp(-1, ScUi.dp(ctx, RAIL_ROW_DP)).apply { bottomMargin = ScUi.dp(ctx, 3f) })
        }
        sv.addView(items, LayoutParams(-1, -2))
        box.addView(sv, lp(-1, 0, 1f))
        return box
    }

    private fun chart(e: ScEntry): View {
        val ctx = context
        val list = currentList()
        val max = (list.maxOfOrNull { it.value } ?: 1).coerceAtLeast(1)
        val p = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; background = ScP.stroke(0x990A1344.toInt(), ScUi.dp(ctx, 18f).toFloat(), ScP.BORDER, ScUi.dp(ctx, 1f)); setPadding(ScUi.dp(ctx, 16f), ScUi.dp(ctx, 8f), ScUi.dp(ctx, 16f), ScUi.dp(ctx, 8f)) }
        val head = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(tv(ScNames.of(e.name), Type.TITLE, true, ScP.GOLD).also { Txt.fit(it, COMPACT_FLOOR) }, lp(0, -2, 1f))
        if (tab == ScTab.SCORERS && list.any { it.penalties != null }) {
            head.addView(View(ctx).apply { background = ScP.rect(ScP.GOLD, ScUi.dp(ctx, 3f).toFloat()) }, lp(ScUi.dp(ctx, 16f), ScUi.dp(ctx, 16f)).apply { marginEnd = ScUi.dp(ctx, 8f) })
            head.addView(tv(ScorersText.COL_PEN, Type.LABEL, false, ScP.TEXT_SOFT), lp(-2, -2))
        }
        list.firstOrNull()?.let { head.addView(tv("${ScorersText.LEADER}  ${ScNames.of(it.name)}", Type.LABEL, false, ScP.GOLD).also { Txt.fit(it, COMPACT_FLOOR) }, lp(-2, -2).apply { marginStart = ScUi.dp(ctx, 18f) }) }
        head.addView(tv("${ScorersText.TOP_PREFIX} ${list.size}", Type.LABEL, false, ScP.TEXT_DIM), lp(-2, -2).apply { marginStart = ScUi.dp(ctx, 18f) })
        season(e)?.let { head.addView(tv(it, Type.LABEL, false, ScP.TEXT_DIM, ltr = true), lp(-2, -2).apply { marginStart = ScUi.dp(ctx, 18f) }) }
        p.addView(head, lp(-1, -2))
        list.forEachIndexed { i, pl -> p.addView(barRow(pl, max, i < 3, i == 0), lp(-1, 0, 1f).apply { topMargin = ScUi.dp(ctx, 3f) }) }
        return p
    }

    private fun barRow(pl: ScPlayer, max: Int, top: Boolean, leader: Boolean): View {
        val ctx = context
        val r = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(ScUi.dp(ctx, 8f), 0, ScUi.dp(ctx, 8f), 0); isFocusable = true; isClickable = true; tag = "sc-row" }
        r.addView(View(ctx).apply { background = ScP.rect(accent(pl), ScUi.dp(ctx, 2f).toFloat()) }, lp(ScUi.dp(ctx, 4f), -1).apply { marginEnd = ScUi.dp(ctx, 6f) })
        if (top) {
            val chip = LinearLayout(ctx).apply { gravity = Gravity.CENTER; background = ScP.rect(ScP.GOLD, ScUi.dp(ctx, 8f).toFloat()) }
            chip.addView(tv(pl.rank.toString(), Type.CAPTION, true, ScP.GOLD_INK, Gravity.CENTER), lp(-2, -2))
            r.addView(chip, lp(ScUi.dp(ctx, 34f), -2))
        } else {
            r.addView(tv(pl.rank.toString(), Type.CAPTION, true, ScP.GOLD, Gravity.CENTER), lp(ScUi.dp(ctx, 34f), -2))
        }
        // One line per row: the bar is the number, so the row stays a chart and never wraps into a second line.
        // Fifteen rows share one panel, so this surface lowers the kit floor for its own two text columns.
        r.addView(tv(ScNames.of(pl.name), Type.LABEL, true, ScP.TEXT, ltr = true).also { Txt.fit(it, BARS_FLOOR) }, lp(ScUi.dp(ctx, 215f), -2))
        r.addView(tv(listOfNotNull(ScNames.of(pl.teamLabel).takeIf { it.isNotEmpty() }, statsLine(pl)).joinToString("  ،  "), Type.CAPTION, false, ScP.TEXT_DIM).also { Txt.fit(it, BARS_FLOOR) }, lp(0, -2, 1f))
        val track = FrameLayout(ctx)
        val pen = if (tab == ScTab.SCORERS) (pl.penalties ?: 0) else 0
        val open = pl.value - pen
        val bar = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        if (open > 0) bar.addView(View(ctx).apply { background = ScP.rect(Palette.accent400, ScUi.dp(ctx, 5f).toFloat()) }, lp(0, -1, open.toFloat()))
        if (pen > 0) bar.addView(View(ctx).apply { background = ScP.rect(ScP.GOLD, ScUi.dp(ctx, 5f).toFloat()) }, lp(0, -1, pen.toFloat()))
        val fill = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        fill.addView(bar, lp(0, -1, pl.value.toFloat()))
        if (max > pl.value) fill.addView(View(ctx), lp(0, -1, (max - pl.value).toFloat()))
        track.addView(fill, LayoutParams(-1, ScUi.dp(ctx, 20f), Gravity.CENTER_VERTICAL))
        r.addView(track, lp(ScUi.dp(ctx, 250f), -1).apply { marginStart = ScUi.dp(ctx, 8f); marginEnd = ScUi.dp(ctx, 8f) })
        r.addView(tv(pl.value.toString(), Type.LABEL, true, ScP.GOLD, Gravity.CENTER), lp(ScUi.dp(ctx, 46f), -2))
        if (tab == ScTab.SCORERS && pl.penalties != null) r.addView(tv(pl.penalties.toString(), Type.CAPTION, true, if (pl.penalties > 0) ScP.GOLD else ScP.TEXT_DIM, Gravity.CENTER), lp(ScUi.dp(ctx, 40f), -2))
        val idle = ScP.washStroke(accent(pl), ScUi.dp(ctx, 10f).toFloat(), if (leader) ScP.GOLD else Palette.stroke,
            ScUi.dp(ctx, if (leader) 2f else 1f), if (top) ScP.ROW_FOC else ScP.ROW_BG, if (top) 0x55 else 0x33)
        ScP.focus(r, 10f, if (top) ScP.ROW_FOC else ScP.ROW_BG, Palette.stroke, 1f, ScP.ROW_FOC) { f -> if (!f) r.background = idle }
        r.background = idle
        return r
    }
}
