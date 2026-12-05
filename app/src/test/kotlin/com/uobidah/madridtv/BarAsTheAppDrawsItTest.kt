package com.uobidah.madridtv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import com.uobidah.madridtv.screenhome.CardModel
import com.uobidah.madridtv.screenhome.CardState
import com.uobidah.madridtv.screenhome.DockTile
import com.uobidah.madridtv.screenhome.HomeModel
import com.uobidah.madridtv.screenhome.HomeText
import com.uobidah.madridtv.screenhome.NewsBand
import com.uobidah.madridtv.screenhome.PrayerCell
import com.uobidah.madridtv.screenhome.PrayerModel
import com.uobidah.madridtv.screenhome.StatusModel
import com.uobidah.madridtv.screenhome.WeatherModel
import com.uobidah.madridtv.tvinput.ApproachId
import com.uobidah.madridtv.tvinput.Attempt
import com.uobidah.madridtv.tvinput.Outcome
import com.uobidah.madridtv.tvinput.Resolution
import com.uobidah.madridtv.tvinput.SwitchReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * The bar as the app draws it, not as a module harness draws it. The module's own renders set their own callbacks, so a
 * render from there showed six chips while the app supplied two - that is exactly the gap this file closes. This binds
 * the app's real HomeHost, so what is asserted and pictured is the wiring in HomeHost.bind.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1559dp-h720dp-mdpi-notouch")
class BarAsTheAppDrawsItTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val out = File(System.getProperty("bar.out") ?: "build/app-shots").apply { mkdirs() }

    /** A host whose HDMI ports really switch, which is what the app does once the switcher resolves them. */
    private class Host(val ports: Set<Int>) : HomeHost.Host {
        var radioPresses = 0
        val hdmiPresses = ArrayList<Int>()
        override fun openMatch(matchKey: String?) {}
        override fun openFavourites() {}
        override fun openSettings() {}
        override fun openHisn() {}
        override fun openIptv() {}
        override fun openMenu() {}
        override fun openRadio() { radioPresses++ }
        override fun openHdmi(port: Int) { hdmiPresses.add(port) }
        override fun canSwitchInput(port: Int) = port in ports
        override fun openApp(tile: DockTile) {}
        override fun openAllApps() {}
    }

    private fun model() = HomeModel(
        StatusModel("الجمعة 4 ديسمبر 2026 م", "24 جمادى الآخرة 1448 هـ", false, "3:50:12 ص", "03:50:12"),
        listOf(
            CardModel("a", "ريال مدريد", "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2", "الدوري الإسباني", "الجولة 23",
                CardState.LIVE, "51", 1, 0, null, "الجمعة 4 ديسمبر", "بي إن سبورت 1", "خليل البلوشي", null, null, emptyList(), emptyList())
        ),
        PrayerModel.Ready(
            listOf(
                PrayerCell("fajr", "الفجر", "05:04 ص", true),
                PrayerCell("dhuhr", "الظهر", "11:47 ص", false),
                PrayerCell("asr", "العصر", "02:41 م", false),
                PrayerCell("maghrib", "المغرب", "05:00 م", false),
                PrayerCell("isha", "العشاء", "06:21 م", false)
            ), "الفجر", "01:13:48", 0.4f, false
        ),
        WeatherModel.Absent, emptyList(), null, emptyList(), NewsBand(), null, emptyList(), null
    )

    private fun find(v: View, desc: String): View? {
        if (v.contentDescription?.toString() == desc) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), desc)?.let { return it }
        return null
    }

    /** The named view is the inert child; the chip around it is the stop the D-pad and a press land on. */
    private fun stop(v: View): View? {
        var c: View? = v
        while (c != null && !(c.isFocusable && c.isClickable)) c = c.parent as? View
        return c
    }

    private fun render(host: Host): View {
        val h = HomeHost(ctx, host, NoCrest)
        // The live ports are a value the activity computes once and hands over; the view never asks the system itself.
        h.setLivePorts(host.ports)
        h.bind(HomeLoader.Loaded(model(), null))
        h.measure(View.MeasureSpec.makeMeasureSpec(1559, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        h.layout(0, 0, 1559, 720)
        return h
    }

    private fun shoot(v: View, name: String) {
        val bmp = Bitmap.createBitmap(1559, 720, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        FileOutputStream(File(out, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theBarCarriesTheChipsTheAppSupplies() {
        val h = render(Host(setOf(1, 2)))
        shoot(h, "bar_as_the_app_draws_it_1559x720")
        assertNotNull("settings", find(h, HomeText.SETTINGS))
        assertNotNull("menu", find(h, HomeText.MENU))
        assertNotNull("radio", find(h, HomeText.RADIO))
        assertNotNull("HDMI 1", find(h, "HDMI 1"))
        assertNotNull("HDMI 2", find(h, "HDMI 2"))
        // The search chip is not on the bar: there is no search destination to open, so the control stays off.
        assertNull("search", find(h, HomeText.SEARCH))
    }

    @Test fun aPortTheDeviceCannotSwitchIsNotDrawn() {
        // The rule changed on purpose. Both chips used to be drawn always, on the argument that a chip which is not
        // drawn cannot tell him the port is there; the cost of that argument was a chip that presses and changes
        // nothing on his own television, which is worse than no chip. So the declaration follows the device: a port
        // this set can switch is drawn, a port it cannot is not.
        val one = render(Host(setOf(1)))
        assertNotNull("HDMI 1", find(one, "HDMI 1"))
        assertNull("a port the TV cannot switch is not drawn", find(one, "HDMI 2"))
        // A TV that can switch nothing keeps the rest of the bar: hiding a dead input must not cost him a live control.
        val host = Host(emptySet())
        val none = render(host)
        assertNull("HDMI 1", find(none, "HDMI 1"))
        assertNull("HDMI 2", find(none, "HDMI 2"))
        assertNotNull("radio", find(none, HomeText.RADIO))
        // The press on a port the device can switch still reaches the app, and the app turns a failure into an Arabic
        // sentence that names the port. Showing the sentence is MainActivity's call; this pins the press and the words.
        val switchable = Host(setOf(2))
        val drawn = render(switchable)
        stop(find(drawn, "HDMI 2")!!)!!.performClick()
        assertEquals("the press on a switchable port did not reach the app", listOf(2), switchable.hdmiPresses)
        val line = HdmiPress.failureLine(
            SwitchReport(
                2,
                Resolution.Unresolved(2, "no TV input service"),
                listOf(Attempt(ApproachId.TV_VIEW_TUNE, Outcome.SKIPPED, "no TV input service", 0))
            )
        )
        assertNotNull("a press that could not switch said nothing", line)
        assertTrue("the sentence does not name the port: " + line, line!!.contains("HDMI 2"))
        assertTrue("the sentence uses Arabic-Indic digits", line.none { it in '\u0660'..'\u0669' })
    }
}
