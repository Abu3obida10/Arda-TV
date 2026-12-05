package com.uobidah.madridtv.screenhome

import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.PrayerTimes
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * The floor on the prayer panel, held by a test so the next edit cannot quietly go under it.
 *
 * Every text the panel draws is at least [FLOOR_SP], and nothing on it is cut. The panel's band comes from
 * HomeModelBuilder at 15:50, so the frame agrees with the app rather than with a list typed into the test.
 */
abstract class PrayerPanelFloorBase : HomeRenderBase() {
    protected val FLOOR_SP = 16f

    private val times = PrayerTimes("05:03", "06:33", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", "04 Dec 2026", "24-06-1448")

    /** 15:50:12 on 4 December, Cairo. */
    private val at1550 = java.time.LocalDateTime.of(2026, 12, 4, 15, 50, 12)
        .toInstant(java.time.ZoneOffset.ofHours(2)).toEpochMilli()

    private val built = HomeModelBuilder.build(
        HomeInput(
            nowMs = at1550, tzOffsetMinutes = 120, favourites = emptyList(),
            matches = DataResult.Failure(FailureReason.NO_DATA, "not read here"),
            prayer = DataResult.Ok(times),
            weather = DataResult.Failure(FailureReason.NO_DATA, "not read here")
        )
    )

    protected val m = model.copy(
        status = StatusModel("الجمعة 4 ديسمبر 2026 م", "24 جمادى الآخرة 1448 هـ", false, "3:50:12 م", "15:50:12"),
        prayer = built.prayer
    )

    private fun allText(v: View, out: MutableList<TextView> = ArrayList()): List<TextView> {
        if (v is TextView) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) allText(v.getChildAt(i), out)
        return out
    }

    protected fun screen(): View {
        val v = HomeScreenView(ctx)
        v.bind(m, HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.layoutOnly(v, pxW, pxH)
        return v
    }

    protected fun panel(v: View): View {
        val title = allText(v).firstOrNull { it.text.toString() == HomeText.PRAYER_TITLE }
            ?: error("the prayer panel drew no title")
        return title.parent as View
    }

    protected fun textsIn(p: View): List<TextView> = allText(p)

    /** What is wrong with the panel's own text, measured on the views that draw it. */
    protected fun faults(p: View): List<String> {
        val out = ArrayList<String>()
        val scaled = ctx.resources.displayMetrics.scaledDensity
        for (tv in allText(p)) {
            val sp = tv.textSize / scaled
            if (sp < FLOOR_SP - 0.01f) out += "under the floor: \"" + tv.text + "\" sp=" + "%.1f".format(sp)
            val l = tv.layout ?: continue
            var wmax = 0f
            for (i in 0 until l.lineCount) wmax = maxOf(wmax, l.getLineWidth(i))
            if (wmax > tv.width + 1) out += "wider than its box: \"" + tv.text + "\" w=" + wmax.toInt() + " box=" + tv.width
            if (l.height > tv.height) out += "taller than its box: \"" + tv.text + "\" need=" + l.height + " box=" + tv.height
        }
        return out
    }

    protected fun shoot(v: View, name: String) {
        val bmp = HomeAudit.render(v, pxW, pxH)
        val out = File("build/home-shots").apply { mkdirs() }
        FileOutputStream(File(out, name + ".png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/** His window: 2560x1183 at density 1.625, where the design is drawn at its own size. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1575dp-h728dp-260dpi-notouch")
class PrayerPanelFloorTest : PrayerPanelFloorBase() {
    override val pxW = 2560
    override val pxH = 1183

    @Test fun everyTextOnThePrayerPanelIsAtTheFloor() {
        val v = screen()
        shoot(v, "prayer_cell_twolines_${pxW}x${pxH}_harness")
        val p = panel(v)
        assertTrue("the panel drew no text at all", textsIn(p).isNotEmpty())
        val f = faults(p)
        assertTrue("the prayer panel: " + f.joinToString("\n"), f.isEmpty())
    }

    @Test fun theLitCellDrawsThePrayerWithItsTimeAndTheCountdown() {
        val v = screen()
        val pr = m.prayer as PrayerModel.Ready
        val cd = textsIn(panel(v)).firstOrNull { it.text.toString().startsWith(HomeText.PRAYER_REMAINING) }
            ?: error("the lit cell drew no countdown")
        val cell = cd.parent as ViewGroup
        fun latin(t: String) = t.map { ch -> if (ch in '\u0660'..'\u0669') ('0' + (ch - '\u0660')) else ch }.joinToString("")
        val lines = textsIn(cell).map { latin(it.text.toString()) }
        assertTrue("the lit cell draws " + lines.size + " lines: " + lines, lines.size == 2)
        val lit = pr.cells.first { it.next }
        assertTrue("the first line must be the prayer with its time, it is " + lines[0], lines[0] == lit.name + " " + lit.timeText)
        // The kit prints the countdown in Arabic-Indic digits, so the comparison is made on the digits rather than on
        // the model's own HH:MM:SS.
        assertTrue("the second line must be the countdown, it is " + lines[1], latin(lines[1]) == HomeText.PRAYER_REMAINING + " " + pr.countdown)
    }

    /** Measurement only: what the same two lines would need at 18 sp. No size is changed here. */
    @Test fun whatEighteenSpWouldNeed() {
        val v = screen()
        val p = panel(v)
        val cell = textsIn(p).firstOrNull { it.text.toString().startsWith(HomeText.PRAYER_REMAINING) }?.parent as? View
            ?: error("the lit cell drew no countdown")
        val d = ctx.resources.displayMetrics.density
        val innerW = cell.width
        val pr = m.prayer as PrayerModel.Ready
        var worst = 0f
        for (c in pr.cells) {
            val line = HV.text(ctx, c.name + " " + c.timeText, 18f, 0, true)
            line.measure(View.MeasureSpec.makeMeasureSpec(innerW, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            line.layout(0, 0, line.measuredWidth, line.measuredHeight)
            var wmax = 0f
            val l = line.layout
            for (i in 0 until (l?.lineCount ?: 0)) wmax = maxOf(wmax, l!!.getLineWidth(i))
            worst = maxOf(worst, wmax)
        }
        val l2 = HV.digits(ctx, HomeText.PRAYER_REMAINING + " " + pr.countdown, 18f, 0)
        l2.measure(View.MeasureSpec.makeMeasureSpec(innerW, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        l2.layout(0, 0, l2.measuredWidth, l2.measuredHeight)
        val l1h = HV.heightAt(HV.text(ctx, "x", 18f, 0, true), innerW)
        val stack = l1h + l2.measuredHeight
        println(
            "EIGHTEEN cellW=" + (innerW / d).toInt() + " cellH=" + (cell.height / d).toInt() +
                " worstLine1=" + (worst / d).toInt() + " over=" + ((worst - innerW) / d).toInt() +
                " countdownW=" + (l2.measuredWidth / d).toInt() +
                " stackedH=" + (stack / d).toInt() + " needsCellH=" + Math.ceil((stack / d).toDouble()).toInt() +
                " cellHSpare=" + ((cell.height - stack) / d).toInt()
        )
    }
}
