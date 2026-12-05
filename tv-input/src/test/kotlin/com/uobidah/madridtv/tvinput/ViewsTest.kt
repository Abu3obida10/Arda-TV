package com.uobidah.madridtv.tvinput

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Harness renders. They are not screenshots of a TV, and direction is pinned LTR in this module. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class ViewsTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val outDir = File(System.getProperty("am.renderDir") ?: "build/tvinput-renders").apply { mkdirs() }

    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
    private fun draw(v: View, name: String, w: Int = 1280, h: Int = 720): Bitmap {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File(outDir, "${name}_${w}x$h.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return b
    }
    private fun colours(b: Bitmap): Int { val s = HashSet<Int>(); for (y in 0 until b.height step 5) for (x in 0 until b.width step 5) s.add(b.getPixel(x, y)); return s.size }

    private val full = Inventory.Present(listOf(
        hdmi("com.mediatek.tvinput/.hdmi.HDMIInputService/HW5", 1, "HDMI 1"), hdmi("com.mediatek.tvinput/.hdmi.HDMIInputService/HW6", 2, "HDMI 2"),
        TUNER, hdmi("com.mediatek.tvinput/.hdmi.HDMIInputService/HW9", 2, "Fire stick", parent = "com.mediatek.tvinput/.hdmi.HDMIInputService/HW6")))

    // ---- chips ----
    @Test fun chipsDrawBothPortsAndEachPressSwitchesItsOwnPort() {
        val (s, aps, _) = chain(full)
        val reports = ArrayList<SwitchReport>()
        val v = HdmiChips(ctx, s, true) { reports.add(it) }
        assertEquals(listOf(1, 2), v.chips.keys.toList())
        for ((p, c) in v.chips) { assertTrue(c.isFocusable && c.isClickable && c.hasOnClickListeners()); assertTrue(c.performClick()) }
        assertEquals(listOf(1, 2), reports.map { it.port })
        assertEquals(listOf("com.mediatek.tvinput/.hdmi.HDMIInputService/HW5", "com.mediatek.tvinput/.hdmi.HDMIInputService/HW6"), aps[0].requests.map { it.input!!.id })
        assertTrue(v.statusText.isNotEmpty())
    }
    @Test fun everyFocusStopInChipsHasAHandler() {
        val v = HdmiChips(ctx, chain(full).first)
        for (c in all(v).filter { it.isFocusable }) assertTrue("focus stop without handler", c.hasOnClickListeners())
    }
    @Test fun unresolvedPortIsNotDrawn() {
        val v = HdmiChips(ctx, chain(Inventory.Present(listOf(hdmi("a", 1)))).first)
        assertEquals(listOf(1), v.chips.keys.toList()); assertFalse(v.notice)
    }
    @Test fun noInputServiceSaysSoAndDrawsNoButton() {
        val v = HdmiChips(ctx, chain(Inventory.NoService).first)
        assertTrue(v.chips.isEmpty()); assertTrue(v.notice)
        assertTrue(all(v).none { it.isFocusable })
        assertTrue(all(v).filterIsInstance<android.widget.TextView>().any { it.text == HdmiChips.NO_SERVICE_AR && it.visibility == View.VISIBLE })
        draw(v, "chips_no_service", 600, 60)
    }
    @Test fun savedInputsAppMakesAnUnresolvedPortPressable() {
        val (s, aps, p) = chain(Inventory.Present(emptyList()), v = Outcome.SKIPPED, t = Outcome.SKIPPED, a = Outcome.OPENED_PICKER); p.inputsApp = "pkg"
        val v = HdmiChips(ctx, s)
        assertEquals(listOf(1, 2), v.chips.keys.toList()); v.chips[2]!!.performClick()
        assertEquals(2, aps[2].requests.single().port)
    }
    @Test fun failureIsShownAsFailureNotSuccess() {
        val (s, _, _) = chain(full, v = Outcome.FAILED, t = Outcome.FAILED, a = Outcome.FAILED)
        val v = HdmiChips(ctx, s); v.chips[1]!!.performClick()
        assertEquals(Strings.failedNoApp(1), v.statusText); assertTrue(v.statusText.contains("الريموت"))
    }
    @Test fun chipsRender() {
        val (s, _, _) = chain(full); val v = HdmiChips(ctx, s); v.chips[1]!!.performClick()
        draw(v, "chips", 500, 70)
    }

    // ---- diagnostics ----
    private fun diag(inv: Inventory, prefs: InputPrefs = MemoryPrefs(), apps: List<AppEntry> = emptyList(), onClose: () -> Unit = {}): Pair<DiagnosticsScreen, List<FakeApproach>> {
        val (s, aps, _) = chain(inv, prefs)
        return DiagnosticsScreen(ctx, s, prefs, FakeAppLister(apps), onClose) to aps
    }
    @Test fun everyDiagnosticsControlIsPressableAndDoesSomething() {
        var closed = 0
        val prefs = MemoryPrefs()
        val (d, aps) = diag(full, prefs, listOf(AppEntry("TV Sources", "com.jvc.sources")), { closed++ })
        val n = d.controls.size
        // 2 ports x 3 approaches + 3 "first" rows + 1 candidate + close
        assertEquals(11, n)
        for (c in all(d).filter { it.isFocusable }) assertTrue("focus stop without handler", c.hasOnClickListeners())
        for (i in 0 until n) { d.controls[i].performClick(); assertEquals("controls survive a refresh", n, d.controls.size) }
        assertEquals(2, aps[0].requests.size); assertEquals(2, aps[1].requests.size); assertEquals(2, aps[2].requests.size)
        assertEquals("com.jvc.sources", prefs.inputsApp); assertEquals(ApproachId.INPUTS_APP, prefs.preferred); assertEquals(1, closed)
    }
    @Test fun backClosesTheScreen() {
        var closed = 0; val (d, _) = diag(full, onClose = { closed++ })
        d.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_BACK))
        d.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK))
        assertEquals(1, closed)
    }
    private fun texts(v: View) = all(v).filterIsInstance<android.widget.TextView>().map { it.text.toString() }
    @Test fun diagnosticsListsEveryInputAndEachAttempt() {
        val (d, _) = diag(full)
        val t = texts(d)
        assertTrue(t.any { it.contains("HW5") }); assertTrue(t.any { it.contains("HW9") }); assertTrue(t.any { it.contains("tuner/1") })
        d.controls[0].performClick()
        assertTrue(texts(d).any { it.contains("HDMI 1") && it.contains("ACTION_VIEW") && it.contains("LAUNCHED") })
    }
    @Test fun diagnosticsSaysWhenThereIsNoInputService() {
        val (d, _) = diag(Inventory.NoService)
        assertTrue(texts(d).any { it.contains("No TV input service") }); assertTrue(texts(d).any { it.contains("unresolved") })
    }
    @Test fun diagnosticsSaysWhenServiceReportsZeroInputs() {
        val (d, _) = diag(Inventory.Present(emptyList())); assertTrue(texts(d).any { it.contains("zero inputs") })
    }
    @Test fun diagnosticsRendersAtBothSizes() {
        val (d, _) = diag(full, apps = listOf(AppEntry("TV Sources", "com.jvc.sources")))
        d.controls[0].performClick(); d.controls[4].performClick()
        for ((w, h) in listOf(1280 to 720, 1920 to 1080)) assertTrue(colours(draw(d, "diagnostics", w, h)) > 8)
        val (e, _) = diag(Inventory.NoService); assertTrue(colours(draw(e, "diagnostics_no_service")) > 8)
        val (f, _) = diag(Inventory.Present((1..14).map { hdmi("in$it", it % 4) })); draw(f, "diagnostics_many_inputs")
    }
}
