package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import com.uobidah.madridtv.screenhome.CardModel
import com.uobidah.madridtv.screenhome.CardState
import com.uobidah.madridtv.screenhome.DockTile
import com.uobidah.madridtv.screenhome.HomeModel
import com.uobidah.madridtv.screenhome.NewsBand
import com.uobidah.madridtv.screenhome.HomeText
import com.uobidah.madridtv.screenhome.PrayerModel
import com.uobidah.madridtv.screenhome.StatusModel
import com.uobidah.madridtv.screenhome.WeatherModel
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The bar draws a control only when the app gives it a handler. The module's own tests set their own callbacks, so they
 * cannot see a host that supplies none - that is how a build shipped a top bar with no buttons on it. This test binds
 * the app's real HomeHost and checks the controls the app claims to supply are actually in the tree and pressable.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppBarSuppliesHandlersTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private class CountingHost : HomeHost.Host {
        var settings = 0
        var menu = 0
        override fun openMatch(matchKey: String?) {}
        override fun openFavourites() {}
        override fun openSettings() { settings++ }
        override fun openHisn() {}
        override fun openIptv() {}
        override fun openMenu() { menu++ }
        override fun openRadio() {}
        override fun openHdmi(port: Int) {}
        override fun canSwitchInput(port: Int) = false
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

    /** The focus stop is the chip frame around the described child, so walk up to the first focusable ancestor. */
    private fun stop(v: View): View? {
        var c: View? = v
        while (c != null && !(c.isFocusable && c.isClickable)) c = c.parent as? View
        return c
    }

    @Test
    fun theBarCarriesTheControlsTheAppSupplies() {
        val host = CountingHost()
        val home = HomeHost(ctx, host, NoCrest)
        home.bind(HomeLoader.Loaded(model(), null))

        val settingsInner = find(home, HomeText.SETTINGS)
        assertTrue("the settings chip is not in the bar the app builds", settingsInner != null)
        val settings = stop(settingsInner!!)
        assertTrue("the settings chip has no focus stop around it", settings != null && settings !== settingsInner)
        settings!!.performClick()
        assertTrue("pressing settings did not reach the app", host.settings == 1)

        val menuInner = find(home, HomeText.MENU)
        assertTrue("the menu button is not in the bar the app builds", menuInner != null)
        val menu = stop(menuInner!!)
        assertTrue("the menu button has no focus stop around it", menu != null && menu !== menuInner)
        menu!!.performClick()
        assertTrue("pressing the menu button did not reach the app", host.menu == 1)
    }
}
