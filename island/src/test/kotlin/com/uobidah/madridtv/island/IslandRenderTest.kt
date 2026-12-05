package com.uobidah.madridtv.island

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** HARNESS RENDERS, not device screenshots: every state, left column large and focused, right column small and at rest. */
abstract class IslandRenderBase(private val pxW: Int, private val pxH: Int) {
    private val act = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val d get() = act.resources.displayMetrics.density

    private val states: List<Pair<String, IslandState>> = listOf(
        "live score" to IslandState.LiveScore("k", "ريال مدريد", "مانشستر يونايتد", 2, 1, "67", "دوري أبطال أوروبا", false, null),
        "live score offline" to IslandState.LiveScore("k", "ريال مدريد", "مانشستر يونايتد", 2, 1, null, null, true, "20:40"),
        "goal" to IslandState.Goal("k", "ريال مدريد", "مانشستر يونايتد", 2, 1, "ريال مدريد", "بيلينغهام", "45+2", 0),
        "kickoff" to IslandState.Moment(IslandState.Moment.Kind.KICKOFF, "k", "ريال مدريد", "مانشستر يونايتد", null, null, 0),
        "full time" to IslandState.Moment(IslandState.Moment.Kind.FULL_TIME, "k", "ريال مدريد", "مانشستر يونايتد", 2, 1, 0),
        "audio" to IslandState.Audio("سورة الإخلاص", "مشاري العفاسي", 754_000, 2_710_000, true),
        "prayer now" to IslandState.PrayerNow("العصر", "14:40"),
        "prayer soon" to IslandState.PrayerSoon("العصر", "14:40", 750_000, 900_000),
        "longest club names" to IslandState.LiveScore("k", "ديبورتيفو ألافيس", "الاتحاد السكندري للمصارعة", 12, 10, "90+7", "كأس العالم تحت 17 سنة", false, null)
    )

    private fun draw(v: IslandView, room: Int, c: Canvas, x: Int, y: Int): Int {
        val host = FrameLayout(act)
        host.addView(v, FrameLayout.LayoutParams(room, FrameLayout.LayoutParams.WRAP_CONTENT))
        host.measure(View.MeasureSpec.makeMeasureSpec(room, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        host.layout(0, 0, host.measuredWidth, host.measuredHeight)
        c.save(); c.translate(x.toFloat(), y.toFloat()); host.draw(c); c.restore()
        return host.measuredHeight
    }

    fun render(name: String) {
        val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#FF060A18"))
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF94A1C0"); textSize = 12f * d }
        val room = (558 * d).toInt()
        val colX = intArrayOf((24 * d).toInt(), (24 * d + room + 48 * d).toInt())
        var y = (24 * d).toInt()
        c.drawText("HARNESS RENDER ${pxW}x$pxH, left: large + focused, right: small + rest, room 558dp", colX[0].toFloat(), y.toFloat(), label)
        y += (16 * d).toInt()
        for ((n, s) in states) {
            c.drawText(n, colX[0].toFloat(), y.toFloat() + 10 * d, label)
            y += (14 * d).toInt()
            val h1 = draw(IslandView(act, IslandSize.LARGE).apply { maxWidthPx = room; bind(s); focusedState = true }, room, c, colX[0], y)
            val h2 = draw(IslandView(act, IslandSize.SMALL).apply { maxWidthPx = room; bind(s); focusedState = false }, room, c, colX[1], y)
            y += maxOf(h1, h2) + (6 * d).toInt()
        }
        assertTrue("render ran past the bottom: $y of $pxH", y <= pxH)
        val dir = File("build/outputs/render").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class IslandRender1280Test : IslandRenderBase(1280, 720) { @Test fun render() = render("harness_island_1280x720") }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-hdpi-notouch")
class IslandRender1920Test : IslandRenderBase(1920, 1080) { @Test fun render() = render("harness_island_1920x1080") }
