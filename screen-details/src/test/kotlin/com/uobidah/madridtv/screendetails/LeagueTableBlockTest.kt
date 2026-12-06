package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Type
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The league table at the four windows he watches on. Two things are asserted here and neither can be eyeballed:
 *
 * - no club name is clipped or wrapped at any of the four, measured against the longest Arabic club name the published
 *   file actually carries rather than a short one;
 * - the table does not shrink to fit. A twenty-row table in a 540-pixel window has less room than it needs, and the
 *   answer is that the page scrolls, not that the type gets smaller. The value type and the row height are asserted to
 *   be identical at all four windows, which is what "it did not shrink" means in numbers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LeagueTableBlockTest {

    private val root = JSONObject(File("../fixtures/match_table_sample.json").readText())

    /** The four windows, each with the density its size implies: 260dpi on the 1558-unit surface, tvdpi on the 960. */
    private data class Win(val w: Int, val h: Int, val qualifiers: String, val density: Float)

    // The density each window's qualifier produces, stated here rather than read back off the resources: Robolectric
    // hands a view the metrics it was created under, and comparing pixels across two densities without the divisor
    // that made them would call the same type smaller on the small window.
    private val windows = listOf(
        Win(2560, 1183, "ar-w1575dp-h728dp-land-260dpi", 1.625f),
        Win(1920, 1080, "ar-w1181dp-h664dp-land-260dpi", 1.625f),
        Win(1280, 720, "ar-w788dp-h443dp-land-260dpi", 1.625f),
        Win(960, 540, "ar-w960dp-h540dp-tvdpi", 1.33125f)
    )

    private fun textInOrNull(v: View): TextView? = when (v) {
        is TextView -> v
        is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { textInOrNull(v.getChildAt(it)) }
        else -> null
    }

    private fun textIn(v: View): TextView = textInOrNull(v) ?: error("no text in ${v.javaClass.simpleName}")

    private class Shot(val v: View, val names: List<TextView>, val values: List<TextView>, val rows: List<View>)

    /**
     * The loader the block asks for a crest. It answers with a plain square for every published URL, which is the
     * strict case for the clipping assertions: every row pays the crest's width out of the name column.
     */
    private val crests: (String) -> android.graphics.drawable.Drawable = { ColorDrawable(0xFF336699.toInt()) }

    private fun shot(w: Int, h: Int, qualifiers: String, table: LeagueTableUi, withCrests: Boolean = true): Shot {
        RuntimeEnvironment.setQualifiers(qualifiers)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val block = LeagueTableBlock.build(ctx, table, if (withCrests) crests else null)
        block.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        block.layout(0, 0, w, block.measuredHeight)
        val rows = (0 until block.childCount).map { block.getChildAt(it) }
        val names = ArrayList<TextView>()
        val values = ArrayList<TextView>()
        for (r in rows) {
            val l = r as LinearLayout
            // The name cell is the crest plus the name when a crest was drawn, the name alone when none was.
            names += textIn(l.getChildAt(0))
            for (i in 1 until l.childCount) values += l.getChildAt(i) as TextView
        }
        return Shot(block, names.drop(1), values, rows)
    }

    private fun table(): LeagueTableUi {
        // The Championship: it holds the longest club name the file publishes.
        val champId = root.getJSONArray("tables").getJSONObject(1).getJSONArray("rows").getJSONObject(0).getString("ys_team_id")
        return LeagueTableReader.find(root, champId, null) ?: error("no table for $champId")
    }

    @Test
    fun noClubNameIsClippedOrWrappedAtAnyOfTheFourWindows() {
        val t = table()
        for (win in windows) {
            val w = win.w; val h = win.h
            val s = shot(w, h, win.qualifiers, t)
            assertEquals("the block does not draw one row per club at ${w}x$h", t.rows.size, s.names.size)
            for (n in s.names) {
                val layout = n.layout ?: error("a name was never laid out at ${w}x$h")
                assertEquals("'${n.text}' is drawn ${layout.lineCount} lines deep at ${w}x$h", 1, layout.lineCount)
                assertTrue(
                    "'${n.text}' is clipped at ${w}x$h: ${layout.getLineWidth(0)} px of text in ${n.width} px",
                    layout.getLineWidth(0) <= n.width.toFloat() + 1f
                )
            }
            assertTrue(
                "the longest club name is not on the block at ${w}x$h",
                s.names.any { it.text.toString().contains("بريستون نورث إيند") }
            )
        }
    }

    @Test
    fun theTableDoesNotShrinkToFitTheWindow() {
        val t = table()
        val shots = windows.map { win -> shot(win.w, win.h, win.qualifiers, t) }
        // Size is compared in sp and height in dp: the windows have different densities, so pixels are not comparable
        // across them, and a raw pixel comparison would call the same type "smaller" on the tvdpi window.
        val valueSizes = shots.mapIndexed { i, s -> s.values.map { Math.round(it.textSize / windows[i].density) }.distinct() }
        assertEquals("the value type changes with the window: $valueSizes", 1, valueSizes.distinct().size)
        // Row heights are compared within 2dp: a row is a line of text plus padding, and two densities round that to
        // the nearest pixel differently. A row that was compressed to fit would be tens of dp short, not one.
        val base = shots[0].rows.map { Math.round(it.height / windows[0].density) }
        for ((i, s) in shots.withIndex()) {
            val hs = s.rows.map { Math.round(it.height / windows[i].density) }
            assertEquals("the row count changed at ${windows[i].w}x${windows[i].h}", base.size, hs.size)
            for ((want, got) in base.zip(hs)) {
                assertTrue("a row is ${got}dp at ${windows[i].w}x${windows[i].h} and ${want}dp at 2560x1183", Math.abs(want - got) <= 2)
            }
        }
        assertTrue("the block is ${shots.last().v.height} px at 960x540, so it did not grow past the window", shots.last().v.height > 540)
    }

    @Test
    fun everyRowDrawsItsPublishedCrestAndTheNameKeepsTheRestOfTheColumn() {
        val win = windows[1]
        val t = table()
        RuntimeEnvironment.setQualifiers(win.qualifiers)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val block = LeagueTableBlock.build(ctx, t, crests)
        block.measure(
            View.MeasureSpec.makeMeasureSpec(win.w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        block.layout(0, 0, win.w, block.measuredHeight)
        val square = LeagueTableBlock.crestPx(ctx)
        assertTrue("the crest square is ${square}px", square > 0)
        var drawn = 0
        for (i in 1 until block.childCount) {
            val cell = (block.getChildAt(i) as LinearLayout).getChildAt(0)
            val row = t.rows[i - 1]
            if (row.crest == null) {
                assertTrue("row $i drew a crest the file does not publish", (cell as LinearLayout).childCount == 1)
                continue
            }
            assertTrue("row '${row.name}' did not draw its crest", cell is LinearLayout)
            val crest = (cell as LinearLayout).getChildAt(0) as ImageView
            assertTrue("'${row.name}' has a null crest drawable", crest.drawable != null)
            assertEquals("the crest is ${crest.width}x${crest.height} px, not $square square", square, crest.width)
            assertEquals(square, crest.height)
            drawn++
            val name = textIn(cell)
            assertEquals("'${name.text}' wrapped once the crest took its room", 1, name.layout.lineCount)
            assertTrue(
                "'${name.text}' is clipped once the crest took its room: ${name.layout.getLineWidth(0)} px in ${name.width}",
                name.layout.getLineWidth(0) <= name.width.toFloat() + 1f
            )
        }
        assertEquals("every published crest was drawn", t.rows.size, drawn)
    }

    @Test
    fun aMissingCrestGivesItsRoomBackToTheNameInsteadOfAHole() {
        val win = windows[1]
        val t = table()
        RuntimeEnvironment.setQualifiers(win.qualifiers)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val none = LeagueTableBlock.build(ctx, t) { null }
        val with = LeagueTableBlock.build(ctx, t, crests)
        val spec = View.MeasureSpec.makeMeasureSpec(win.w, View.MeasureSpec.EXACTLY)
        none.measure(spec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        with.measure(spec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        none.layout(0, 0, win.w, none.measuredHeight)
        val rowWith = (with.getChildAt(1) as LinearLayout).getChildAt(0) as LinearLayout
        val nameWith = textIn(rowWith)
        val rowNone = (none.getChildAt(1) as LinearLayout).getChildAt(0) as LinearLayout
        assertEquals("a null crest still built a crest cell", 1, rowNone.childCount)
        assertTrue("a null crest still built a crest cell", rowNone.getChildAt(0) is TextView)
        val nameNone = rowNone.getChildAt(0) as TextView
        assertTrue(
            "the name did not take back the crest's room: ${nameNone.width} px with no crest, ${nameWith.width} px with one",
            nameNone.width > nameWith.width
        )
    }

    @Test
    fun everyNameIsDrawnInTheShippingFontAtItsRealSize() {
        // The requirement is not that it fits in a render class, it is that what is drawn is the shipped face at the
        // shipped size: a string that fits because the harness substituted a system font is the defect he reports most.
        val win = windows[1]
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val s = shot(win.w, win.h, win.qualifiers, table())
        val kufi = Kufi.medium(ctx)
        val bold = Kufi.bold(ctx)
        for (n in s.names) {
            assertEquals("the club name '${n.text}' is not drawn in the shipping bold face", bold.toString(), n.typeface.toString())
        }
        for (n in s.values) {
            assertEquals("the value '${n.text}' is not drawn in the shipping face", kufi.toString(), n.typeface.toString())
            val sp = n.textSize / win.density
            assertTrue("'${n.text}' is drawn at $sp sp, which is not a shipped size", Math.abs(sp - Type.LABEL) < 0.5f || Math.abs(sp - Type.CAPTION) < 0.5f)
        }
    }
}
