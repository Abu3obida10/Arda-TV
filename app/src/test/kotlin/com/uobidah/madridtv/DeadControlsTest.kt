package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Gate test for "drawn but dead": a control that takes focus or a tap must do something, and no two menu rows may
 * lead to the same place. It runs the real MainActivity on API 30, the API of the JVC TV.
 *
 * Honest limits: it proves a handler exists and that the destination changes. It does not prove the destination is
 * a real screen (see destinationsAreNotPlaceholders) and it does not render anything.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class DeadControlsTest {
    private fun activity() = screen().get()

    /**
     * An activity that is built and then torn down. A built-and-abandoned one is never paused, stopped or destroyed, so
     * its window, its side menu and its all-apps overlay stay set up after the test that made it: the next test in the
     * class inherits a half-open screen whose focusable children no longer answer. That is why
     * everyFocusableControlHasAHandler passed on its own and failed in a whole-class run.
     */
    private fun screen() = Robolectric.buildActivity(MainActivity::class.java).setup()

    private fun shutdown(c: org.robolectric.android.controller.ActivityController<MainActivity>) {
        runCatching { allAppsOf(c.get()).close() }
        runCatching { menuOf(c.get()).close() }
        runCatching { c.pause().stop().destroy() }
    }

    private fun allAppsOf(a: MainActivity): AllAppsOverlay {
        val f = MainActivity::class.java.getDeclaredField("allApps"); f.isAccessible = true
        return f.get(a) as AllAppsOverlay
    }

    private fun all(v: View, out: MutableList<View> = ArrayList()): List<View> {
        out.add(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), out)
        return out
    }

    /** A name a person can act on: the view, the first label inside it, and where it sits. */
    private fun name(v: View): String {
        var d: String? = null
        val q = ArrayDeque<View>()
        q.add(v)
        while (q.isNotEmpty() && d == null) {
            val x = q.removeFirst()
            if (x.contentDescription != null) d = x.contentDescription.toString()
            if (x is ViewGroup) for (i in 0 until x.childCount) q.add(x.getChildAt(i))
        }
        return v.javaClass.simpleName + "[" + (d ?: "no label") + "]@" + v.left + "," + v.top + " " + v.width + "x" + v.height
    }

    /**
     * The all-apps overlay is a third observable state, and it is read as the drawn state: open AND visible. A callback
     * that was merely invoked would pass this test even if the overlay never drew, which is the dead-control bug itself.
     */
    private fun allAppsShown(a: MainActivity): Boolean {
        val f = MainActivity::class.java.getDeclaredField("allApps"); f.isAccessible = true
        val ov = f.get(a) as AllAppsOverlay
        return ov.isOpen && ov.visibility == View.VISIBLE
    }

    private fun menuOf(a: MainActivity): SideMenu {
        val f = MainActivity::class.java.getDeclaredField("menu"); f.isAccessible = true
        return f.get(a) as SideMenu
    }

    @Test fun everyFocusableControlHasAHandler() {
        val a = activity()
        val dead = all(a.window.decorView).filter { it.isFocusable && it.isShown && !it.hasOnClickListeners() }
        assertTrue("focusable views with no click handler: " + dead.size + " " + dead.map { name(it) }, dead.isEmpty())
    }

    @Test fun threeLinesChipOpensTheMenuFromTheRemote() {
        val a = activity()
        val inner = all(a.window.decorView).first { it.contentDescription?.toString() == com.uobidah.madridtv.screenhome.HomeText.MENU }
        // The remote's OK press clicks the focusable view, which is the inner view or the nearest focusable ancestor.
        var v: View? = inner
        while (v != null && !v.isFocusable) v = v.parent as? View
        assertTrue("no focusable view around the chip", v != null)
        v!!.performClick()
        assertTrue("clicking the focusable chip did not open the menu", menuOf(a).isOpen)
    }

    /**
     * Robolectric never grants window focus, so findFocus() is always null here for a reason that has nothing to do with
     * the menu: asserting it would fail on a correct menu and pass on nothing. The property is that open() targets the
     * first real row, so the target is asserted by identity, the same way SideMenuRenderTest does.
     */
    @Test fun openMenuTakesFocusOnAMenuRow() {
        val a = activity()
        val menu = menuOf(a)
        menu.open(a.window.decorView)
        val target = menu.focusTarget
        assertTrue("open() did not target a row inside the menu: " + target, target != null && all(menu).contains(target))
    }

    @Test fun everyMenuRowChangesTheDestinationAndNoTwoShareOne() {
        val seen = LinkedHashMap<String, Dest?>()
        val labels = ArrayList<String>()
        val rowNames = ArrayList<String>()
        run {
            val a0 = activity(); val m0 = menuOf(a0)
            val rows0 = all(m0).filter { it.isFocusable && it.hasOnClickListeners() }
            rows0.forEachIndexed { i, v -> labels.add("row" + i); rowNames.add("row" + i + "=" + name(v)) }
        }
        labels.indices.forEach { i ->
            val a = activity(); val menu = menuOf(a)
            menu.open(a.window.decorView)
            val row = all(menu).filter { it.isFocusable && it.hasOnClickListeners() }[i]
            val before = a.router.current
            row.performClick()
            val after = a.router.current
            seen["row" + i] = if (after != before) after else null
        }
        val stuck = seen.filterValues { it == null }.keys
        assertTrue("menu rows that lead nowhere: " + stuck + " of " + rowNames, stuck.isEmpty())
        val dests = seen.values.filterNotNull()
        assertEquals("two menu rows lead to the same destination: " + seen, dests.size, dests.toSet().size)
    }

    @Test fun destinationsAreNotPlaceholders() {
        val a = activity()
        val f = Router::class.java.getDeclaredField("factories"); f.isAccessible = true
        @Suppress("UNCHECKED_CAST") val reg = f.get(a.router) as Map<Dest, Any>
        val missing = Dest.values().filter { it !in reg.keys }
        assertTrue("destinations still showing a title-only placeholder: " + missing, missing.isEmpty())
    }

    /**
     * Main's stronger half: a handler that is an empty lambda is invisible to hasOnClickListeners(), so a control
     * only counts as live if pressing it changes something observable - the router destination, the menu, or the
     * all-apps overlay. The overlay is observed because opening a list is a real change that neither of the other two
     * shows, and without it a working dock tile read as dead.
     * The All-apps tile and the "+" tile in the dock are the reason this test exists: both have listeners and both do
     * nothing.
     */
    @Test fun everyFocusableControlChangesSomething() {
        val dead = ArrayList<String>()
        val count = all(activity().window.decorView).count { it.isFocusable && it.isShown && it.hasOnClickListeners() }
        for (i in 0 until count) {
            val c = screen()
            val a = c.get()
            try {
                val controls = all(a.window.decorView).filter { it.isFocusable && it.isShown && it.hasOnClickListeners() }
                if (i >= controls.size) break
                val v = controls[i]
                val beforeDest = a.router.current
                val beforeMenu = menuOf(a).isOpen
                val beforeApps = allAppsShown(a)
                val outcome = try { v.performClick(); "ok" } catch (t: Throwable) { "threw " + t.javaClass.simpleName }
                val changed = a.router.current != beforeDest || menuOf(a).isOpen != beforeMenu || allAppsShown(a) != beforeApps
                if (!changed) dead.add("control" + i + "=" + name(v) + " (" + outcome + ")")
            } finally {
                shutdown(c)
            }
        }
        assertTrue("focusable controls whose press changes nothing: " + dead, dead.isEmpty())
    }

    /**
     * The dock is rebuilt whenever the design size changes: HomeScreenView.onMeasure recomputes the design size and
     * build() clears the stage and every list with it, then redraws the tiles. The listeners used to be attached by the
     * host after bind, against the views that first bind drew, so from the first size change onward the fresh tiles were
     * focusable and dead - which is why the handler test went red on some runs and green on others. The listeners now
     * live inside the build that draws each tile, and this is the guard for it: after a size change the all-apps tile is
     * a different view and still answers.
     */
    @Test fun theAllAppsTileStillAnswersAfterASizeChange() {
        val c = screen()
        val a = c.get()
        try {
            val hf = MainActivity::class.java.getDeclaredField("home"); hf.isAccessible = true
            val host = hf.get(a) ?: throw AssertionError("no home")
            val sf = host.javaClass.getDeclaredField("home"); sf.isAccessible = true
            val homeView = sf.get(host) as com.uobidah.madridtv.screenhome.HomeScreenView
            val before = homeView.dockAllAppsView
            assertTrue("the all-apps tile is drawn", before != null)
            assertTrue("and answers on the first layout", before!!.hasOnClickListeners())
            val w = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
            val h = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
            a.window.decorView.measure(w, h)
            a.window.decorView.layout(0, 0, 1920, 1080)
            val after = homeView.dockAllAppsView
            assertTrue("the all-apps tile is drawn again", after != null)
            assertTrue("the rebuild drew a new tile, so this is not the old view passing", before !== after)
            assertTrue("the rebuilt all-apps tile must still answer", after!!.hasOnClickListeners())
        } finally {
            shutdown(c)
        }
    }

    /** Every dock row must do something: Main's rule for a dock row, checked row by row instead of by view tree. */
    @Test fun everyDockRowChangesSomething() {
        val dead = ArrayList<String>()
        val rows = dockOf(activity())
        rows.indices.forEach { i ->
            val c = screen()
            val a = c.get()
            try {
                val v = dockOf(a).getOrNull(i) ?: return@forEach
                val beforeDest = a.router.current
                val beforeMenu = menuOf(a).isOpen
                val beforeApps = allAppsShown(a)
                val outcome = try { v.performClick(); "ok" } catch (t: Throwable) { "threw " + t.javaClass.simpleName }
                if (a.router.current == beforeDest && menuOf(a).isOpen == beforeMenu && allAppsShown(a) == beforeApps)
                    dead.add("dockRow" + i + "=" + name(v) + " (" + outcome + ")")
            } finally {
                shutdown(c)
            }
        }
        assertTrue("dock rows whose press changes nothing: " + dead + " of " + rows.indices.map { "row" + it + "=" + name(rows[it]) }, dead.isEmpty())
    }

    private fun dockOf(a: MainActivity): List<View> {
        val hf = MainActivity::class.java.getDeclaredField("home"); hf.isAccessible = true
        val host = hf.get(a) ?: return emptyList()
        val sf = host.javaClass.getDeclaredField("home"); sf.isAccessible = true
        val view = sf.get(host)
        val df = view.javaClass.getDeclaredField("dockViews"); df.isAccessible = true
        @Suppress("UNCHECKED_CAST") return df.get(view) as List<View>
    }
}
