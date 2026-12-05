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
import com.uobidah.madridtv.dataprayerweather.PrayerMinuteSlot
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import com.uobidah.madridtv.dataprayerweather.PrayerSoundSlot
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

    /**
     * The iqama sounds: that is the state the app enters, because every iqama entry in the catalog ships in the APK and
     * the alarm plays the file the plan carried. The harness used to default to silence, a state no host produces, so
     * every screenshot we reviewed showed an iqama that would never ring. Pass false only to draw that impossible state.
     */
    private fun build(seed: PrayerSettings, wPx: Int, hPx: Int, iqamaSound: Boolean = true): Pair<View, PrayerSettingsPanel> {
        val ctl = Robolectric.buildActivity(Activity::class.java).setup()
        ctl.visible()
        val act = ctl.get()
        val binder = PrayerAlertBinder(MemoryPrayerSettingsStore(seed), Silent(), { now }, zone) {
            mapOf(date to today, date.plusDays(1) to tomorrow)
        }
        binder.refresh()
        val panel = PrayerSettingsPanel(act, binder, PrayerScreenInput(now, zone, date, today, null, tomorrow, seed, iqamaSound))
        val host = FrameLayout(act).apply {
            setBackgroundColor(Palette.bgDeep)
            val p = dp(24f)
            setPadding(p, p, p, p)
            // The panel is placed on the whole stage, as the host places it, so its own vertical centring shows.
            addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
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

    /** Centre x of a view in [root]'s own coordinates: the drawn position, not the layout intent. */
    private fun cx(v: View, root: View): Float {
        var x = v.left + v.width / 2f
        var p = v.parent as? View
        while (p != null && p !== root) { x += p.left - p.scrollX; p = p.parent as? View }
        return x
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

    /** The nearest ancestor that draws a surface of its own: the row, the chip, the card. */
    private fun surfaceOf(v: View): View? {
        var cur = v.parent as? View
        while (cur != null) {
            if (cur.background != null) return cur
            cur = cur.parent as? View
        }
        return null
    }

    /** Where [v] sits inside [root], in root's own coordinates. Read from the window, so a translation counts too. */
    private fun offsetIn(v: View, root: View): Pair<Int, Int> {
        val a = IntArray(2)
        val b = IntArray(2)
        v.getLocationInWindow(a)
        root.getLocationInWindow(b)
        return (a[0] - b[0]) to (a[1] - b[1])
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
                    // A wrapped line never ends on a bare separator: the dot travels with the item it introduces.
                    val drawn = view.text.toString().substring(lay.getLineStart(i), lay.getLineEnd(i)).trim()
                    if (drawn.endsWith("·")) problems.add("$label a line ends on a bare separator: '$drawn'")
                    // The layout's own line width is what the device wraps and ellipsizes by; the drawn ink is
                    // checked separately below, which is where a face that paints past its advance shows up.
                    val w = lay.getLineWidth(i)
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
                    // A string that fits its own box can still sit on the row's edge: the drawn ink is checked against the
                    // inner bounds of the surface it is printed on, so a padding change that pushes a word out fails here
                    // instead of being noticed on a television.
                    val surface = surfaceOf(view)
                    if (surface != null) {
                        val (ox, oy) = offsetIn(view, surface)
                        val left = ox + b[0]
                        val right = ox + b[1]
                        val top = oy + b[2]
                        val bottom = oy + b[3]
                        val inLeft = surface.paddingLeft
                        val inRight = surface.width - surface.paddingRight
                        val inTop = surface.paddingTop
                        val inBottom = surface.height - surface.paddingBottom
                        if (left < inLeft || right > inRight || top < inTop || bottom > inBottom) {
                            problems.add("$label ink outside its surface's inner bounds: '${view.text}' ink $left..$right x $top..$bottom vs inner $inLeft..$inRight x $inTop..$inBottom")
                        }
                    }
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

    /** Fajr on a recording of its own, the state he has to be able to see without reading twice. */
    private val fajrOwn = PrayerSettings(soundOverrides = mapOf(Prayer.FAJR to mapOf(PrayerSoundSlot.ADHAN to "murattal")))

    /**
     * The sounds page in the three states he will judge it on: the default every prayer follows, one prayer on its own
     * file, and the picker open. Rendered at his window first, then at 1280 by 720.
     */
    @Config(qualifiers = "w1558dp-h720dp-263dpi") @Test fun hisWindowSoundsPage() {
        val (host, panel) = build(PrayerSettings(), 2560, 1183)
        panel.showSounds()
        idle(); layout(host, 2560, 1183)
        dumpTree(host, "tv2560-sounds-default")
        audit(host, "his window sounds default")
        render(host, "prayer-sounds-2560x1183-default")

        val (own, ownPanel) = build(fajrOwn, 2560, 1183)
        ownPanel.showSounds(Prayer.FAJR)
        idle(); layout(own, 2560, 1183)
        dumpTree(own, "tv2560-sounds-own")
        audit(own, "his window sounds own")
        render(own, "prayer-sounds-2560x1183-own")

        val (pick, pickPanel) = build(fajrOwn, 2560, 1183)
        pickPanel.showSounds(Prayer.FAJR)
        pickPanel.openPicker(PrayerSoundSlot.ADHAN)
        idle(); layout(pick, 2560, 1183)
        dumpTree(pick, "tv2560-sounds-picker")
        audit(pick, "his window sounds picker")
        render(pick, "prayer-sounds-2560x1183-picker")
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun soundsPage1280x720() {
        val (host, panel) = build(PrayerSettings(), 1280, 720)
        panel.showSounds()
        idle(); layout(host, 1280, 720)
        dumpTree(host, "tv1280-sounds-default")
        audit(host, "tv1280 sounds default")
        render(host, "prayer-sounds-1280x720-default")

        val (own, ownPanel) = build(fajrOwn, 1280, 720)
        ownPanel.showSounds(Prayer.FAJR)
        idle(); layout(own, 1280, 720)
        dumpTree(own, "tv1280-sounds-own")
        audit(own, "tv1280 sounds own")
        render(own, "prayer-sounds-1280x720-own")

        val (pick, pickPanel) = build(fajrOwn, 1280, 720)
        pickPanel.showSounds(Prayer.FAJR)
        pickPanel.openPicker(PrayerSoundSlot.ADHAN)
        idle(); layout(pick, 1280, 720)
        dumpTree(pick, "tv1280-sounds-picker")
        audit(pick, "tv1280 sounds picker")
        render(pick, "prayer-sounds-1280x720-picker")
    }

    /** A phone in portrait has to hold the whole page too, picker open, or the sounds would be a TV-only setting. */
    @Config(qualifiers = "w360dp-h779dp-xxhdpi") @Test fun phoneSoundsPage() {
        val (host, panel) = build(fajrOwn, 1080, 2337)
        panel.showSounds(Prayer.FAJR)
        panel.openPicker(PrayerSoundSlot.ADHAN)
        idle(); layout(host, 1080, 2337)
        dumpTree(host, "phone-sounds")
        audit(host, "phone sounds")
        render(host, "prayer-sounds-1080x2337")
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun everyPrayerOffAndNoMinutesStillFits() {
        val (host, _) = build(PrayerSettings(adhanOff = Prayer.values().toSet(), leadMinutes = null, iqamaMinutes = null), 1280, 720)
        audit(host, "tv1280 all off")
        render(host, "prayer-settings-1280x720-all-off")
    }

    /**
     * His own window: a 1558.5 by 720 box on a 2560 by 1183 canvas, which is density 1.6425. That is the only size
     * that matters, so it is rendered and audited first.
     */
    @Config(qualifiers = "w1558dp-h720dp-263dpi") @Test fun hisWindow2560x1183() {
        val (host, _) = build(PrayerSettings(), 2560, 1183)
        assertEquals(2560, host.width)
        assertEquals(1183, host.height)
        dumpTree(host, "tv2560-his")
        // The drawn tree, not the intent: on his TV the label sits on the right of its row and the switch on the left.
        val row = all(host).first { it.tag == PrayerSettingsModel.adhanRowId(Prayer.ASR) }
        val knob = all(row).first { it is PrayerSwitch }
        val label = all(row).filterIsInstance<TextView>().first { it.text.toString() == "أذان العصر" }
        assertTrue("the label is not on the right of its row: ${cx(label, row)} of ${row.width}", cx(label, row) > row.width / 2f)
        assertTrue("the switch is not on the left of its row: ${cx(knob, row)} of ${row.width}", cx(knob, row) < row.width / 2f)
        audit(host, "his window 2560x1183")
        render(host, "prayer-settings-2560x1183")
    }

    /**
     * The iqama row once the host plays the bundled tone: the words follow what the host reports, so this is the same
     * panel with the one flag the host sets at iqama time.
     */
    @Config(qualifiers = "w1558dp-h720dp-263dpi") @Test fun theIqamaRowSaysItWillSoundWhenTheHostPlaysTheTone() {
        val (host, _) = build(PrayerSettings(), 2560, 1183, iqamaSound = true)
        val iqama = all(host).filterIsInstance<TextView>().first { it.text.toString().contains("الإقامة ") && it.text.toString().contains("·") }
        assertTrue("the row still says there is no sound: '${iqama.text}'", iqama.text.contains(PrayerSettingsModel.IQAMA_SOUND))
        assertTrue("the row still says there is no sound: '${iqama.text}'", !iqama.text.contains(PrayerSettingsModel.IQAMA_SILENT))
        dumpTree(host, "tv2560-his-iqama-tone")
        audit(host, "his window 2560x1183 iqama tone")
        render(host, "prayer-settings-2560x1183-iqama-tone")
    }

    /**
     * 1920x1080: the pair under the three switch cards keeps their card width and is centred in the band, so the two
     * lines look like one grid rather than a full line and a short one.
     */
    @Config(qualifiers = "w1280dp-h720dp-240dpi") @Test fun theSwitchPairIsCentredAt1920x1080() {
        val (host, _) = build(PrayerSettings(), 1920, 1080)
        assertEquals(1920, host.width)
        assertEquals(1080, host.height)
        val asr = all(host).first { it.tag == PrayerSettingsModel.adhanRowId(Prayer.ASR) }
        val maghrib = all(host).first { it.tag == PrayerSettingsModel.adhanRowId(Prayer.MAGHRIB) }
        val isha = all(host).first { it.tag == PrayerSettingsModel.adhanRowId(Prayer.ISHA) }
        assertEquals("the pair is not the width of a card in the full line", asr.width.toDouble(), maghrib.width.toDouble(), 2.0)
        assertEquals("the pair is not the width of a card in the full line", asr.width.toDouble(), isha.width.toDouble(), 2.0)
        val middle = (cx(maghrib, host) + cx(isha, host)) / 2f
        assertTrue("the pair is not centred in the band: $middle of ${host.width}", kotlin.math.abs(middle - host.width / 2f) <= 3f)
        dumpTree(host, "tv1920")
        audit(host, "1920x1080")
        render(host, "prayer-settings-1920x1080")
    }

    /**
     * The same canvas at density 2 is only 591dp tall, the shortest stage the panel can meet. The compact sizes have to
     * fit there as well, or a denser screen would clip its last row.
     */
    @Config(qualifiers = "w1280dp-h591dp-320dpi") @Test fun theSameCanvasAtDensityTwoStillFits() {
        val (host, _) = build(PrayerSettings(), 2560, 1183)
        dumpTree(host, "tv2560-density2")
        audit(host, "tv2560 density 2")
        render(host, "prayer-settings-2560x1183-density2")
    }

    /**
     * A prayer on its own minutes: the alert at twenty minutes instead of the default ten, and the iqama switched off for
     * that prayer alone. Both rows print his number, that it is his own, and the clock that number produces.
     */
    private val maghribOwnMinutes = PrayerSettings()
        .withMinutes(Prayer.MAGHRIB, PrayerMinuteSlot.ALERT, 20)
        .withMinutes(Prayer.MAGHRIB, PrayerMinuteSlot.IQAMA, null)

    @Config(qualifiers = "w1558dp-h720dp-263dpi") @Test fun hisWindowPrayerMinutesPage() {
        val (host, panel) = build(maghribOwnMinutes, 2560, 1183)
        panel.showSounds(Prayer.MAGHRIB)
        idle(); layout(host, 2560, 1183)
        dumpTree(host, "tv2560-minutes-own")
        audit(host, "his window minutes own")
        render(host, "prayer-minutes-2560x1183")
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun prayerMinutesPage1280x720() {
        val (host, panel) = build(maghribOwnMinutes, 1280, 720)
        panel.showSounds(Prayer.MAGHRIB)
        idle(); layout(host, 1280, 720)
        dumpTree(host, "tv1280-minutes-own")
        audit(host, "tv1280 minutes own")
        render(host, "prayer-minutes-1280x720")
    }

    /**
     * And the same page on a phone, with one sound of its own as well: a prayer carrying a change key and a way back on
     * the same row is the widest control the page has, so it is the one that has to fit.
     */
    @Config(qualifiers = "w360dp-h779dp-xxhdpi") @Test fun phoneMinutesPage() {
        val seed = maghribOwnMinutes.withSound(Prayer.MAGHRIB, PrayerSoundSlot.ADHAN, "murattal")
        val (host, panel) = build(seed, 1080, 2337)
        panel.showSounds(Prayer.MAGHRIB)
        idle(); layout(host, 1080, 2337)
        dumpTree(host, "phone-minutes-own")
        audit(host, "phone minutes own")
        render(host, "prayer-minutes-1080x2337")
    }

    /**
     * The stage the settings lane hosts on: 1559 by 720. The settings page and the sounds page are both audited here, so
     * every string is checked against the inner bounds of the surface it is printed on at the width the host gives it.
     */
    @Config(qualifiers = "w1559dp-h720dp-mdpi-notouch") @Test fun hisHostWindow1559x720() {
        val (host, _) = build(PrayerSettings(leadMinutes = 20, iqamaMinutes = 10), 1559, 720)
        assertEquals(1559, host.width)
        assertEquals(720, host.height)
        dumpTree(host, "host1559-settings")
        audit(host, "host 1559x720 settings")
        render(host, "prayer-settings-1559x720")

        val (sounds, soundsPanel) = build(fajrOwn, 1559, 720)
        soundsPanel.showSounds()
        idle(); layout(sounds, 1559, 720)
        dumpTree(sounds, "host1559-sounds")
        audit(sounds, "host 1559x720 sounds")
        render(sounds, "prayer-sounds-1559x720")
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
