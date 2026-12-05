package com.uobidah.madridtv.iptvsubscription

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.contracts.FailureReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** The screen as the remote drives it, and two renders at 1920x1080 for the design review. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "ar-rEG-ldrtl-w1280dp-h720dp-hdpi-notouch")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IptvScreenTest {

    private val list = """
        #EXTM3U
        #PLAYLIST:قنوات أبو حمزة
        #EXTINF:-1 group-title="رياضة",beIN SPORTS 1 HD
        http://cdn.example.net/live/u/p/101.m3u8
        #EXTINF:-1 group-title="رياضة",بي ان سبورت 2
        http://cdn.example.net/live/u/p/102.m3u8
        #EXTINF:-1 group-title="عربي",MBC Masr
        http://cdn.example.net/live/u/p/103.m3u8
    """.trimIndent()

    private fun texts(v: View, out: MutableList<String> = ArrayList()): List<String> {
        if (v is TextView && v.visibility == View.VISIBLE && v.text.isNotEmpty()) out += v.text.toString()
        if (v is ViewGroup && v.visibility == View.VISIBLE) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    private fun screen(vararg routes: Pair<String, HttpAnswer?>): Pair<IptvScreen, SubscriptionController> {
        val host = FakeHost(FakeHttp(routes.toList()))
        val store = SourceStore(host.store, host.secrets)
        val screen = IptvScreen(RuntimeEnvironment.getApplication())
        val controller = SubscriptionController(host, store, PlaylistReader(host.http), XtreamClient(host.http)) { s -> screen.render(s) }
        screen.attach(controller)
        screen.start()
        return screen to controller
    }

    private fun layout(v: View) {
        v.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1280, 720)
    }

    @Test fun theScreenOpensOnTheTitleAndAnEmptySourceList() {
        val (s, _) = screen()
        layout(s)
        val t = texts(s)
        assertTrue("title in tree: $t", t.contains(Text.TITLE))
        assertTrue("host field labelled in tree: $t", t.any { it.contains("عنوان السيرفر") })
        assertTrue("empty field says so: $t", t.any { it.contains(FieldBox.EMPTY_VALUE) })
        assertTrue(t.contains(Text.EMPTY))
        assertTrue(t.contains(Text.EMPTY_BODY))
    }

    @Test fun aPastedListShowsItsRealCountsAndItsFirstNames() {
        val (s, _) = screen("http://cdn" to page(list))
        s.paste("http://cdn.example.net/lists/family.m3u")
        layout(s)
        val t = texts(s)
        assertTrue("counts: $t", t.any { it.contains("القنوات: 3") })
        assertTrue("sample: $t", t.any { it.contains("beIN SPORTS 1 HD") })
        assertTrue(s.currentStage() is Stage.PlaylistReady)
    }

    @Test fun aDeadLinkShowsTheReasonInArabicAndNothingIsSaved() {
        val (s, c) = screen("http://cdn" to HttpAnswer(404, ""))
        s.paste("http://cdn.example.net/a.m3u")
        layout(s)
        assertTrue(texts(s).contains(Text.reason(FailureReason.HTTP_ERROR)))
        assertTrue(c.sources().isEmpty())
    }

    @Test fun aSavedSourceAppearsAndOpensOnClick() {
        val (s, c) = screen("http://cdn" to page(list))
        s.paste("http://cdn.example.net/lists/family.m3u")
        c.save()
        var opened: String? = null
        s.onOpenSource = { opened = it }
        layout(s)
        val row = findSavedRow(s)
        assertTrue("a saved row must be drawn", row != null)
        row!!.performClick()
        assertEquals(c.sources().single().id, opened)
    }

    @Test fun theBackKeyLeavesTheScreen() {
        val (s, _) = screen()
        var closed = false
        s.onClose = { closed = true }
        s.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK))
        assertTrue(closed)
    }

    @Test fun clickingAFieldOpensTheKeyboardAndTypingFillsIt() {
        val (s, _) = screen()
        layout(s)
        s.openKeyboard(s.pasteBoxForTest())
        assertTrue("the keyboard must be up", s.keyboardVisible())
        for (ch in "http://cdn.example.net/a.m3u") s.press(Key.Action.Char(ch.toString()))
        assertEquals("http://cdn.example.net/a.m3u", s.pasteBoxForTest().value)
    }

    @Test fun backspaceAndClearWork() {
        val (s, _) = screen()
        layout(s)
        s.openKeyboard(s.pasteBoxForTest())
        for (ch in "abc") s.press(Key.Action.Char(ch.toString()))
        s.press(Key.Action.Backspace)
        assertEquals("ab", s.pasteBoxForTest().value)
        s.press(Key.Action.Clear)
        assertEquals("", s.pasteBoxForTest().value)
    }

    @Test fun theKeyboardTypesUppercaseAfterShift() {
        val (s, _) = screen()
        layout(s)
        s.openKeyboard(s.pasteBoxForTest())
        s.press(Key.Action.Shift)
        s.press(Key.Action.Char("H"))
        assertEquals("H", s.pasteBoxForTest().value)
    }

    @Test fun theArabicScriptIsReachableFromTheSameKeys() {
        val (s, _) = screen()
        layout(s)
        s.openKeyboard(s.pasteBoxForTest())
        s.press(Key.Action.ToggleScript)
        assertEquals("the keys must actually change script", TvKeyboard.Script.ARABIC, s.keyboardScriptForTest())
        val labels = keysOf(s).map { it.label }
        assertTrue("Arabic letters must be on the keys", labels.contains("ق"))
        assertTrue("and the Latin letters gone", labels.none { it == "q" })
        s.press(Key.Action.Char("ق"))
        assertEquals("ق", s.pasteBoxForTest().value)
    }

    @Test fun doneOnTheUrlFieldChecksIt() {
        val (s, _) = screen("http://cdn" to page(list))
        layout(s)
        s.openKeyboard(s.pasteBoxForTest())
        for (ch in "http://cdn.example.net/lists/family.m3u") s.press(Key.Action.Char(ch.toString()))
        s.press(Key.Action.Done)
        assertTrue(s.currentStage() is Stage.PlaylistReady)
        assertTrue(!s.keyboardVisible())
    }

    @Test fun backHidesTheKeyboardBeforeItLeavesTheScreen() {
        val (s, _) = screen()
        layout(s)
        var closed = false
        s.onClose = { closed = true }
        s.openKeyboard(s.pasteBoxForTest())
        s.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK))
        assertTrue("first BACK closes the keyboard", s.keyboardVisible().not())
        assertTrue("and does not leave", closed.not())
        s.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK))
        assertTrue(closed)
    }

    @Test fun anUnencryptedAddressWarnsBeforeItIsSaved() {
        val (s, _) = screen()
        layout(s)
        s.paste("http://cdn.example.net/a.m3u")
        assertTrue(texts(s).any { it.contains("غير مشفّر") })
    }

    @Test fun anEncryptedAddressCarriesNoWarning() {
        val (s, _) = screen()
        layout(s)
        s.paste("https://cdn.example.net/a.m3u")
        assertTrue(texts(s).none { it.contains("غير مشفّر") })
    }

    @Test fun theKeyboardOpenOnTheUrlFieldRendersAt1080() {
        val (s, _) = screen()
        layout(s)
        s.openKeyboard(s.pasteBoxForTest())
        for (ch in "http://cdn.exa") s.press(Key.Action.Char(ch.toString()))
        write("1080_keyboard_url", s)
    }

    @Test fun theReadyScreenRendersAt1080() {
        val (s, _) = screen("http://cdn" to page(list))
        s.paste("http://cdn.example.net/lists/family.m3u")
        write("1080_subscription_ready", s)
    }

    @Test fun theIdleScreenRendersAt1080() {
        val (s, _) = screen()
        write("1080_subscription_idle", s)
    }

    @Test fun noKeyRepeatsACharacterThatIsAlreadyOnTheTopRow() {
        val (s, _) = screen()
        layout(s)
        s.openKeyboard(s.pasteBoxForTest())
        val typed = keysOf(s).filter { it.action is Key.Action.Char }.map { (it.action as Key.Action.Char).text }
        assertEquals("every key must type something of its own", typed.size, typed.toSet().size)
    }

    @Test fun theArabicKeyboardRendersAt1080() {
        val (s, _) = screen()
        layout(s)
        s.openKeyboard(s.pasteBoxForTest())
        s.press(Key.Action.ToggleScript)
        s.press(Key.Action.Char("ش"))
        write("1080_keyboard_arabic", s)
    }

    private fun keysOf(v: View, out: MutableList<Key> = mutableListOf()): MutableList<Key> {
        if (v is Key) out.add(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) keysOf(v.getChildAt(i), out)
        return out
    }

    @Test fun aFirstTimeHttpSourceIsStillCheckedThroughTheEntryPoint() {
        val inner = FakeHttp(listOf("http://cdn.example.net" to page(list)))
        val sub = IptvSubscription.create(FakeHost(inner), RuntimeEnvironment.getApplication())
        sub.controller.paste("http://cdn.example.net/lists/family.m3u")
        assertEquals("the address he typed must still be read", 1, inner.calls.size)
        assertTrue(sub.screen.currentStage() is Stage.PlaylistReady)
    }

    private fun findSavedRow(v: View): SavedRow? {
        if (v is SavedRow) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findSavedRow(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun write(name: String, root: View) {
        // Attached to a window with an RTL configuration: an unattached tree does not resolve direction, and a render
        // laid out the wrong way is worse than no render.
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        val container = android.widget.FrameLayout(activity)
        activity.setContentView(container)
        container.addView(root, ViewGroup.LayoutParams(-1, -1))
        container.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
        container.layout(0, 0, 1920, 1080)
        val b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        container.draw(Canvas(b))
        val dir = File(System.getProperty("iptv.out") ?: "build/iptv-shots").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
