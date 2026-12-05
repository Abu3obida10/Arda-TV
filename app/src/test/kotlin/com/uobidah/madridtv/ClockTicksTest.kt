package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.screenhome.DockTile
import com.uobidah.madridtv.screenhome.HomeModel
import com.uobidah.madridtv.screenhome.NewsBand
import com.uobidah.madridtv.screenhome.PrayerModel
import com.uobidah.madridtv.screenhome.StatusModel
import com.uobidah.madridtv.screenhome.WeatherModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The bar clock stood on one second for a whole recording on his TV: the home was rebuilt once a minute and nothing
 * moved the time in between. This drives the tick the app schedules and reads the drawn text, not the model, so a tick
 * that recomputes a time and never puts it on the bar fails here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class ClockTicksTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private class Fake : HomeHost.Host {
        override fun openMatch(matchKey: String?) {}
        override fun openSettings() {}
        override fun openHisn() {}
        override fun openIptv() {}
        override fun openMenu() {}
        override fun openRadio() {}
        override fun openHdmi(port: Int) {}
        override fun canSwitchInput(port: Int) = false
        override fun openApp(tile: DockTile) {}
        override fun openAllApps() {}
    }

    private fun model(clock: String) = HomeModel(
        StatusModel("\u0627\u0644\u062c\u0645\u0639\u0629 4 \u062f\u064a\u0633\u0645\u0628\u0631", null, false, clock),
        emptyList(), PrayerModel.Absent, WeatherModel.Absent, emptyList(), null, emptyList(), NewsBand(), null, emptyList(), null
    )

    private fun texts(v: View, out: MutableList<String> = ArrayList()): List<String> {
        if (v is TextView && v.text.isNotEmpty()) out.add(v.text.toString())
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    @Test
    fun theBarClockMovesWithTheClock() {
        val home = HomeHost(ctx, Fake(), NoCrest)
        home.bind(HomeLoader.Loaded(model("10:24:07 \u0645"), null))
        val first = texts(home)
        // 10:24:07 م is 22:24:07 on a 24-hour bar: the bar draws the 24-hour reading, so the digits move with the
        // meridiem rather than being printed beside it.
        assertTrue("the clock is not on the bar: " + first, first.contains("22:24:07"))
        // No meridiem is asserted here: the bar's clock is 24-hour with seconds and draws none, which is what he asked
        // for twice (HomeScreenView.barClock). The two assertions that required one predate that change and are gone.

        home.tick(model("10:24:08 \u0645"))
        val next = texts(home)
        assertTrue("the clock did not move a second: " + next, next.contains("22:24:08"))
        assertFalse("the second that has passed is still on the bar: " + next, next.contains("22:24:07"))

        // Noon is where a 24-hour clock and a 12-hour one part company: the digits have to follow it either way.
        home.tick(model("12:00:00 \u0635"))
        val noon = texts(home)
        // 12:00:00 ص is midnight on a 24-hour bar, which is 00:00:00: the hour that parts the two readings.
        assertTrue("the clock did not follow to midnight: " + noon, noon.contains("00:00:00"))
        assertFalse("the evening clock is still on the bar: " + noon, noon.contains("22:24:08"))
    }
}
