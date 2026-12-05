package com.uobidah.madridtv.screenhome

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.designkit.Contrast
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** One thing the audit found. [where] is the view path, [what] the measured detail. */
data class Finding(val kind: String, val where: String, val what: String) {
    override fun toString() = "$kind  $where  $what"
}

/** Clipping, contrast and dead-space checks on a laid-out view tree and its rendered bitmap. Harness only. */
object HomeAudit {
    /** The tree the current render is of, so absolute positions stop at it and window decoration never leaks into them. */
    private var rootView: View? = null

    /** Put [root] in a real activity window, so the configuration's layout direction and window metrics resolve as on a device. */
    fun attach(root: View, w: Int, h: Int): Activity {
        rootView = root
        val controller = Robolectric.buildActivity(Activity::class.java)
        controller.get().setTheme(android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
        controller.setup()
        val a = controller.get()
        a.setContentView(root, ViewGroup.LayoutParams(w, h))
        shadowOf(Looper.getMainLooper()).idle()
        return a
    }

    fun renderAttached(root: View, w: Int, h: Int): Bitmap {
        attach(root, w, h)
        return render(root, w, h)
    }

    /**
     * Measure and lay out without a bitmap: the tree the checks read, at a fraction of the memory a full-size ARGB
     * render costs. Used where a test needs the layout of many states and only one picture.
     */
    fun layoutOnly(root: View, w: Int, h: Int) {
        rootView = root
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
    }

    fun render(root: View, w: Int, h: Int): Bitmap {
        rootView = root
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        // Refuse to sample rather than sample the wrong rectangle. The home lays out on a design surface and the window
        // scales that surface, so a rect in the tree's units is only a rect in the bitmap's pixels when the scale is
        // known. When it cannot be computed this throws instead of producing confident numbers from the wrong place.
        val density = root.resources.displayMetrics.density
        val designH = (root as? HomeScreenView)?.designH ?: (h / density)
        val drawScale = if (designH > 0f && density > 0f) h / (designH * density) else Float.NaN
        check(drawScale.isFinite() && drawScale > 0f) {
            "the audit cannot map this tree's units to pixels at ${w}x$h (designH=$designH density=$density): " +
                "every pixel check would sample the wrong rectangle, so it refuses to run"
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        return bmp
    }

    private fun path(v: View): String {
        val parts = ArrayList<String>()
        var c: View? = v
        while (c != null) { parts.add(0, c.javaClass.simpleName); c = c.parent as? View }
        return parts.takeLast(4).joinToString("/")
    }

    /**
     * Where a view is in the rendered bitmap. The home draws its surface at a scale of its own choosing (a 4:3 window
     * scales a 960-unit surface by 1.333), so the walk has to carry every ancestor's scale with it: summing left and top
     * alone returns design units and the bitmap is in pixels, which sampled the wrong place and reported low contrast on
     * text that sits on a bright fill.
     */
    private fun abs(v: View): android.graphics.Rect {
        var x = 0f; var y = 0f; var sx = 1f; var sy = 1f
        var c: View? = v
        val stop = rootView
        while (c != null && c !== stop) {
            val p = c.parent as? View ?: break
            x = (x + c.left + c.translationX) * p.scaleX + p.translationX
            y = (y + c.top + c.translationY) * p.scaleY + p.translationY
            sx *= p.scaleX; sy *= p.scaleY
            c = p
        }
        return android.graphics.Rect(Math.round(x), Math.round(y), Math.round(x + v.width * sx), Math.round(y + v.height * sy))
    }

    fun clipping(root: View): List<Finding> {
        val out = ArrayList<Finding>()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is TextView && v.text.isNotEmpty() && v.width > 0) {
                val lay = v.layout
                if (lay != null) {
                    val need = lay.height + v.compoundPaddingTop + v.compoundPaddingBottom
                    if (need > v.height) out += Finding("text-taller-than-box", path(v), "text=\"${v.text}\" need=$need box=${v.height} lines=${lay.lineCount}")
                    var wmax = 0f
                    for (i in 0 until lay.lineCount) wmax = maxOf(wmax, lay.getLineWidth(i))
                    if (wmax > v.width - v.compoundPaddingLeft - v.compoundPaddingRight + 1) out += Finding("text-wider-than-box", path(v), "text=\"${v.text}\" w=$wmax box=${v.width}")
                    val sp = v.textSize / v.resources.displayMetrics.scaledDensity
                    if (sp < 15.99f) out += Finding("text-below-floor", path(v), "text=\"${v.text}\" sp=$sp")
                }
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i)
                    if (c.visibility == View.VISIBLE && c.width > 0 && (c.left < 0 || c.top < 0 || c.left + c.width * c.scaleX > v.width + 0.5f || c.top + c.height * c.scaleY > v.height + 0.5f))
                        out += Finding("child-outside-parent", path(c), "child=${c.left},${c.top},${c.right},${c.bottom} parent=${v.width}x${v.height}")
                    walk(c)
                }
            }
        }
        walk(root)
        return out
    }

    private fun modal(bmp: Bitmap, r: android.graphics.Rect): Int {
        val counts = HashMap<Int, Int>()
        val x0 = r.left.coerceIn(0, bmp.width - 1); val x1 = r.right.coerceIn(1, bmp.width)
        val y0 = r.top.coerceIn(0, bmp.height - 1); val y1 = r.bottom.coerceIn(1, bmp.height)
        var y = y0
        while (y < y1) { var x = x0; while (x < x1) { val p = bmp.getPixel(x, y); counts[p] = (counts[p] ?: 0) + 1; x += 2 }; y += 2 }
        return counts.maxByOrNull { it.value }?.key ?: Color.BLACK
    }

    /** Background behind a text: the commonest colour in its box that is not the text colour, so glyphs never count as background. */
    private fun ringModal(bmp: Bitmap, r: android.graphics.Rect, fg: Int): Int {
        val counts = HashMap<Int, Int>()
        val x0 = r.left.coerceIn(0, bmp.width - 1); val x1 = r.right.coerceIn(1, bmp.width)
        val y0 = r.top.coerceIn(0, bmp.height - 1); val y1 = r.bottom.coerceIn(1, bmp.height)
        var y = y0
        while (y < y1) { var x = x0; while (x < x1) {
            val p = bmp.getPixel(x, y)
            val dist = Math.abs(Color.red(p) - Color.red(fg)) + Math.abs(Color.green(p) - Color.green(fg)) + Math.abs(Color.blue(p) - Color.blue(fg))
            if (dist > 90) counts[p] = (counts[p] ?: 0) + 1
            x += 2 }; y += 2 }
        return counts.maxByOrNull { it.value }?.key ?: Color.BLACK
    }

    fun contrast(root: View, bmp: Bitmap): List<Finding> {
        val out = ArrayList<Finding>()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is TextView && v.text.isNotBlank() && v.width > 0 && v.height > 0) {
                val fg = v.currentTextColor or 0xFF000000.toInt()
                val bg = ringModal(bmp, abs(v), fg)
                val sp = v.textSize / v.resources.displayMetrics.scaledDensity
                val min = if (sp >= 24f) 3.0 else 4.5
                val r = Contrast.ratio(fg, bg or 0xFF000000.toInt())
                if (r < min) out += Finding("low-contrast", path(v), "text=\"${v.text}\" ratio=%.2f min=%.1f".format(r, min))
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    /** Largest rectangle of the card's own background colour, as a share of the card. Content breaks it up. */
    fun deadSpaceShare(bmp: Bitmap, r: android.graphics.Rect): Double {
        val bg = modal(bmp, r)
        fun near(p: Int) = Math.abs(Color.red(p) - Color.red(bg)) + Math.abs(Color.green(p) - Color.green(bg)) + Math.abs(Color.blue(p) - Color.blue(bg)) < 24
        val step = 4
        val inset = 6
        val cols = (r.width() - 2 * inset) / step
        val rows = (r.height() - 2 * inset) / step
        if (cols <= 0 || rows <= 0) return 0.0
        val h = IntArray(cols)
        var best = 0
        for (j in 0 until rows) {
            for (i in 0 until cols) {
                val p = bmp.getPixel((r.left + inset + i * step).coerceIn(0, bmp.width - 1), (r.top + inset + j * step).coerceIn(0, bmp.height - 1))
                h[i] = if (near(p)) h[i] + 1 else 0
            }
            val stack = ArrayDeque<Int>()
            for (i in 0..cols) {
                val cur = if (i == cols) 0 else h[i]
                while (stack.isNotEmpty() && h[stack.last()] >= cur) {
                    val height = h[stack.removeLast()]
                    val left = if (stack.isEmpty()) 0 else stack.last() + 1
                    best = maxOf(best, height * (i - left))
                }
                stack.addLast(i)
            }
        }
        return best.toDouble() / (r.width() * r.height() / (step * step).toDouble())
    }

    fun bounds(v: View) = abs(v)
}
