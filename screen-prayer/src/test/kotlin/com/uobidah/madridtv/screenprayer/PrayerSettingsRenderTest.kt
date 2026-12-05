package com.uobidah.madridtv.screenprayer

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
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
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp
import java.io.File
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
 * Harness renders and the clipping audit: every string on the panel, at the TV stage and at a phone in portrait. The
 * numbers in this class are measured from the drawn tree, not asserted from the layout code.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrayerSettingsRenderTest {
    private val outDir = File(System.getProperty("prayer.render.dir") ?: "build/prayer-renders").apply { mkdirs() }
    private val inkLog = ArrayList<String>()
    private val zone = ZoneId.of("Africa/Cairo")
    private val date = LocalDate.parse("2026-12-04")
    private val today = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val tomorrow = today.copy(fajr = "05:05")
    private val now: Instant = date.atTime(5, 30).atZone(zone).toInstant()

    private class Silent : PrayerAlarmSink {
        override fun set(alarm: PlannedAlarm) {}
        override fun cancel(requestCode: Int) {}
    }

    private fun build(seed: PrayerSettings, wPx: Int, hPx: Int): Pair<View, PrayerSettingsPanel> {
        val ctl = Robolectric.buildActivity(Activity::class.java).setup()
        ctl.visible()
        val act = ctl.get()
        val binder = PrayerAlertBinder(MemoryPrayerSettingsStore(seed), Silent(), { now }, zone) {
            mapOf(date to today, date.plusDays(1) to tomorrow)
        }
        binder.refresh()
        val panel = PrayerSettingsPanel(act, binder, PrayerScreenInput(now, zone, date, today, null, tomorrow, seed))
        val host = FrameLayout(act).apply {
            setBackgroundColor(Palette.bgDeep)
            val p = dp(24f)
            setPadding(p, p, p, p)
            addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        act.setContentView(host)
        idle()
        layout(host, wPx, hPx)
        return host to panel
    }

    private fun idle() = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun layout(v: View, wPx: Int, hPx: Int) {
        v.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, wPx, hPx)
    }

    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)

    private fun inkBounds(t: TextView): IntArray? {
        val m = 40
        val bmp = Bitmap.createBitmap(t.width + 2 * m, t.height + 2 * m, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        t.paint.color = t.currentTextColor
        cv.translate((m + t.compoundPaddingLeft).toFloat(), (m + t.extendedPaddingTop).toFloat())
        t.layout.draw(cv)
        var l = Int.MAX_VALUE; var r = -1; var top = Int.MAX_VALUE; var bot = -1
        val px = IntArray(bmp.width)
        for (y in 0 until bmp.height) {
            bmp.getPixels(px, 0, bmp.width, 0, y, bmp.width, 1)
            for (x in px.indices) if ((px[x] ushr 24) > 24) { if (x < l) l = x; if (x > r) r = x; if (y < top) top = y; if (y > bot) bot = y }
        }
        return if (r < 0) null else intArrayOf(l - m, r - m, top - m, bot - m)
    }

    /** No ellipsis, nothing under the kit's 16sp floor, every line inside its box, every glyph inside its view, every target 48dp. */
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
                if (view.height < lay.height + view.compoundPaddingTop + view.compoundPaddingBottom) problems.add("$label text clipped vertically: '${view.text}'")
                val b = inkBounds(view)
                if (b == null) problems.add("$label no ink: '${view.text}'")
                else {
                    inkLog.add("$label ink ${b[0]}..${b[1]} of ${view.width} '${view.text}'")
                    if (b[0] < -1 || b[1] > view.width) problems.add("$label ink outside box horizontally: '${view.text}' ${b[0]}..${b[1]} vs 0..${view.width - 1}")
                    if (b[2] < 0 || b[3] > view.height - 1) problems.add("$label ink outside box vertically: '${view.text}' ${b[2]}..${b[3]} vs 0..${view.height - 1}")
                }
            }
            val p = view.parent as? ViewGroup
            if (p != null && view !== root && p.width > 0 && (view.left < 0 || view.right > p.width)) problems.add("$label child out of parent horizontally: ${view.javaClass.simpleName} ${view.left}..${view.right} in ${p.width}")
            if (p != null && view !== root && p.height > 0 && (view.top < 0 || view.bottom > p.height)) problems.add("$label child out of parent vertically: ${view.javaClass.simpleName} ${view.top}..${view.bottom} in ${p.height}")
        }
        all(root).filter { it.isFocusable && it.isClickable }.filter { it.height < 48 * root.resources.displayMetrics.density - 1 }
            .forEach { problems.add("$label focus target under 48dp: ${it.contentDescription}") }
        File(outDir, ("ink-$label.txt").replace(' ', '_')).writeText(inkLog.joinToString("\n")); inkLog.clear()
        assertEquals(problems.joinToString("\n"), 0, problems.size)
    }

    private fun render(v: View, name: String) {
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("$name is empty", File(outDir, "$name.png").length() > 2000)
    }

    private fun dumpTree(v: View, name: String) {
        val sb = StringBuilder()
        fun walk(x: View, d: Int) {
            if (d > 8) return
            sb.append("  ".repeat(d)).append(x.javaClass.simpleName).append(" w=").append(x.width).append(" h=").append(x.height)
            if (x is TextView) sb.append(" t='").append(x.text).append('\'')
            if (x.isFocused) sb.append(" FOCUSED")
            sb.append('\n')
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i), d + 1)
        }
        walk(v, 0)
        File(outDir, "tree-$name.txt").writeText(sb.toString())
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun tv1280x720() {
        val (host, panel) = build(PrayerSettings(leadMinutes = 20, iqamaMinutes = 10), 1280, 720)
        dumpTree(host, "tv1280")
        audit(host, "tv1280 default")
        render(host, "prayer-settings-1280x720")
        // The focused look on a switch row and on a stepper key, through the same listeners the D-pad drives.
        val row = all(host).first { it.tag == PrayerSettingsModel.adhanRowId(Prayer.ASR) }
        row.onFocusChangeListener?.onFocusChange(row, true)
        val key = all(host).first { it.tag == PrayerSettingsModel.LEAD + ".plus" }
        key.onFocusChangeListener?.onFocusChange(key, true)
        layout(host, 1280, 720)
        audit(host, "tv1280 focused")
        render(host, "prayer-settings-1280x720-focused")
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun everyPrayerOffAndNoMinutesStillFits() {
        val (host, _) = build(PrayerSettings(adhanOff = Prayer.values().toSet(), leadMinutes = null, iqamaMinutes = null), 1280, 720)
        audit(host, "tv1280 all off")
        render(host, "prayer-settings-1280x720-all-off")
    }

    @Config(qualifiers = "w360dp-h779dp-xxhdpi") @Test fun phonePortrait1080x2337() {
        val (host, _) = build(PrayerSettings(leadMinutes = 20, iqamaMinutes = 10), 1080, 2337)
        assertEquals(1080, host.width)
        assertEquals(2337, host.height)
        dumpTree(host, "phone")
        audit(host, "phone 1080x2337")
        render(host, "prayer-settings-1080x2337")
    }
}
