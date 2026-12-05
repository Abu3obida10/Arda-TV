package com.uobidah.madridtv.screenallmatches

import android.view.View
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A club name is drawn inside its card, at every size the screen runs at.
 *
 * The defect this holds: at 2560x1183 the away name of نادي مصر للتأمين الرياضي / الاتحاد السكندري للألعاب الرياضية
 * ran off the left edge of its card and was cut mid-word at the screen boundary. A weighted row measures a cell at no
 * width and again at its share, so a name that needs more than its share drew past the card with nothing to stop it.
 * The renderer now hands each side the width it actually has; this asserts the result on the view, not on the number.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmNameEdgeTest {
    private val tv1559 = Harness.Device("tv1559x720", "w1559dp-h720dp-mdpi-notouch", 1559, 720, 1559)

    private fun cardOf(v: View): View? {
        var p: View? = v.parent as? View
        while (p != null && !(p.tag as? String).orEmpty().startsWith("card:")) p = p.parent as? View
        return p
    }

    @Test fun everyClubNameIsDrawnInsideItsOwnCard() {
        for (d in listOf(Harness.tv2560, Harness.tv, Harness.tv640, tv1559)) for (l in AmLayout.values()) {
            val s = Harness.screen(d, l)
            var names = 0
            Harness.walk(s) { v ->
                val tag = (v.tag as? String).orEmpty()
                if (!tag.startsWith("name:") || v !is TextView || v.visibility != View.VISIBLE) return@walk
                names++
                val card = cardOf(v) ?: throw AssertionError("${d.name}/${l.name}: a name is drawn outside any card: ${v.text}")
                val n = Harness.absRect(v, s)
                val c = Harness.absRect(card, s)
                assertTrue("${d.name}/${l.name}: name starts left of its card: ${v.text} name=${n.left}..${n.right} card=${c.left}..${c.right}",
                    n.left >= c.left - 1)
                assertTrue("${d.name}/${l.name}: name runs past the right of its card: ${v.text} name=${n.left}..${n.right} card=${c.left}..${c.right}",
                    n.right <= c.right + 1)
                assertTrue("${d.name}/${l.name}: name needs more than two lines: ${v.text}", v.lineCount <= 2)
                assertTrue("${d.name}/${l.name}: name carries an ellipsis: ${v.text}", !v.text.contains("\u2026"))
            }
            assertTrue("${d.name}/${l.name}: no club name was drawn", names > 0)
        }
    }

    /** The longest away name in the fixture, on the widest list, is drawn whole and inside the card. */
    @Test fun theLongestAwayNameIsDrawnWholeOnTheWideList() {
        val d = Harness.tv2560
        val s = Harness.screen(d, AmLayout.LIST)
        val card = Harness.byTag<View>(s, "card:m5") ?: throw AssertionError("card m5 is not in the tree")
        val away = Harness.byTag<TextView>(card, "name:away") ?: throw AssertionError("card m5 has no away name")
        assertEquals("الاتحاد السكندري للألعاب الرياضية", away.text.toString())
        assertEquals("the away name needs a second line at 2560 wide", 1, away.lineCount)
        val floorPx = 16f * s.resources.displayMetrics.density
        assertTrue("the name was set below the kit floor: ${away.textSize}px against ${floorPx}px", away.textSize >= floorPx - 0.5f)
        val n = Harness.absRect(away, s)
        val c = Harness.absRect(card, s)
        assertTrue("the away name is not inside its card: ${n.left}..${n.right} against ${c.left}..${c.right}", n.left >= c.left - 1 && n.right <= c.right + 1)
    }
}
