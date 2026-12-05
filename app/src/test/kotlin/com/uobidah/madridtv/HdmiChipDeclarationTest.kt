package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import com.uobidah.madridtv.screenhome.CardModel
import com.uobidah.madridtv.screenhome.CardState
import com.uobidah.madridtv.screenhome.DockTile
import com.uobidah.madridtv.screenhome.HomeModel
import com.uobidah.madridtv.screenhome.NewsBand
import com.uobidah.madridtv.screenhome.PrayerModel
import com.uobidah.madridtv.screenhome.StatusModel
import com.uobidah.madridtv.screenhome.WeatherModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A declared control must do something, and the home must not declare a control this device cannot keep.
 *
 * The bar used to draw an input chip for every port it knew of, whether or not the set could switch to it, and a press
 * on a port the device could not honour changed nothing at all - a dead control on his television, which is worse than
 * no control. The fix is in the declaration, not in the test: a port the host cannot switch is not drawn, and this test
 * holds both halves of that - the chip that cannot work is absent, and the chip that can work is present and presses.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HdmiChipDeclarationTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private class Host(private val switchable: Set<Int>) : HomeHost.Host {
        val ports = ArrayList<Int>()
        override fun openMatch(matchKey: String?) {}
        override fun openFavourites() {}
        override fun openSettings() {}
        override fun openHisn() {}
        override fun openIptv() {}
        override fun openMenu() {}
        override fun openRadio() {}
        override fun openHdmi(port: Int) { ports.add(port) }
        override fun canSwitchInput(port: Int) = port in switchable
        override fun openApp(tile: DockTile) {}
        override fun openAllApps() {}
    }

    private fun model() = HomeModel(
        StatusModel("الجمعة 4 ديسمبر", null, false, "6:52 م"),
        listOf(
            CardModel("a", "ريال مدريد", "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2", "الدوري", "الجولة",
                CardState.LIVE, "51", 1, 0, null, null, null, null, null, null, emptyList(), emptyList())
        ),
        PrayerModel.Absent, WeatherModel.Absent, emptyList(), null, emptyList(), NewsBand(), null, emptyList(), null
    )

    private fun find(v: View, desc: String): View? {
        if (v.contentDescription?.toString() == desc) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), desc)?.let { return it }
        return null
    }

    private fun stop(v: View): View? {
        var c: View? = v
        while (c != null && !(c.isFocusable && c.isClickable)) c = c.parent as? View
        return c
    }

    @Test fun aPortTheDeviceCannotSwitchIsNotDrawnAndOneItCanIsDrawnAndPresses() {
        val host = Host(setOf(2))
        val home = HomeHost(ctx, host, NoCrest)
        home.bind(HomeLoader.Loaded(model(), null))
        val two = find(home, "HDMI 2")
        assertTrue("a port the device can switch is drawn", two != null)
        assertNull("a port the device cannot switch is not drawn", find(home, "HDMI 1"))
        val chip = stop(two!!)
        assertTrue("the input chip has a focus stop around it", chip != null && chip !== two)
        chip!!.performClick()
        assertEquals("the input chip presses the port it names", listOf(2), host.ports)
    }

    @Test fun noInputChipIsDrawnWhenTheDeviceCanSwitchNothing() {
        val host = Host(emptySet())
        val home = HomeHost(ctx, host, NoCrest)
        home.bind(HomeLoader.Loaded(model(), null))
        assertNull("no dead input chip is drawn", find(home, "HDMI 1"))
        assertNull("no dead input chip is drawn", find(home, "HDMI 2"))
        assertTrue("the settings chip is still drawn", find(home, com.uobidah.madridtv.screenhome.HomeText.SETTINGS) != null)
    }
}
