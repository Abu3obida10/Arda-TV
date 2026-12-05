package com.uobidah.madridtv.radio

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.uobidah.madridtv.designkit.Digits
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Type
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The radio screen: a station column on the right, the now-playing panel on the left, one button that does what
 * the state needs and a retry that only exists after a failure. Drawn on the 1280x720 stage and scaled to the
 * window (1 unit = 1dp at 720p, 1.5px at 1080p).
 *
 * Every pixel comes from [RadioLayout.plan]: this class renders the plan and forwards keys to
 * [RadioController]. It has no state of its own beyond the spinner angle, so a plan test proves the screen.
 */
class RadioScreen(
    context: Context,
    val controller: RadioController,
    private val clock: () -> Long = { SystemClock.uptimeMillis() }
) : View(context) {

    /** Set by the host to close the screen when BACK is pressed. */
    var onExit: (() -> Unit)? = null

    /** Set by the host (or by [RadioEntry]) to keep the stream alive outside this screen. */
    var onPlaybackStarted: (() -> Unit)? = null

    private val kufi: Typeface = Kufi.medium(context)
    private val kufiBold: Typeface = Kufi.bold(context)
    private val display: Typeface = Kufi.displayHeavy(context)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    /** The plan drawn in the last frame, and the controls it carried: what a test reads instead of the pixels. */
    var lastPlan: List<Element> = emptyList()
        private set
    var drawnControls: List<Control> = emptyList()
        private set

    private var announcedStart = false
    private val onChange: () -> Unit = {
        if (!announcedStart && controller.status != RadioStatus.IDLE) {
            announcedStart = true
            onPlaybackStarted?.invoke()
        }
        invalidate()
        if (controller.status == RadioStatus.LOADING) postInvalidateOnAnimation()
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        layoutDirection = LAYOUT_DIRECTION_RTL
        controller.addListener(onChange)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        controller.addListener(onChange)
        requestFocus()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        // Playback stays in the controller: this only stops the screen from redrawing a tree that is gone.
        controller.removeListener(onChange)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val k = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> HKey.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> HKey.DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> HKey.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> HKey.RIGHT
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> HKey.OK
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> HKey.BACK
            else -> null
        }
        if (k == HKey.OK && event.repeatCount > 0) return true // a held OK must not toggle twice
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> return controller.toggle()
            KeyEvent.KEYCODE_MEDIA_PAUSE -> return if (controller.status == RadioStatus.PLAYING) { controller.pause(); true } else false
            KeyEvent.KEYCODE_MEDIA_PLAY -> return if (controller.status == RadioStatus.PAUSED) { controller.resume(); true } else false
        }
        if (k == null) return super.onKeyDown(keyCode, event)
        if (k == HKey.BACK) {
            onExit?.invoke()
            return onExit != null
        }
        return controller.key(k) || super.onKeyDown(keyCode, event)
    }

    /**
     * A finger, on a phone. Every screen in this app is drawn on a canvas and driven by the D-pad, so a tap used to do
     * nothing at all and the radio looked broken. The tap is mapped back through the same fit the drawing uses, then a
     * station row selects its station and the button toggles playback.
     */
    private var lastTouchY = 0f
    private var draggedPx = 0f
    private var moved = false

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (width <= 0 || height <= 0) return true
        val u = min(width / RadioLayout.W, height / RadioLayout.H)
        if (u <= 0f) return true
        // A drag moves the list a row at a time, the same way the D-pad does: the column shows four rows and there are
        // more stations than that, so a finger that can only tap could never reach the rest of them.
        val rowPx = (RadioLayout.ROW_H + RadioLayout.ROW_GAP) * u
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchY = e.y
                draggedPx = 0f
                moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                draggedPx += lastTouchY - e.y
                lastTouchY = e.y
                while (draggedPx >= rowPx) {
                    controller.key(HKey.DOWN)
                    draggedPx -= rowPx
                    moved = true
                }
                while (draggedPx <= -rowPx) {
                    controller.key(HKey.UP)
                    draggedPx += rowPx
                    moved = true
                }
                return true
            }
            MotionEvent.ACTION_UP -> if (moved) return true
            else -> return true
        }
        val x = (e.x - (width - RadioLayout.W * u) / 2f) / u
        val y = (e.y - (height - RadioLayout.H * u) / 2f) / u
        val b = RadioLayout.buttonRect()
        if (x >= b.l && x <= b.r && y >= b.t && y <= b.b) {
            controller.toggle()
            performClick()
            return true
        }
        val rows = RadioLayout.drawnRows(controller)
        val first = rows.first
        for (i in rows) {
            val r = RadioLayout.rowRect(i, first)
            if (y >= r.t && y <= r.b) {
                controller.select(i)
                performClick()
                return true
            }
        }
        return true
    }

    // ---------------------------------------------------------------- drawing

    private fun rounded(c: Canvas, r: Rect, rad: Float, color: Int) {
        fill.shader = null
        fill.color = color
        rect.set(r.l, r.t, r.r, r.b)
        c.drawRoundRect(rect, rad, rad, fill)
    }

    private fun gradient(c: Canvas, r: Rect, rad: Float, from: Int, to: Int) {
        fill.shader = LinearGradient(r.l, r.t, r.r, r.b, from, to, Shader.TileMode.CLAMP)
        fill.alpha = 255
        rect.set(r.l, r.t, r.r, r.b)
        c.drawRoundRect(rect, rad, rad, fill)
        fill.shader = null
    }

    private fun hairline(c: Canvas, r: Rect, rad: Float, color: Int, width: Float) {
        stroke.shader = null
        stroke.color = color
        stroke.strokeWidth = width
        rect.set(r.l, r.t, r.r, r.b)
        c.drawRoundRect(rect, rad, rad, stroke)
    }

    /** 4dp gold ring with the kit's three-stroke glow. */
    private fun focusRing(c: Canvas, r: Rect, rad: Float) {
        val alphas = intArrayOf(0x14, 0x24, 0x38)
        for (i in 0..2) {
            val a = alphas[i]
            hairline(
                c, Rect(r.l - 2f, r.t - 2f, r.r + 2f, r.b + 2f), rad + 2f,
                (Palette.gold400 and 0xFFFFFF) or (a shl 24), 3f + (2 - i) * 3f
            )
        }
        hairline(c, r, rad, Palette.focus, 4f)
    }

    private fun paintFor(role: TextRole, failed: Boolean): TextPaint {
        val (sp, color, face) = when (role) {
            TextRole.TITLE -> Triple(Type.HERO, Palette.gold300, display)
            TextRole.HINT -> Triple(Type.CAPTION, Palette.textMuted, kufi)
            // Names are content, not display numerals: the text face covers every letter and harakah, and the
            // geometric display face's flat terminals read as a cut word at row size.
            TextRole.NAME -> Triple(Type.HEADLINE, Palette.textPrimary, kufi)
            TextRole.STATUS -> Triple(Type.BODY_L, if (failed) Palette.error else Palette.textSecondary, kufi)
            TextRole.DETAIL -> Triple(Type.CAPTION, Palette.liveText, kufi)
            TextRole.FOOTER -> Triple(Type.CAPTION, Palette.textMuted, kufi)
            TextRole.BUTTON -> Triple(Type.TITLE, Palette.textOnGold, kufiBold)
        }
        return TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            typeface = face
            textSize = sp
            this.color = color
        }
    }

    /** Largest size from the role's step down to the kit floor at which [text] fits [box] in [maxLines]. Never clips. */
    private fun fit(text: String, box: Rect, p: TextPaint, maxLines: Int): StaticLayout {
        val width = box.w.toInt().coerceAtLeast(1)
        var sp = p.textSize
        while (true) {
            val l = StaticLayout.Builder.obtain(text, 0, text.length, p, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setIncludePad(true)
                .setLineSpacing(0f, Type.LINE)
                .build()
            if ((l.lineCount <= maxLines && l.height <= box.h) || sp <= Type.MIN) return l
            sp -= 1f
            p.textSize = sp
        }
    }

    /**
     * The paint that makes [text]'s *ink* fit [box], and the ink box itself in stage units. A line box is not the
     * ink: the display face's letters, their hamza and their descenders reach above and below it, so fitting a line
     * box leaves the top and the bottom of the word outside the row. This measures the ink and fits that.
     */
    private fun fittedInk(role: TextRole, text: String, box: Rect): Triple<TextPaint, Rect, android.graphics.Rect> {
        val p = paintFor(role, false)
        val s = Digits.toLatin(text)
        val r = android.graphics.Rect()
        var sp = p.textSize
        while (true) {
            p.textSize = sp
            p.getTextBounds(s, 0, s.length, r)
            if ((r.height() <= box.h && r.width() <= box.w) || sp <= Type.MIN) break
            sp -= 1f
        }
        val w = r.width().toFloat(); val h = r.height().toFloat()
        val left = box.r - w
        val top = box.t + (box.h - h) / 2f
        return Triple(p, Rect(left, top, left + w, top + h), r)
    }

    /** One line, drawn from its measured ink box, so no letter is cut by the line box it was laid out in. */
    private fun inkLabel(c: Canvas, role: TextRole, text: String, box: Rect, color: Int? = null) {
        if (text.isEmpty()) return
        val (p, ink, bounds) = fittedInk(role, text, box)
        if (color != null) p.color = color
        p.textAlign = Paint.Align.RIGHT
        c.drawText(Digits.toLatin(text), box.r, ink.t - bounds.top, p)
    }

    /**
     * The ink box a name will occupy inside a row, in stage units. Every row is the same height, so the render test
     * measures each station's name against a row rather than against whichever page happens to be on screen.
     */
    internal fun nameInkForTest(name: String, row: Rect): Rect =
        fittedInk(TextRole.NAME, name, rowNameBox(row)).second

    private fun rowNameBox(r: Rect): Rect =
        Rect(r.l + Space.XL, r.t + 6f, r.r - Space.XL, r.t + 62f)

    private fun label(
        c: Canvas, role: TextRole, text: String, box: Rect, failed: Boolean, maxLines: Int = 1, color: Int? = null
    ) {
        if (text.isEmpty()) return
        val p = paintFor(role, failed)
        if (color != null) p.color = color
        val l = fit(Digits.toLatin(text), box, p, maxLines)
        c.save()
        c.translate(box.r - box.w, box.t + (box.h - l.height) / 2f)
        l.draw(c)
        c.restore()
    }

    private fun centeredLabel(c: Canvas, role: TextRole, text: String, box: Rect) {
        val p = paintFor(role, false)
        val l = fit(Digits.toLatin(text), box, p, 1)
        c.save()
        c.translate(box.cx - l.width / 2f, box.t + (box.h - l.height) / 2f)
        l.draw(c)
        c.restore()
    }

    private fun glyph(c: Canvas, g: Glyph, cx: Float, cy: Float, size: Float, color: Int) {
        fill.shader = null
        fill.color = color
        stroke.shader = null
        stroke.color = color
        stroke.strokeWidth = size * 0.16f
        stroke.strokeCap = Paint.Cap.ROUND
        val p = Path()
        when (g) {
            Glyph.PLAY -> {
                p.moveTo(cx - size * 0.28f, cy - size * 0.42f)
                p.lineTo(cx + size * 0.42f, cy)
                p.lineTo(cx - size * 0.28f, cy + size * 0.42f)
                p.close()
                c.drawPath(p, fill)
            }
            Glyph.PAUSE -> {
                rounded(c, Rect(cx - size * 0.34f, cy - size * 0.4f, cx - size * 0.1f, cy + size * 0.4f), 3f, color)
                rounded(c, Rect(cx + size * 0.1f, cy - size * 0.4f, cx + size * 0.34f, cy + size * 0.4f), 3f, color)
            }
            Glyph.NONE -> Unit
            Glyph.STOP -> rounded(c, Rect(cx - size * 0.32f, cy - size * 0.32f, cx + size * 0.32f, cy + size * 0.32f), 4f, color)
            // A retry is a circle with a gap at the top and an arrowhead riding the arc into the gap. The old arc
            // opened at three o'clock, and at button size that read as a letter C.
            Glyph.RETRY -> {
                val r = size * 0.36f
                rect.set(cx - r, cy - r, cx + r, cy + r)
                val from = 305.0
                c.drawArc(rect, from.toFloat(), 290f, false, stroke)
                val a = Math.toRadians(from)
                val sx = cx + r * cos(a).toFloat()
                val sy = cy + r * sin(a).toFloat()
                val dx = -sin(a).toFloat()
                val dy = cos(a).toFloat()
                val px = -dy
                val py = dx
                val tip = size * 0.26f
                val half = size * 0.17f
                p.moveTo(sx + dx * tip, sy + dy * tip)
                p.lineTo(sx + px * half, sy + py * half)
                p.lineTo(sx - px * half, sy - py * half)
                p.close()
                c.drawPath(p, fill)
            }
        }
        stroke.strokeCap = Paint.Cap.BUTT
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        // His window is 1559x720 and the stage is 1280x720. Scaling by width alone would push the footer and the last
        // row past the bottom edge, so the whole stage is fitted inside the window and centred, and the background
        // fills the window so the fit leaves no black bars.
        val u = min(width / RadioLayout.W, height / RadioLayout.H)
        fill.alpha = 255
        fill.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), Palette.bgDeep, Palette.bgRaise, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        fill.shader = null
        canvas.save()
        canvas.translate((width - RadioLayout.W * u) / 2f, (height - RadioLayout.H * u) / 2f)
        canvas.scale(u, u)

        val angle = if (controller.status == RadioStatus.LOADING) ((clock() / 8L) % 360L).toFloat() else 0f
        val plan = RadioLayout.plan(controller, angle)
        lastPlan = plan
        drawnControls = RadioLayout.drawnControls(plan)

        for (e in plan) when (e) {
            is Element.Panel -> {
                rounded(canvas, e.rect, Radius.PANEL, Palette.bgRaise)
                hairline(canvas, e.rect, Radius.PANEL, if (e.failed) Palette.liveSoft else Palette.stroke, 1f)
            }
            is Element.Row -> {
                // Selected is the same gold as every other focused card in the app: the identity is royal blue and
                // gold, and a second blue for "selected" reads as a third colour.
                if (e.focused) {
                    gradient(canvas, e.rect, Radius.CARD_S, Palette.gold300, Palette.gold500)
                    focusRing(canvas, e.rect, Radius.CARD_S)
                } else {
                    gradient(canvas, e.rect, Radius.CARD_S, Palette.card, Palette.bgRaise)
                    hairline(canvas, e.rect, Radius.CARD_S, Palette.stroke, 1f)
                }
                val pad = Space.XL
                inkLabel(canvas, TextRole.NAME, e.name, rowNameBox(e.rect), if (e.focused) Palette.textOnGold else null)
                // The hint sits on the gold card when the row is selected, so it takes the on-gold ink: muted grey on
                // gold is the one place in the list where a subtitle nearly disappears.
                label(
                    canvas, TextRole.HINT, e.subtitle,
                    Rect(e.rect.l + pad, e.rect.t + 64f, e.rect.r - pad, e.rect.b - 6f), false,
                    color = if (e.focused) Palette.textOnGold else null
                )
                if (e.playing) {
                    fill.shader = null
                    fill.color = if (e.focused) Palette.textOnGold else Palette.gold400
                    canvas.drawCircle(e.rect.l + 20f, e.rect.cy, 7f, fill)
                }
            }
            is Element.Button -> {
                if (e.focused) gradient(canvas, e.rect, RadioLayout.BUTTON_RADIUS, Palette.gold300, Palette.gold500)
                else gradient(canvas, e.rect, RadioLayout.BUTTON_RADIUS, Palette.cardStrong, Palette.card)
                if (e.focused) focusRing(canvas, e.rect, RadioLayout.BUTTON_RADIUS)
                else hairline(canvas, e.rect, RadioLayout.BUTTON_RADIUS, Palette.stroke, 1f)
                val ink = if (e.focused) Palette.textOnGold else Palette.gold300
                glyph(canvas, e.glyph, e.rect.l + 64f, e.rect.cy, 40f, ink)
                val textBox = Rect(e.rect.l + 110f, e.rect.t + 8f, e.rect.r - 32f, e.rect.b - 8f)
                inkLabel(canvas, TextRole.BUTTON, e.label, textBox, ink)
            }
            is Element.Spinner -> {
                stroke.shader = null
                stroke.color = Palette.gold400
                stroke.strokeWidth = 6f
                stroke.strokeCap = Paint.Cap.ROUND
                rect.set(e.cx - e.radius, e.cy - e.radius, e.cx + e.radius, e.cy + e.radius)
                canvas.drawArc(rect, e.angleDeg, 270f, false, stroke)
                stroke.strokeCap = Paint.Cap.BUTT
            }
            is Element.Cue -> {
                stroke.shader = null
                stroke.color = Palette.textMuted
                stroke.strokeWidth = 3f
                stroke.strokeCap = Paint.Cap.ROUND
                val p = Path()
                p.moveTo(e.cx - e.halfW * 0.7f, e.cy - e.halfH * 0.45f)
                p.lineTo(e.cx, e.cy + e.halfH * 0.45f)
                p.lineTo(e.cx + e.halfW * 0.7f, e.cy - e.halfH * 0.45f)
                canvas.drawPath(p, stroke)
                stroke.strokeCap = Paint.Cap.BUTT
            }
            is Element.Label -> {
                if (e.role == TextRole.FOOTER) centeredLabel(canvas, e.role, e.text, e.rect)
                else label(canvas, e.role, e.text, e.rect, controller.status == RadioStatus.ERROR, if (e.role == TextRole.NAME) 2 else 1)
            }
        }
        canvas.restore()
    }

    /** Height the screen wants when it is measured with AT_MOST: the stage aspect, never a square. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val byWidth = (w * RadioLayout.H / RadioLayout.W).toInt()
        val want = min(h, byWidth)
        setMeasuredDimension(w, if (want > 0) want else h)
    }
}
