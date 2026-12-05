package com.uobidah.madridtv.designkit

import android.app.Activity
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The D-pad has to scroll a page that scrolls.
 *
 * He reported from the television that the all-matches list, حصن المسلم and the details page all sit still when he
 * presses down. The cause was here: a page built through PageFit with scrolls = true was measured with an unspecified
 * height, so it grew to its content, its own ScrollView was as tall as the thing it scrolls, the scroll range was zero,
 * and a press that moved focus below the fold asked a ScrollView with nothing to scroll. The card took focus and was
 * never shown.
 *
 * These tests are a page built through the real PageFit, real DPAD_DOWN key events, and the scroll offset read back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DpadScrollTest {

    private val windowW = 2532
    private val windowH = 1170
    private val rowH = 200
    private val rowCount = 20
    private val rowW = 1200

    private class Page(val fit: PageFit, val scroll: ScrollView, val rows: List<View>)

    private fun page(scrolls: Boolean): Page {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val scroll = ScrollView(a)
        val column = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val rows = ArrayList<View>()
        for (i in 0 until rowCount) {
            val row = TextView(a).apply {
                text = "block $i"
                isFocusable = true
                isFocusableInTouchMode = true
                layoutParams = LinearLayout.LayoutParams(rowW, rowH)
            }
            column.addView(row)
            rows.add(row)
        }
        scroll.addView(
            column,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        val root = FrameLayout(a).apply {
            addView(scroll, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        val fit = PageFit(a)
        fit.setContent(root, scrolls = scrolls)
        lay(fit)
        return Page(fit, scroll, rows)
    }

    private fun lay(fit: PageFit) {
        fit.measure(
            View.MeasureSpec.makeMeasureSpec(windowW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(windowH, View.MeasureSpec.EXACTLY)
        )
        fit.layout(0, 0, windowW, windowH)
    }

    private fun pressDown(p: Page): Boolean {
        val root = p.fit.getChildAt(0) ?: return false
        root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        root.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
        shadowOf(Looper.getMainLooper()).idle()
        lay(p.fit)
        return true
    }

    /** The viewport the page's own ScrollView is given is the window, in the page's units, so it clips and scrolls. */
    @Test
    fun aScrollingPageIsGivenAViewportOfTheWindow() {
        val p = page(scrolls = true)
        val content = p.scroll.getChildAt(0)
        val drawnH = p.scroll.height * p.fit.scale.toDouble()
        assertEquals("the scroll viewport scaled up must be the window height", windowH.toDouble(), drawnH, 1.5)
        assertTrue(
            "the content must be taller than the viewport, or there is nothing to scroll: content " +
                content.height + " viewport " + p.scroll.height,
            content.height > p.scroll.height
        )
    }

    /** A real DPAD_DOWN that moves focus below the fold must move the page. This is the bug he filmed. */
    @Test
    fun aDpadPressBelowTheFoldScrollsThePage() {
        val p = page(scrolls = true)
        p.rows[0].requestFocus()
        lay(p.fit)
        var presses = 0
        while (presses < rowCount * 3 && p.scroll.scrollY == 0) {
            pressDown(p)
            presses++
        }
        assertTrue(
            "a D-pad press that moves focus below the fold must scroll the page; presses $presses, scrollY ${p.scroll.scrollY}",
            p.scroll.scrollY > 0
        )
    }

    /** The last block has to be reachable, not just focused somewhere off the bottom of the window. */
    @Test
    fun theLastBlockIsReachable() {
        val p = page(scrolls = true)
        p.rows[0].requestFocus()
        lay(p.fit)
        repeat(rowCount * 3) { pressDown(p) }
        val last = p.rows.last()
        val top = last.top - p.scroll.scrollY
        assertTrue("focus must reach the last block", last.hasFocus())
        assertTrue(
            "the last block must be inside the viewport when it takes focus: top $top height ${last.height} viewport ${p.scroll.height}",
            top >= 0 && top + last.height <= p.scroll.height + 1
        )
    }

    /** A page that does not scroll is untouched: natural height, shrunk to fit, centred. */
    @Test
    fun aPageThatDoesNotScrollIsUnchanged() {
        val p = page(scrolls = false)
        val content = p.fit.getChildAt(0)
        val natural = rowCount * rowH
        assertEquals("a non-scrolling page keeps its natural height", natural, content.height)
        assertEquals("and is shrunk to the window", windowH.toFloat() / natural, p.fit.scale, 0.002f)
        assertTrue("and centred, never negative", content.translationX >= 0f)
    }
}
