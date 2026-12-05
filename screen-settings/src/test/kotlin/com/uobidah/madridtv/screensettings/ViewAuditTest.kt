package com.uobidah.madridtv.screensettings

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ViewAuditTest {
    private val outDir = File(System.getProperty("settings.render.dir") ?: "build/renders").apply { mkdirs() }
    private val inkLog = ArrayList<String>()

    private fun build(wPx: Int, hPx: Int, section: SectionId, settings: Settings = Settings(MemoryStore()), left: MutableList<LeaveTo> = ArrayList()): Pair<SettingsView, Settings> {
        val ctl = Robolectric.buildActivity(Activity::class.java).setup()
        ctl.visible() // a real attached window, so requestFocus() lands and the focused row can be audited and rendered
        val act = ctl.get()
        val v = SettingsView(act, settings, {}, { left.add(it) }, section)
        act.setContentView(v)
        layout(v, wPx, hPx)
        return v to settings
    }

    private fun layout(v: View, wPx: Int, hPx: Int) {
        v.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, wPx, hPx)
    }

    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)

    private fun inkBounds(t: TextView): IntArray? {
        val m = 40
        val bmp = Bitmap.createBitmap(t.width + 2 * m, t.height + 2 * m, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        t.paint.color = t.currentTextColor
        cv.translate((m + t.compoundPaddingLeft).toFloat(), (m + t.extendedPaddingTop).toFloat())
        t.layout.draw(cv)
        var l = Int.MAX_VALUE; var r = -1; var top = Int.MAX_VALUE; var bot = -1
        val px = IntArray(bmp.width)
        for (y in 0 until bmp.height) {
            bmp.getPixels(px, 0, bmp.width, 0, y, bmp.width, 1)
            for (x in px.indices) if ((px[x] ushr 24) > 24) { if (x < l) l = x; if (x > r) r = x; if (y < top) top = y; if (y > bot) bot = y }
        }
        return if (r < 0) null else intArrayOf(l - m, r - m, top - m, bot - m)
    }

    /**
     * For every text: no ellipsis, size at least 16sp, every laid-out line measures no wider than the content area, glyph ink stays inside the
     * view box (a TextView clips there), no child outside its parent, focus targets 48dp or more. SDK 34 makes layout, measureText and ink agree.
     */
    private fun audit(root: View, wPx: Int, label: String) {
        val problems = ArrayList<String>()
        val scaled = root.resources.displayMetrics.scaledDensity
        all(root).forEach { view ->
            if (view is TextView && view.width > 0 && view.visibility == View.VISIBLE) {
                val lay = view.layout ?: run { problems.add("$label no layout: '${view.text}'"); return@forEach }
                for (i in 0 until lay.lineCount) {
                    if (lay.getEllipsisCount(i) > 0) problems.add("$label ellipsis: '${view.text}'")
                    val w = view.paint.measureText(view.text.toString(), lay.getLineStart(i), lay.getLineEnd(i)).toFloat()
                    val avail = view.width - view.compoundPaddingLeft - view.compoundPaddingRight
                    if (w > avail + 1f) problems.add("$label line wider than content: '${view.text}' $w > $avail")
                }
                if (view.textSize / scaled < 15.99f) problems.add("$label text under 16sp: '${view.text}' ${view.textSize / scaled}")
                if (view.height < lay.height + view.compoundPaddingTop + view.compoundPaddingBottom) problems.add("$label text clipped vertically: '${view.text}'")
                val b = inkBounds(view)
                if (b == null) problems.add("$label no ink: '${view.text}'")
                else {
                    val cl = view.compoundPaddingLeft; val cr = view.width - view.compoundPaddingRight
                    inkLog.add("$label ink ${b[0]}..${b[1]} content $cl..${cr - 1} '${view.text}'")
                    // The box is the limit, not the padding: a TextView clips at its bounds, and a face's ink can overhang its
                    // own advance (a synthesised bold does, by a few pixels), so the padding a view carries is room it may use.
                    // The advance itself still has to fit the content area, which the line check above enforces. 1px tolerance, as
                    // before: a glyph can overshoot its advance by a sub-pixel and land on the box edge, where nothing visible is lost.
                    if (b[0] < -1 || b[1] > view.width) problems.add("$label ink outside box horizontally: '${view.text}' ${b[0]}..${b[1]} vs 0..${view.width - 1}")
                    if (b[2] < 0 || b[3] > view.height - 1) problems.add("$label ink outside box vertically: '${view.text}' ${b[2]}..${b[3]} vs 0..${view.height - 1}")
                }
            }
            val p = view.parent as? ViewGroup
            if (p != null && view !== root && p !is ScrollView && p.width > 0 && (view.left < 0 || view.right > p.width)) problems.add("$label child out of parent horizontally: ${view.javaClass.simpleName} ${view.left}..${view.right} in ${p.width}")
        }
        all(root).filter { it.isFocusable && it.isClickable }.filter { it.height < 48 * root.resources.displayMetrics.density - 1 }.forEach { problems.add("$label focus target under 48dp: ${it.contentDescription}") }
        File(outDir, ("ink-$label.txt").replace(' ', '_')).writeText(inkLog.joinToString("\n")); inkLog.clear()
        assertEquals(problems.joinToString("\n"), 0, problems.size)
    }

    private fun render(v: View, name: String) {
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(outDir, "$name.png").length() > 2000)
    }

    /** Heights of the real tree, so row and rail metrics can be tuned against numbers instead of guesses. */
    private fun idle() = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun dumpTree(v: View, name: String) {
        val sb = StringBuilder()
        fun walk(x: View, d: Int) {
            if (d > 7) return
            sb.append("  ".repeat(d)).append(x.javaClass.simpleName).append(" h=").append(x.height).append(" w=").append(x.width)
            if (x is TextView) sb.append(" t='").append(x.text).append('\'')
            if (x.isFocused) sb.append(" FOCUSED")
            sb.append('\n')
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i), d + 1)
        }
        walk(v, 0)
        File(outDir, "tree-$name.txt").writeText(sb.toString())
    }

    private fun sweep(w: Int, h: Int, tag: String) {
        SectionId.values().forEach { s ->
            val (v, _) = build(w, h, s)
            idle()
            layout(v, w, h) // idle() can re-lay-out against the window; keep the audit on the exact stage size
            audit(v, w, "$tag ${s.name.lowercase()}"); render(v, "$tag-${s.name.lowercase()}")
            if (s == SectionId.LOOK) {
                // The focused row's look. Robolectric cannot grant window focus, so the focus change is applied through the same
                // listener and the same state list the D-pad drives: setViewFocus fires the row's listener, the state list paints gold.
                val row = all(v).first { it.tag is ChoiceKey }
                org.robolectric.shadow.api.Shadow.extract<org.robolectric.shadows.ShadowView>(row).setViewFocus(true)
                (row.background as? android.graphics.drawable.StateListDrawable)?.state = intArrayOf(android.R.attr.state_focused)
                layout(v, w, h)
                dumpTree(v, "$tag-look-focused")
                audit(v, w, "$tag look focused"); render(v, "$tag-look-focused")
            }
        }
        // Largest font on the busiest section must still not clip.
        val st = Settings(MemoryStore()); st.setChoice(ChoiceKey.FONT_SIZE, ChoiceKey.FONT_SIZE.values.first { it.id == "large" })
        val (v, _) = build(w, h, SectionId.ISLAND, st)
        audit(v, w, "$tag island large font"); render(v, "$tag-island-large")
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun tv1280x720() = sweep(1280, 720, "tv1280")
    @Config(qualifiers = "w1280dp-h720dp-hdpi-notouch") @Test fun tv1920x1080() = sweep(1920, 1080, "tv1920")
    // Phone portrait is not covered: the rail plus content layout does not fit 360dp. See the report.

    /** Every bundled face, on the busiest section at 720: a font with wider metrics must not clip a single label. */
    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun everyFaceRendersWithoutClipping() {
        FontFaces.ALL.forEach { face ->
            val st = Settings(MemoryStore())
            st.setChoice(ChoiceKey.FONT_FAMILY, ChoiceKey.FONT_FAMILY.values.first { it.id == face.id })
            val act = Robolectric.buildActivity(Activity::class.java).setup().get()
            val v = SettingsView(act, st, {}, {}, SectionId.LOOK)
            act.setContentView(v)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            layout(v, 1280, 720)
            audit(v, 1280, "tv1280 face ${face.id}")
            if (face.id != "kufi" && face.id != "amiri") render(v, "tv1280-face-${face.id}")
        }
    }

    /**
     * A row the host cannot back with data must not be drawn at all: the page it opens would be empty, and a focus stop
     * that leads nowhere is worse than a missing row. The default view still draws every destination.
     */
    @Config(qualifiers = "w1280dp-h720dp-mdpi") @Test fun omittedDestinationIsNotDrawnAndIsNotAFocusStop() {
        val ctl = Robolectric.buildActivity(Activity::class.java).setup(); ctl.visible()
        val act = ctl.get()
        val allDest = Destination.values().toSet()
        val v = SettingsView(act, Settings(MemoryStore()), {}, {}, SectionId.MATCHES, allDest - Destination.SCORE_SOURCES)
        act.setContentView(v); layout(v, 1280, 720)
        assertEquals("the other rows on this section stay", setOf(Destination.FAVOURITE_TEAMS), all(v).mapNotNull { it.tag as? Destination }.toSet())
        assertTrue("an omitted destination still has a view", all(v).none { it.tag == Destination.SCORE_SOURCES })
        assertTrue("an omitted destination is still a focus stop", all(v).none { it.isFocusable && it.tag == Destination.SCORE_SOURCES })
        val full = SettingsView(act, Settings(MemoryStore()), {}, {}, SectionId.MATCHES)
        act.setContentView(full); layout(full, 1280, 720)
        assertEquals("the default draws every destination", setOf(Destination.FAVOURITE_TEAMS, Destination.SCORE_SOURCES), all(full).mapNotNull { it.tag as? Destination }.toSet())
    }

    /** Preview of the same screen with the Amiri face chosen: the font row is the only difference. */
    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun lookWithAmiriFace() {
        val st = Settings(MemoryStore())
        st.setChoice(ChoiceKey.FONT_FAMILY, ChoiceKey.FONT_FAMILY.values.first { it.id == "amiri" })
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        val v = SettingsView(act, st, {}, {}, SectionId.LOOK)
        act.setContentView(v)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        layout(v, 1280, 720)
        audit(v, 1280, "tv1280 look amiri"); render(v, "tv1280-look-amiri")
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi") @Test fun layoutWidthMatchesDrawnInkInThisHarness() {
        val p = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = 22f; color = -1 }
        val str = "عند دخول وقت الصلاة"
        val sl = android.text.StaticLayout.Builder.obtain(str, 0, str.length, p, 1000).build()
        assertTrue("layout ${sl.getLineWidth(0)} vs measureText ${p.measureText(str)}", Math.abs(sl.getLineWidth(0) - p.measureText(str)) <= 2f)
    }

    private fun row(v: View, tag: Any): View = all(v).first { it.tag == tag }

    @Config(qualifiers = "w1280dp-h720dp-mdpi") @Test fun clickingASwitchRowFlipsTheStoredValueAndWord() {
        val (v, s) = build(1280, 720, SectionId.ISLAND)
        val r = row(v, SettingKey.ISLAND_ON_GOAL)
        assertTrue(s[SettingKey.ISLAND_ON_GOAL]); r.performClick()
        assertTrue(!s[SettingKey.ISLAND_ON_GOAL])
        assertTrue(all(r).filterIsInstance<TextView>().any { it.text == "متوقف" })
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi") @Test fun choiceRowCyclesAndFontSizeChangesTextSizeAtOnce() {
        val (v, s) = build(1280, 720, SectionId.LOOK)
        val title = all(v).filterIsInstance<TextView>().first { it.text == ChoiceKey.FONT_SIZE.labelAr }
        val before = title.textSize
        row(v, ChoiceKey.FONT_SIZE).performClick() // medium to large
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("large", s.choice(ChoiceKey.FONT_SIZE).id)
        layout(v, 1280, 720)
        val after = all(v).filterIsInstance<TextView>().first { it.text == ChoiceKey.FONT_SIZE.labelAr }.textSize
        assertTrue("label grew $before to $after", after > before * 1.1f)
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi") @Test fun colourSchemeChangesTheLiveScreen() {
        val (v, s) = build(1280, 720, SectionId.LOOK)
        val before = all(v).filterIsInstance<TextView>().first { it.text == "الإعدادات" }.currentTextColor
        s.setChoice(ChoiceKey.COLOR_SCHEME, ChoiceKey.COLOR_SCHEME.values.first { it.id == "teal_mint" })
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        layout(v, 1280, 720)
        val after = all(v).filterIsInstance<TextView>().first { it.text == "الإعدادات" }.currentTextColor
        assertTrue("title colour should change ($before -> $after)", before != after)
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi") @Test fun railChoosesTheSectionAndBackWalksContentRailThenLeaves() {
        val left = ArrayList<LeaveTo>()
        val (v, s) = build(1280, 720, SectionId.LOOK, left = left)
        val rail = all(v).first { it.contentDescription == SectionId.HOME.titleAr && it.isFocusable }
        rail.performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(SectionId.HOME, v.currentSection); assertEquals(Zone.CONTENT, v.zone)
        v.handleBack(); assertEquals(Zone.RAIL, v.zone)
        s[SettingKey.BACK_TO_PREVIOUS_TAB] = false
        v.handleBack(); assertEquals(listOf(LeaveTo.HOME), left)
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi") @Test fun everyRowAndRailItemIsReachableAndDpadLinksRailAndContent() {
        val (v, _) = build(1280, 720, SectionId.ISLAND)
        val rows = all(v).filter { it.tag is SettingKey || it.tag is ChoiceKey || it.tag is Destination }
        assertEquals(Board.section(SectionId.ISLAND).rows.size, rows.size)
        rows.forEach { assertTrue(it.isFocusable); assertNotNull(it.nextFocusRightId); assertTrue(it.nextFocusRightId != View.NO_ID) }
        val rail = all(v).filter { it.isFocusable && SectionId.values().any { s -> s.titleAr == it.contentDescription } }
        assertEquals(SectionId.values().size, rail.size)
        rail.forEach { assertEquals(rows.first().id, it.nextFocusLeftId) }
    }

    @Suppress("unused") private val keyEnter = KeyEvent.KEYCODE_DPAD_CENTER
}
