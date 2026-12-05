package com.uobidah.madridtv.screenprayer

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.MemoryPrayerSettingsStore
import com.uobidah.madridtv.dataprayerweather.PlannedAlarm
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerAlarmSink
import com.uobidah.madridtv.dataprayerweather.PrayerAlertBinder
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The panel is drawn right to left on his TV, and this proves it on a view tree ATTACHED to an activity: an unattached
 * tree resolves every direction to left to right, and a render of it says nothing about the device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1558dp-h720dp-263dpi")
class PrayerSettingsDirectionTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val date = LocalDate.parse("2026-12-04")
    private val today = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val now: Instant = date.atTime(5, 30).atZone(zone).toInstant()

    private class Silent : PrayerAlarmSink {
        override fun set(alarm: PlannedAlarm) {}
        override fun cancel(requestCode: Int) {}
    }

    private fun attached(): Pair<View, PrayerSettingsPanel> {
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        val seed = PrayerSettings()
        val binder = PrayerAlertBinder(MemoryPrayerSettingsStore(seed), Silent(), { now }, zone) {
            mapOf(date to today, date.plusDays(1) to today.copy(fajr = "05:05"))
        }
        binder.refresh()
        val panel = PrayerSettingsPanel(act, binder, PrayerScreenInput(now, zone, date, today, null, today, seed))
        val host = FrameLayout(act).apply { addView(panel, FrameLayout.LayoutParams(-1, -1)) }
        act.setContentView(host)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue("the tree must be attached for direction to resolve", panel.isAttachedToWindow)
        host.measure(View.MeasureSpec.makeMeasureSpec(2560, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1183, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, 2560, 1183)
        return host to panel
    }

    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)

    /** Centre x of a view in the panel's own coordinates. */
    private fun cx(v: View, root: View): Float {
        var x = v.left + v.width / 2f
        var p = v.parent as? View
        while (p != null && p !== root) { x += p.left - p.scrollX; p = p.parent as? View }
        return x
    }

    @Test fun thePanelResolvesRightToLeftAndDrawsItsLabelsOnTheRight() {
        val (host, panel) = attached()
        assertEquals("the panel resolves left to right", View.LAYOUT_DIRECTION_RTL, panel.layoutDirection)
        val row = all(panel).first { it.tag == PrayerSettingsModel.adhanRowId(Prayer.ASR) }
        assertEquals("a prayer row resolves left to right", View.LAYOUT_DIRECTION_RTL, row.layoutDirection)
        // The control belongs on the left of its row and the label on the right, or the row reads backwards on his TV.
        val knob = all(row).first { it is PrayerSwitch }
        assertTrue("the switch sits on the right of its row: ${cx(knob, row)} of ${row.width}", cx(knob, row) < row.width / 2f)
        val label = all(row).filterIsInstance<TextView>().first { it.text.toString() == "أذان العصر" }
        assertTrue("the label sits on the left of its row: ${cx(label, row)} of ${row.width}", cx(label, row) > row.width / 2f)
        // Two stepper keys keep their order: the less key is the right hand one.
        val less = all(host).first { it.tag == PrayerSettingsModel.LEAD + ".minus" }
        val more = all(host).first { it.tag == PrayerSettingsModel.LEAD + ".plus" }
        assertTrue("the less key is not to the right of the more key: ${cx(less, host)} vs ${cx(more, host)}", cx(less, host) > cx(more, host))
        // The header sits on the right of the card, and its own box is only as wide as its text, so the drawn position
        // comes from the layout direction and not from a paragraph direction the harness may resolve the other way.
        val header = all(host).filterIsInstance<TextView>().first { it.text.toString() == "إعدادات التنبيه" }
        assertTrue("the header sits on the left of the panel: ${cx(header, panel)} of ${panel.width}", cx(header, panel) > panel.width / 2f)
        assertTrue("the header box is as wide as the panel: ${header.width} of ${panel.width}", header.width < panel.width / 2f)
    }
}
