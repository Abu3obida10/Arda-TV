package com.uobidah.madridtv.screenhome

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import com.uobidah.madridtv.designkit.ArdaText
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.dp

/**
 * Small view helpers shared by the home's parts. Positions are absolute units on the 1280x720 design surface, left to
 * right. One unit is one pixel of that surface: the surface is measured at the device density and then scaled by the
 * window, so a unit always ends up the same fraction of the screen whatever density the device reports.
 *
 * No text on the home is sized in sp. [text] sets pixels, so the user's font scale cannot grow the type on a TV that
 * reports a hostile density; that is what made every reading on his screen bigger than the design.
 */
internal object HV {
    /** The design unit in pixels: one unit of the surface is this many pixels before the window scale is applied. */
    private fun unitPx(c: Context, u: Float): Float = u * c.resources.displayMetrics.density

    /** Text sized in surface pixels: the floor is lowered first, then the size is set in px, never sp. */
    fun text(
        c: Context, s: String, size: Float, color: Int, bold: Boolean = false, gravity: Int = Gravity.CENTER,
        lines: Int = 1, floorSp: Float = 8f, display: Boolean = false
    ): ArdaText {
        val px = unitPx(c, size)
        val v = (if (display) Txt.display(c, s, size, color, true, lines, gravity) else Txt.make(c, s, size, color, bold, lines, gravity)) as ArdaText
        v.floor = unitPx(c, floorSp)
        v.sizePx(px)
        v.textAlignment = View.TEXT_ALIGNMENT_GRAVITY
        return v
    }

    /**
     * Text that keeps its own digits.
     *
     * The kit's Txt prints every string on every screen in Latin digits, and that stays true: this is the one path that
     * does not pass through it, and it exists because the approved screens split the two systems by string, not by
     * screen. The clock and the score are Latin; the date block, the hijri line, the card pill's time and every prayer
     * time are Arabic-Indic. So this draws the same face, the same RTL paragraph and the same never-clip measure as
     * [text], without the digit conversion. Nothing else on the home may use it, and a string that belongs on this path
     * is named at its call site.
     */
    fun digits(
        c: Context, s: String, size: Float, color: Int, bold: Boolean = false, gravity: Int = Gravity.CENTER,
        lines: Int = 1, floorSp: Float = 8f, display: Boolean = false
    ): ArdaText {
        val px = unitPx(c, size)
        val v = ArdaText(c).apply {
            sizePx(px)
            face(if (display) Kufi.displayHeavy(c) else if (bold) Kufi.bold(c) else Kufi.medium(c))
            // The model keeps one canonical reading of every value, in Latin digits, and this path is where the bar's
            // own digit system is applied: the date block, the hijri line, a card pill's time and every prayer time are
            // printed Arabic-Indic on the approved screens, so the conversion happens here, once, at draw time.
            text = s.map { if (it in '0'..'9') '\u0660' + (it - '0') else it }.joinToString("")
            setTextColor(color)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            textDirection = View.TEXT_DIRECTION_RTL
            this.gravity = gravity
            wantedLines = lines
            maxLines = lines
            ellipsize = null
            includeFontPadding = false
            setLineSpacing(0f, Type.LINE)
            if (display) letterSpacing = Type.TRACK_DISPLAY
            floor = unitPx(c, floorSp)
            textAlignment = View.TEXT_ALIGNMENT_GRAVITY
        }
        return v
    }

    /** Height a view needs at an exact width. The text decides it, never a guess. */
    fun heightAt(v: View, widthPx: Int): Int {
        v.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        return v.measuredHeight
    }

    fun widthOf(v: View, maxPx: Int): Int {
        v.measure(View.MeasureSpec.makeMeasureSpec(maxPx, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        return v.measuredWidth
    }

    /** Puts [v] at dp coordinates in [p], with its own size in dp, or the measured size when w or h is null. */
    fun put(p: FrameLayout, v: View, l: Float, t: Float, w: Float?, h: Float?, maxW: Float = 400f) {
        val c = p.context
        val wp = if (w != null) c.dp(w) else widthOf(v, c.dp(maxW))
        val hp = if (h != null) c.dp(h) else heightAt(v, wp)
        p.addView(v, FrameLayout.LayoutParams(wp, hp).apply { leftMargin = c.dp(l); topMargin = c.dp(t); gravity = Gravity.LEFT or Gravity.TOP })
    }

    fun round(color: Int, rDp: Float, c: Context, strokeColor: Int? = null, strokeDp: Float = 1f): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = c.dp(rDp).toFloat(); setColor(color)
            if (strokeColor != null) setStroke(c.dp(strokeDp), strokeColor)
        }

    fun withAlpha(color: Int, a: Float) = (color and 0x00FFFFFF) or ((a * 255).toInt() shl 24)

    /** Focus look drawn inside the view's own box so no parent clips it: a 2dp ring and a translucent glow band under it. */
    fun focusRing(c: Context, skin: HomeSkin, rDp: Float): Drawable {
        // Three units of gold, and a fill under it that warms the surface it sits on rather than only outlining it.
        val ring = GradientDrawable().apply { cornerRadius = c.dp(rDp).toFloat(); setStroke(c.dp(3f), skin.accent) }
        val warm = GradientDrawable().apply { cornerRadius = c.dp(rDp).toFloat(); setColor(withAlpha(skin.accent, 0.10f)) }
        val glow = GradientDrawable().apply { cornerRadius = c.dp(rDp).toFloat(); setStroke(c.dp(7f), withAlpha(skin.accent, 0.38f)) }
        val glowIn = InsetDrawable(GradientDrawable().apply { cornerRadius = c.dp(rDp).toFloat(); setStroke(c.dp(5f), withAlpha(skin.accent, 0.38f)) }, c.dp(2f))
        val on = LayerDrawable(arrayOf(warm, glow, glowIn, ring))
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), on)
            addState(intArrayOf(), GradientDrawable().apply { setColor(Color.TRANSPARENT) })
        }
    }

    fun focusable(v: View, skin: HomeSkin, rDp: Float) {
        v.isFocusable = true
        v.isClickable = true
        v.foreground = focusRing(v.context, skin, rDp)
    }

    fun icon(c: Context, name: String, tint: Int): ImageView? {
        val id = c.resources.getIdentifier(name, "drawable", c.packageName)
        if (id == 0) return null
        return ImageView(c).apply {
            setImageDrawable(c.getDrawable(id)?.mutate()?.also { it.setTint(tint) })
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    }

    /**
     * The answer is kept per drawable. Reading it rasterises the crest into a 16x16 bitmap on the calling thread, and a
     * card asks for it up to three times per club on every rebuild - the home rebuilds on every live tick, so the work
     * was paid again on each one. Crest objects come from CrestCache, so their instances are stable and this holds.
     */
    private val dominantCache = java.util.WeakHashMap<Drawable, Int>()

    /** Average colour of the opaque pixels of a crest, or null when it has none. Used only for the card's cover wash. */
    fun dominant(d: Drawable): Int? {
        dominantCache[d]?.let { return it }
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val old = d.copyBounds()
        d.setBounds(0, 0, 16, 16); d.draw(cv); d.bounds = old
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (y in 0 until 16) for (x in 0 until 16) {
            val p = bmp.getPixel(x, y)
            if (Color.alpha(p) > 200) { r += Color.red(p); g += Color.green(p); b += Color.blue(p); n++ }
        }
        if (n == 0) return null
        val c = Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
        dominantCache[d] = c
        return c
    }

    fun clip(v: ViewGroup) { v.clipChildren = false; v.clipToPadding = false }
}
