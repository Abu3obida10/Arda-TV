package com.uobidah.madridtv.screensettings

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import com.uobidah.madridtv.screensettings.pages.FavouriteTeamsPage
import com.uobidah.madridtv.screensettings.pages.Fixture
import com.uobidah.madridtv.screensettings.pages.FixtureState
import com.uobidah.madridtv.screensettings.pages.Photos
import com.uobidah.madridtv.screensettings.pages.Scorer
import com.uobidah.madridtv.screensettings.pages.TeamPage
import com.uobidah.madridtv.screensettings.pages.TeamRef
import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A section row raises its page over the settings instead of taking him to a new screen, and BACK walks up exactly one
 * level per press: the panel, then the content to the rail, then out. Every press here is a real key or a real click.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class PanelDepthTest {

    private val outDir = File(System.getProperty("settings.render.dir") ?: "build/renders").apply { mkdirs() }
    private val now = 1_767_000_000_000L

    private class Built(val view: SettingsView, val opened: MutableList<Destination>, val left: MutableList<LeaveTo>, val activity: Activity)

    private fun build(wPx: Int, hPx: Int, section: SectionId = SectionId.values().first(), openable: Set<Destination> = Destination.values().toSet()): Built {
        val ctl = Robolectric.buildActivity(Activity::class.java).setup()
        ctl.visible()
        val act = ctl.get()
        val opened = ArrayList<Destination>()
        val left = ArrayList<LeaveTo>()
        val v = SettingsView(act, Settings(MemoryStore()), { opened.add(it) }, { left.add(it) }, section, openable)
        act.setContentView(v)
        layout(v, wPx, hPx)
        return Built(v, opened, left, act)
    }

    private fun layout(v: View, w: Int, h: Int) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
    }

    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
    private fun press(v: View, code: Int) {
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    /** The first row on the board that opens a page, on whichever section carries one. */
    private fun openRow(b: Built): View {
        SectionId.values().forEach { id ->
            b.view.openSection(id)
            idle()
            layout(b.view, b.view.width, b.view.height)
            all(b.view).firstOrNull { it.tag is Destination }?.let { return it }
        }
        throw AssertionError("no destination row on the board")
    }

    private fun page(act: Activity, label: String, onBack: () -> Unit): FrameLayout {
        val p = FrameLayout(act)
        val back = Button(act).apply { text = label; isFocusable = true; isClickable = true; setOnClickListener { onBack() } }
        p.addView(back, FrameLayout.LayoutParams(320, 96))
        return p
    }

    @Test
    fun theRowAsksTheHostForItsPageAndTheHostRaisesItOverTheSettings() {
        val b = build(1280, 720)
        val row = openRow(b)
        val dest = row.tag as Destination
        row.performClick()
        assertEquals("the row still asks the host for the page it cannot build itself", listOf(dest), b.opened)
        assertFalse("nothing is open before the host hands the page over", b.view.panelOpen)

        val p = page(b.activity, "back", { b.view.closePanel() })
        b.view.openPanel(p, row)
        idle()
        assertTrue(b.view.panelOpen)
        assertTrue("the page is drawn inside the settings screen, not added to the window by the host", all(b.view).contains(p))
        val rail = all(b.view).first { it.contentDescription == SectionId.values().first().titleAr }
        assertTrue("the settings stay drawn under the panel", rail.isShown)
        assertTrue("the panel is the top layer", all(b.view.getChildAt(b.view.childCount - 1)).contains(p))
    }

    /** It opens out of the row he pressed: the pivot is that row's centre, and it grows from there. */
    @Test
    fun thePanelGrowsFromTheRowHePressed() {
        val b = build(1280, 720)
        val row = openRow(b)
        val p = page(b.activity, "back", { b.view.closePanel() })
        b.view.openPanel(p, row)
        val box = p.parent as View
        val m = box.layoutParams as android.widget.FrameLayout.LayoutParams
        var x = 0f
        var y = 0f
        var c: View? = row
        while (c != null && c !== b.view) { x += c.left; y += c.top; c = c.parent as? View }
        assertEquals("the pivot is on the row he pressed, across", x + row.width / 2f - m.leftMargin, box.pivotX, 1f)
        assertEquals("and down", y + row.height / 2f - m.topMargin, box.pivotY, 1f)
        assertTrue("the panel starts smaller than its place", box.scaleX < 1f && box.scaleY < 1f)
        assertEquals("and does not travel in from the edge", 0f, box.translationX, 0.01f)
        assertTrue("dim, so the growth reads as it arrives", box.alpha < 1f)
        settle()
        assertEquals("it settles at its own size", 1f, box.scaleX, 0.01f)
        assertEquals("and fully lit", 1f, box.alpha, 0.01f)
    }

    @Test
    fun theRemoteBackKeyClosesThePanelAndLeavesTheSettingsShowing() {
        val b = build(1280, 720)
        val row = openRow(b)
        val p = page(b.activity, "back", { b.view.closePanel() })
        b.view.openPanel(p, row)
        idle()
        press(b.view, KeyEvent.KEYCODE_BACK)
        assertFalse("one press of the remote's back key closes the panel", b.view.panelOpen)
        assertTrue("and does not leave the settings in the same press", b.left.isEmpty())
        settle()
        assertFalse("the page is gone from the screen", all(b.view).contains(p))
    }

    @Test
    fun thePanelsOwnControlClosesIt() {
        val b = build(1280, 720)
        val row = openRow(b)
        val p = page(b.activity, "رجوع", { b.view.closePanel() })
        b.view.openPanel(p, row)
        idle()
        all(p).first { it is Button }.performClick()
        assertFalse("the on-screen control closes the panel", b.view.panelOpen)
        assertTrue("and stays inside the settings", b.left.isEmpty())
    }

    /**
     * One press, one level: the panel is a level of its own above whatever the screen was showing, and it is the only
     * level a single press takes. What back does below the panel is the screen's own walk (content to rail, then out),
     * which SettingsNav already owns.
     */
    @Test
    fun onePressIsOneLevel() {
        val b = build(1280, 720)
        val row = openRow(b)
        val p = page(b.activity, "back", { b.view.closePanel() })
        b.view.openPanel(p, row)
        idle()

        assertTrue(b.view.handleBack())
        assertFalse("the first press takes the panel down and nothing else", b.view.panelOpen)
        assertTrue("and leaves the settings alone", b.left.isEmpty())

        var presses = 0
        while (b.left.isEmpty() && presses < 4) {
            val zone = b.view.zone
            assertTrue(b.view.handleBack())
            presses++
            if (zone == Zone.RAIL) assertEquals("the rail press is the one that leaves", 1, b.left.size)
            else assertTrue("a press in the content stops at the rail, it does not leave", b.left.isEmpty())
        }
        assertEquals("the settings left exactly once", 1, b.left.size)
        assertTrue("the panel cost one press of its own, and the screen's walk the rest", presses in 1..2)
    }

    @Test
    fun dpadCannotReachTheSettingsUnderThePanel() {
        val b = build(1280, 720)
        val row = openRow(b)
        val settingsColumn = b.view.getChildAt(1) as ViewGroup
        val p = page(b.activity, "back", { b.view.closePanel() })
        b.view.openPanel(p, row)
        idle()
        assertEquals("the settings are out of the D-pad's reach while the panel is up", ViewGroup.FOCUS_BLOCK_DESCENDANTS, settingsColumn.descendantFocusability)
        b.view.closePanel()
        settle()
        assertEquals("and back in reach when it closes", ViewGroup.FOCUS_BEFORE_DESCENDANTS, settingsColumn.descendantFocusability)
    }

    @Test
    fun thePanelHoldsTheFocusAndTheRowIsStillThereAfterwards() {
        val b = build(1280, 720)
        val row = openRow(b)
        val p = page(b.activity, "رجوع", { b.view.closePanel() })
        b.view.openPanel(p, row)
        idle()
        assertTrue("the panel has a focus target to take", all(p).any { it.isFocusable && it.visibility == View.VISIBLE })
        b.view.closePanel()
        settle()
        assertTrue("the row he pressed is still on the screen to take focus back", all(b.view).contains(row) && row.isFocusable)
    }

    @Test
    fun aSecondPageReplacesTheFirst() {
        val b = build(1280, 720)
        val row = openRow(b)
        val first = page(b.activity, "one", {})
        val second = page(b.activity, "two", {})
        b.view.openPanel(first, row)
        idle()
        b.view.openPanel(second, row)
        idle()
        assertFalse("the page underneath is gone", all(b.view).contains(first))
        assertTrue(b.view.panelOpen)
        assertEquals("one panel at a time", 1, (second.parent as ViewGroup).childCount)
    }

    /** A theme change rebuilds the screen; a panel he is reading has to survive it. */
    @Test
    fun aRebuildKeepsThePanelHeIsReading() {
        val b = build(1280, 720)
        val row = openRow(b)
        val p = page(b.activity, "back", { b.view.closePanel() })
        b.view.openPanel(p, row)
        idle()
        b.view.openSection(SectionId.values().last())
        idle()
        assertTrue("the panel is still up", b.view.panelOpen)
        assertTrue("and still the page he opened", all(b.view).contains(p))
    }


    /**
     * The prayer sounds picker is a module of its own, built by the host and handed to this screen as a panel. The row
     * that opens it lives in the prayer section, and it only exists when the host says it can back it.
     */
    @Test
    fun thePrayerSoundsRowOpensThePickerOverTheSettings() {
        val b = build(1280, 720, SectionId.PRAYER)
        idle()
        layout(b.view, 1280, 720)
        val row = all(b.view).firstOrNull { it.tag == Destination.PRAYER_SOUNDS }
        assertNotNull("the prayer section offers the sounds picker", row)
        row!!.performClick()
        assertEquals("the row asks the host for the picker it cannot build itself", listOf(Destination.PRAYER_SOUNDS), b.opened)

        val picker = page(b.activity, "رجوع", { b.view.closePanel() })
        b.view.openPanel(picker, row)
        idle()
        assertTrue("the picker comes up over the settings", b.view.panelOpen)
        press(b.view, KeyEvent.KEYCODE_BACK)
        assertFalse("one back press takes it down", b.view.panelOpen)
        assertTrue("and leaves the settings where it was", b.left.isEmpty())

        // Without the host offering it, no row is drawn: a row that leads nowhere is worse than a missing row.
        val noHost = build(1280, 720, SectionId.PRAYER, openable = setOf(Destination.FAVOURITE_TEAMS))
        idle()
        layout(noHost.view, 1280, 720)
        assertTrue("a picker the host cannot back draws no row", all(noHost.view).none { it.tag == Destination.PRAYER_SOUNDS })
    }

    // ---- renders: the panel over the settings, at his two stage sizes ----

    private val photos = object : Photos {
        override fun team(id: String): Bitmap? = null
        override fun player(id: String): Bitmap? = null
    }

    private fun f(id: String, opp: String, state: FixtureState, h: Int?, a: Int?, min: Int?) =
        Fixture(id, opp, opp, "الدوري", now, true, state, h, a, min, listOf(Scorer("p$id", "لاعب", 12, true)), null)

    private val teams = listOf(
        TeamPage(TeamRef("a", "الأهلي"), f("f1", "الزمالك", FixtureState.FINISHED, 2, 1, null), f("f2", "بيراميدز", FixtureState.LIVE, 1, 1, 63), f("f3", "المصري", FixtureState.UPCOMING, null, null, null)),
        TeamPage(TeamRef("b", "ريال مدريد"), f("f4", "برشلونة", FixtureState.FINISHED, 3, 2, null), null, f("f5", "أتلتيكو", FixtureState.UPCOMING, null, null, null))
    )

    private fun renderWithPanel(w: Int, h: Int, tag: String) {
        val b = build(w, h)
        val row = openRow(b)
        val p = FavouriteTeamsPage(b.activity, teams, photos, {}, null, { b.view.closePanel() })
        b.view.openPanel(p, row)
        settle()
        layout(b.view, w, h)
        settle()
        val problems = ArrayList<String>()
        val scaled = b.view.resources.displayMetrics.scaledDensity
        all(p).forEach { view ->
            if (view is TextView && view.width > 0 && view.visibility == View.VISIBLE) {
                val lay = view.layout ?: return@forEach
                for (i in 0 until lay.lineCount) if (lay.getEllipsisCount(i) > 0) problems.add("ellipsis: '${view.text}'")
                if (view.height < lay.height + view.compoundPaddingTop + view.compoundPaddingBottom) problems.add("clipped vertically: '${view.text}'")
                val ink = Rect()
                view.paint.getTextBounds(view.text.toString(), 0, view.text.length, ink)
                // 2px, because getTextBounds rounds to whole pixels and this runs at 1.5x density as well as 1x.
                if (ink.left + view.compoundPaddingLeft < -2 || ink.right + view.compoundPaddingLeft > view.width + 2) problems.add("ink past the box: '${view.text}'")
            }
            val parent = view.parent as? ViewGroup
            if (parent != null && parent.width > 0 && (view.left < 0 || view.right > parent.width)) problems.add("out of its parent: ${view.javaClass.simpleName}")
        }
        assertEquals(problems.joinToString("\n"), 0, problems.size)
        val bmp = Bitmap.createBitmap(b.view.width, b.view.height, Bitmap.Config.ARGB_8888)
        b.view.draw(Canvas(bmp))
        File(outDir, "panel-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(outDir, "panel-$tag.png").length() > 2000)
    }



    /**
     * The dim leads. The breadcrumb behind the panel and the panel's own title land in the same part of the screen, so if
     * both were readable at the same moment the frame would be two screens on top of each other. The scrim is at full
     * value before the panel is legible, and the panel does not start to grow until it is.
     */
    @Test
    fun theDimLeadsThePanel() {
        val b = build(1280, 720)
        val row = openRow(b)
        val p = page(b.activity, "back", { b.view.closePanel() })
        val layer = b.view.getChildAt(b.view.childCount - 1) as ViewGroup
        val scrim = layer.getChildAt(0)
        b.view.openPanel(p, row)
        val box = p.parent as View

        // Geometry alone does not save this: the panel's box covers the breadcrumb's line.
        val breadcrumb = all(b.view).first { it is TextView && (it.text?.contains("\u2014") == true) }
        var bx = 0f
        var by = 0f
        var c: View? = breadcrumb
        while (c != null && c !== b.view) { bx += c.left; by += c.top; c = c.parent as? View }
        val m = box.layoutParams as android.widget.FrameLayout.LayoutParams
        assertTrue(
            "the panel does not cover the breadcrumb, so this test proves nothing: panel ${m.leftMargin}..${b.view.width - m.rightMargin} against breadcrumb $bx..${bx + breadcrumb.width}",
            bx < b.view.width - m.rightMargin && bx + breadcrumb.width > m.leftMargin && by < b.view.height - m.bottomMargin
        )

        assertEquals("nothing is dimmed before the press is answered", 0f, scrim.alpha, 0.001f)
        assertEquals("and the panel is barely there", 0.12f, box.alpha, 0.001f)
        var t = 0L
        var dimDone = -1L
        while (t <= 180L) {
            if (scrim.alpha > 0.99f && dimDone < 0) dimDone = t
            assertTrue(
                "at ${t}ms the background is at ${scrim.alpha} while the panel is at ${box.alpha}: two screens readable at once",
                !(scrim.alpha < 0.5f && box.alpha > 0.5f)
            )
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(15))
            t += 15
        }
        assertTrue("the scrim reached full value at ${dimDone}ms, inside the first third of the 160ms transition", dimDone in 0L..60L)
        assertEquals("the panel ends at its own size", 1f, box.scaleX, 0.01f)
        assertEquals("and fully lit", 1f, box.alpha, 0.01f)
        assertEquals("with the scrim still up", 1f, scrim.alpha, 0.001f)
    }

    /**
     * The frame the growth starts from, so the origin is visible: the panel at its start size, anchored on the row he
     * pressed. Drawn before the animation clock is allowed to run, because a Robolectric idle takes the animation to its
     * end and would hand back the settled frame instead.
     */
    @Test
    @Config(qualifiers = "w1559dp-h720dp-mdpi-notouch")
    fun panelFirstFrameFromTheRow() {
        val b = build(1559, 720)
        val row = openRow(b)
        val p = FavouriteTeamsPage(b.activity, teams, photos, {}, null, { b.view.closePanel() })
        b.view.openPanel(p, row)
        layout(b.view, 1559, 720) // lay the panel out, but do not idle: no animation frame has run yet
        val box = p.parent as View
        assertEquals("the panel is at its start size, not its own", 0.90f, box.scaleX, 0.001f)
        assertEquals("and barely lit, so the dim has the first word", 0.12f, box.alpha, 0.001f)
        val bmp = Bitmap.createBitmap(1559, 720, Bitmap.Config.ARGB_8888)
        b.view.draw(Canvas(bmp))
        File(outDir, "panel-first-frame-tv1559x720.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(outDir, "panel-first-frame-tv1559x720.png").length() > 2000)

    }

    @Test
    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch")
    fun panelAt1280x720() = renderWithPanel(1280, 720, "tv1280x720")

    @Test
    @Config(qualifiers = "w1559dp-h720dp-mdpi-notouch")
    fun panelAt1559x720() = renderWithPanel(1559, 720, "tv1559x720")

    /** His television window at device pixels: 2560x1183, which lays out at 1558.5x720 units. */
    @Test
    @Config(qualifiers = "w1280dp-h591dp-hdpi-notouch")
    fun panelAt2560x1183() = renderWithPanel(2560, 1183, "tv2560x1183")
}
