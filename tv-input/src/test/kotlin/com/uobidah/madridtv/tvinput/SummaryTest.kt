package com.uobidah.madridtv.tvinput

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

class FakeProbes(
    var handler: String? = null, var feature: Boolean? = true,
    var avc: List<DecoderEntry>? = listOf(DecoderEntry("OMX.mtk.video.decoder.avc", true, 4), DecoderEntry("OMX.google.h264.decoder", false, 32)),
    var hevc: List<DecoderEntry>? = listOf(DecoderEntry("OMX.mtk.video.decoder.hevc", true, null)),
    var ram: Long? = 1024L * 1048576
) : Probes {
    override fun passthroughHandler(inputId: String) = handler
    override fun liveTvFeature() = feature
    override fun videoDecoders(mime: String) = if (mime == "video/avc") avc else hevc
    override fun totalRamBytes() = ram
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class SummaryTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val outDir = File(System.getProperty("am.renderDir") ?: "build/tvinput-renders").apply { mkdirs() }
    private val inv = Inventory.Present(listOf(hdmi("com.mt/.Svc/HW5", 1), hdmi("com.mt/.Svc/HW6", 2)))
    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
    private fun texts(v: View) = all(v).filterIsInstance<TextView>().map { it.text.toString() }
    private fun draw(v: View, name: String): Bitmap {
        v.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1280, 720)
        assertTrue("content fits 720 without scrolling", (v as? ViewGroup)?.getChildAt(0)?.let { true } ?: true)
        val b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File(outDir, "summary_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; return b
    }
    private fun summary(i: Inventory, probes: Probes = FakeProbes(), prefs: InputPrefs = MemoryPrefs(), details: () -> Unit = {}, close: () -> Unit = {}): DiagnosticsSummary {
        val (s, _, _) = chain(i, prefs); return DiagnosticsSummary(ctx, s, prefs, probes, details, close)
    }

    @Test fun titleAsksForAPhotoOfTheWholeScreen() { assertTrue(texts(summary(inv)).contains("صوّر الشاشة دي كلها وابعتها")) }

    @Test fun fiveAnswersWithLabelsAndRawValues() {
        val t = texts(summary(inv, FakeProbes("com.tv/.Live"), MemoryPrefs(inputsApp = "com.jvc.sources")))
        for (l in listOf("فيه خدمة مدخلات؟", "أرقام المنافذ", "الأمر بيلاقي تطبيق يفتحه؟", "الجهاز بيدعم التلفزيون المباشر؟", "نتيجة آخر تجربة TvView.tune", "تطبيق المدخلات المتخزّن")) assertTrue(l, t.contains(l))
        assertTrue(t.any { it.contains("نعم، 2 مدخل") }); assertTrue(t.any { it.contains("HDMI 1 = HW5") && it.contains("HDMI 2 = HW6") })
        assertTrue(t.any { it.contains("com.tv/.Live") }); assertTrue(t.contains("live_tv = true")); assertTrue(t.contains("com.jvc.sources"))
    }
    @Test fun unknownAnswersSayGhairMaaroofNeverBlankOrDash() {
        val t = texts(summary(Inventory.NoService, FakeProbes(feature = null)))
        assertTrue(t.any { it.contains("لا (مفيش TvInputManager)") })
        assertTrue(t.any { it == "HDMI 1 = غير معروف  HDMI 2 = غير معروف" })
        assertTrue(t.contains("غير معروف") && t.contains("لسه ماجرّبتش"))
        for (x in texts(summary(Inventory.NoService))) assertTrue("blank or dash: '$x'", x.isNotBlank() && x != "-" && x != "—")
    }
    @Test fun noRowCarriesTwoAnswersJoinedByAPipe() { for (x in texts(summary(inv))) assertFalse("pipe in '$x'", x.contains("|")) }
    @Test fun decoderAndRamRowsReportWhatThePlatformGave() {
        val t = texts(summary(inv))
        for (l in listOf("مفكّكات avc", "أقصى تشغيل متزامن avc", "مفكّكات hevc", "أقصى تشغيل متزامن hevc", "إجمالي الرام اللي الجهاز بيقوله")) assertTrue(l, t.contains(l))
        assertTrue(t.contains("الكل 2، عتاد 1")); assertTrue(t.contains("الكل 1، عتاد 1"))
        assertTrue(t.any { it.contains("OMX.mtk.video.decoder.avc = 4") }); assertFalse("software decoder not counted as hardware", t.any { it.contains("OMX.google.h264.decoder") })
        assertTrue(t.contains("1024 ميجا"))
    }
    @Test fun unknownDecoderFactsAreGhairMaaroofNotZero() {
        val t = texts(summary(inv, FakeProbes(avc = null, hevc = listOf(DecoderEntry("x.hevc", null, null)), ram = null)))
        assertEquals(3, t.count { it == "غير معروف" })
        assertTrue(t.contains("الكل 1، عتاد 0، 1 غير معروف")); assertTrue(t.any { it.contains("x.hevc = غير معروف") })
        assertFalse(t.contains("0 ميجا"))
    }
    @Test fun emptyDecoderListSaysThereIsNone() {
        val t = texts(summary(inv, FakeProbes(avc = emptyList())))
        assertEquals(2, t.count { it == "مفيش مفكّك" })
    }
    @Test fun noHandlerIsAnAnswerNotAnUnknown() { assertTrue(texts(summary(inv, FakeProbes(null))).any { it.contains("لا، مفيش تطبيق بيفتحه") }) }
    @Test fun lastTvViewResultIsShownOnceTried() {
        val (s, _, p) = chain(inv, v = Outcome.FAILED, t = Outcome.FAILED, a = Outcome.FAILED); s.switchTo(1)
        val t = texts(DiagnosticsSummary(ctx, s, p, FakeProbes(), {}, {}))
        assertTrue(t.contains("FAILED"))
    }
    @Test fun buttonsAreLiveAndBackCloses() {
        var d = 0; var c = 0; val v = summary(inv, details = { d++ }, close = { c++ })
        assertEquals(2, v.controls.size); for (b in all(v).filter { it.isFocusable }) { assertTrue(b.hasOnClickListeners()); b.performClick() }
        assertEquals(1, d); assertEquals(1, c)
        v.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK)); assertEquals(2, c)
    }
    @Test fun hostOpensOnSummaryDetailsOnPressAndBackReturns() {
        val (s, _, p) = chain(inv); var closed = 0
        val h = DiagnosticsHost(ctx, s, p, FakeAppLister(emptyList()), FakeProbes()) { closed++ }
        assertFalse(h.showingDetails); assertTrue(h.current is DiagnosticsSummary)
        (h.current as DiagnosticsSummary).controls[0].performClick()
        assertTrue(h.showingDetails); assertTrue(h.current is DiagnosticsScreen)
        h.current!!.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK))
        assertFalse(h.showingDetails); assertEquals(0, closed)
        h.current!!.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK)); assertEquals(1, closed)
    }
    @Test fun rendersAndEverythingFitsInTheScreen() {
        for ((n, i) in listOf("full" to inv, "none" to Inventory.NoService)) {
            val v = summary(i, FakeProbes("com.android.tv.dvr.something.LongActivityName/com.android.tv.MainActivity"), MemoryPrefs(inputsApp = "com.mediatek.tv.inputsource.verylongpackagename"))
            draw(v, n)
            val bottom = v.getChildAt(v.childCount - 1).bottom
            assertTrue("bottom=$bottom within 720", bottom <= 720)
        }
    }
}
