package com.uobidah.madridtv.quran

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.View
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Stage
import com.uobidah.madridtv.designkit.Type

/**
 * What the user sees when the Quran data cannot be read: one plain line saying so and what to do next, and at the foot the
 * asset and the failure type, small. The foot is for us, not for him: a photo of it says in one shot whether the asset is
 * missing from the APK or a field changed, which is the difference we have otherwise been guessing at.
 */
class QuranFailureView(context: Context, private val asset: String, private val detail: String) : View(context) {
    /** Called when BACK or OK is pressed, so the host can leave the destination. Both leave: a chip that does nothing
     *  under the remote's own OK is the dead control he reports, and this screen must never be one. */
    var onExit: (() -> Unit)? = null

    internal val message = "تعذّر قراءة بيانات القرآن"
    internal val advice = "أعد تثبيت التطبيق أو تحقّق من وجود تحديث، ثم افتح الشاشة مرة أخرى"
    internal val foot: String get() = "$asset · $detail"
    /** Every line this view drew, so a test proves the words are on the frame and at or above the floor. */
    internal val drawn = ArrayList<Pair<String, Float>>()

    private val kufi = QuranFonts.kufi(context, false)
    private val kufiB = QuranFonts.kufi(context, true)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tf = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    init { isFocusable = true; isFocusableInTouchMode = true }

    /** The router does not focus what it shows, so the view asks for it: without focus the remote cannot reach the chip. */
    override fun onAttachedToWindow() { super.onAttachedToWindow(); requestFocus() }

    /** The chip is a control, so it is drawn as one: a ring while this view holds the focus, which it does from the first frame. */
    internal val chipRect = RectF()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE,
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
            if (event.repeatCount == 0) onExit?.invoke()
            true
        }
        else -> super.onKeyDown(keyCode, event)
    }

    override fun onDraw(canvas: Canvas) {
        drawn.clear()
        val u = if (height > 0) height / Stage.H_DP else width / Stage.W_DP
        val boxW = width / u
        canvas.save(); canvas.scale(u, u)
        fill.alpha = 255
        fill.shader = LinearGradient(0f, 0f, 0f, Stage.H_DP, Palette.bgDeep, Palette.bgRaise, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, boxW, Stage.H_DP, fill); fill.shader = null
        val m = Space.XL
        fill.color = (Palette.card and 0xFFFFFF) or (0xB0 shl 24)
        rect.set(m, Space.M, boxW - m, Space.M + 52f)
        canvas.drawRoundRect(rect, Radius.CARD_S, Radius.CARD_S, fill)
        stroke.color = (Palette.stroke and 0xFFFFFF) or (0x90 shl 24); stroke.strokeWidth = 1f
        canvas.drawRoundRect(rect, Radius.CARD_S, Radius.CARD_S, stroke)
        right(canvas, boxW - m - Space.L, Space.M + 34f, "القرآن الكريم", Type.TITLE, kufiB, Palette.textPrimary)
        // The way back, drawn as a control: a pill the focus sits on, with a ring while this view has the focus.
        chipRect.set(m + Space.S, Space.M + 8f, m + Space.S + 76f, Space.M + 44f)
        fill.color = Palette.card
        canvas.drawRoundRect(chipRect, Radius.PILL, Radius.PILL, fill)
        if (isFocused) {
            stroke.color = Palette.gold300; stroke.strokeWidth = 2f
            canvas.drawRoundRect(chipRect, Radius.PILL, Radius.PILL, stroke)
        }
        left(canvas, m + Space.S + 18f, Space.M + 33f, "رجوع", Type.CAPTION, kufi,
            if (isFocused) Palette.textPrimary else Palette.textMuted)
        centred(canvas, boxW, 320f, message, Type.HEADLINE, kufiB, Palette.textPrimary)
        centred(canvas, boxW, 376f, advice, Type.LABEL, kufi, Palette.textSecondary)
        centred(canvas, boxW, Stage.H_DP - 24f, foot, Type.CAPTION, kufi, Palette.textMuted)
        canvas.restore()
    }

    private fun right(c: Canvas, rightEdge: Float, baseline: Float, s: String, size: Float, face: Typeface, colour: Int) {
        var sp = size
        tf.typeface = face; tf.textAlign = Paint.Align.RIGHT; tf.color = colour; tf.textSize = sp
        while (sp > Type.MIN && tf.measureText(s) > rightEdge - Space.XL) { sp -= 1f; tf.textSize = sp }
        if (tf.measureText(s) > rightEdge - Space.XL) return
        c.drawText(s, rightEdge, baseline, tf); drawn.add(s to sp)
    }

    private fun left(c: Canvas, leftEdge: Float, baseline: Float, s: String, size: Float, face: Typeface, colour: Int) {
        tf.typeface = face; tf.textAlign = Paint.Align.LEFT; tf.color = colour; tf.textSize = size
        c.drawText(s, leftEdge, baseline, tf); drawn.add(s to size)
    }

    private fun centred(c: Canvas, boxW: Float, baseline: Float, s: String, size: Float, face: Typeface, colour: Int) {
        var sp = size
        tf.typeface = face; tf.textAlign = Paint.Align.CENTER; tf.color = colour; tf.textSize = sp
        val maxW = boxW - Space.XL * 2
        while (sp > Type.MIN && tf.measureText(s) > maxW) { sp -= 1f; tf.textSize = sp }
        if (tf.measureText(s) > maxW) return
        c.drawText(s, boxW / 2f, baseline, tf); drawn.add(s to sp)
    }
}
