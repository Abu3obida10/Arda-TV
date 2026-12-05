package com.uobidah.madridtv.screendetails

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * On his TV the stat rows collided at the ends: the label drawn over the value and the percentage on top of the label.
 * A uniform scale shrinks type, it does not make two views share space, so this is the row's own layout.
 *
 * The assertion is geometry, not appearance: in every stat row the two value cells and the middle cell must not overlap,
 * and no label may draw wider than the cell it was given.
 *
 * Non-overlap alone was green while his screen was broken: at dp640 the label cell was squeezed to a sliver, each line
 * held one character, the label still "fit" its cell and only the numbers were readable. So a row now also has to leave
 * its label room to be read: the cell must be at least as wide as the label's longest word at the drawn size, and the
 * label must not need more than two lines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w640dp-h360dp-land-xxhdpi")
class StatsRowDoesNotOverlapTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private fun screen(): DetailsScreen {
        val s = DetailsScreen(ctx)
        s.open(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)))
        s.show(DataResult.Ok(Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("finished")))), statsAsOfMs = 1_795_953_600_000L, nowMs = 1_795_953_600_000L)
        val spec = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        val hspec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        s.measure(spec, hspec); s.layout(0, 0, 1920, 1080)
        s.details.selectTab(1)
        force(s)
        s.measure(spec, hspec); s.layout(0, 0, 1920, 1080)
        return s
    }

    private fun force(v: View) { v.forceLayout(); if (v is ViewGroup) for (i in 0 until v.childCount) force(v.getChildAt(i)) }

    private fun rows(v: View, out: MutableList<LinearLayout> = ArrayList()): List<LinearLayout> {
        if (v is LinearLayout && v.orientation == LinearLayout.HORIZONTAL && v.childCount == 3 &&
            v.getChildAt(0) is TextView && v.getChildAt(1) is LinearLayout && v.getChildAt(2) is TextView
        ) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) rows(v.getChildAt(i), out)
        return out
    }

    @Test
    fun everyStatRowKeepsItsCellsApart() {
        val s = screen()
        val found = rows(s)
        assertTrue("no stat row found: the test is not measuring anything", found.isNotEmpty())
        val problems = ArrayList<String>()
        for (row in found) {
            val home = row.getChildAt(0); val middle = row.getChildAt(1); val away = row.getChildAt(2)
            if (home.right > middle.left) problems.add("the home value runs into the label cell: " + home.right + " > " + middle.left)
            if (middle.right > away.left) problems.add("the label cell runs into the away value: " + middle.right + " > " + away.left)
            val label = (middle as LinearLayout).getChildAt(0) as TextView
            if (label.width > 0 && label.layout != null && label.layout.getLineWidth(0) > label.width + 1) {
                problems.add("the label is drawn wider than its cell: " + label.layout.getLineWidth(0) + " > " + label.width + " (" + label.text + ")")
            }
            // A label crushed to a sliver passes every check above. These two are what his screen needed: a cell wide
            // enough for the longest word at this size, and a label that does not have to wrap more than twice to fit.
            val text = label.text?.toString().orEmpty()
            val longestWord = text.split(' ').maxOfOrNull { label.paint.measureText(it) } ?: 0f
            if (label.width < longestWord) {
                problems.add("the label cell is narrower than its longest word: " + label.width + " < " + longestWord.toInt() + " (" + text + ")")
            }
            if (label.layout != null && label.layout.lineCount > 2) {
                problems.add("the label needs " + label.layout.lineCount + " lines in " + label.width + "px (" + text + ")")
            }
        }
        assertTrue("a stat row overlaps itself: " + problems, problems.isEmpty())
    }
}
