package com.uobidah.madridtv.screensearch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Clipping is measured as drawn ink, not looked at. Each frame is drawn twice, once with every text colour made
 * transparent and once as normal; the pixels that changed are the ink. Every inked pixel must fall inside the box of
 * the text view that drew it, every one of those boxes must fall inside the row that holds it, no line may be wider
 * than its box, and a text that draws nothing at all is a defect too.
 *
 * The states that matter are all here: the answers, the keyboard, an empty query, a query with no answers, a channel
 * with no matches, a loading screen, a failed fixture read, and the list scrolled.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SearchInkAuditTest {

    private class Box(val v: TextView, val rect: Rect)

    private companion object { const val SLACK = 2 }

    private fun press(s: SearchScreen, key: Int) {
        s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        Harness.idle()
        Harness.allowFocus(s)
        Harness.relayout(s)
        s.takeFocus()
        Harness.idle()
    }

    /** A named state of the screen, built the way a viewer would reach it. */
    private class Scene(val name: String, val build: (Harness.Device) -> View)

    private fun keyboardOpen(d: Harness.Device): SearchScreen {
        val s = Harness.screen(d)
        press(s, KeyEvent.KEYCODE_DPAD_UP)
        repeat(6) { press(s, KeyEvent.KEYCODE_DPAD_LEFT) }
        press(s, KeyEvent.KEYCODE_DPAD_CENTER)
        Harness.settle(s, d)
        return s
    }

    private val scenes = listOf(
        Scene("answers") { d -> Harness.screen(d) },
        Scene("keyboard") { d -> keyboardOpen(d) },
        Scene("empty") { d -> Harness.screen(d, data = Samples.noData()) },
        Scene("typed") { d -> Harness.screen(d, initialQuery = "بي إن سبورت 1") },
        Scene("none") { d -> Harness.screen(d, initialQuery = "زززززز") },
        // A channel opened from its own tab: the header switches to matches, the query becomes the channel, and the list
        // is what that channel carries.
        Scene("channel") { d ->
            val s = Harness.screen(d, initialQuery = "بي إن سبورت 1")
            press(s, KeyEvent.KEYCODE_DPAD_UP)
            press(s, KeyEvent.KEYCODE_DPAD_UP) // the chips, then the bar
            press(s, KeyEvent.KEYCODE_DPAD_LEFT)
            press(s, KeyEvent.KEYCODE_DPAD_LEFT) // the channels tab
            press(s, KeyEvent.KEYCODE_DPAD_CENTER)
            press(s, KeyEvent.KEYCODE_DPAD_DOWN)
            press(s, KeyEvent.KEYCODE_DPAD_DOWN) // the chips, then the answers
            press(s, KeyEvent.KEYCODE_DPAD_CENTER) // opens the channel
            check(s.currentState.channel != null) { "the channel scene did not open a channel" }
            s
        },
        Scene("loading") { d -> Harness.screen(d, bind = false) },
        Scene("matches-unavailable") { d -> Harness.screen(d, data = Samples.dataWithoutMatches()) },
        Scene("scrolled") { d ->
            val s = Harness.screen(d)
            repeat(18) { press(s, KeyEvent.KEYCODE_DPAD_DOWN) }
            Harness.settle(s, d)
            s
        }
    )

    private fun draw(root: View, d: Harness.Device, hideText: Boolean): Bitmap {
        val restore = mutableListOf<Pair<TextView, Float>>()
        if (hideText) Harness.walk(root) { if (it is TextView) { restore += it to it.alpha; it.alpha = 0f } }
        val bmp = Bitmap.createBitmap(d.wPx, d.hPx, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        for ((v, a) in restore) v.alpha = a
        return bmp
    }

    /** Every defect found in one drawn frame. An empty list means the frame is clean. */
    private fun defects(d: Harness.Device, scene: Scene): List<String> {
        val s = scene.build(d)
        Harness.settle(s, d)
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
        assertTrue("${d.name}/${scene.name}: the audit saw only ${boxes.size} texts", boxes.size >= 12)

        val rows = Array(h) { mutableListOf<Int>() }
        for (bx in boxes) {
            for (y in maxOf(0, bx.rect.top - SLACK) until minOf(h, bx.rect.bottom + SLACK)) {
                rows[y] += bx.rect.left - SLACK
                rows[y] += bx.rect.right + SLACK
            }
        }
        val out = mutableListOf<String>()
        // The screen must fill the window it was given: a panel that hugs one side is the next thing he would notice.
        if (s.width != d.wPx) out += "the screen does not fill the window: " + s.width + " of " + d.wPx
        if (s.height != d.hPx) out += "the screen does not fill the window height: " + s.height + " of " + d.hPx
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

        for (bx in boxes) {
            if (bx.rect.bottom <= 0 || bx.rect.top >= h || bx.rect.right <= 0 || bx.rect.left >= w) continue
            val v = bx.v
            val label = "\"${v.text}\" at ${bx.rect}"
            var ink = 0
            for (y in maxOf(0, bx.rect.top - SLACK) until minOf(h, bx.rect.bottom + SLACK)) {
                for (x in maxOf(0, bx.rect.left - SLACK) until minOf(w, bx.rect.right + SLACK)) {
                    if (a[y * w + x] != b[y * w + x]) ink++
                }
            }
            val whole = bx.rect.top >= 0 && bx.rect.bottom <= h && bx.rect.left >= 0 && bx.rect.right <= w &&
                Harness.clipRect(v, s) == bx.rect
            if (ink == 0 && whole) out += "no ink drawn for $label"

            val box = Harness.boxOf(v, s)
            if (box != null) {
                val br = Harness.absRect(box, s)
                if (!br.contains(bx.rect)) out += "text outside its row $label row=${box.tag} $br"
            }
            if (bx.rect.left < 0 || bx.rect.right > w) out += "text off the screen horizontally $label"

            val lay = v.layout ?: run { out += "no text layout for $label"; null } ?: continue
            val inner = v.height - v.compoundPaddingTop - v.compoundPaddingBottom
            if (lay.height > inner + 1) out += "text taller than its box (${lay.height} > $inner) $label"
            val avail = v.width - v.compoundPaddingLeft - v.compoundPaddingRight
            for (i in 0 until lay.lineCount) {
                if (lay.getLineMax(i) > avail + 1f) out += "line ${i + 1} wider than its box (${lay.getLineMax(i)} > $avail) $label"
            }
            if (lay.getLineEnd(lay.lineCount - 1) < v.text.length) out += "text cut off $label"
            if (v.text.contains('\u2026')) out += "ellipsis on the search screen $label"
        }
        return out
    }

    private fun audit(d: Harness.Device): List<String> =
        scenes.flatMap { defects(d, it).map { m -> "${d.name}/${it.name}: $m" } }

    @Test fun noDefectOnTheTv() = assertEquals(emptyList<String>(), audit(Harness.tv))

    @Test fun noDefectAtHisWindowWidth() = assertEquals(emptyList<String>(), audit(Harness.wide))

    @Test fun everyVisibleStringIsArabic() {
        val s = Harness.screen(Harness.tv)
        val latin = Harness.texts(s).filter { t -> t.any { it.code in 0x41..0x7a } }
        // The app labels come from the device's own app list, and a channel keeps the name the feed published.
        val allowed = Samples.data().apps.map { it.label } + listOf("HD", "FIFA+", "MBC 2")
        val unexpected = latin.filter { t -> allowed.none { t.contains(it) } }
        assertEquals("non-Arabic strings on screen: $unexpected", emptyList<String>(), unexpected)
    }

    /**
     * A key is only usable if the letter it draws fits inside it. The width is measured from the key's own paint, so the
     * assertion follows the typeface and the type scale instead of a number someone chose once.
     */
    @Test fun everyKeyIsWiderThanTheLetterItDraws() {
        for (d in Harness.devices) {
            val s = keyboardOpen(d)
            Harness.settle(s, d)
            val keys = Harness.byPrefix(s, "key:").filterIsInstance<TextView>()
            assertTrue(d.name + ": the keyboard drew no keys", keys.size >= 30)
            val tight = keys.mapNotNull { k ->
                val inner = k.width - k.compoundPaddingLeft - k.compoundPaddingRight
                val drawn = k.paint.measureText(k.text.toString())
                if (inner + 1f < drawn) d.name + ": inner " + inner + " < " + drawn.toInt() + " drawn for " + k.text else null
            }
            assertEquals(emptyList<String>(), tight)
        }
    }

    /** Previews for the report. They come from the harness, not from the app, and are labelled as previews. */
    @Test fun renderPreviews() {
        val out = File(System.getProperty("ss.renderDir") ?: "build/renders-search").apply { mkdirs() }
        out.listFiles()?.forEach { it.delete() }
        for (d in Harness.devices) for (scene in scenes) {
            val s = scene.build(d)
            Harness.settle(s, d)
            val bmp = Bitmap.createBitmap(d.wPx, d.hPx, Bitmap.Config.ARGB_8888)
            s.draw(Canvas(bmp))
            File(out, "search-${d.name}-${scene.name}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertEquals(Harness.devices.size * scenes.size, out.listFiles()!!.size)
    }
}
