package com.uobidah.madridtv.browserplayer

import android.app.Application
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A link he can type with the remote. No external browser: the panel hands the link to the player, and the player keeps
 * it, so the picker is never empty again after one link.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1559dp-h720dp-263dpi")
class UrlEntryTest {

    private val app: Application get() = RuntimeEnvironment.getApplication()

    private class Host : BrowserPlayerHost {
        val saved = ArrayList<Pair<String, String>>()
        override fun onExit() {}
        override fun onSave(title: String, url: String) { saved += title to url }
    }

    private fun layout(v: View) {
        v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1920, 1080)
    }

    @Test fun aTypedLinkOpensInThePlayerAndIsKept() {
        val host = Host()
        val v = BrowserPlayerView(app, host) { FakeEngine() }
        layout(v)
        v.showPicker()
        // The picker is never a dead end, even with nothing saved.
        v.urlEntryForTest().open()
        for (ch in "https://a.b/live.m3u8") v.urlEntryForTest().pressKeyForTest(ch.toString())
        assertEquals("https://a.b/live.m3u8", v.urlEntryForTest().typedForTest())
        v.urlEntryForTest().submitForTest()
        assertFalse("the entry stayed open after play", v.urlEntryForTest().isOpen)
        assertEquals("the link was not kept", 1, host.saved.size)
        assertEquals("https://a.b/live.m3u8", host.saved[0].second)
        assertEquals("the player did not open the typed link", "https://a.b/live.m3u8", v.paneAt(0)!!.currentRequest()?.url)
    }

    @Test fun theDeleteKeyTakesOneCharacterAndClearTakesThemAll() {
        val v = BrowserPlayerView(app, Host()) { FakeEngine() }
        layout(v)
        v.urlEntryForTest().open()
        for (ch in "abc") v.urlEntryForTest().pressKeyForTest(ch.toString())
        v.urlEntryForTest().pressKeyForTest("حذف")
        assertEquals("ab", v.urlEntryForTest().typedForTest())
        v.urlEntryForTest().pressKeyForTest("مسح الكل")
        assertEquals("", v.urlEntryForTest().typedForTest())
        v.urlEntryForTest().submitForTest()
        assertEquals("an empty field started a stream", null, v.paneAt(0)?.currentRequest())
    }

    @Test fun everyKeyIsAFocusStopSoTheRemoteCanWalkTheGrid() {
        val v = BrowserPlayerView(app, Host()) { FakeEngine() }
        layout(v)
        v.urlEntryForTest().open()
        val stops = ArrayList<View>()
        fun walk(x: View) {
            if (x is android.widget.Button && x.isFocusable) stops += x
            if (x is android.view.ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v.urlEntryForTest())
        // 45 link characters and the four actions, each one stop the remote can land on.
        assertTrue("the grid has too few stops: ${stops.size}", stops.size >= 49)
        val faces = stops.map { (it as android.widget.Button).text.toString() }.toSet()
        for (needed in listOf("a", "z", "0", "9", ".", "/", ":", "%", "حذف", "مسح الكل", "إلغاء", "تشغيل"))
            assertTrue("the grid is missing $needed", needed in faces)
        assertTrue("a key has no face", stops.all { (it as android.widget.Button).text.isNotEmpty() })
    }

    @Test fun theDeleteKeyAndCancelDoNotShareAFace() {
        val v = BrowserPlayerView(app, Host()) { FakeEngine() }
        layout(v)
        v.urlEntryForTest().open()
        val delete = v.urlEntryForTest().iconOfForTest("حذف")
        val clear = v.urlEntryForTest().iconOfForTest("مسح الكل")
        val cancel = v.urlEntryForTest().iconOfForTest("إلغاء")
        val play = v.urlEntryForTest().iconOfForTest("تشغيل")
        assertTrue("حذف has no face of its own", delete != null)
        assertEquals("حذف and إلغاء share a face", false, delete == cancel)
        assertEquals("مسح الكل reads as refresh or undo", false, clear == v.urlEntryForTest().iconOfForTest("حذف"))
        assertEquals("two actions share a face", 4, setOf(delete, clear, cancel, play).size)
    }

    @Test fun theBarIsNotReachableWhileTheEntryIsOpen() {
        val v = BrowserPlayerView(app, Host()) { FakeEngine() }
        layout(v)
        v.showPicker()
        assertTrue(v.clickMenuRowForTest("رابط جديد"))
        // A drawn control under a dialog is still a control the remote can reach, so the bar is hidden outright.
        assertTrue("the entry did not open", v.urlEntryForTest().isOpen)
        assertTrue("the bar is still on screen under the entry", !v.chromeVisibleForTest())
        v.urlEntryForTest().pressKeyForTest("a")
        v.urlEntryForTest().pressKeyForTest("إلغاء")
        assertTrue("the bar did not come back after the entry closed", v.chromeVisibleForTest())
    }

    @Test fun thePrimaryActionLeadsTheRowForAnArabicReader() {
        val v = BrowserPlayerView(app, Host()) { FakeEngine() }
        layout(v)
        v.urlEntryForTest().open()
        layout(v.urlEntryForTest())
        val row = v.urlEntryForTest().actionRowForTest()
        val play = v.urlEntryForTest().actionViewForTest("تشغيل")
        val cancel = v.urlEntryForTest().actionViewForTest("إلغاء")
        // The first thing his eye lands on in an Arabic row is the rightmost control, so تشغيل must sit there.
        assertTrue("the action row was not laid out", row.width > 0)
        assertTrue(
            "تشغيل is not the rightmost action: play at ${play.left}, cancel at ${cancel.left}",
            play.left > cancel.left
        )
    }
}
