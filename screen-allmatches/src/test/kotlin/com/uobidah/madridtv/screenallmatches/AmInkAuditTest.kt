package com.uobidah.madridtv.screenallmatches

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.widget.TextView
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Clipping is measured, not eyeballed. The screen is drawn twice, once with every text colour made transparent and
 * once as normal. The pixels that changed are the ink. Every inked pixel must fall inside the box of the text view
 * that drew it, and that box must fall inside its card. A text view that draws no ink at all is a defect too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmInkAuditTest {

    private class Box(val v: TextView, val rect: Rect)

    private companion object { const val SLACK = 2 }

    private fun draw(root: View, d: Harness.Device, hideText: Boolean): Bitmap {
        val restore = mutableListOf<Pair<TextView, Float>>()
        if (hideText) Harness.walk(root) { if (it is TextView) { restore += it to it.alpha; it.alpha = 0f } }
        val bmp = Bitmap.createBitmap(d.wPx, d.hPx, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        for ((v, a) in restore) v.alpha = a
        return bmp
    }

    /** Every defect found in one drawn frame. An empty list means the frame is clean. */
    private fun defects(d: Harness.Device, layout: AmLayout, scroll: Int): List<String> {
        val s = Harness.screen(d, layout)
        if (scroll > 0) scrollBy(s, scroll)
        val w = d.wPx
        val h = d.hPx
        val hidden = draw(s, d, hideText = true)
        val shown = draw(s, d, hideText = false)
        val a = IntArray(w * h); hidden.getPixels(a, 0, w, 0, 0, w, h)
        val b = IntArray(w * h); shown.getPixels(b, 0, w, 0, 0, w, h)

        val boxes = mutableListOf<Box>()
        Harness.walk(s) { v ->
            if (v is TextView && v.visibility == View.VISIBLE && v.text.isNotEmpty()) {
                val r = Harness.absRect(v, s)
                if (r.width() > 0 && r.height() > 0) boxes += Box(v, r)
            }
        }
        assertTrue("${d.name}/$layout: the audit saw only ${boxes.size} texts", boxes.size >= 15)

        // Which boxes cover each pixel row, so a stray inked pixel can be attributed (or not) quickly.
        // The two pixels of slack absorb sub-pixel rounding when the pinned bar is translated.
        val rows = Array(h) { mutableListOf<Int>() }
        for (bx in boxes) {
            for (y in maxOf(0, bx.rect.top - SLACK) until minOf(h, bx.rect.bottom + SLACK)) {
                rows[y] += bx.rect.left - SLACK
                rows[y] += bx.rect.right + SLACK
            }
        }
        val out = mutableListOf<String>()
        // Occupancy: ink and clipping say nothing about whether the screen fills the window it was given, and a list that
        // hugs one side is the next thing he would photograph.
        if (s.width != d.wPx) out += "the screen does not fill the window: " + s.width + " of " + d.wPx
        for (y in 0 until h) {
            val iv = rows[y]
            for (x in 0 until w) {
                if (a[y * w + x] == b[y * w + x]) continue
                var inside = false
                var i = 0
                while (i < iv.size) { if (x >= iv[i] && x < iv[i + 1]) { inside = true; break }; i += 2 }
                if (!inside && out.size < 6) out += "ink outside every text box at ($x,$y)"
            }
        }

        var judged = 0
        for (bx in boxes) {
            // A box scrolled out of the frame is not drawn, so it cannot be judged.
            if (bx.rect.bottom <= 0 || bx.rect.top >= h || bx.rect.right <= 0 || bx.rect.left >= w) continue
            val v = bx.v
            val label = "\"${v.text}\" at ${bx.rect}"
            var ink = 0
            for (y in maxOf(0, bx.rect.top - SLACK) until minOf(h, bx.rect.bottom + SLACK)) {
                for (x in maxOf(0, bx.rect.left - SLACK) until minOf(w, bx.rect.right + SLACK)) {
                    if (a[y * w + x] != b[y * w + x]) ink++
                }
            }
            // Only a box that can be drawn in full is required to show ink. Fully inside the frame is not enough: a
            // row scrolled under the pinned bar is inside the frame and outside the list's viewport, and clipRect
            // hands back an empty rect for it.
            val whole = bx.rect.top >= 0 && bx.rect.bottom <= h && bx.rect.left >= 0 && bx.rect.right <= w &&
                Harness.clipRect(v, s) == bx.rect
            if (whole) judged++
            if (ink == 0 && whole) out += "no ink drawn for $label"

            val card = Harness.cardOf(v, s)
            if (card != null) {
                val cr = Harness.absRect(card, s)
                if (!cr.contains(bx.rect)) out += "text outside its card $label card=$cr"
            }
            if (bx.rect.left < 0 || bx.rect.right > w) out += "text off the screen horizontally $label"

            val lay = v.layout
            if (lay == null) { out += "no text layout for $label"; continue }
            val inner = v.height - v.compoundPaddingTop - v.compoundPaddingBottom
            if (lay.height > inner + 1) out += "text taller than its box (${lay.height} > $inner) $label"
            val avail = v.width - v.compoundPaddingLeft - v.compoundPaddingRight
            for (i in 0 until lay.lineCount) {
                if (lay.getLineMax(i) > avail + 1f) out += "line ${i + 1} wider than its box (${lay.getLineMax(i)} > $avail) $label"
            }
            val cut = v is AmTheme.FitText || v is AmTheme.OneLine
            if (!cut && lay.getLineEnd(lay.lineCount - 1) < v.text.length) out += "text cut off $label"
            if (!cut && v.text.contains('\u2026')) out += "ellipsis outside a cut-capable cell $label"
        }
        // A frame that judged nothing would pass every rule above without having looked at anything. If the viewport
        // test ever gets too strict, this says so instead of going quietly green.
        if (judged == 0) out += "the audit judged no text in this frame"
        return out
    }

    private fun scrollBy(s: View, y: Int) {
        val sv = Harness.byTag<View>(s, "scroll") as android.widget.ScrollView
        sv.scrollTo(0, y)
        Harness.idle()
    }

    private fun auditDevice(d: Harness.Device, scroll: Int = 0): List<String> {
        val out = mutableListOf<String>()
        for (l in AmLayout.values()) out += defects(d, l, scroll).map { "${d.name}/$l/scroll$scroll: $it" }
        return out
    }

    @Test fun noDefectOnTheTv() = assertEquals(emptyList<String>(), auditDevice(Harness.tv))

    @Test fun noDefectOnThePhone() = assertEquals(emptyList<String>(), auditDevice(Harness.phone))

    @Test fun noDefectOnceTheListIsScrolled() {
        assertEquals(emptyList<String>(), auditDevice(Harness.tv, 260))
        assertEquals(emptyList<String>(), auditDevice(Harness.phone, 700))
    }

    /**
     * The evidence behind the viewport rule, in the frame that raised the question. The failure named "18:00" at
     * Rect(276, 24 - 377, 68) on tv1280x720/GRID at scroll 260. That box is inside the frame and entirely above the
     * list, which starts below the header and the pinned bar, so the cell was scrolled out of the list and not blank.
     * If this test ever fails, the diagnosis was wrong and the blank cell is real.
     */
    @Test fun aCellScrolledAboveTheListIsInsideTheFrameAndOutsideTheViewport() {
        val s = Harness.screen(Harness.tv, AmLayout.GRID)
        scrollBy(s, 260)
        val list = Harness.byTag<View>(s, "scroll")!!
        val listTop = Harness.absRect(list, s).top
        // The pinned bar occupies the top 68 units of the frame; a list that starts above that is under the bar.
        assertTrue("the list starts at $listTop, which is not below the pinned bar's 68", listTop > 68)
        val hidden = mutableListOf<String>()
        Harness.walk(s) { v ->
            if (v is TextView && v.text.isNotEmpty()) {
                val r = Harness.absRect(v, s)
                if (r.top >= 0 && r.bottom <= Harness.tv.hPx && r.bottom <= listTop) hidden += "${v.tag}:${v.text} at $r"
            }
        }
        assertTrue("no cell is fully above the list at scroll 260: $listTop", hidden.isNotEmpty())
        // The top row's kickoff rides in the card's pill, so it is found by its tag: the digit form of the string is
        // this screen's business, and a test that pins the literal form breaks every time the rule for it changes.
        assertTrue("the top row's kickoff is not one of the cells scrolled above the list: $hidden",
            hidden.any { it.startsWith("kickoff:") })
        assertTrue("the list starts at $listTop, which is not below the reported cell", listTop > 68)
    }

    @Test fun aFailureWithoutFallbackShowsTheReasonAndNoRows() {
        val s = Harness.screen(Harness.tv, result = DataResult.Failure(FailureReason.OFFLINE, "x"))
        assertTrue(Harness.texts(s).contains(s.context.getString(R.string.am_err_offline)))
        assertTrue(Harness.byPrefix(s, "card:").isEmpty())
        assertEquals(emptyList<String>(), defects(Harness.tv, AmLayout.GRID, 0))
    }

    @Test fun oldDataIsLabelledAsOld() {
        val fallback = DataResult.Ok(Samples.days(), true, Samples.nowMs - 3_600_000, 3_600_000)
        val s = Harness.screen(Harness.tv, result = DataResult.Failure(FailureReason.OFFLINE, "x", null, fallback))
        val texts = Harness.texts(s)
        assertTrue(texts.any { it.contains(s.context.getString(R.string.am_old_data)) })
        assertTrue(texts.any { it.contains(s.context.getString(R.string.am_err_offline)) })
        assertEquals(Samples.drawn(Samples.TODAY), Harness.byPrefix(s, "card:").size)
        assertEquals(emptyList<String>(), defects(Harness.tv, AmLayout.GRID, 0))
    }

    /** Previews for the report. They come from the harness, not from the app, and are labelled as previews. */
    @Test fun renderPreviews() {
        val out = File(System.getProperty("am.renderDir") ?: "build/renders").apply { mkdirs() }
        out.listFiles()?.forEach { it.delete() }
        for (d in Harness.devices) for (l in AmLayout.values()) {
            val s = Harness.screen(d, l)
            val bmp = Bitmap.createBitmap(d.wPx, d.hPx, Bitmap.Config.ARGB_8888)
            s.draw(Canvas(bmp))
            File(out, "preview-${d.name}-${l.name.lowercase()}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val s = Harness.screen(Harness.tv, AmLayout.LIST)
        scrollBy(s, 300)
        val bmp = Bitmap.createBitmap(Harness.tv.wPx, Harness.tv.hPx, Bitmap.Config.ARGB_8888)
        s.draw(Canvas(bmp))
        File(out, "preview-tv-list-scrolled.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(Harness.devices.size * AmLayout.values().size + 1, out.listFiles()!!.size)
    }
}
