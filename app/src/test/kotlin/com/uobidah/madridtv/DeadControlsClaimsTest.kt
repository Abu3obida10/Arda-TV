package com.uobidah.madridtv

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The dead-control claims, one class per claim, because a second activity build in one JVM costs far more than the
 * first and the three together never finished. The `deadControlsTest` task runs these with forkEvery = 1, so each
 * class gets its own JVM.
 *
 * The claim is "every focusable control changes something". The controls are enumerated from what the home and the
 * menu declare, not from a walk of a rendered decor view: a walk makes the number of controls unknown, and every
 * control used to cost a whole activity setup plus a screen rebuild when the press navigated.
 */
internal object DeadControlsFixture {
    fun screen() = Robolectric.buildActivity(MainActivity::class.java).setup()

    fun shutdown(c: org.robolectric.android.controller.ActivityController<MainActivity>) {
        runCatching { allAppsOf(c.get()).close() }
        runCatching { menuOf(c.get()).close() }
        runCatching { c.pause().stop().destroy() }
    }

    fun menuOf(a: MainActivity): SideMenu {
        val f = MainActivity::class.java.getDeclaredField("menu"); f.isAccessible = true
        return f.get(a) as SideMenu
    }

    fun allAppsOf(a: MainActivity): AllAppsOverlay {
        val f = MainActivity::class.java.getDeclaredField("allApps"); f.isAccessible = true
        return f.get(a) as AllAppsOverlay
    }

    /** The all-apps overlay is read as the drawn state: open AND visible. */
    fun allAppsShown(a: MainActivity): Boolean {
        val ov = allAppsOf(a)
        return ov.isOpen && ov.visibility == View.VISIBLE
    }

    fun homeOf(a: MainActivity): com.uobidah.madridtv.screenhome.HomeScreenView {
        val hf = MainActivity::class.java.getDeclaredField("home"); hf.isAccessible = true
        val host = hf.get(a) ?: throw AssertionError("no home host")
        val sf = host.javaClass.getDeclaredField("home"); sf.isAccessible = true
        return sf.get(host) as com.uobidah.madridtv.screenhome.HomeScreenView
    }

    @Suppress("UNCHECKED_CAST")
    fun menuRows(a: MainActivity): List<View> {
        val f = SideMenu::class.java.getDeclaredField("rows"); f.isAccessible = true
        return f.get(menuOf(a)) as List<View>
    }

    /** The home's control fields are internal to the screen-home module, so these are read the way the menu's rows are. */
    fun viewField(home: com.uobidah.madridtv.screenhome.HomeScreenView, name: String): View? {
        val f = home.javaClass.getDeclaredField(name); f.isAccessible = true
        return f.get(home) as? View
    }

    @Suppress("UNCHECKED_CAST")
    fun listField(home: com.uobidah.madridtv.screenhome.HomeScreenView, name: String): List<View> {
        val f = home.javaClass.getDeclaredField(name); f.isAccessible = true
        return (f.get(home) as? List<View>) ?: emptyList()
    }

    /** A control is listed only when it is drawn, and the home draws a control only when the host gave it a handler. */
    fun declared(a: MainActivity): LinkedHashMap<String, View> {
        val out = LinkedHashMap<String, View>()
        val home = homeOf(a)
        listField(home, "cardViews").forEachIndexed { i, v ->
            // The home draws three card slots whatever the host has, padding with an empty slot. An empty slot carries no
            // description because it has no clubs to describe. It is left out of the declared set on purpose: it holds
            // no match, so a press cannot go anywhere by design. A card that does carry one is still walked below, so a
            // drawn card that is dead fails exactly as before - the filter is "carries a card", not "answers a press".
            if (!v.contentDescription.isNullOrEmpty()) out["card" + i] = v
        }
        listField(home, "dockAppViews").forEachIndexed { i, v -> out["dock" + i] = v }
        viewField(home, "dockAllAppsView")?.let { out["allAppsTile"] = it }
        viewField(home, "menuChip")?.let { out["menuChip"] = it }
        viewField(home, "settingsChip")?.let { out["settingsChip"] = it }
        viewField(home, "searchChip")?.let { out["searchChip"] = it }
        viewField(home, "radioChip")?.let { out["radioChip"] = it }
        listField(home, "hdmiChips").forEachIndexed { i, v -> out["hdmi" + i] = v }
        menuRows(a).forEachIndexed { i, v -> out["menuRow" + i] = v }
        return out
    }

    /** The destination is the whole fact for these: pressing one must land somewhere else. */
    fun navigationNames(declared: Map<String, View>) =
        declared.keys.filter { it.startsWith("card") || it == "settingsChip" || it.startsWith("menuRow") }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class DeadControlsNavigationTest {
    @Test fun everyDeclaredNavigationControlGoesToItsDestination() {
        val c = DeadControlsFixture.screen()
        val a = c.get()
        try {
            DeadControlsFixture.menuOf(a).open(a.window.decorView)
            val declared = DeadControlsFixture.declared(a)
            val nav = DeadControlsFixture.navigationNames(declared)
            assertTrue("no declared navigation control was found", nav.isNotEmpty())
            val start = a.router.current
            nav.forEach { n ->
                // Back to where the walk started, so the fact is "this control navigates" and not "this control
                // happens to differ from whatever the previous press left behind". The three cards all open the same
                // destination, and that is correct: they sit in the same row.
                var guard = 0
                while (a.router.current != start && guard++ < 16) if (!a.router.back()) break
                declared.getValue(n).performClick()
                assertTrue(n + " left the router on the starting destination " + start, a.router.current != start)
            }
        } finally {
            DeadControlsFixture.shutdown(c)
        }
    }
}

/**
 * These do not leave the screen, so their fact is that some observable state moved: the menu opened, the all-apps
 * overlay drew, or an app was launched. A launch is read as a started activity, which is what MainActivity.launch(tile)
 * does. One activity serves all of them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class DeadControlsStateTest {
    @Test fun everyDeclaredStateControlChangesSomething() {
        val c = DeadControlsFixture.screen()
        val a = c.get()
        try {
            val declared = DeadControlsFixture.declared(a)
            val nav = DeadControlsFixture.navigationNames(declared).toSet()
            val rest = declared.keys.filter { it !in nav }
            assertTrue("no declared state control was found", rest.isNotEmpty())
            rest.forEach { n ->
                val beforeMenu = DeadControlsFixture.menuOf(a).isOpen
                val beforeApps = DeadControlsFixture.allAppsShown(a)
                while (shadowOf(a).nextStartedActivity != null) Unit
                declared.getValue(n).performClick()
                val started = shadowOf(a).nextStartedActivity != null
                val afterMenu = DeadControlsFixture.menuOf(a).isOpen
                val afterApps = DeadControlsFixture.allAppsShown(a)
                assertTrue(
                    n + " press changed nothing: menu " + beforeMenu + " to " + afterMenu +
                        ", all-apps " + beforeApps + " to " + afterApps + ", launched an app " + started,
                    afterMenu != beforeMenu || afterApps != beforeApps || started
                )
            }
        } finally {
            DeadControlsFixture.shutdown(c)
        }
    }
}

/**
 * The guard for the next control someone adds: a control field declared on the home or the menu that no test above
 * covers fails here, by name, in four seconds. Static, no activity needed, and the cheapest test in the set.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class DeadControlsCoverageTest {
    @Test fun everyDeclaredControlFieldIsCovered() {
        val covered = setOf(
            "cardViews", "dockAppViews", "dockAllAppsView", "menuChip", "settingsChip",
            "searchChip", "radioChip", "hdmiChips", "rows"
        )
        // Views the home and the menu hold that are not controls: the two slots, the ticker, the stage, the clock and
        // date texts, the countdown, dockViews because it holds the same tiles dockAppViews holds, and the menu's
        // panel, design, scrim, blur layer, the view behind it and its focus target. dockBand is the dock's clip box, not
        // a control: it takes no press and no focus. Its fact is geometry - that it is the band DockWindow.fit computed
        // and that nothing crosses its edge - and that is asserted by DockBandIsTheWindowsBandTest in screen-home, which
        // fails if the band and the window ever drift apart.
        val notControls = setOf(
            "verseSlot", "tickerSlot", "ticker", "stage", "dockViews", "dockBand", "panel", "design", "scrim",
            "blurLayer", "focusTarget", "behind", "clockNum", "clockMer", "dateView", "hijriView",
            "countdownView", "countdownCells", "verseBand"
        )
        val viewFields = (com.uobidah.madridtv.screenhome.HomeScreenView::class.java.declaredFields +
            SideMenu::class.java.declaredFields)
            .filter { View::class.java.isAssignableFrom(it.type) || List::class.java.isAssignableFrom(it.type) }
            .map { it.name }
            .filter { it !in notControls }
            .toSet()
        assertEquals(
            "control fields declared but covered by no test: " + (viewFields - covered) +
                ", covered names that are not declared: " + (covered - viewFields),
            viewFields, covered
        )
    }
}
