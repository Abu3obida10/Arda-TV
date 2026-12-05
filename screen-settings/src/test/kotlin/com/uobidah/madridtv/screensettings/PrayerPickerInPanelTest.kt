package com.uobidah.madridtv.screensettings

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.MemoryPrayerSettingsStore
import com.uobidah.madridtv.dataprayerweather.PlannedAlarm
import com.uobidah.madridtv.dataprayerweather.PrayerAlarmSink
import com.uobidah.madridtv.dataprayerweather.PrayerAlertBinder
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.screenprayer.PrayerScreenInput
import com.uobidah.madridtv.screenprayer.PrayerSettingsPanel
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The real prayer sounds picker, built by its own module, inside this screen's panel box. It was approved at the full
 * 1558.5x720 stage; here it gets the panel's inner box, which is narrower and shorter, so every string is checked for
 * ellipsis, for clipping, and for ink outside its own box, and the box it actually got is asserted rather than assumed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PrayerPickerInPanelTest {
    private val outDir = File(System.getProperty("settings.render.dir") ?: "build/renders").apply { mkdirs() }
    private val zone = ZoneId.of("Africa/Cairo")
    private val date = LocalDate.parse("2026-12-04")
    private val today = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val tomorrow = today.copy(fajr = "05:05")
    private val now: Instant = date.atTime(5, 30).atZone(zone).toInstant()
    private val inkLog = ArrayList<String>()

    private class Silent : PrayerAlarmSink {
        override fun set(alarm: PlannedAlarm) {}
        override fun cancel(requestCode: Int) {}
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)

    private fun layout(v: View, w: Int, h: Int) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
    }

    private fun picker(act: Activity): PrayerSettingsPanel {
        val seed = PrayerSettings(leadMinutes = 20, iqamaMinutes = 10)
        val binder = PrayerAlertBinder(MemoryPrayerSettingsStore(seed), Silent(), { now }, zone) {
            mapOf(date to today, date.plusDays(1) to tomorrow)
        }
        binder.refresh()
        return PrayerSettingsPanel(act, binder, PrayerScreenInput(now, zone, date, today, null, tomorrow, seed))
    }

    private fun inkBounds(t: TextView): IntArray? {
        val m = 40
        val bmp = Bitmap.createBitmap(t.width + 2 * m, t.height + 2 * m, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        t.paint.color = t.currentTextColor
        cv.translate((m + t.compoundPaddingLeft).toFloat(), (m + t.extendedPaddingTop).toFloat())
        t.layout.draw(cv)
        var l = Int.MAX_VALUE
        var r = -1
        var top = Int.MAX_VALUE
        var bot = -1
        val px = IntArray(bmp.width)
        for (y in 0 until bmp.height) {
            bmp.getPixels(px, 0, bmp.width, 0, y, bmp.width, 1)
            for (x in px.indices) if ((px[x] ushr 24) > 24) { if (x < l) l = x; if (x > r) r = x; if (y < top) top = y; if (y > bot) bot = y }
        }
        return if (r < 0) null else intArrayOf(l - m, r - m, top - m, bot - m)
    }

    private fun audit(root: View, label: String) {
        val problems = ArrayList<String>()
        val scaled = root.resources.displayMetrics.scaledDensity
        all(root).forEach { view ->
            if (view is TextView && view.width > 0 && view.visibility == View.VISIBLE) {
                val lay = view.layout ?: run { problems.add("$label no layout: '${view.text}'"); return@forEach }
                for (i in 0 until lay.lineCount) {
                    if (lay.getEllipsisCount(i) > 0) problems.add("$label ellipsis: '${view.text}'")
                    val w = view.paint.measureText(view.text.toString(), lay.getLineStart(i), lay.getLineEnd(i)).toFloat()
                    val avail = view.width - view.compoundPaddingLeft - view.compoundPaddingRight
                    if (w > avail + 1f) problems.add("$label line wider than content: '${view.text}' $w > $avail")
                }
                if (view.textSize / scaled < Type.MIN - 0.01f) problems.add("$label text under 16sp: '${view.text}' ${view.textSize / scaled}")
                if (view.height < lay.height + view.compoundPaddingTop + view.compoundPaddingBottom) problems.add("$label clipped vertically: '${view.text}'")
                val b = inkBounds(view)
                if (b == null) problems.add("$label no ink: '${view.text}'")
                else {
                    inkLog.add("$label ink ${b[0]}..${b[1]} of ${view.width} '${view.text}'")
                    if (b[0] < -1 || b[1] > view.width) problems.add("$label ink outside box horizontally: '${view.text}' ${b[0]}..${b[1]} vs 0..${view.width - 1}")
                    if (b[2] < 0 || b[3] > view.height - 1) problems.add("$label ink outside box vertically: '${view.text}' ${b[2]}..${b[3]} vs 0..${view.height - 1}")
                }
            }
            val parent = view.parent as? ViewGroup
            if (parent != null && view !== root && parent.width > 0 && (view.left < 0 || view.right > parent.width)) problems.add("$label child out of parent: ${view.javaClass.simpleName}")
            if (parent != null && view !== root && parent.height > 0 && (view.top < 0 || view.bottom > parent.height)) problems.add("$label child out of parent vertically: ${view.javaClass.simpleName} ${view.top}..${view.bottom} in ${parent.height}")
        }
        File(outDir, ("picker-ink-$label.txt").replace(' ', '_')).writeText(inkLog.joinToString("\n"))
        inkLog.clear()
        assertEquals(problems.joinToString("\n"), 0, problems.size)
    }

    /** The picker in the full-stage page layer: the whole stage, no inset, no hairline, no clip. */
    private fun runFullStage(stageW: Int, stageH: Int, tag: String) {
        val ctl = Robolectric.buildActivity(Activity::class.java).setup()
        ctl.visible()
        val act = ctl.get()
        val v = SettingsView(act, Settings(MemoryStore()), {}, {}, SectionId.PRAYER)
        act.setContentView(v)
        layout(v, stageW, stageH)
        idle()
        val row = all(v).first { it.tag == Destination.PRAYER_SOUNDS }
        val panel = picker(act)
        v.openPanel(panel, row, fullStage = true)
        settle()
        layout(v, stageW, stageH)
        settle()

        // The box the picker actually got, measured, not assumed.
        assertEquals("the picker gets the whole stage across at $tag", stageW, panel.width)
        assertEquals("and the whole stage down", stageH, panel.height)
        assertTrue("the picker's height inside the panel at $tag: ${panel.height}", panel.height > 0)
        val bmp = Bitmap.createBitmap(stageW, stageH, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(outDir, "picker-full-stage-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(outDir, "picker-full-stage-$tag.png").length() > 2000)
        audit(panel, tag)
    }

    /** The same picker in a plain container: the isolation that showed the panel box was too short, kept as the record. */
    private fun control(w: Int, h: Int, tag: String) {
        val ctl = Robolectric.buildActivity(Activity::class.java).setup()
        ctl.visible()
        val act = ctl.get()
        val panel = picker(act)
        val host = android.widget.FrameLayout(act)
        host.addView(panel, android.widget.FrameLayout.LayoutParams(w, h))
        act.setContentView(host)
        layout(host, w + 40, h + 40)
        idle()
        layout(host, w + 40, h + 40)
        assertEquals("the picker got the box it was given at $tag", w, panel.width)
        assertEquals("and the height it was given", h, panel.height)
        audit(panel, tag)
    }

    @Test
    @Config(qualifiers = "w1559dp-h720dp-mdpi-notouch")
    fun pickerAtTheFullApprovedStage() = control(1558, 720, "control-full-stage")

    @Test
    @Config(qualifiers = "w1559dp-h720dp-mdpi-notouch")
    fun pickerAtThePanelsWidthWithFullHeight() = control(1389, 720, "control-panel-width")

    @Test
    @Config(qualifiers = "w1559dp-h720dp-mdpi-notouch")
    fun pickerInTheFullStageLayerAtHisStage() = runFullStage(1559, 720, "tv1559x720")

    @Test
    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch")
    fun pickerInTheFullStageLayerAt1280() = runFullStage(1280, 720, "tv1280x720")
}
