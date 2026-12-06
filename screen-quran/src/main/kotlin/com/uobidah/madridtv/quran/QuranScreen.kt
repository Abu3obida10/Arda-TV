package com.uobidah.madridtv.quran

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.view.KeyEvent
import android.view.View
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Stage
import com.uobidah.madridtv.designkit.Type
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * القرآن الكريم: surah list, mushaf reader, reciter grid and player bar, drawn on a 1280x720 design canvas scaled to
 * the view. Reciters follow section 11 of the design spec. The surah list and the reader have no spec yet and are built
 * from the same tokens.
 *
 * The reader is the tab that reads the bundled Uthmani text (assets/quran/mushaf.json.gz). It is drawn here, on the same
 * canvas and in the same design units as everything else, rather than as a ScrollView: a ScrollView on this screen had
 * no focus, no key handling and no frame, which on a remote-only television is a page nobody can turn.
 */
/**
 * The pin hint's right edge. Its text is right-aligned on it, so however long the hint gets, its ink never passes this x.
 */
private const val PIN_HINT_LEFT = 620f
/** The more chevron is drawn this far right of that edge, so it clears the hint's letters whatever the hint says. */
private const val PIN_HINT_CHEVRON_GAP = 20f
/** The reciter grid's top, which the card height is measured down from. */
private const val REC_TOP = 132f

class QuranScreen(
    context: Context,
    val controller: QuranController,
    private val photos: ReciterPhotos = NoPhotos,
    private val clock: () -> Long = { SystemClock.uptimeMillis() }
) : View(context) {

    /** Called when BACK is pressed on the surah list, so the host can close the screen. */
    var onExit: (() -> Unit)? = null

    private val kufi = QuranFonts.kufi(context, false)
    /** The bar typeface, so a test measures the elapsed label with the paint the screen draws it with. */
    internal val kufiForTest get() = kufi
    private val kufiB = QuranFonts.kufi(context, true)
    private val cairo7 = QuranFonts.cairo(context, 700)
    /** The box width in design units for the frame being drawn: the view's width over its unit. */
    var boxW = Stage.W_DP
        private set

    private val margin get() = Space.XL
    private val right get() = boxW - margin

    /**
     * Card width comes from the window, never a fixed number: a wider box gets wider cards instead of a void on the
     * left. The grid spans margin..right and the gaps are Space.M.
     */
    private val gridGap get() = Space.M
    private fun gridW(cols: Int) = (right - margin - (cols - 1) * gridGap) / cols

    /** A page taller than the box given to it is not a page: the box is exactly 720 units tall. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val d = resources.displayMetrics.density
        val h = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(heightMeasureSpec)
            else -> (Stage.H_DP * d).toInt()
        }
        setMeasuredDimension(w, h)
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private var attached = false

    /** Every text drawn in the last frame: its size and box, so a test can prove nothing sat under the floor or clipped. */
    class Drawn(val text: String, val sp: Float, val boxW: Float, val boxH: Float, val fit: Fit, val maxLines: Int = 1)
    val drawn = ArrayList<Drawn>()

    init {
        controller.mushafPageCount = { mushafPages() }
        isFocusable = true
        isFocusableInTouchMode = true
        layoutDirection = LAYOUT_DIRECTION_RTL
        controller.onChange = { invalidate(); scheduleTick() }
    }

    private val tick = object : Runnable {
        override fun run() { invalidate(); if (controller.state.status == PlayStatus.PLAYING) postDelayed(this, 66) }
    }
    private fun scheduleTick() { removeCallbacks(tick); if (controller.state.status == PlayStatus.PLAYING) postDelayed(tick, 66) }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); attached = true; scheduleTick() }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(tick); attached = false }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP -> controller.key(QKey.UP)
        KeyEvent.KEYCODE_DPAD_DOWN -> controller.key(QKey.DOWN)
        KeyEvent.KEYCODE_DPAD_LEFT -> controller.key(QKey.LEFT)
        KeyEvent.KEYCODE_DPAD_RIGHT -> controller.key(QKey.RIGHT)
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
            if (event.repeatCount == 0) { event.startTracking(); okPending = true }   // OK acts on release, so a long press can pin instead
            true
        }
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> controller.media("toggle")
        KeyEvent.KEYCODE_MEDIA_NEXT -> controller.media("next")
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> controller.media("prev")
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> controller.media("forward")
        KeyEvent.KEYCODE_MEDIA_REWIND -> controller.media("rewind")
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
            val used = controller.back()
            if (!used) onExit?.invoke()
            true
        }
        else -> super.onKeyDown(keyCode, event)
    }

    private var okPending = false

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> { okPending = false; controller.longOk(); true }
        else -> super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
            if (okPending && !event.isCanceled) controller.key(QKey.OK)
            okPending = false   // a long press was already handled and is cancelled here
            true
        }
        else -> super.onKeyUp(keyCode, event)
    }

    // ---------------------------------------------------------------- drawing helpers (design units)

    private fun rr(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float, color: Int) {
        fill.shader = null; fill.color = color; rect.set(l, t, r, b); c.drawRoundRect(rect, rad, rad, fill)
    }

    private fun rrLine(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float, color: Int, w: Float) {
        stroke.color = color; stroke.strokeWidth = w; rect.set(l, t, r, b); c.drawRoundRect(rect, rad, rad, stroke)
    }

    /**
     * The owner's rule: a gold fill belongs to a small control. A panel wider than [GOLD_FILL_MAX] filled gold reads as
     * a banner and pulls the eye off the content, so a wide focused element takes the gold as a frame instead.
     */
    private fun goldFilled(l: Float, r: Float) = r - l <= Read.GOLD_FILL_MAX

    private fun goldFill(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float, alpha: Int = 255) {
        fill.shader = LinearGradient(l, t, r, b, Palette.gold300, Palette.gold500, Shader.TileMode.CLAMP)
        fill.alpha = alpha
        rect.set(l, t, r, b); c.drawRoundRect(rect, rad, rad, fill)
        fill.shader = null; fill.alpha = 255
    }

    private fun ring(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float) {
        val a = intArrayOf(0x12, 0x1E, 0x2E)
        for (i in 0..2) rrLine(c, l - 1, t - 1, r + 1, b + 1, rad + 1, (Palette.gold500 and 0xFFFFFF) or (a[i] shl 24), 3f + (3 - i) * 2.5f)
        rrLine(c, l, t, r, b, rad, Palette.focus, 3f)
    }

    /** Draws [s] in a box whose right edge is [right]; returns the fit so callers can place what follows. */
    private fun text(
        c: Canvas, s: String, right: Float, top: Float, w: Float, sp: Float, tf: android.graphics.Typeface, color: Int,
        maxLines: Int = 1, floor: Float = min(sp, QuranText.FLOOR_SP), align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): Fit {
        val f = QuranText.fit(s, w.toInt(), sp, floor, maxLines, tf, color, align)
        c.save(); c.translate(right - w.toInt(), top); f.layout.draw(c); c.restore()
        drawn.add(Drawn(s, f.sp, w, f.height.toFloat(), f, maxLines))
        return f
    }

    /** Vertically centred in [top, bottom]. */
    private fun textMid(
        c: Canvas, s: String, right: Float, top: Float, bottom: Float, w: Float, sp: Float, tf: android.graphics.Typeface,
        color: Int, maxLines: Int = 1, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): Fit {
        val f = QuranText.fit(s, w.toInt(), sp, min(sp, QuranText.FLOOR_SP), maxLines, tf, color, align)
        c.save(); c.translate(right - w.toInt(), (top + bottom - f.height) / 2f); f.layout.draw(c); c.restore()
        drawn.add(Drawn(s, f.sp, w, f.height.toFloat(), f, maxLines))
        return f
    }

    /**
     * A label that must stay on one line, drawn in a box exactly as wide as the line it measured, so a narrow box can
     * never split a word (the المصحف defect: a 56-wide box for a word that needs more).
     */
    private fun labelLine(c: Canvas, s: String, right: Float, top: Float, sp: Float, tf: android.graphics.Typeface, color: Int): Fit {
        val w = ceil(QuranText.paint(tf, sp, color).measureText(s)).toInt() + 2
        return text(c, s, right, top, w.toFloat(), sp, tf, color, 1)
    }

    private fun star(c: Canvas, cx: Float, cy: Float, r: Float, on: Boolean, color: Int = Palette.gold400) {
        val p = Path()
        for (i in 0 until 10) {
            val rad = if (i % 2 == 0) r else r * 0.45f
            val a = Math.toRadians((-90 + i * 36).toDouble())
            val x = cx + (rad * cos(a)).toFloat(); val y = cy + (rad * sin(a)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        if (on) { fill.shader = null; fill.color = color; c.drawPath(p, fill) }
        else { stroke.color = color; stroke.strokeWidth = 1.6f; c.drawPath(p, stroke) }
    }

    private fun ornament(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val p = Path()
        for (i in 0 until 16) {
            val rad = if (i % 2 == 0) r else r * 0.55f
            val a = Math.toRadians((-90 + i * 22.5))
            val x = cx + (rad * cos(a)).toFloat(); val y = cy + (rad * sin(a)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close(); fill.shader = null; fill.color = color; c.drawPath(p, fill)
    }

    private fun check(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        stroke.color = color; stroke.strokeWidth = s * 0.28f; stroke.strokeCap = Paint.Cap.ROUND; stroke.strokeJoin = Paint.Join.ROUND
        val p = Path(); p.moveTo(cx - s * 0.5f, cy); p.lineTo(cx - s * 0.12f, cy + s * 0.38f); p.lineTo(cx + s * 0.55f, cy - s * 0.42f)
        c.drawPath(p, stroke); stroke.strokeCap = Paint.Cap.BUTT
    }

    private fun chevronDown(c: Canvas, cx: Float, cy: Float, color: Int) {
        val p = Path(); p.moveTo(cx - 7, cy - 4); p.lineTo(cx + 7, cy - 4); p.lineTo(cx, cy + 5); p.close()
        fill.shader = null; fill.color = color; c.drawPath(p, fill)
    }


    /** Arabic-Indic digits, for the strings that need them: times and dates, never the clock or a score. */
    /** The RTL rule and D-019: every number in this app is Latin. The seam stays named so the call sites read. */
    private fun arabicDigits(s: String) = s

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0); val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    /** Three bars that move while [anim] is true (a clock-driven phase), still otherwise. */
    private fun equaliser(c: Canvas, cx: Float, cy: Float, h: Float, color: Int, now: Long, anim: Boolean) {
        for (i in 0..2) {
            val f = if (anim) 0.35f + 0.65f * abs(sin(now / 170.0 + i * 1.7)).toFloat() else listOf(0.5f, 0.9f, 0.65f)[i]
            val bh = h * f; val x = cx + (i - 1) * 6f
            rr(c, x - 2f, cy + h / 2f - bh, x + 2f, cy + h / 2f, 1.5f, color)
        }
    }

    private fun badge(c: Canvas, right: Float, top: Float, now: Long, anim: Boolean, onGold: Boolean = false) {
        // on a gold (selected) card a gold pill disappears: the pill goes dark and the bars gold, so the indicator still reads
        if (onGold) rr(c, right - margin, top, right, top + 22f, Radius.PILL, Palette.bgDeep) else goldFill(c, right - margin, top, right, top + 22f, Radius.PILL)
        equaliser(c, right - 15f, top + 11f, 12f, if (onGold) Palette.gold400 else Palette.textOnGold, now, anim)
    }

    private fun portrait(c: Canvas, cx: Float, cy: Float, r: Float, reciter: Reciter, big: Boolean) {
        val tone = controller.data.tone(reciter)
        val bmp = photos.photo(reciter.id)
        if (bmp != null) {
            val s = (2 * r) / min(bmp.width, bmp.height).toFloat()
            c.save()
            val p = Path(); p.addCircle(cx, cy, r, Path.Direction.CW); c.clipPath(p)
            c.translate(cx - bmp.width * s / 2f, cy - bmp.height * s / 2f); c.scale(s, s)
            fill.shader = null; fill.alpha = 255; c.drawBitmap(bmp, 0f, 0f, fill)
            c.restore()
            stroke.color = Palette.gold400; stroke.strokeWidth = 1.6f; c.drawCircle(cx, cy, r, stroke)
        } else {
            // placeholder: two letters on a disc with a dashed ring, so it never reads as a real photo. The disc's tone
            // walks from the theme's royal to its gold and never leaves the two colours the app owns: the old hue wheel
            // put green, cyan and purple discs on a royal-and-gold screen, and they were its only saturated fills.
            fill.shader = LinearGradient(cx, cy - r, cx, cy + r, discTone(tone, 1f), discTone(tone, 0.55f), Shader.TileMode.CLAMP)
            fill.alpha = 255; c.drawCircle(cx, cy, r, fill); fill.shader = null
            stroke.color = Palette.gold400; stroke.strokeWidth = 1.4f
            stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(5f, 4f), 0f)
            c.drawCircle(cx, cy, r - 1f, stroke); stroke.pathEffect = null
            val w = (r * 1.7f)
            val f = QuranText.fit(reciter.initials, w.toInt(), if (big) Type.TITLE_L else Type.BODY, QuranText.FLOOR_SP, 1, kufiB, Palette.gold200, Layout.Alignment.ALIGN_CENTER)
            c.save(); c.translate(cx - w.toInt() / 2f, cy - f.height / 2f); f.layout.draw(c); c.restore()
            drawn.add(Drawn(reciter.initials, f.sp, w, f.height.toFloat(), f))
        }
    }

    /** A placeholder disc tone: the theme's royal at tone 0 to its gold at tone 7, scaled by [k] for the gradient's foot. */
    private fun discTone(tone: Int, k: Float): Int {
        val t = tone.coerceIn(0, 7) / 7f
        fun ch(a: Int, b: Int, shift: Int): Int =
            ((((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t) * k).toInt().coerceIn(0, 255)
        return android.graphics.Color.rgb(ch(Palette.accent600, Palette.gold400, 16), ch(Palette.accent600, Palette.gold400, 8), ch(Palette.accent600, Palette.gold400, 0))
    }

    // ---------------------------------------------------------------- frame

    override fun onDraw(canvas: Canvas) {
        drawn.clear()
        val u = if (height > 0) height / Stage.H_DP else width / Stage.W_DP
        boxW = width / u
        canvas.save(); canvas.scale(u, u)
        val now = clock()
        fill.alpha = 255
        fill.shader = LinearGradient(0f, 0f, 0f, Stage.H_DP, Palette.bgDeep, Palette.bgRaise, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, boxW, Stage.H_DP, fill); fill.shader = null
        header(canvas)
        tabs(canvas)
        when (controller.tab) {
            QTab.SURAHS -> surahs(canvas, now)
            QTab.RECITERS -> reciters(canvas, now)
            QTab.SEARCH -> searchTab(canvas, now)
            QTab.FAVS -> favsTab(canvas, now)
            QTab.MUSHAF -> mushafTab(canvas)
        }
        if (controller.state.request != null) playerBar(canvas)
        canvas.restore()
    }

    private fun header(c: Canvas) {
        val ct = controller
        rr(c, margin, Space.M, right, Space.M + 52f, Radius.CARD_S, (Palette.card and 0xFFFFFF) or (0xB0 shl 24))
        rrLine(c, margin, Space.M, right, Space.M + 52f, Radius.CARD_S, (Palette.stroke and 0xFFFFFF) or (0x70 shl 24), 1f)
        val tf = text(c, "القرآن الكريم", right - Space.L, 20f, 560f, Type.BODY_L, kufiB, Palette.textPrimary)
        text(c, "${arabicDigits(ct.data.surahs.size.toString())} سورة · ${arabicDigits(ct.data.reciters.size.toString())} قارئاً", right - Space.L - tf.widestLine() - 16f, 27f, 300f, Type.CAPTION, kufi, Palette.textMuted)
        rr(c, margin + Space.M, Space.M + Space.S, margin + Space.M + 92f, Space.M + 44f, Radius.CHIP, (Palette.cardStrong and 0xFFFFFF) or (0xC0 shl 24))
        textMid(c, "رجوع", 112f, 22f, 54f, 60f, Type.CAPTION, kufi, Palette.textPrimary)
    }

    /** One chip of the tab row as it was drawn: the audit test reads these to prove the row never changes shape. */
    internal class TabBox(val left: Float, val right: Float, val selected: Boolean)
    private val tabBoxes = ArrayList<TabBox>()
    internal val tabsDrawn: List<TabBox> get() = tabBoxes

    private fun tabs(c: Canvas) {
        val ct = controller
        tabBoxes.clear()
        // The reader is appended at the end so the four tabs he knows keep their places.
        val names = listOf(
            "السور" to QTab.SURAHS, "القرّاء" to QTab.RECITERS, "بحث" to QTab.SEARCH, "المفضلة" to QTab.FAVS,
            "المصحف" to QTab.MUSHAF
        )
        for ((i, p) in names.withIndex()) {
            val r = right - Space.L - i * 118f; val l = r - 110f
            val sel = ct.tab == p.second
            if (sel) goldFill(c, l, 72f, r, 116f, Radius.CARD_S) else rr(c, l, 72f, r, 116f, Radius.CARD_S, Palette.card)
            textMid(c, p.first, r - Space.S, 72f, 116f, 104f, Type.LABEL, kufiB, if (sel) Palette.textOnGold else Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
            if (ct.zone == QZone.TABS && sel) ring(c, l, 72f, r, 116f, Radius.CARD_S)
            tabBoxes.add(TabBox(l, r, sel))
        }
    }

    // ---------------------------------------------------------------- surah list

    private fun surahs(c: Canvas, now: Long) {
        val ct = controller
        strip(c)
        val list = ct.availableSurahs
        val top = ct.surahTop
        val rows = ct.surahVisibleRows
        val cardH = surahCardHeight(rows)
        val pitch = cardH + Grid.ROW_GAP
        val footerY = surahFooterY()
        val cardW = gridW(QuranController.SURAH_COLS)
        for (row in top until min(top + rows, ct.surahRows)) for (col in 0 until QuranController.SURAH_COLS) {
            val idx = row * QuranController.SURAH_COLS + col
            if (idx >= list.size) break
            val cr = right - col * (cardW + gridGap); val y = Grid.TOP + (row - top) * pitch
            itemCard(c, Item.S(list[idx]), cr - cardW, y, cr, y + cardH, ct.zone == QZone.GRID && ct.surahIndex == idx, now, true)
        }
        footer(c, "السور", ct.moreBelowSurahs, list.size, footerY)
        pinHint(c, footerY, "اضغط مطولاً على OK للتثبيت في المفضلة")
    }

    /** The surah grid's own geometry. The bar's band is 600..684 and belongs to the grid whenever the bar is absent. */
    private object Grid {
        const val TOP = 182f
        /** The favourites grid starts under the tabs, above where the surah strip sits. */
        const val FAV_TOP = 132f
        const val ROW_GAP = 8f
        /** Between the last row and the footer's line. */
        const val FOOTER_GAP = 24f
        /** One caption line, at Type.CAPTION and the kit's 1.3 line height. */
        const val FOOTER_LINE = 21f
        /** The player bar's bottom edge, which is also where the footer ends when the bar is not there. */
        const val BAR_BOTTOM = 684f
        const val FOOTER_ABOVE_BAR = 566f
    }

    /**
     * Where the footer sits: above the player bar while the bar is on screen, and on the bar's own bottom edge when it is
     * not, so the frame ends at the same margin in both states instead of the footer floating over an empty 84-unit band.
     */
    private fun surahFooterY() = if (controller.barPresent) Grid.FOOTER_ABOVE_BAR else Grid.BAR_BOTTOM - Grid.FOOTER_LINE

    /**
     * The card height that makes the drawn rows land exactly on the grid's bottom edge. Computed from the rows that are
     * actually drawn, never a constant: four rows with the bar gives the 84 the screen always had, five without it gives
     * 85 and the band the bar would have used.
     */
    private fun gridCardHeight(top: Float, rows: Int): Float {
        val gridBottom = surahFooterY() - Grid.FOOTER_GAP
        return (gridBottom - top - (rows - 1) * Grid.ROW_GAP) / rows
    }
    private fun surahCardHeight(rows: Int) = gridCardHeight(Grid.TOP, rows)

    /**
     * The reciter card height that makes the two rows land on the same footer line the surah grid uses. The tab used to
     * stop at 560 and leave 160 units of the stage bare under it while the grid next door filled to 639.
     */
    private fun reciterCardHeight(): Float {
        val gridBottom = surahFooterY() - Grid.FOOTER_GAP
        val rows = QuranController.REC_ROWS
        return (gridBottom - REC_TOP - (rows - 1) * Grid.ROW_GAP) / rows
    }

    private fun strip(c: Canvas) {
        val ct = controller
        // reciter chip
        val rf = ct.zone == QZone.STRIP && ct.stripIndex == 0
        val recFilled = chip(c, right - 472f, 116f, right, 170f, rf)
        val ink = if (recFilled) Palette.textOnGold else Palette.textPrimary
        val sub = if (recFilled) Palette.textOnGold else Palette.gold300
        val recLab = labelLine(c, "القارئ", right - 16f, 130f, Type.CAPTION, kufi, sub)
        // the name's right edge starts left of the label's own ink, never under it: a long name cannot run into it
        val recNameRight = right - 16f - recLab.widestLine() - 12f
        textMid(c, ct.reciter.name, recNameRight, 116f, 170f, recNameRight - (right - 472f), Type.LABEL, kufiB, ink)
        if (ct.hasMoshafChoice) {   // a fact about the reciter, so it sits beside the name
            val n = ct.reciter.moshafs.indexOf(ct.moshaf) + 1
            textMid(c, "$n من ${ct.reciter.moshafs.size}", right - 368f, 116f, 170f, 84f, Type.CAPTION, kufi, sub, align = Layout.Alignment.ALIGN_OPPOSITE)
        }
        // moshaf chip, a control only when the reciter has more than one recording
        if (ct.hasMoshafChoice) {
            val mf = ct.zone == QZone.STRIP && ct.stripIndex == 1
            val mosFilled = chip(c, margin, 116f, right - 484f, 170f, mf)
            val ink2 = if (mosFilled) Palette.textOnGold else Palette.textPrimary
            val sub2 = if (mosFilled) Palette.textOnGold else Palette.gold300
            val mosLab = labelLine(c, "المصحف", right - 484f - Space.L, 130f, Type.CAPTION, kufi, sub2)
            val mosNameRight = right - 484f - Space.L - mosLab.widestLine() - 12f
            textMid(c, ct.moshaf.name, mosNameRight, 116f, 170f, mosNameRight - margin, Type.LABEL, kufiB, ink2)
        } else {
            // one recording only: an information panel of the same size, not a control, so the row looks the same in every state
            rr(c, margin, 116f, right - 484f, 170f, 16f, (Palette.card and 0xFFFFFF) or (0x80 shl 24))
            val mosLab2 = labelLine(c, "المصحف", right - 484f - Space.L, 130f, Type.CAPTION, kufi, Palette.gold300)
            val mosNameRight2 = right - 484f - Space.L - mosLab2.widestLine() - 12f
            textMid(c, ct.moshaf.name, mosNameRight2, 116f, 170f, mosNameRight2 - margin, Type.LABEL, kufi, Palette.textSecondary)
        }
    }

    /** Returns true when the chip took the gold fill, so the caller can pick ink that reads on it. */
    private fun chip(c: Canvas, l: Float, t: Float, r: Float, b: Float, focused: Boolean): Boolean {
        val filled = focused && goldFilled(l, r)
        if (filled) goldFill(c, l, t, r, b, Radius.CARD_S)
        else if (focused) { rr(c, l, t, r, b, Radius.CARD_S, Palette.cardStrong) }
        else { rr(c, l, t, r, b, Radius.CARD_S, Palette.card); rrLine(c, l, t, r, b, Radius.CARD_S, (Palette.stroke and 0xFFFFFF) or (0x90 shl 24), 1f) }
        if (focused) ring(c, l, t, r, b, Radius.CARD_S)
        return filled
    }

    private fun pinHint(c: Canvas, y: Float, text: String) =
        text(c, text, PIN_HINT_LEFT, y, 560f, Type.CAPTION, kufi, Palette.textMuted)

    /**
     * One row for a surah or a reciter, used in the surah list, favourites and search results: the name on one line
     * with a short fact under it, the same shape as a Hisn card. A gold star sits at the left when the item is pinned.
     */
    private fun itemCard(c: Canvas, item: Item, l: Float, t: Float, r: Float, b: Float, focused: Boolean, now: Long, showPin: Boolean) {
        val ct = controller
        val surah = (item as? Item.S)?.surah
        val dim = surah != null && !ct.isAvailable(surah)
        val playing = surah != null && ct.isPlayingSurah(surah)
        val filled = focused && goldFilled(l, r)
        if (filled) goldFill(c, l, t, r, b, Radius.CARD_S) else {
            rr(c, l, t, r, b, Radius.CARD_S, if (focused) Palette.cardStrong else Palette.card)
            rrLine(c, l, t, r, b, Radius.CARD_S, if (playing || focused) Palette.gold400 else (Palette.stroke and 0xFFFFFF) or (0x90 shl 24), if (playing || focused) 1.6f else 1f)
        }
        fun fade(col: Int) = if (dim && !focused) (col and 0xFFFFFF) or (0x90 shl 24) else col
        val ink = fade(if (filled) Palette.textOnGold else Palette.textPrimary)
        val sub = fade(if (filled) Palette.textOnGold else Palette.textMuted)
        val cx = r - Space.XXL - Space.XS; val cy = (t + b) / 2f
        val name: String; val meta: String
        if (surah != null) {
            val badgeInk = fade(if (filled) Palette.textOnGold else Palette.gold400)
            stroke.color = badgeInk; stroke.strokeWidth = 2f; stroke.strokeCap = Paint.Cap.ROUND; c.drawCircle(cx, cy, 19f, stroke)
            val num = surah.id.toString()
            val np = QuranText.paint(cairo7, Type.CAPTION, badgeInk)
            c.drawText(num, cx - np.measureText(num) / 2f, cy + 5f, np)
            name = surah.name
            meta = if (dim) "اختر قارئاً آخر" else (if (surah.makki) "مكية" else "مدنية") + " · الصفحة ${arabicDigits(surah.startPage.toString())}"
        } else {
            val rec = (item as Item.R).reciter
            portrait(c, cx, cy, 22f, rec, false)
            name = rec.name
            meta = "قارئ · " + countLabel(rec.moshafs.first().surahs.size)
        }
        val textRight = r - 66f
        val textW = (textRight - (l + Space.L)).toInt()
        val nf = QuranText.fit(name, textW, Type.LABEL, Type.MIN, 1, kufiB, ink)
        val sf = QuranText.fit(meta, textW, Type.CAPTION, Type.MIN, 1, kufi, sub)
        val total = nf.height + sf.height
        val y0 = (t + b - total) / 2f
        c.save(); c.translate(textRight - textW, y0); nf.layout.draw(c); c.restore()
        c.save(); c.translate(textRight - textW, y0 + nf.height); sf.layout.draw(c); c.restore()
        drawn.add(Drawn(name, nf.sp, textW.toFloat(), b - t, nf)); drawn.add(Drawn(meta, sf.sp, textW.toFloat(), b - t, sf))
        val starX = l + Space.XL
        if (showPin && ct.isPinned(item)) star(c, starX, cy, 9f, true, if (filled) Palette.textOnGold else Palette.gold400)
        if (playing) badge(c, starX + 44f, cy - 11f, now, true, onGold = filled)
        if (focused) ring(c, l, t, r, b, Radius.CARD_S)
    }

    // ---------------------------------------------------------------- favourites

    private fun favsTab(c: Canvas, now: Long) {
        val ct = controller
        val items = ct.favItems
        if (items.isEmpty()) {
            star(c, 640f, 270f, margin, false, Palette.gold400)
            textMid(c, "لا مفضلة بعد", 640f + 250f, 310f, 346f, 500f, Type.BODY, kufiB, Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
            textMid(c, "اضغط مطولاً على OK فوق أي سورة أو قارئ لتثبيته هنا", 640f + 330f, 348f, 392f, 660f, Type.LABEL, kufi, Palette.textMuted, align = Layout.Alignment.ALIGN_CENTER)
            return
        }
        val top = ct.favTop
        val rows = ct.favVisibleRows
        val cardH = gridCardHeight(Grid.FAV_TOP, rows)
        val pitch = cardH + Grid.ROW_GAP
        val footerY = surahFooterY()
        val cardW = gridW(QuranController.SURAH_COLS)
        for (row in top until min(top + rows, ct.favRows)) for (col in 0 until QuranController.SURAH_COLS) {
            val idx = row * QuranController.SURAH_COLS + col
            if (idx >= items.size) break
            val cr = right - col * (cardW + gridGap); val y = Grid.FAV_TOP + (row - top) * pitch
            itemCard(c, items[idx], cr - cardW, y, cr, y + cardH, ct.zone == QZone.GRID && ct.favIndex == idx, now, false)
        }
        footer(c, "المفضلة", ct.moreBelowFavs, items.size, footerY)
        pinHint(c, footerY, "اضغط مطولاً على OK لإزالة العنصر من المفضلة")
    }

    // ---------------------------------------------------------------- search

    private fun resultsLine(n: Int, q: String) = when {
        n == 1 -> "نتيجة واحدة للبحث عن «$q»"
        n == 2 -> "نتيجتان للبحث عن «$q»"
        n in 3..10 -> "$n نتائج للبحث عن «$q»"
        else -> "$n نتيجة للبحث عن «$q»"
    }

    private fun searchTab(c: Canvas, now: Long) {
        val ct = controller
        val active = ct.zone == QZone.KEYS || ct.zone == QZone.RESULTS
        rr(c, margin, 72f, right, 120f, Radius.CARD_S, Palette.card)
        rrLine(c, margin, 72f, right, 120f, Radius.CARD_S, if (active) Palette.gold400 else Palette.stroke, 1.6f)
        stroke.color = Palette.gold300; stroke.strokeWidth = 2f
        c.drawCircle(right - Space.XL, 135f, 6f, stroke); c.drawLine(1230.5f, 139.5f, right - Space.L, 145f, stroke)
        var caretX = right - Space.XXL
        if (ct.query.isNotEmpty()) {
            val f = textMid(c, ct.query, right - Space.XXL, 118f, 156f, 760f, Type.LABEL, kufiB, Palette.textPrimary)
            caretX = right - Space.XXL - f.widestLine() - 4f
        } else textMid(c, "اكتب اسم سورة أو قارئ", right - Space.XXL, 118f, 156f, 400f, Type.LABEL, kufi, Palette.textMuted)
        fill.shader = null; fill.color = Palette.gold400; c.drawRect(caretX - 2f, 128f, caretX, 146f, fill)
        textMid(c, "يتجاهل التشكيل", 150f, 118f, 156f, 120f, Type.CAPTION, kufi, Palette.textMuted, align = Layout.Alignment.ALIGN_OPPOSITE)
        // keyboard
        rr(c, margin, 132f, margin + 574f, 440f, Radius.CARD_S, Palette.card)
        rrLine(c, margin, 132f, margin + 574f, 440f, Radius.CARD_S, (Palette.stroke and 0xFFFFFF) or (0x80 shl 24), 1f)
        for (row in 0 until QuranKeyboard.ROWS) {
            val y = 180f + row * 52f
            if (row < QuranKeyboard.LETTER_ROWS) for (col in 0 until QuranKeyboard.COLS) {
                val rt = 592f - col * 66f; keyCap(c, QuranKeyboard.keyAt(row, col), rt - 60f, y, rt, y + 44f, ct.zone == QZone.KEYS && ct.keyRow == row && ct.keyCol == col)
            } else {
                val widths = listOf(256f, 126f, 126f); var rt = 592f
                for (col in 0 until 3) {
                    val w = widths[col]
                    val lab = when (QuranKeyboard.BOTTOM[col]) { QuranKeyboard.SPACE -> "مسافة"; QuranKeyboard.DELETE -> "حذف"; else -> "مسح" }
                    keyCap(c, lab, rt - w, y, rt, y + 44f, ct.zone == QZone.KEYS && ct.keyRow == row && ct.keyCol == col)
                    rt -= w + 8f
                }
            }
        }
        // results
        if (ct.query.isBlank()) {
            textMid(c, "ابحث عن سورة أو قارئ بالاسم", right, 250f, 290f, 612f, Type.LABEL, kufiB, Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
            textMid(c, "تظهر السور أولاً ثم القرّاء", right, 292f, 322f, 612f, Type.CAPTION, kufi, Palette.textMuted, align = Layout.Alignment.ALIGN_CENTER)
            return
        }
        if (ct.hitCount == 0) {
            textMid(c, "لا نتائج للبحث عن «${ct.query}»", right, 250f, 290f, 612f, Type.LABEL, kufiB, Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
            return
        }
        text(c, resultsLine(ct.hitCount, ct.query), right, 166f, 612f, Type.CAPTION, kufiB, Palette.gold300)
        for (i in 0 until QuranController.RESULT_SLOTS) {
            val k = ct.resultTop + i
            val row = ct.rows.getOrNull(k) ?: break
            val y = 196f + i * 92f
            when (row) {
                is ResultRow.Header -> textMid(c, row.text, right - 6f, y, y + 56f, 300f, Type.CAPTION, kufiB, Palette.gold300)
                is ResultRow.Hit -> itemCard(c, row.item, 640f, y, right, y + 84f, ct.zone == QZone.RESULTS && ct.resultIndex == k, now, true)
            }
        }
        if (ct.moreBelowResults) chevronDown(c, 946f, 586f, Palette.gold300)
    }

    private fun keyCap(c: Canvas, label: String, l: Float, t: Float, r: Float, b: Float, focused: Boolean) {
        if (focused) { goldFill(c, l, t, r, b, Radius.CHIP); ring(c, l, t, r, b, Radius.CHIP) } else rr(c, l, t, r, b, Radius.CHIP, Palette.cardStrong)
        val ink = if (focused) Palette.textOnGold else Palette.textPrimary
        textMid(c, label, r - 2f, t, b, r - l - 4f, if (label.length > 1) Type.CAPTION else Type.BODY, kufiB, ink, align = Layout.Alignment.ALIGN_CENTER)
    }

    // ---------------------------------------------------------------- reciters (spec section 11)

    private fun countLabel(n: Int) = when { n == 1 -> "سورة واحدة"; n == 2 -> "سورتان"; n in 3..10 -> "${arabicDigits(n.toString())} سور"; else -> "${arabicDigits(n.toString())} سورة" }

    private fun reciters(c: Canvas, now: Long) {
        val ct = controller
        val top = ct.reciterTop
        val cardW = gridW(QuranController.REC_COLS)
        val cardH = reciterCardHeight()
        for (row in top until min(top + QuranController.REC_ROWS, ct.reciterRows)) for (col in 0 until QuranController.REC_COLS) {
            val idx = row * QuranController.REC_COLS + col
            if (idx >= ct.data.reciters.size) break
            val cr = right - col * (cardW + gridGap); val y = REC_TOP + (row - top) * (cardH + Grid.ROW_GAP)
            reciterCard(c, ct.data.reciters[idx], cr - cardW, y, cr, y + cardH, ct.zone == QZone.GRID && ct.reciterIndex == idx, now)
        }
        val footerY = surahFooterY()
        footer(c, "القرّاء", ct.moreBelowReciters, ct.data.reciters.size, footerY)
        pinHint(c, footerY, "اضغط مطولاً على OK للتثبيت في المفضلة")
    }

    private fun reciterCard(c: Canvas, r: Reciter, l: Float, t: Float, rt: Float, b: Float, focused: Boolean, now: Long) {
        val ct = controller
        fill.shader = LinearGradient(l, t, l, b, Palette.accent600, Palette.bgDeep, Shader.TileMode.CLAMP); fill.alpha = 255
        rect.set(l, t, rt, b); c.drawRoundRect(rect, Radius.CARD_S, Radius.CARD_S, fill); fill.shader = null
        val selected = r.id == ct.reciter.id
        rrLine(c, l, t, rt, b, Radius.CARD_S, (Palette.gold400 and 0xFFFFFF) or ((if (selected) 0xEB else 0x45) shl 24), if (selected) 2f else 1f)
        if (focused) ring(c, l, t, rt, b, Radius.CARD_S)
        val cx = (l + rt) / 2f
        portrait(c, cx, t + 50f, 26f, r, true)
        val m = r.moshafs.first()
        // name, riwaya and count flow down from y + 104 and are measured, so a long name wraps instead of shrinking under the floor
        val inner = (rt - l - Space.M * 2).coerceAtLeast(Type.MIN)
        val nf = QuranText.fit(r.name, inner.toInt(), Type.LABEL, Type.MIN, 2, kufiB, Palette.textPrimary, Layout.Alignment.ALIGN_CENTER)
        val rf = QuranText.fit(m.riwaya, inner.toInt(), Type.CAPTION, Type.MIN, 2, kufi, Palette.textMuted, Layout.Alignment.ALIGN_CENTER)
        val kf = QuranText.fit(countLabel(m.surahs.size), inner.toInt(), Type.CAPTION, Type.MIN, 1, kufi, Palette.gold300, Layout.Alignment.ALIGN_CENTER)
        var y = t + 68f
        for (f in listOf(nf, rf, kf)) { c.save(); c.translate(cx - inner / 2f, y); f.layout.draw(c); c.restore(); y += f.height }
        drawn.add(Drawn(r.name, nf.sp, inner, 0f, nf, 2)); drawn.add(Drawn(m.riwaya, rf.sp, inner, 0f, rf, 2)); drawn.add(Drawn(countLabel(m.surahs.size), kf.sp, inner, 0f, kf))
        if (ct.isPlayingReciter(r)) badge(c, rt - 12f, t + 12f, now, true)
        if (ct.isPinned(Item.R(r))) star(c, rt - 24f, t + 176f, 9f, true)
        if (r.id == ct.reciter.id) {   // the reciter the surah list is using
            fill.shader = null; fill.color = Palette.gold400; c.drawCircle(l + 24f, t + 24f, 11f, fill)
            check(c, l + 24f, t + 24f, 9f, Palette.textOnGold)
        }
    }

    private fun footer(c: Canvas, noun: String, more: Boolean, total: Int, y: Float) {
        val (a, z) = controller.footerRange()
        // A count, not a clock: the range and the total read in Arabic-Indic, like the ayah badge and the page counter.
        val line = "$noun ${arabicDigits(a.toString())} – ${arabicDigits(z.toString())} من ${arabicDigits(total.toString())}" + if (more) " · اضغط لأسفل لعرض المزيد" else ""
        text(c, line, right, y, 700f, Type.CAPTION, kufi, Palette.gold300)
        if (more) chevronDown(c, PIN_HINT_LEFT + PIN_HINT_CHEVRON_GAP, y + 10f, Palette.gold300)
    }

    // ---------------------------------------------------------------- mushaf (the reading tab)

    /**
     * The reading panel's geometry, in design units. It owns everything between the tab row and the player bar's band,
     * and takes that band back when the bar is not on screen: the same rule the surah grid follows, so the frame is
     * never half empty.
     */
    private object Read {
        /** Past this width a gold fill stops reading as a control and starts reading as a banner. The owner's number. */
        const val GOLD_FILL_MAX = 300f

        const val TOP = 128f
        const val PAD = 20f
        /** The reading size: big enough from three metres, and never below the kit's floor. */
        const val SP = 26f
        /**
         * Uthmani text carries harakat above and below the line, and the bundled Kufi already reserves room for them in
         * its own line box (about 1.8 em). Measured at 1.5 the pitch was 70 units for a 26-unit face - five lines in a
         * 420-unit box, more than a third of the panel empty. 1.2 gives seven lines and still clears the marks.
         */
        const val LINE_MULT = 1.2f
        /** The largest face a surah that fits one page is grown to, so a short surah is not two lines in an empty frame. */
        const val MAX_SP = 38f
        const val TITLE_H = 38f
        const val META_H = 24f
        const val FOOT_H = 22f
        /** The player bar's top edge is 600; the panel stops short of it, and ends on the frame's own margin without it. */
        fun bottom(bar: Boolean) = if (bar) 592f else 684f
    }

    private var mushafText: MushafText? = null
    /** The asset that failed and why, drawn on the panel instead of an empty page. */
    private var mushafError: String? = null
    private var layoutSurah = -1
    private var layoutW = -1
    private var layoutH = -1
    private var readLayout: StaticLayout? = null
    private var lineTops = IntArray(0)
    /** The first line of every page. Greedy: a page takes every line that fits, so no page leaves a line of its box empty. */
    private var pageStarts = IntArray(0)
    private var readPages = 1
    /** The page on screen as its own layout, so the line above it and the line below it can never bleed into it. */
    private var pageLayout: StaticLayout? = null
    private var pageKey = ""
    /** The face the open surah is drawn at: [Read.SP], or larger when the whole surah fits one page. */
    private var readSp = Read.SP
    /** The text box the panel was last drawn in, so the keys can clamp to the same page count the frame shows. */
    private var readW = 0
    private var readH = 0
    /** Where the last page was drawn, and where its clip ended: the audit tests read these to prove nothing is sliced. */
    private var pageTopDrawn = 0f
    private var pageBottomDrawn = 0f
    private var pageClipBottomDrawn = 0f

    /**
     * The bundled text, read once and only when the reader is opened: the surah list, the reciters and the player never
     * touch it, so the screen still costs nothing until someone presses المصحف.
     */
    private fun mushaf(): MushafText? {
        mushafText?.let { return it }
        if (mushafError != null) return null
        return try {
            MushafLoader.load(context).also { mushafText = it }
        } catch (e: QuranDataException) {
            mushafError = e.asset + " · " + (e.cause?.javaClass?.simpleName ?: e.javaClass.simpleName)
            null
        }
    }

    /**
     * The whole surah laid out once, then cut into pages at line boundaries. That is the rule the owner asked for: a
     * verse longer than a page is split over two pages, never dropped, and a page can never end in the middle of a line
     * because a page is a whole number of lines.
     */
    private fun layoutFor(surah: MushafSurah, w: Int, h: Int): StaticLayout? {
        readLayout?.let { if (layoutSurah == surah.number && layoutW == w && layoutH == h) return it }
        if (w <= 0 || h <= 0) return null
        val body = surah.oneText()
        var sp = Read.SP
        var l = buildBody(body, sp, w)
        // A surah that fits one page is grown until one more step would spill onto a second page, so الفاتحة is not two
        // lines at the top of an empty frame. A surah of more than one page keeps one size, so paging never resizes.
        if (pageCountOf(l, h) == 1) {
            var next = sp + 2f
            while (next <= Read.MAX_SP) {
                val bigger = buildBody(body, next, w)
                if (pageCountOf(bigger, h) > 1) break
                l = bigger; sp = next; next += 2f
            }
        }
        readSp = sp
        val n = l.lineCount
        val tops = IntArray(n + 1)
        for (i in 0 until n) tops[i] = l.getLineTop(i)
        tops[n] = l.getLineBottom(n - 1)
        lineTops = tops
        // Greedy pages: each takes every line whose bottom still fits the box. A fixed number of lines per page was the
        // first cut and it wasted half the panel, because Uthmani lines are not all the same height: one tall line set
        // the count for the whole surah.
        val starts = ArrayList<Int>(n / 4 + 1)
        starts.add(0)
        var i = 0
        while (i < n) {
            val top = tops[i]
            var j = i
            while (j + 1 < n && tops[j + 2] - top <= h) j++
            if (j + 1 < n) starts.add(j + 1)
            i = j + 1
        }
        pageStarts = starts.toIntArray()
        readPages = starts.size
        pageLayout = null; pageKey = ""
        layoutSurah = surah.number; layoutW = w; layoutH = h; readLayout = l
        return l
    }

    /**
     * One page as its own layout, cut at the master layout's own line boundaries. Drawn from a substring the page
     * carries only its lines: the marks of the line above or below cannot show inside it, which a clip on the master
     * layout allowed at the page's edge.
     */
    private fun buildBody(body: CharSequence, sp: Float, w: Int): StaticLayout =
        StaticLayout.Builder.obtain(body, 0, body.length, QuranText.paint(kufi, sp, Palette.textPrimary), w)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)   // RTL: normal is the right edge
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setIncludePad(true)                            // harakat above and below stay inside the line
            .setLineSpacing(0f, Read.LINE_MULT)
            .build()

    /** How many pages a layout takes in a box [h] tall, by the same greedy rule the pages are cut with. */
    private fun pageCountOf(l: StaticLayout, h: Int): Int {
        val n = l.lineCount
        var pages = 1
        var i = 0
        while (i < n) {
            val top = l.getLineTop(i)
            var j = i
            while (j + 1 < n && l.getLineBottom(j + 1) - top <= h) j++
            if (j + 1 < n) pages++
            i = j + 1
        }
        return pages
    }

    private fun pageLayoutFor(master: StaticLayout, from: Int, to: Int, w: Int): StaticLayout {
        val key = "$layoutSurah:$from:$to:$w:$layoutH"
        pageLayout?.let { if (pageKey == key) return it }
        val body = master.text
        val a = master.getLineStart(from)
        val b = master.getLineEnd(to - 1)
        val l = buildBody(body.subSequence(a, b), readSp, w)
        pageLayout = l; pageKey = key
        return l
    }

    /** The reader's measured geometry, for the tests that prove no line is lost between two pages. */
    internal val readerPages get() = readPages
    internal val readerLineCount get() = (lineTops.size - 1).coerceAtLeast(0)
    internal val readerPageStarts get() = pageStarts
    internal val readerBoxHeight get() = readH
    internal fun readerPageLayout(surah: Int, page: Int): StaticLayout? {
        val s = mushaf()?.surah(surah) ?: return null
        val m = layoutFor(s, readW, readH) ?: return null
        val from = pageStarts.getOrElse(page) { 0 }
        val to = if (page + 1 < pageStarts.size) pageStarts[page + 1] else m.lineCount
        return pageLayoutFor(m, from, to, readW)
    }
    internal val readerPageTop get() = pageTopDrawn
    internal val readerPageBottom get() = pageBottomDrawn
    internal val readerPageClipBottom get() = pageClipBottomDrawn
    internal val readerSp get() = readSp
    internal val readerWidth get() = readW
    internal fun readerLineTop(i: Int) = lineTops[i]
    internal fun readerLineBottom(i: Int) = lineTops[i + 1]
    internal fun readerPageOfLine(line: Int) = pageStarts.indexOfLast { it <= line }.coerceAtLeast(0)
    internal fun readerLayout(surah: Int): StaticLayout? = mushaf()?.surah(surah)?.let { layoutFor(it, readW, readH) }
    internal fun mushafSurah(number: Int): MushafSurah? = mushaf()?.surah(number)

    /** Pages the open surah takes in the box it was last drawn in: what the remote's page keys clamp to. */
    private fun mushafPages(): Int {
        val d = mushaf() ?: return 1
        val s = d.surah(controller.mushafSurah) ?: return 1
        layoutFor(s, readW, readH) ?: return 1
        return readPages
    }

    private fun mushafTab(c: Canvas) {
        val top = Read.TOP
        val bottom = Read.bottom(controller.barPresent)
        val l = margin
        val r = right
        rr(c, l, top, r, bottom, Radius.CARD, (Palette.card and 0xFFFFFF) or (0xDC shl 24))
        rrLine(c, l, top, r, bottom, Radius.CARD, (Palette.gold400 and 0xFFFFFF) or (0x66 shl 24), 1.6f)
        // the frame is thick and clear while the reader holds the focus: three glow rings and a 3-unit focus line
        if (controller.zone == QZone.MUSHAF) ring(c, l, top, r, bottom, Radius.CARD)

        val number = controller.mushafSurah
        val meta = controller.data.surah(number)
        val loaded = mushaf()
        val verseCount = loaded?.surah(number)?.verses
        val name = "سورة " + (meta?.name ?: arabicDigits(number.toString()))
        text(c, name, r - Read.PAD, top + Space.L, 620f, Type.TITLE, kufiB, Palette.textPrimary)
        val facts = buildList {
            if (meta != null) add(if (meta.makki) "مكية" else "مدنية")
            if (verseCount != null) add(arabicDigits(verseCount.toString()) + " آية")
            // the surah's own pages in the printed mushaf, from suwar.json: a real fact, not a page we computed
            if (meta != null) add("صفحات المصحف " + arabicDigits(meta.startPage.toString()) + "–" + arabicDigits(meta.endPage.toString()))
        }
        text(c, facts.joinToString(" · "), r - Read.PAD, top + Space.L + Read.TITLE_H, 760f, Type.CAPTION, kufi, Palette.gold300)

        val tl = l + Read.PAD
        val tr = r - Read.PAD
        val tt = top + Space.L + Read.TITLE_H + Read.META_H + Space.S
        val tb = bottom - Read.PAD - Read.FOOT_H - Space.S
        readW = (tr - tl).toInt(); readH = (tb - tt).toInt()

        val page = controller.mushafPage
        val foot = bottom - Read.PAD - Read.FOOT_H
        text(c, "صفحة " + arabicDigits((page + 1).toString()) + " من " + arabicDigits(readPages.toString()),
            r - Read.PAD, foot, 400f, Type.CAPTION, kufiB, Palette.gold300)
        text(c, "OK قائمة السور · أعلى وأسفل الصفحات · يمين ويسار السور", tl + 420f, foot, 420f, Type.CAPTION, kufi,
            Palette.textMuted, align = Layout.Alignment.ALIGN_OPPOSITE)

        if (loaded == null) {
            text(c, "تعذّر تحميل نص المصحف", tr, tt, tr - tl, Type.LABEL, kufiB, Palette.textPrimary)
            text(c, mushafError ?: "", tr, tt + 34f, tr - tl, Type.CAPTION, kufi, Palette.textMuted)
            return
        }
        val surah = loaded.surah(number)
        if (surah == null) {
            text(c, "السورة " + arabicDigits(number.toString()) + " غير موجودة في النص", tr, tt, tr - tl, Type.LABEL, kufiB, Palette.textPrimary)
            return
        }
        val master = layoutFor(surah, readW, readH) ?: return
        val start = pageStarts.getOrElse(page) { 0 }
        val end = if (page + 1 < pageStarts.size) pageStarts[page + 1] else master.lineCount
        val one = pageLayoutFor(master, start, end, readW)
        // a surah that fits one page is centred in it; a page of a longer surah starts at the top, where it continues
        val ty = if (readPages == 1) tt + ((tb - tt - one.height) / 2f).coerceAtLeast(0f) else tt
        // The clip is expressed where the page is actually drawn: with the page centred the box top is above it, and a
        // clip at tt + height used to slice the last line in half (the 1280x720 overlap).
        val clipBottom = min(tb, ty + one.height)
        pageTopDrawn = ty; pageBottomDrawn = ty + one.height; pageClipBottomDrawn = clipBottom
        c.save()
        c.clipRect(tl, ty, tr, clipBottom)
        c.translate(tl, ty)
        one.draw(c)
        c.restore()
        // the page is recorded with its own line count, so the no-clip audit sees the layout that was actually drawn
        drawn.add(Drawn("«$name» صفحة " + arabicDigits((page + 1).toString()), readSp, tr - tl, tb - tt, Fit(one, readSp), one.lineCount))
    }

    // ---------------------------------------------------------------- player bar (spec section 11)

    /**
     * The player bar's progress geometry, in one place so a test can prove the gold fill never runs under a time label.
     * The track sits between the two labels with 20 units of clearance on each side.
     */
    object BarGeom {
        const val TRACK_W = 300f
        const val TRACK_RIGHT = 560f   // from the box's right edge: 20 clear of the elapsed label
        const val ELAPSED_RIGHT = 480f
        const val REMAINING_RIGHT = 880f
        const val CLEAR = 20f
        fun trackLeft(boxRight: Float, frac: Float) = boxRight - TRACK_RIGHT - TRACK_W * frac.coerceIn(0f, 1f)
        fun trackRightEdge(boxRight: Float) = boxRight - TRACK_RIGHT
        const val PREV_R = 17f
        const val PLAY_R = 20f
        const val NEXT_R = 17f
        const val SPEED_W = 68f
        const val REPEAT_W = 120f
        /** Base gaps inside the cluster, right to left: prev|play, play|next, next|speed, speed|repeat. */
        const val GAP_A = 15f
        const val GAP_B = 15f
        const val GAP_C = 15f
        const val GAP_D = 16f
        /** How close the cluster's right edge may come to the elapsed label. */
        const val CLUSTER_CLEAR = 24f
        /**
         * The cluster's five x positions: the repeat pill's left, the speed pill's left, and the three control centres.
         * Fitted: the cluster keeps the right edge it always had when there is room, moves right toward the elapsed
         * label when there is not, and shrinks its gaps before it would ever run past the frame's margin.
         */
        fun cluster(boxRight: Float, elapsedLeft: Float, margin: Float): FloatArray {
            val w = 2 * PREV_R + 2 * PLAY_R + 2 * NEXT_R + SPEED_W + REPEAT_W
            val gaps = GAP_A + GAP_B + GAP_C + GAP_D
            val rightEdge = minOf(boxRight - 953f, elapsedLeft - CLUSTER_CLEAR)
            var g = 1f
            var left = rightEdge - (w + gaps)
            if (left < margin) {
                g = ((gaps - (margin - left)) / gaps).coerceIn(0.15f, 1f)
                left = rightEdge - (w + gaps * g)
                if (left < margin) left = margin
            }
            val repeatLeft = left
            val speedLeft = repeatLeft + REPEAT_W + GAP_D * g
            val nextX = speedLeft + SPEED_W + GAP_C * g + NEXT_R
            val playX = nextX + NEXT_R + GAP_B * g + PLAY_R
            val prevX = playX + PLAY_R + GAP_A * g + PREV_R
            return floatArrayOf(repeatLeft, speedLeft, prevX, playX, nextX)
        }
        fun elapsedBox(boxRight: Float, w: Float) = floatArrayOf(boxRight - ELAPSED_RIGHT - w, boxRight - ELAPSED_RIGHT)
        fun remainingBox(boxRight: Float, w: Float) = floatArrayOf(boxRight - REMAINING_RIGHT - w, boxRight - REMAINING_RIGHT)
    }

    /** The bar is 84 tall (600..684): its two lines measure 76 together, so 64 cut the name and 84 still clears the footer. */
    private fun playerBar(c: Canvas) {
        val ct = controller; val st = ct.state; val req = st.request ?: return
        val rec = ct.data.reciter(req.reciterId)
        rr(c, margin, 600f, right, 684f, Radius.CARD_S, Palette.cardStrong)
        rrLine(c, margin, 600f, right, 684f, Radius.CARD_S, (Palette.gold400 and 0xFFFFFF) or (0x45 shl 24), 1f)
        if (rec != null) portrait(c, right - 42f, 640f, 22f, rec, false)
        val tf = QuranText.fit(req.surahName, 240, Type.LABEL, Type.MIN, 1, kufiB, Palette.textPrimary)
        val sf = QuranText.fit(req.reciterName, 240, Type.CAPTION, Type.MIN, 1, kufi, Palette.textMuted)
        val y0 = 640f - (tf.height + sf.height) / 2f
        c.save(); c.translate(right - 80f - 240f, y0); tf.layout.draw(c); c.restore()
        c.save(); c.translate(right - 80f - 240f, y0 + tf.height); sf.layout.draw(c); c.restore()
        drawn.add(Drawn(req.surahName, tf.sp, 240f, 0f, tf)); drawn.add(Drawn(req.reciterName, sf.sp, 240f, 0f, sf))
        val tp = QuranText.paint(cairo7, Type.CAPTION, Palette.textSecondary)
        // The clock is Latin, everywhere: he read Arabic-Indic ٥ as ٧ and a four-dot ٠٠:٠٠ as a cut time. Arabic-Indic
        // stays where a number is a count (the ayah badge, the page counter), never where it is a clock.
        val el = fmt(st.positionMs); val rem = "\u2212" + fmt(maxOf(0, st.durationMs - st.positionMs))
        val elX = BarGeom.elapsedBox(right, tp.measureText(el))[0]; val remX = BarGeom.remainingBox(right, tp.measureText(rem))[0]
        // progress: x 470..870, fills from the right
        rr(c, BarGeom.trackLeft(right, 1f), 637f, BarGeom.trackRightEdge(right), 643f, Radius.PILL, Palette.stroke)
        val frac = if (st.durationMs > 0) (st.positionMs.toFloat() / st.durationMs).coerceIn(0f, 1f) else 0f
        if (frac > 0f) rr(c, BarGeom.trackLeft(right, frac), 637f, BarGeom.trackRightEdge(right), 643f, Radius.PILL, Palette.gold400)
        // the times go on top of the fill: at a high position the gold used to run under the remaining label
        c.drawText(el, elX, 644f, tp); c.drawText(rem, remX, 644f, tp)
        val fz = ct.zone == QZone.PLAYER
        fun foc(i: Int) = fz && ct.playerIndex == i
        // The cluster is fitted to the frame the way the chrome is: measured widths, gaps that shrink, and a right edge
        // that gives way to the elapsed label. Fixed offsets hung the repeat chip off the left edge at 1280, and a bar
        // can be the right width and still have a child hanging off its end.
        val cl = BarGeom.cluster(right, BarGeom.elapsedBox(right, tp.measureText(el))[0], margin)
        val repeatLeft = cl[0]; val speedLeft = cl[1]; val prevX = cl[2]; val playX = cl[3]; val nextX = cl[4]
        // prev points right, next points left (mirrored in RTL)
        control(c, prevX, 640f, 17f, foc(0)) { skip(c, prevX, 640f, pointRight = true) }
        control(c, playX, 640f, 20f, foc(1), gold = true) { playGlyph(c, playX, 640f, st.status == PlayStatus.PLAYING) }
        control(c, nextX, 640f, 17f, foc(2)) { skip(c, nextX, 640f, pointRight = false) }
        val sp = (if (st.speed % 1f == 0f) st.speed.toInt().toString() else st.speed.toString()) + "×"
        pill(c, speedLeft, 626f, speedLeft + BarGeom.SPEED_W, 658f, foc(3), false) {
            val p = QuranText.paint(cairo7, Type.CAPTION, if (foc(3)) Palette.textOnGold else Palette.textPrimary)
            c.drawText(sp, speedLeft + BarGeom.SPEED_W / 2f - p.measureText(sp) / 2f, 647f, p)
        }
        pill(c, repeatLeft, 626f, repeatLeft + BarGeom.REPEAT_W, 658f, foc(4), st.repeat) {
            val col = if (foc(4) || st.repeat) Palette.textOnGold else Palette.textPrimary
            // textMid takes the box's right edge, as the fixed version did: inside the chip, 8 clear of its border.
            textMid(c, "تكرار السورة", repeatLeft + BarGeom.REPEAT_W - 8f, 626f, 658f, BarGeom.REPEAT_W - 16f, Type.CAPTION, kufi, col, align = Layout.Alignment.ALIGN_CENTER)
        }
    }

    private fun control(c: Canvas, cx: Float, cy: Float, r: Float, focused: Boolean, gold: Boolean = false, glyph: () -> Unit) {
        if (gold) { fill.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, Palette.gold300, Palette.gold500, Shader.TileMode.CLAMP); fill.alpha = 255; c.drawCircle(cx, cy, r, fill); fill.shader = null }
        else { fill.shader = null; fill.color = if (focused) Palette.gold400 else Palette.card; c.drawCircle(cx, cy, r, fill) }
        if (focused) { stroke.color = Palette.focus; stroke.strokeWidth = 3f; c.drawCircle(cx, cy, r + 3f, stroke) }
        glyph()
    }

    private fun pill(c: Canvas, l: Float, t: Float, r: Float, b: Float, focused: Boolean, on: Boolean, content: () -> Unit) {
        if (focused || on) goldFill(c, l, t, r, b, Radius.CHIP) else { rr(c, l, t, r, b, Radius.CARD_S, Palette.card); rrLine(c, l, t, r, b, Radius.CARD_S, (Palette.stroke and 0xFFFFFF) or (0x90 shl 24), 1f) }
        if (focused) ring(c, l, t, r, b, Radius.CHIP)
        content()
    }

    private fun skip(c: Canvas, cx: Float, cy: Float, pointRight: Boolean) {
        val s = 7f; val p = Path()
        if (pointRight) { p.moveTo(cx - s, cy - s); p.lineTo(cx + s - 3f, cy); p.lineTo(cx - s, cy + s); p.close() }
        else { p.moveTo(cx + s, cy - s); p.lineTo(cx - s + 3f, cy); p.lineTo(cx + s, cy + s); p.close() }
        fill.shader = null; fill.color = Palette.textPrimary; c.drawPath(p, fill)
        val bx = if (pointRight) cx + s - 1f else cx - s + 1f
        c.drawRect(bx - 1.5f, cy - s, bx + 1.5f, cy + s, fill)
    }

    private fun playGlyph(c: Canvas, cx: Float, cy: Float, playing: Boolean) {
        fill.shader = null; fill.color = Palette.textOnGold
        if (playing) { c.drawRect(cx - 7f, cy - 8f, cx - 2.5f, cy + 8f, fill); c.drawRect(cx + 2.5f, cy - 8f, cx + 7f, cy + 8f, fill) }
        else { val p = Path(); p.moveTo(cx + 7f, cy - 9f); p.lineTo(cx - 8f, cy); p.lineTo(cx + 7f, cy + 9f); p.close(); c.drawPath(p, fill) }
    }
}
