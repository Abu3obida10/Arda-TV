package com.uobidah.madridtv.hisn

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.uobidah.madridtv.designkit.Palette

/**
 * What the user sees when the Hisn screen cannot be built or its data cannot be read: one plain line saying so, and at the
 * foot, small, the asset and the failure type, so a photo of it says what failed. A press on the menu row always puts
 * something on the screen; a screen that throws leaves a dead button and no evidence. BACK, OK or a tap leaves.
 */
class HisnFailureView(context: Context, private val asset: String, private val detail: String) : View(context) {
    var onExit: (() -> Unit)? = null

    internal val message = "تعذّر فتح حصن المسلم"
    internal val advice = "أعد تثبيت التطبيق أو تحقّق من وجود تحديث، ثم افتح الشاشة مرة أخرى"
    internal val foot: String get() = "$asset · $detail"

    private val face: Typeface = try { HisnFonts.kufi(context, true) } catch (t: Throwable) { Typeface.DEFAULT_BOLD }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tf = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chip = RectF()

    init { isFocusable = true; isFocusableInTouchMode = true; layoutDirection = LAYOUT_DIRECTION_RTL }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); requestFocus() }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE,
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
            if (event.repeatCount == 0) onExit?.invoke()
            true
        }
        else -> super.onKeyDown(keyCode, event)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) { performClick(); onExit?.invoke() }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }

    private fun line(c: Canvas, boxW: Float, y: Float, s: String, size: Float, color: Int) {
        var sp = size
        tf.typeface = face; tf.textAlign = Paint.Align.CENTER; tf.color = color; tf.textSize = sp
        while (sp > 10f && tf.measureText(s) > boxW - 80f) { sp -= 1f; tf.textSize = sp }
        c.drawText(s, boxW / 2f, y, tf)
    }

    override fun onDraw(canvas: Canvas) {
        val u = if (height > 0) height / 720f else width / 1280f
        val boxW = width / u
        canvas.save(); canvas.scale(u, u)
        fill.alpha = 255
        fill.shader = LinearGradient(0f, 0f, 0f, 720f, Palette.bgDeep, Palette.bgRaise, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, boxW, 720f, fill); fill.shader = null
        chip.set(40f, 22f, 124f, 54f)
        fill.color = Palette.card
        canvas.drawRoundRect(chip, 16f, 16f, fill)
        stroke.color = Palette.gold300; stroke.strokeWidth = 2f
        if (isFocused) canvas.drawRoundRect(chip, 16f, 16f, stroke)
        line(canvas, 164f, 44f, "رجوع", 13f, Palette.textPrimary)
        line(canvas, boxW, 320f, message, 28f, Palette.textPrimary)
        line(canvas, boxW, 376f, advice, 16f, Palette.textSecondary)
        line(canvas, boxW, 696f, foot, 11f, Palette.textMuted)
        canvas.restore()
    }
}
