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
        override fun openFavourites() {}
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
        // Twelve-hour with its meridiem, seconds kept: the digits are his reading and the meridiem is what makes it
        // unambiguous. The approved bar's "3:50" carries no marker only because the picture is a still.
        assertTrue("the clock is not on the bar: " + first, first.contains("10:24:07"))
        assertTrue("the clock carries its meridiem: " + first, first.contains("\u0645"))

        home.tick(model("10:24:08 \u0645"))
        val next = texts(home)
        assertTrue("the clock did not move a second: " + next, next.contains("10:24:08"))
        assertFalse("the second that has passed is still on the bar: " + next, next.contains("10:24:07"))

        // Noon flips the meridiem as well as the hour: the marker has to follow the reading.
        home.tick(model("12:00:00 \u0635"))
        val noon = texts(home)
        assertTrue("the clock did not follow to noon: " + noon, noon.contains("12:00:00"))
        assertTrue("the meridiem did not follow to \u0635: " + noon, noon.contains("\u0635"))
        assertFalse("the evening clock is still on the bar: " + noon, noon.contains("10:24:08"))
    }
}
