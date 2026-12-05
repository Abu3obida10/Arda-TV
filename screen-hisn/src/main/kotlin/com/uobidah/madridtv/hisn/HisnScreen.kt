package com.uobidah.madridtv.hisn

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.text.Layout
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.View
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.RowFit
import kotlin.math.roundToInt
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * حصن المسلم, drawn on a 720-unit-high surface whose width follows the window's aspect, and scaled to whatever size it
 * is given (1 unit = 1dp at 720p, 1.5px at 1080p). Geometry follows section 14 of the design spec and the approved
 * renders. All state lives in [HisnController]; this view draws it and forwards keys.
 */
class HisnScreen(
    context: Context,
    val controller: HisnController,
    private val clock: () -> Long = { SystemClock.uptimeMillis() }
) : View(context) {

    /** Set by the host to show the phone hand-off chip under the keyboard. Without it the chip is not drawn. */
    var onPhoneSearch: (() -> Unit)? = null
    /** Called when BACK is pressed on the first screen, so the host can close it. */
    var onExit: (() -> Unit)? = null

    private val kufi = HisnFonts.kufi(context, false)
    private val kufiB = HisnFonts.kufi(context, true)
    private val cairo7 = HisnFonts.cairo(context, 700)
    private val cairo8 = HisnFonts.cairo(context, 800)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val rowCache = HashMap<String, Fit>()
    /** Read by the D-pad guard, which has to see the offset the screen actually draws at. */
    internal var scrollY = 0f
    private var resultTop = 0
    private var attached = false

    /** The drawn surface width in design units: 1280 on a 16:9 window, 1558 on his 2560x1183. */
    private var boxW = 1280f

    /** Every text drawn in the last frame: its size and box, so a test can prove nothing was shrunk below the floor or clipped. */
    class Drawn(val text: String, val sp: Float, val boxW: Float, val boxH: Float, val fit: Fit)
    val drawn = ArrayList<Drawn>()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        layoutDirection = LAYOUT_DIRECTION_RTL
        controller.onChange = { invalidate(); scheduleTick() }
    }

    private val tick = object : Runnable {
        override fun run() {
            controller.tick(clock())
            invalidate()
            if (controller.holding || controller.advanceAt >= 0) postDelayed(this, 33)
        }
    }

    private fun scheduleTick() {
        removeCallbacks(tick)
        if (controller.holding || controller.advanceAt >= 0) postDelayed(tick, 33)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow(); attached = true
        // This screen is one focusable view with no children, and every key it takes it takes in onKeyDown. A screen
        // swapped in by the host arrives with nothing focused, and the window drops the press before it gets here: on
        // his TV the whole screen sat still. It asks for the focus itself so the first DOWN is already the screen's.
        post { if (!hasFocus() && findFocus() == null) requestFocus() }
    }
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(tick)
        // Idempotent: it writes the current counters, never adds to what is stored, so a second call cannot double count.
        if (attached) controller.flush()
        attached = false
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val now = clock()
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> controller.key(HKey.UP, now)
            KeyEvent.KEYCODE_DPAD_DOWN -> controller.key(HKey.DOWN, now)
            KeyEvent.KEYCODE_DPAD_LEFT -> controller.key(HKey.LEFT, now)
            KeyEvent.KEYCODE_DPAD_RIGHT -> controller.key(HKey.RIGHT, now)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (event.repeatCount == 0) controller.okDown(now)   // auto repeat must never count again
                true
            }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                val used = controller.back()
                if (!used) onExit?.invoke()
                used || onExit != null
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> { controller.okUp(clock()); true }
        else -> super.onKeyUp(keyCode, event)
    }

    // ---------------------------------------------------------------- touch
    // The screen was written for the remote and took no touch at all: on a phone every tap did nothing. A tap now hits what
    // was drawn under the finger (the rectangles of the last frame), and a drag moves like the D-pad.

    /** Where the last frame drew its tappable things, in design units, newest last. */
    private class Hit(val l: Float, val t: Float, val r: Float, val b: Float, val act: () -> Unit)
    private val hitRects = ArrayList<Hit>()
    private var downX = 0f
    private var downY = 0f
    private var lastStepY = 0f
    private var lastStepX = 0f
    private var dragged = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private fun hit(l: Float, t: Float, r: Float, b: Float, act: () -> Unit) { hitRects.add(Hit(l, t, r, b, act)) }

    /** A tap that landed on no drawn target still counts: in the reader it is the count, elsewhere it is OK. */
    internal fun tapAt(ux: Float, uy: Float) {
        val h = hitRects.lastOrNull { ux >= it.l && ux <= it.r && uy >= it.t && uy <= it.b }
        if (h != null) { h.act(); return }
        val now = clock()
        if (controller.inReader || controller.overlay) { controller.okDown(now); controller.okUp(now) }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val u = if (height > 0) height / 720f else width / 1280f
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; lastStepX = e.x; lastStepY = e.y; dragged = false
                if (!hasFocus()) requestFocus()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val step = 90f
                val now = clock()
                var dy = e.y - lastStepY
                while (dy <= -step) { controller.key(HKey.DOWN, now); lastStepY -= step; dy += step; dragged = true }
                while (dy >= step) { controller.key(HKey.UP, now); lastStepY += step; dy -= step; dragged = true }
                var dx = e.x - lastStepX
                while (dx <= -step * 2) { controller.key(HKey.LEFT, now); lastStepX -= step * 2; dx += step * 2; dragged = true }
                while (dx >= step * 2) { controller.key(HKey.RIGHT, now); lastStepX += step * 2; dx -= step * 2; dragged = true }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!dragged && Math.abs(e.x - downX) < slop * 2 && Math.abs(e.y - downY) < slop * 2) {
                    performClick()
                    tapAt(e.x / u, e.y / u)
                }
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    override fun performClick(): Boolean { super.performClick(); return true }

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
        maxLines: Int = 1, floor: Float = min(sp, HisnText.FLOOR_SP), align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): Fit {
        val f = HisnText.fit(HisnText.latin(s), w.toInt(), sp, floor, maxLines, tf, color, align)
        c.save(); c.translate(right - w.toInt(), top); f.layout.draw(c); c.restore()
        drawn.add(Drawn(s, f.sp, w, f.height.toFloat(), f))
        return f
    }

    /** Vertically centred in [top, bottom]. */
    private fun textMid(
        c: Canvas, s: String, right: Float, top: Float, bottom: Float, w: Float, sp: Float, tf: android.graphics.Typeface,
        color: Int, maxLines: Int = 1, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): Fit {
        val f = HisnText.fit(HisnText.latin(s), w.toInt(), sp, min(sp, HisnText.FLOOR_SP), maxLines, tf, color, align)
        c.save(); c.translate(right - w.toInt(), (top + bottom - f.height) / 2f); f.layout.draw(c); c.restore()
        drawn.add(Drawn(s, f.sp, w, f.height.toFloat(), f))
        return f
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

    // ---------------------------------------------------------------- frame

    override fun onDraw(canvas: Canvas) {
        drawn.clear()
        hitRects.clear()
        // The height sets the scale, so nothing is clipped top or bottom, and the surface is as wide as the window's
        // aspect asks. Scaling by the width drew 1440 units tall inside a 1183-high view on his window and cut the
        // footer and the last row off the bottom.
        val u = if (height > 0) height / 720f else width / 1280f
        boxW = if (u > 0f) width / u else 1280f
        canvas.save(); canvas.scale(u, u)
        val now = clock()
        fill.alpha = 255   // a shader draws with the paint's alpha: never inherit the last frame's translucent fill
        fill.shader = LinearGradient(0f, 0f, 0f, 720f, Palette.bgDeep, Palette.bgRaise, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, boxW, 720f, fill); fill.shader = null
        val ct = controller
        header(canvas)
        if (!ct.inReader) tabs(canvas)
        when {
            ct.inReader -> reader(canvas, now)
            ct.tab == Tab.BROWSE -> browse(canvas)
            ct.tab == Tab.SEARCH -> searchView(canvas)
            else -> reader(canvas, now)
        }
        if (ct.overlay) overlay(canvas)
        canvas.restore()
    }

    private fun header(c: Canvas) {
        val ct = controller
        rr(c, 28f, 14f, boxW - 28f, 62f, 16f, (Palette.card and 0xFFFFFF) or (0xB0 shl 24))
        rrLine(c, 28f, 14f, boxW - 28f, 62f, 16f, (Palette.stroke and 0xFFFFFF) or (0x70 shl 24), 1f)
        val ch = ct.readerChapter
        val title = if (ct.inReader && ch != null) ch.title else "حصن المسلم"
        val sub = if (ct.inReader && ch != null) HisnText.dhikrCount(ch.items.size)
        else "${ct.book.chapters.size} باباً · ${ct.book.dhikrCount} ذكراً"
        val tf = text(c, title, boxW - 44f, 20f, 560f, 22f, kufiB, Palette.textPrimary)
        text(c, sub, boxW - 44f - tf.widestLine() - 16f, 27f, 260f, 12f, kufi, Palette.textMuted)
        // the back hint (the remote's back key does the work)
        hit(40f, 14f, 140f, 62f) { if (!controller.back()) onExit?.invoke() }
        rr(c, 40f, 22f, 124f, 54f, 16f, (Palette.cardStrong and 0xFFFFFF) or (0xC0 shl 24))
        textMid(c, "رجوع", 112f, 22f, 54f, 60f, 13f, kufi, Palette.textPrimary)
    }

    private fun tabs(c: Canvas) {
        val ct = controller
        val names = listOf("تصفح" to Tab.BROWSE, "بحث" to Tab.SEARCH, "مفضلة" to Tab.FAVS)
        for ((i, p) in names.withIndex()) {
            val r = boxW - 40f - i * 118f; val l = r - 110f
            val sel = ct.tab == p.second
            hit(l, 72f, r, 108f) { controller.tapTab(p.second) }
            if (sel) goldFill(c, l, 72f, r, 108f, 18f) else rr(c, l, 72f, r, 108f, 18f, Palette.card)
            textMid(c, p.first, r - 8f, 72f, 108f, 94f, 14f, kufiB, if (sel) Palette.textOnGold else Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
            if (ct.zone == Zone.TABS && sel) ring(c, l, 72f, r, 108f, 18f)
        }
    }

    // ---------------------------------------------------------------- browse

    private fun browse(c: Canvas) {
        val ct = controller
        val top = ct.gridTopRow
        val showRows = HisnController.BROWSE_VISIBLE_ROWS
        // The three columns fill the band between the margins whatever the surface width: 396 each on a 16:9 window,
        // 488 on his. A fixed 396 with a fixed 414 pitch stopped short of the band on every wider window.
        val gridRow = RowFit.fit((boxW - 56f).roundToInt(), 3, 18)
        val gridCell = gridRow.card.toFloat()
        val gridRight = FloatArray(3)
        var gridEdge = boxW - 28f
        for (i in 0 until 3) {
            gridRight[i] = gridEdge
            gridEdge -= gridCell + (gridRow.gaps.getOrNull(i) ?: 0).toFloat()
        }
        for (row in top until min(top + showRows, ct.gridRows)) {
            for (col in 0 until 3) {
                val idx = row * 3 + col
                if (idx >= ct.gridCount) break
                val right = gridRight[col]; val left = right - gridCell
                val y = 120f + (row - top) * 96f
                hit(left, y, right, y + 84f) { controller.tapGrid(idx) }
                card(c, idx, left, y, right, y + 84f, ct.zone == Zone.GRID && ct.gridIndex == idx)
            }
        }
        // 52 tall fade over the bottom of the last row: the list never looks complete while there is more
        if (ct.moreBelow) {
            val y1 = 120f + showRows * 96f - 12f; val y0 = y1 - 52f
            fill.alpha = 255
            fill.shader = LinearGradient(0f, y0, 0f, y1, Palette.bgRaise and 0xFFFFFF, Palette.bgRaise or (0xFF shl 24), Shader.TileMode.CLAMP)
            c.drawRect(0f, y0, boxW, y1 + 36f, fill); fill.shader = null
        }
        val (a, b) = ct.footerRange()
        val line = "الأبواب $a – $b من ${ct.book.chapters.size}" + if (ct.moreBelow) " · اضغط لأسفل لعرض المزيد" else ""
        text(c, line, boxW - 28f, 686f, 700f, 11f, kufi, Palette.gold300)
        if (ct.moreBelow) chevronDown(c, boxW / 2f, 694f, Palette.gold300)
        // No scrollbar: the fade above and the row counter in the footer carry position, as on every other list.
    }

    private fun card(c: Canvas, idx: Int, l: Float, t: Float, r: Float, b: Float, focused: Boolean) {
        val ct = controller
        val isFav = idx == 0
        val ch = if (isFav) null else ct.book.chapters[idx - 1]
        if (focused) goldFill(c, l, t, r, b, 14f) else {
            rr(c, l, t, r, b, 14f, Palette.card)
            rrLine(c, l, t, r, b, 14f, (Palette.stroke and 0xFFFFFF) or (0x90 shl 24), 1f)
        }
        val ink = if (focused) Palette.textOnGold else Palette.textPrimary
        val sub = if (focused) Palette.textOnGold else Palette.textMuted
        val icx = r - 31f; val icy = (t + b) / 2f
        if (isFav) star(c, icx, icy, 13f, true, if (focused) Palette.textOnGold else Palette.gold400) else ornament(c, icx, icy, 11f, if (focused) Palette.textOnGold else Palette.gold400)
        val name = if (isFav) "مفضلتي" else ch!!.title
        val count = if (isFav) HisnText.dhikrCount(ct.pinnedDhikr.size) else HisnText.dhikrCount(ch!!.items.size)
        val nf = HisnText.fit(name, 286, 15f, HisnText.FLOOR_SP, 1, kufiB, ink)
        val cf = HisnText.fit(count, 286, 11f, HisnText.FLOOR_SP, 1, kufi, sub)
        val total = nf.height + cf.height
        val y0 = t + (84f - total) / 2f
        c.save(); c.translate(r - 58f - 286f, y0); nf.layout.draw(c); c.restore()
        c.save(); c.translate(r - 58f - 286f, y0 + nf.height); cf.layout.draw(c); c.restore()
        drawn.add(Drawn(name, nf.sp, 286f, 84f - 8f, nf)); drawn.add(Drawn(count, cf.sp, 286f, 0f, cf))
        // inside the card, y0..y0+total must sit inside t..b; BrowseFitTest proves it for all 132
        if (!isFav) {
            val tf = HisnText.paint(cairo7, 11f, sub)
            val n = idx.toString()
            c.drawText(n, l + 18f, (t + b) / 2f + 4f, tf)
        }
        if (focused) ring(c, l, t, r, b, 14f)
    }

    // ---------------------------------------------------------------- search

    private fun searchView(c: Canvas) {
        val ct = controller
        val fieldFocus = false
        rr(c, 30f, 72f, 880f, 108f, 18f, Palette.card)
        rrLine(c, 30f, 72f, 880f, 108f, 18f, if (ct.zone == Zone.KEYS || ct.zone == Zone.RESULTS) Palette.gold400 else Palette.stroke, 1.6f)
        // magnifier
        stroke.color = Palette.gold300; stroke.strokeWidth = 2f
        c.drawCircle(855f, 88f, 6f, stroke); c.drawLine(859.5f, 92.5f, 865f, 98f, stroke)
        val q = ct.query
        var caretX = 836f
        if (q.isNotEmpty()) {
            val f = textMid(c, q, 836f, 72f, 108f, 600f, 15f, kufiB, Palette.textPrimary)
            caretX = 836f - f.widestLine() - 4f
        }
        fill.color = Palette.gold400; c.drawRect(caretX - 2f, 79f, caretX, 101f, fill)
        textMid(c, "يتجاهل التشكيل", 150f, 72f, 108f, 110f, 11f, kufi, Palette.textMuted, align = Layout.Alignment.ALIGN_OPPOSITE)
        if (fieldFocus) ring(c, 30f, 72f, 880f, 108f, 18f)

        // keyboard panel
        rr(c, 30f, 120f, 490f, 376f, 18f, Palette.card)
        rrLine(c, 30f, 120f, 490f, 376f, 18f, (Palette.stroke and 0xFFFFFF) or (0x80 shl 24), 1f)
        for (r in 0 until Keyboard.ROWS) {
            val y = 134f + r * 46f
            if (r < Keyboard.LETTER_ROWS) for (col in 0 until Keyboard.COLS) {
                val rt = 474f - col * 54f; hit(rt - 48f, y, rt, y + 40f) { controller.tapKey(r, col) }; key(c, Keyboard.keyAt(r, col), rt - 48f, y, rt, y + 40f, ct.zone == Zone.KEYS && ct.keyRow == r && ct.keyCol == col)
            } else {
                val widths = listOf(214f, 100f, 100f); var rt = 474f
                for (col in 0 until 3) {
                    val w = widths[col]; val lab = when (Keyboard.BOTTOM[col]) { Keyboard.SPACE -> "مسافة"; Keyboard.DELETE -> "حذف"; else -> "مسح" }
                    val kc = col; hit(rt - w, y, rt, y + 40f) { controller.tapKey(r, kc) }
                    key(c, lab, rt - w, y, rt, y + 40f, ct.zone == Zone.KEYS && ct.keyRow == r && ct.keyCol == col)
                    rt -= w + 6f
                }
            }
        }
        if (onPhoneSearch != null) {
            rr(c, 30f, 388f, 490f, 428f, 20f, Palette.card)
            rrLine(c, 30f, 388f, 490f, 428f, 20f, (Palette.gold400 and 0xFFFFFF) or (0x70 shl 24), 1f)
            textMid(c, "إدخال البحث من الهاتف بمسح الكود", 474f, 388f, 428f, 430f, 12f, kufiB, Palette.gold300)
        }
        text(c, "البحث يعمل بالريموت وحده: الأسهم لاختيار الحرف، OK للكتابة", 490f, if (onPhoneSearch != null) 440f else 392f, 460f, 11f, kufi, Palette.textMuted)

        // results panel
        rr(c, 510f, 120f, boxW - 30f, 664f, 22f, (Palette.card and 0xFFFFFF) or (0x90 shl 24))
        rrLine(c, 510f, 120f, boxW - 30f, 664f, 22f, (Palette.stroke and 0xFFFFFF) or (0x60 shl 24), 1f)
        val hits = ct.hits
        when {
            q.isBlank() -> panelMessage(c, "اكتب كلمة للبحث", "ابحث في ${ct.book.dhikrCount} ذكراً من ${ct.book.chapters.size} باباً")
            hits.isEmpty() -> panelMessage(c, "لا نتائج لـ «$q»", "جرّب حذف بعض الحروف")
            else -> results(c)
        }
    }

    private fun panelMessage(c: Canvas, title: String, hint: String) {
        textMid(c, title, boxW - 50f, 330f, 370f, 700f, 16f, kufiB, Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
        textMid(c, hint, boxW - 50f, 380f, 410f, 700f, 12f, kufi, Palette.textMuted, align = Layout.Alignment.ALIGN_CENTER)
    }

    private fun key(c: Canvas, label: String, l: Float, t: Float, r: Float, b: Float, focused: Boolean) {
        if (focused) goldFill(c, l, t, r, b, 10f) else rr(c, l, t, r, b, 10f, Palette.cardStrong)
        val ink = if (focused) Palette.textOnGold else Palette.textPrimary
        val sp = if (label.length > 1) 12f else 17f
        textMid(c, label, r - 2f, t, b, r - l - 4f, sp, kufiB, ink, align = Layout.Alignment.ALIGN_CENTER)
    }

    private fun results(c: Canvas) {
        val ct = controller
        text(c, HisnText.resultsLine(ct.hits.size, ct.query), boxW - 50f, 126f, 700f, 13f, kufiB, Palette.gold300)
        val per = 5
        if (ct.resultIndex < resultTop) resultTop = ct.resultIndex
        if (ct.resultIndex >= resultTop + per) resultTop = ct.resultIndex - per + 1
        for (i in 0 until per) {
            val k = resultTop + i
            val h = ct.hits.getOrNull(k) ?: break
            val y = 160f + i * 98f
            val focused = ct.zone == Zone.RESULTS && ct.resultIndex == k
            hit(522f, y, boxW - 42f, y + 88f) { controller.tapResult(k) }
            rr(c, 522f, y, boxW - 42f, y + 88f, 14f, if (focused) Palette.cardStrong else Palette.card)
            rrLine(c, 522f, y, boxW - 42f, y + 88f, 14f, (Palette.stroke and 0xFFFFFF) or (0x70 shl 24), 1f)
            val txRight = boxW - 60f; val txW = 640f
            val f = resultFit(h, txW.toInt())
            val ty = y + 10f
            c.save(); c.translate(txRight - txW, ty); f.layout.draw(c)
            underline(c, f, h.start - resultOffset(h), h.end - resultOffset(h))
            c.restore()
            drawn.add(Drawn(h.dhikr.text, f.sp, txW, RESULT_TEXT_H.toFloat(), f))
            text(c, h.chapterTitle, txRight, y + 88f - 27f, txW, HisnText.SMALLEST_SP, kufi, Palette.textMuted)
            val pinned = ct.isPinned(h.dhikr)
            star(c, 560f, y + 44f, 13f, pinned)
            if (focused && ct.resultStar) ring(c, 538f, y + 24f, 582f, y + 64f, 12f)
            if (focused && !ct.resultStar) ring(c, 522f, y, boxW - 42f, y + 88f, 14f)
        }
        text(c, "اضغط OK للانتقال إلى الذكر داخل بابه", boxW - 50f, 642f, 700f, 11f, kufi, Palette.textMuted)
    }

    private val resultCache = HashMap<String, Pair<Int, Fit>>()

    /** Offset of the excerpt inside the full text. */
    private fun resultOffset(h: SearchHit): Int = resultCache["${h.dhikr.key}|${h.start}"]?.first ?: 0

    /** Two lines starting a little before the match; cut at a word boundary, never mid word, never with dots. */
    private fun resultFit(h: SearchHit, w: Int): Fit {
        val key = "${h.dhikr.key}|${h.start}"
        resultCache[key]?.let { return it.second }
        val full = h.dhikr.text
        var from = (h.start - 36).coerceAtLeast(0)
        while (from > 0 && full[from - 1] != ' ') from--
        var ex = full.substring(from)
        var f = HisnText.fit(HisnText.highlighted(ex, h.start - from, h.end - from, Palette.gold300, kufiB), w, 15f, HisnText.FLOOR_SP, 2, kufi, Palette.textPrimary, maxHeight = RESULT_TEXT_H)
        if (f.lines > 2) {
            var end = f.layout.getLineEnd(1)
            while (end > h.end - from && end > 0 && ex[end - 1] != ' ') end--
            if (end <= h.end - from) end = f.layout.getLineEnd(1)
            ex = ex.substring(0, end).trimEnd()
            f = HisnText.fit(HisnText.highlighted(ex, h.start - from, h.end - from, Palette.gold300, kufiB), w, 15f, HisnText.FLOOR_SP, 2, kufi, Palette.textPrimary, maxHeight = RESULT_TEXT_H)
        }
        resultCache[key] = from to f
        return f
    }

    private fun underline(c: Canvas, f: Fit, s: Int, e: Int) {
        val l = f.layout
        val len = l.text.length
        val a = s.coerceIn(0, len); val b = e.coerceIn(a, len)
        if (a == b) return
        fill.shader = null; fill.color = Palette.gold300
        for (line in 0 until l.lineCount) {
            val ls = maxOf(a, l.getLineStart(line)); val le = minOf(b, l.getLineEnd(line))
            if (ls >= le) continue
            val x1 = l.getPrimaryHorizontal(ls); val x2 = l.getPrimaryHorizontal(le)
            val y = l.getLineBaseline(line) + 3f
            c.drawRect(minOf(x1, x2), y, maxOf(x1, x2), y + 1.5f, fill)
        }
    }

    // ---------------------------------------------------------------- reader and favourites

    private fun rowFit(it: RowItem): Fit = rowCache.getOrPut(it.d.key + "|" + it.d.text.length) {
        HisnText.fit(it.d.text, ROW_TEXT_W.toInt(), 15f, HisnText.FLOOR_SP, 2, kufi, Palette.textPrimary)
    }

    fun rowHeight(it: RowItem, favs: Boolean): Float {
        val f = rowFit(it)
        val extra = if (favs) 26f else 0f
        return maxOf(88f, f.height + extra + 24f)
    }

    private fun reader(c: Canvas, now: Long) {
        val ct = controller
        val favs = !ct.inReader
        val rows = ct.rows
        val top: Float
        if (ct.inReader) {
            val done = ct.doneIn(rows.map { it.d })
            text(c, "أكملت $done من ${rows.size} · العدّاد يُحفظ حتى تغلق الباب", boxW - 28f, 74f, 900f, 11f, kufiB, Palette.textPrimary)
            val n = rows.size.coerceAtLeast(1); val gap = 12f
            val sw = (boxW - 56f - gap * (n - 1)) / n
            for (i in 0 until rows.size) {
                val r = boxW - 28f - i * (sw + gap)
                rr(c, r - sw, 98f, r, 103f, 2.5f, (Palette.stroke and 0xFFFFFF) or (0x70 shl 24))
                if (i < done) rr(c, r - sw, 98f, r, 103f, 2.5f, Palette.gold400)
            }
            top = 114f
        } else {
            text(c, "مفضلتي · ${HisnText.dhikrCount(ct.pinnedDhikr.size)}", boxW - 28f, 114f, 600f, 13f, kufiB, Palette.gold300)
            top = 148f
        }
        if (rows.isEmpty()) {
            rr(c, 46f, top, boxW - 46f, 520f, 22f, (Palette.card and 0xFFFFFF) or (0x90 shl 24))
            textMid(c, "لم تثبّت أي ذكر بعد", boxW - 46f, 260f, 320f, boxW - 92f, 18f, kufiB, Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
            textMid(c, "اضغط يمين على أي ذكر ثم OK لتثبيته", boxW - 46f, 330f, 370f, boxW - 92f, 12f, kufi, Palette.textMuted, align = Layout.Alignment.ALIGN_CENTER)
            return
        }
        val bottom = 656f
        // scroll so the focused row is fully inside [top, bottom]
        val tops = FloatArray(rows.size); var acc = 0f
        for (i in rows.indices) { tops[i] = acc; acc += rowHeight(rows[i], favs) + 12f }
        val fi = ct.rowIndex.coerceIn(0, rows.size - 1)
        val fb = tops[fi] + rowHeight(rows[fi], favs)
        if (tops[fi] < scrollY) scrollY = tops[fi]
        if (fb > scrollY + (bottom - top)) scrollY = fb - (bottom - top)
        scrollY = scrollY.coerceIn(0f, maxOf(0f, acc - 12f - (bottom - top)))
        c.save(); c.clipRect(0f, top - 4f, boxW, bottom + 4f)
        var lastBottom = top
        for (i in rows.indices) {
            val y = top + tops[i] - scrollY; val h = rowHeight(rows[i], favs)
            if (y + h < top - 4f || y > bottom + 4f) continue
            row(c, rows[i], y, h, favs, i == ct.rowIndex && ct.zone == Zone.ROWS, now)
            lastBottom = y + h
        }
        c.restore()
        if (scrollY + (bottom - top) < acc - 12f - 1f) {   // more rows below: fade them into the page above the hint bar
            fill.alpha = 255
            fill.shader = LinearGradient(0f, bottom - 40f, 0f, bottom, Palette.bgRaise and 0xFFFFFF, Palette.bgRaise or (0xFF shl 24), Shader.TileMode.CLAMP)
            c.drawRect(0f, bottom - 40f, boxW, bottom, fill); fill.shader = null
        }
        hintBar(c, minOf(lastBottom + 24f, 668f), now)
    }

    private fun hintBar(c: Canvas, y: Float, now: Long) {
        val ct = controller
        rr(c, 46f, y, boxW - 46f, y + 34f, 17f, (Palette.card and 0xFFFFFF) or (0xA0 shl 24))
        val msg = when {
            ct.holdProgress(now) >= 0f -> "استمر بالضغط على OK لتصفير عدّاد هذا الذكر · الإفلات يلغي"
            ct.inReader -> "OK = عدّة · عند الإكمال ينتقل التركيز إلى الذكر التالي · يمين للنجمة"
            else -> "يمين للنجمة ثم OK لإزالة الذكر من المفضلة · OK على الذكر يعدّ مرة واحدة"
        }
        textMid(c, msg, boxW - 62f, y, y + 34f, 1100f, 12f, kufi, Palette.textPrimary)
    }

    private fun row(c: Canvas, item: RowItem, y: Float, h: Float, favs: Boolean, focused: Boolean, now: Long) {
        val ct = controller
        val d = item.d
        val left = 46f; val right = boxW - 46f
        val done = ct.isDone(d)
        rr(c, left, y, right, y + h, 16f, Palette.card)
        rrLine(c, left, y, right, y + h, 16f, (Palette.stroke and 0xFFFFFF) or (0x70 shl 24), 1f)
        if (focused) ring(c, left, y, right, y + h, 16f)
        val pinned = ct.isPinned(d)
        star(c, boxW - 74f, y + h / 2f, 13f, pinned)
        if (ct.zone == Zone.ROWS && ct.starFocus && ct.rowIndex >= 0 && item === ct.rows.getOrNull(ct.rowIndex)) ring(c, boxW - 94f, y + h / 2f - 20f, boxW - 54f, y + h / 2f + 20f, 12f)
        val f = rowFit(item)
        val extra = if (favs) 26f else 0f
        val ty = y + (h - f.height - extra) / 2f
        // dim a completed row's text to 47%
        val alpha = if (done) (255 * 0.47f).toInt() else 255
        c.save(); c.translate(boxW - 104f - ROW_TEXT_W, ty)
        if (done) c.saveLayerAlpha(0f, 0f, ROW_TEXT_W, f.height.toFloat(), alpha)
        f.layout.draw(c)
        if (done) c.restore()
        c.restore()
        drawn.add(Drawn(d.text, f.sp, ROW_TEXT_W, h, f))
        if (favs) text(c, item.chapterTitle, boxW - 104f, ty + f.height + 2f, ROW_TEXT_W, HisnText.SMALLEST_SP, kufi, Palette.gold300)
        pill(c, d, 62f, y + (h - 56f) / 2f, now, focused)
    }

    private fun pill(c: Canvas, d: Dhikr, l: Float, t: Float, now: Long, rowFocused: Boolean) {
        val ct = controller
        val r = l + 112f; val b = t + 56f
        val left = ct.remaining(d)
        val hold = if (rowFocused && ct.holdProgress(now) >= 0f) ct.holdProgress(now) else -1f
        when {
            hold >= 0f -> {
                rr(c, l, t, r, b, 16f, Palette.cardStrong); rrLine(c, l, t, r, b, 16f, Palette.gold400, 1.6f)
                textMid(c, "تصفير", r, t + 4f, t + 28f, 112f, 14f, kufiB, Palette.gold300, align = Layout.Alignment.ALIGN_CENTER)
                textMid(c, "استمر بالضغط", r, t + 26f, t + 49f, 112f, HisnText.SMALLEST_SP, kufi, Palette.textMuted, align = Layout.Alignment.ALIGN_CENTER)
                bar(c, l, b, hold)
            }
            left == 0 -> {
                goldFill(c, l, t, r, b, 16f)
                check(c, (l + r) / 2f, t + 18f, 12f, Palette.textOnGold)
                textMid(c, "تم", r, t + 28f, b - 2f, 112f, 13f, kufiB, Palette.textOnGold, align = Layout.Alignment.ALIGN_CENTER)
            }
            else -> {
                val started = left < d.repeat
                rr(c, l, t, r, b, 16f, Palette.card)
                rrLine(c, l, t, r, b, 16f, if (started) Palette.gold500 else Palette.stroke, 1.4f)
                val numPaint = HisnText.paint(cairo8, 22f, if (started) Palette.gold300 else Palette.textPrimary)
                val ns = left.toString(); val nw = numPaint.measureText(ns)
                c.drawText(ns, (l + r) / 2f - nw / 2f, t + 23f, numPaint)
                drawn.add(Drawn(ns, 22f, 112f, 56f, HisnText.fit(ns, 112, 22f, 22f, 1, cairo8, 0)))
                val lab = if (d.repeat == 1) "مرة واحدة" else "من ${d.repeat}"
                textMid(c, lab, r, t + 25f, t + 48f, 112f, HisnText.SMALLEST_SP, kufi, Palette.textMuted, align = Layout.Alignment.ALIGN_CENTER)
                bar(c, l, b, (d.repeat - left).toFloat() / d.repeat)
            }
        }
    }

    /** 3dp bar inside the pill, filling from the right. */
    private fun bar(c: Canvas, l: Float, b: Float, frac: Float) {
        val x0 = l + 14f; val x1 = l + 98f; val y = b - 6f
        rr(c, x0, y, x1, y + 3f, 1.5f, (Palette.stroke and 0xFFFFFF) or (0x70 shl 24))
        if (frac > 0f) rr(c, x1 - (x1 - x0) * frac.coerceAtMost(1f), y, x1, y + 3f, 1.5f, Palette.gold400)
    }

    // ---------------------------------------------------------------- done overlay

    private fun overlay(c: Canvas) {
        val ct = controller
        fill.shader = null; fill.color = (Palette.bgDeep and 0xFFFFFF) or (0xC8 shl 24)
        c.drawRect(0f, 0f, boxW, 720f, fill)
        val cx = boxW / 2f
        val l = cx - 260f; val t = 220f; val r = cx + 260f; val b = 500f
        fill.alpha = 255
        fill.shader = LinearGradient(l, t, l, b, Palette.accent700, Palette.accent900, Shader.TileMode.CLAMP)
        rect.set(l, t, r, b); c.drawRoundRect(rect, 22f, 22f, fill); fill.shader = null
        rrLine(c, l, t, r, b, 22f, Palette.gold500, 1.6f)
        goldFill(c, cx - 38f, 232f, cx + 38f, 308f, 38f)
        check(c, cx, 270f, 26f, Palette.textOnGold)
        val ch = ct.readerChapter
        textMid(c, "أتممت ${ch?.title ?: ""}", r - 20f, 316f, 356f, 480f, 20f, kufiB, Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
        val n = ch?.items?.size ?: 0
        textMid(c, "$n من $n مكتملة", r - 20f, 358f, 384f, 480f, 12f, kufi, Palette.textSecondary, align = Layout.Alignment.ALIGN_CENTER)
        // الباب التالي is the right button (initial focus), إعادة العدّ the left
        val bY = 408f
        if (ct.overlayButton == 0) goldFill(c, cx + 18f, bY, cx + 238f, bY + 48f, 24f) else rr(c, cx + 18f, bY, cx + 238f, bY + 48f, 24f, Palette.cardStrong)
        textMid(c, "الباب التالي", cx + 238f, bY, bY + 48f, 220f, 14f, kufiB, if (ct.overlayButton == 0) Palette.textOnGold else Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
        if (ct.overlayButton == 1) goldFill(c, cx - 238f, bY, cx - 18f, bY + 48f, 24f) else rr(c, cx - 238f, bY, cx - 18f, bY + 48f, 24f, Palette.cardStrong)
        textMid(c, "إعادة العدّ", cx - 18f, bY, bY + 48f, 220f, 14f, kufiB, if (ct.overlayButton == 1) Palette.textOnGold else Palette.textPrimary, align = Layout.Alignment.ALIGN_CENTER)
        if (ct.overlayButton == 0) ring(c, cx + 18f, bY, cx + 238f, bY + 48f, 24f) else ring(c, cx - 238f, bY, cx - 18f, bY + 48f, 24f)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (w * 9f / 16f).toInt().coerceAtMost(MeasureSpec.getSize(heightMeasureSpec).takeIf { it > 0 } ?: Int.MAX_VALUE))
    }

    companion object {
        /** Reader row text: right edge 1176, left limit 200. */
        const val ROW_TEXT_W = 976f
        /** Room for the matched text inside an 88 tall result row, above the chapter name. */
        const val RESULT_TEXT_H = 50
    }
}
