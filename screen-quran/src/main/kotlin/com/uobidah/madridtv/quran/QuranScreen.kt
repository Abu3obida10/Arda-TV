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
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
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
 * القرآن الكريم: surah list, reciter grid and player bar, drawn on a 1280x720 design canvas scaled to the view.
 * Reciters follow section 11 of the design spec. The surah list has no spec yet and is built from the same tokens.
 * The page reader is not part of this build: it waits on a verified page-to-ayah map.
 */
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

    /** The surah open in the reader, or null when the tabs are showing. */
    private var readerSurah: Surah? = null
    private var readerRows: List<ReaderRow> = emptyList()
    private var readerTop = 0
    /** Where the reader's tafsir comes from. The app reads its assets; a harness can point it at the same files on disk. */
    internal var tafsirSource: TafsirSource? = null
    private val tafsirIndex by lazy { TafsirIndex(tafsirSource ?: AssetTafsirSource(context.applicationContext.assets)) }

    /** Opens the reader on [surah]: its ayahs with their tafsir, as the data has them. */
    fun openReader(surah: Surah) {
        readerSurah = surah
        readerRows = QuranReader.rows(tafsirIndex, surah.id)
        readerTop = 0
        invalidate()
    }

    /**
     * Moves through the reader: down first turns the page inside a long tafsir, and only when its lines run out does it
     * move to the next ayah. Nothing is skipped and nothing is cut.
     */
    fun readerNext(delta: Int) {
        val n = readerRows.size
        if (n == 0) return
        if (delta > 0) {
            if (readerNextLine in 1 until readerLineCount) { readerLine = readerNextLine }
            else { readerPage = (readerPage + 1).coerceIn(0, n - 1); readerLine = 0 }
        } else {
            if (readerLine > 0) readerLine = 0
            else { readerPage = (readerPage - 1).coerceIn(0, n - 1); readerLine = 0 }
        }
        invalidate()
    }

    /** The page the reader is on, for tests: ayah index and the first line of its tafsir shown. */
    internal fun readerPosition() = readerPage to readerLine

    fun closeReader() {
        if (readerSurah == null) return
        readerSurah = null; readerRows = emptyList(); invalidate()
    }

    init {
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
        KeyEvent.KEYCODE_DPAD_UP -> if (readerSurah != null) { readerNext(-1); true } else controller.key(QKey.UP)
        KeyEvent.KEYCODE_DPAD_DOWN -> if (readerSurah != null) { readerNext(1); true } else controller.key(QKey.DOWN)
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
            if (readerSurah != null) closeReader() else {
                val used = controller.back()
                if (!used) onExit?.invoke()
            }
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
    private fun arabicDigits(s: String) = QuranText.arabic(s)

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
            // placeholder: initials on a disc with a dashed ring, so it never reads as a real photo
            val hue = tone * 45f + 20f
            fill.shader = LinearGradient(cx, cy - r, cx, cy + r, android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.72f)), android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.65f, 0.38f)), Shader.TileMode.CLAMP)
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

    // ---------------------------------------------------------------- reader

    /** The reader shows one ayah and its tafsir per page: the tafsir of a single ayah can be longer than the screen. */
    private var readerPage = 0
    private var readerLine = 0          // the first line of the current ayah's tafsir that this page shows
    private var readerNextLine = 0      // the first line the next page should show
    private var readerLineCount = 0     // how many lines this ayah's tafsir has in total

    /**
     * The surah's ayahs with their tafsir, one ayah per page. The quoted scripture inside ﴿﴾ is drawn at full ink and bold
     * at the same size as its line; the explanation around it recedes to the secondary ink; the attribution and licence
     * sit at the foot in muted ink and never below Type.MIN. An ayah the data does not carry has no page and no badge.
     * When a tafsir is longer than the page, the rest is not clipped away silently: the foot says it continues.
     */
    private fun reader(c: Canvas, surah: Surah) {
        val rows = readerRows
        rr(c, margin, Space.M, right, Space.M + 52f, Radius.CARD_S, (Palette.card and 0xFFFFFF) or (0xB0 shl 24))
        text(c, surah.name, right - Space.L, 20f, 560f, Type.BODY_L, kufiB, Palette.textPrimary)
        text(c, "${arabicDigits((readerPage + 1).toString())} من ${arabicDigits(rows.size.toString())}", right - Space.L - 320f, 27f, 300f, Type.CAPTION, kufi, Palette.textMuted)
        rr(c, margin + Space.M, Space.M + Space.S, margin + Space.M + 92f, Space.M + 44f, Radius.CHIP, (Palette.cardStrong and 0xFFFFFF) or (0xC0 shl 24))
        textMid(c, "رجوع", 112f, 22f, 54f, 60f, Type.CAPTION, kufi, Palette.textPrimary)
        val r = rows.getOrNull(readerPage) ?: return
        var x = right - Space.L
        val num = r.ayah
        if (num != null) {   // only where the data carries a number, never from the position
            stroke.color = Palette.gold400; stroke.strokeWidth = 2f; stroke.strokeCap = Paint.Cap.ROUND
            c.drawCircle(right - 44f, 122f, 18f, stroke)
            val np = QuranText.paint(cairo7, Type.CAPTION, Palette.gold400)
            val s2 = arabicDigits(num.toString())
            c.drawText(s2, right - 44f - np.measureText(s2) / 2f, 127f, np)
            x = right - 74f
        }
        val aw = (x - margin - Space.L).toInt().coerceAtLeast(1)
        val af = QuranText.fit(r.ayahText, aw, Type.BODY, Type.MIN, 2, kufiB, Palette.textPrimary)
        c.save(); c.translate(x - aw, 96f); af.layout.draw(c); c.restore()
        drawn.add(Drawn(r.ayahText, af.sp, aw.toFloat(), af.height.toFloat(), af, 2))
        val sb = SpannableStringBuilder()
        for (sp in r.spans) {
            val start = sb.length
            sb.append(sp.text)
            if (sp.quoted) {
                sb.setSpan(ForegroundColorSpan(Palette.textPrimary), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(StyleSpan(android.graphics.Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else sb.setSpan(ForegroundColorSpan(Palette.textSecondary), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val ty = 96f + af.height + Space.M
        val tf = QuranText.fit(sb, aw, Type.CAPTION, Type.MIN, Int.MAX_VALUE, kufi, Palette.textSecondary)
        val pageBottom = 552f
        // how many lines of this tafsir fit on the page from the current line on
        var line = readerLine.coerceIn(0, maxOf(0, tf.layout.lineCount - 1))
        var last = line
        while (last < tf.layout.lineCount && ty + tf.layout.getLineBottom(last) - tf.layout.getLineTop(line) <= pageBottom) last++
        c.save()
        c.clipRect((x - aw), ty, x, pageBottom)
        c.translate(x - aw, ty - tf.layout.getLineTop(line))
        tf.layout.draw(c)
        c.restore()
        drawn.add(Drawn(r.tafsirText, tf.sp, aw.toFloat(), tf.height.toFloat(), tf, Int.MAX_VALUE))
        readerNextLine = last; readerLineCount = tf.layout.lineCount
        val more = last < tf.layout.lineCount
        val m = tafsirIndex.meta()
        if (more) text(c, "يتبع · اضغط لأسفل", right, 560f, 300f, Type.CAPTION, kufiB, Palette.gold300)
        // The licence line is a legal claim and a URL: it has to be readable at 1:1, not just present. One step up from
        // the floor, quiet, and the licence line gets the secondary ink because it carries the claim.
        text(c, m.creditLine(), right, 588f, right - margin, Type.CAPTION, kufi, Palette.textMuted)
        text(c, m.licenseLine(), right, 616f, right - margin, Type.CAPTION, kufi, Palette.textSecondary)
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
        val open = readerSurah
        if (open != null) { reader(canvas, open); canvas.restore(); return }
        header(canvas)
        tabs(canvas)
        when (controller.tab) {
            QTab.SURAHS -> surahs(canvas, now)
            QTab.RECITERS -> reciters(canvas, now)
            QTab.SEARCH -> searchTab(canvas, now)
            QTab.FAVS -> favsTab(canvas, now)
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

    private fun tabs(c: Canvas) {
        val ct = controller
        val names = listOf("السور" to QTab.SURAHS, "القرّاء" to QTab.RECITERS, "بحث" to QTab.SEARCH, "المفضلة" to QTab.FAVS)
        for ((i, p) in names.withIndex()) {
            val r = right - Space.L - i * 118f; val l = r - 110f
            val sel = ct.tab == p.second
            if (sel) goldFill(c, l, 72f, r, 116f, Radius.CARD_S) else rr(c, l, 72f, r, 116f, Radius.CARD_S, Palette.card)
            textMid(c, p.first, r - Space.S, 72f, 116f, 104f, Type.LABEL, kufiB, if (sel) Palette.textOnGold else Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
            if (ct.zone == QZone.TABS && sel) ring(c, l, 72f, r, 116f, Radius.CARD_S)
        }
    }

    // ---------------------------------------------------------------- surah list

    private fun surahs(c: Canvas, now: Long) {
        val ct = controller
        strip(c)
        val list = ct.availableSurahs
        val top = ct.surahTop
        val cardW = gridW(QuranController.SURAH_COLS)
        for (row in top until min(top + QuranController.SURAH_ROWS, ct.surahRows)) for (col in 0 until QuranController.SURAH_COLS) {
            val idx = row * QuranController.SURAH_COLS + col
            if (idx >= list.size) break
            val cr = right - col * (cardW + gridGap); val y = 182f + (row - top) * 92f
            itemCard(c, Item.S(list[idx]), cr - cardW, y, cr, y + 84f, ct.zone == QZone.GRID && ct.surahIndex == idx, now, true)
        }
        footer(c, "السور", ct.moreBelowSurahs, list.size, 566f)
        pinHint(c, 566f, "اضغط مطولاً على OK للتثبيت في المفضلة")
    }

    private fun strip(c: Canvas) {
        val ct = controller
        // reciter chip
        val rf = ct.zone == QZone.STRIP && ct.stripIndex == 0
        chip(c, right - 472f, 116f, right, 170f, rf)
        val ink = if (rf) Palette.textOnGold else Palette.textPrimary
        val sub = if (rf) Palette.textOnGold else Palette.gold300
        labelLine(c, "القارئ", right - 16f, 130f, Type.CAPTION, kufi, sub)
        textMid(c, ct.reciter.name, right - 76f, 116f, 170f, 290f, Type.LABEL, kufiB, ink)
        if (ct.hasMoshafChoice) {   // a fact about the reciter, so it sits beside the name
            val n = ct.reciter.moshafs.indexOf(ct.moshaf) + 1
            textMid(c, "$n من ${ct.reciter.moshafs.size}", right - 368f, 116f, 170f, 84f, Type.CAPTION, kufi, sub, align = Layout.Alignment.ALIGN_OPPOSITE)
        }
        // moshaf chip, a control only when the reciter has more than one recording
        if (ct.hasMoshafChoice) {
            val mf = ct.zone == QZone.STRIP && ct.stripIndex == 1
            chip(c, margin, 116f, right - 484f, 170f, mf)
            val ink2 = if (mf) Palette.textOnGold else Palette.textPrimary
            val sub2 = if (mf) Palette.textOnGold else Palette.gold300
            labelLine(c, "المصحف", right - 484f - Space.L, 130f, Type.CAPTION, kufi, sub2)
            textMid(c, ct.moshaf.name, right - 484f - 78f, 116f, 170f, right - 484f - 94f - margin, Type.LABEL, kufiB, ink2)
        } else {
            // one recording only: an information panel of the same size, not a control, so the row looks the same in every state
            rr(c, margin, 116f, right - 484f, 170f, 16f, (Palette.card and 0xFFFFFF) or (0x80 shl 24))
            labelLine(c, "المصحف", right - 484f - Space.L, 130f, Type.CAPTION, kufi, Palette.gold300)
            textMid(c, ct.moshaf.name, right - 484f - 78f, 116f, 170f, right - 484f - 94f - margin, Type.LABEL, kufi, Palette.textSecondary)
        }
    }

    private fun chip(c: Canvas, l: Float, t: Float, r: Float, b: Float, focused: Boolean) {
        if (focused) { goldFill(c, l, t, r, b, Radius.CARD_S); ring(c, l, t, r, b, Radius.CARD_S) }
        else { rr(c, l, t, r, b, Radius.CARD_S, Palette.card); rrLine(c, l, t, r, b, Radius.CARD_S, (Palette.stroke and 0xFFFFFF) or (0x90 shl 24), 1f) }
    }

    private fun pinHint(c: Canvas, y: Float, text: String) =
        text(c, text, 620f, y, 560f, Type.CAPTION, kufi, Palette.textMuted)

    /**
     * One row for a surah or a reciter, used in the surah list, favourites and search results: the name on one line
     * with a short fact under it, the same shape as a Hisn card. A gold star sits at the left when the item is pinned.
     */
    private fun itemCard(c: Canvas, item: Item, l: Float, t: Float, r: Float, b: Float, focused: Boolean, now: Long, showPin: Boolean) {
        val ct = controller
        val surah = (item as? Item.S)?.surah
        val dim = surah != null && !ct.isAvailable(surah)
        val playing = surah != null && ct.isPlayingSurah(surah)
        if (focused) goldFill(c, l, t, r, b, Radius.CARD_S) else {
            rr(c, l, t, r, b, Radius.CARD_S, Palette.card)
            rrLine(c, l, t, r, b, Radius.CARD_S, if (playing) Palette.gold400 else (Palette.stroke and 0xFFFFFF) or (0x90 shl 24), if (playing) 1.6f else 1f)
        }
        fun fade(col: Int) = if (dim && !focused) (col and 0xFFFFFF) or (0x90 shl 24) else col
        val ink = fade(if (focused) Palette.textOnGold else Palette.textPrimary)
        val sub = fade(if (focused) Palette.textOnGold else Palette.textMuted)
        val cx = r - Space.XXL - Space.XS; val cy = (t + b) / 2f
        val name: String; val meta: String
        if (surah != null) {
            val badgeInk = fade(if (focused) Palette.textOnGold else Palette.gold400)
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
        if (showPin && ct.isPinned(item)) star(c, starX, cy, 9f, true, if (focused) Palette.textOnGold else Palette.gold400)
        if (playing) badge(c, starX + 44f, cy - 11f, now, true, onGold = focused)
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
        val cardW = gridW(QuranController.SURAH_COLS)
        for (row in top until min(top + QuranController.SURAH_ROWS, ct.favRows)) for (col in 0 until QuranController.SURAH_COLS) {
            val idx = row * QuranController.SURAH_COLS + col
            if (idx >= items.size) break
            val cr = right - col * (cardW + gridGap); val y = 132f + (row - top) * 92f
            itemCard(c, items[idx], cr - cardW, y, cr, y + 84f, ct.zone == QZone.GRID && ct.favIndex == idx, now, false)
        }
        footer(c, "المفضلة", ct.moreBelowFavs, items.size, 566f)
        pinHint(c, 566f, "اضغط مطولاً على OK لإزالة العنصر من المفضلة")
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
        for (row in top until min(top + QuranController.REC_ROWS, ct.reciterRows)) for (col in 0 until QuranController.REC_COLS) {
            val idx = row * QuranController.REC_COLS + col
            if (idx >= ct.data.reciters.size) break
            val cr = right - col * (cardW + gridGap); val y = 132f + (row - top) * 216f
            reciterCard(c, ct.data.reciters[idx], cr - cardW, y, cr, y + 212f, ct.zone == QZone.GRID && ct.reciterIndex == idx, now)
        }
        footer(c, "القرّاء", ct.moreBelowReciters, ct.data.reciters.size, 556f)
        pinHint(c, 556f, "اضغط مطولاً على OK للتثبيت في المفضلة")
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
        if (more) chevronDown(c, 640f, y + 10f, Palette.gold300)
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
