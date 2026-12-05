package com.uobidah.madridtv.screendetails

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertTrue

/**
 * Home is on the RIGHT, away on the LEFT, whether the app resolves LTR (it is pinned LTR) or RTL.
 * The screen sets its own RTL direction, and this proves it on a view tree ATTACHED to an activity, because an
 * unattached tree lays out left to right and a render of it says nothing about the TV (docs/HARNESS-TRAPS.md).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AttachedDirectionTest {
    private val kickoff = 1_795_953_600_000L

    private fun attached(qualifiers: String, w: Int = 1280, h: Int = 720): DetailsScreen {
        RuntimeEnvironment.setQualifiers(qualifiers)
        // The host manifest sets supportsRtl=true (app/src/main/AndroidManifest.xml); the test application does not inherit it.
        androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>().let { it.applicationInfo.flags = it.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL }
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        act.applicationInfo.flags = act.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val s = DetailsScreen(act)
        act.setContentView(s, ViewGroup.LayoutParams(w, h))
        assertTrue(s.isAttachedToWindow, "the tree must be attached for direction to resolve")
        s.open(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)))
        s.show(DataResult.Ok(Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("finished")))), statsAsOfMs = kickoff, nowMs = kickoff + 100 * 60_000L)
        fun lay() { s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); s.layout(0, 0, w, h) }
        lay(); force(s); lay(); force(s); lay()
        return s
    }
    private fun force(v: View) { v.forceLayout(); if (v is ViewGroup) for (i in 0 until v.childCount) force(v.getChildAt(i)) }

    private fun texts(v: View, out: MutableList<TextView> = ArrayList()): List<TextView> {
        if (v is TextView) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }
    /** Centre x of a view in the screen's own coordinates. */
    private fun cx(v: View, root: View): Float {
        var x = v.left + v.width / 2f
        var p = v.parent as? View
        while (p != null && p !== root) { x += p.left - p.scrollX; p = p.parent as? View }
        return x
    }
    private fun at(s: DetailsScreen, text: String) = texts(s).first { it.text.toString() == text }

    private fun check(qualifiers: String, w: Int = 1280, h: Int = 720) {
        val s = attached(qualifiers, w, h)
        // The goal rows start with the minute; the same names also appear in the teams block, which this must not pick up.
        val home = texts(s).first { it.text.toString().startsWith("23") && it.text.toString().contains("كالفرت لوين") }
        val away = texts(s).first { it.text.toString().contains("محمد صلاح") && it.text.toString().contains("45") }
        assertTrue(cx(home, s) > cx(away, s), "$qualifiers: the home scorer (Everton) is right of the away scorer: home=${cx(home, s)} away=${cx(away, s)} dir=${s.details.layoutDirection} w=${s.width} homeW=${home.width} awayW=${away.width}")
        assertTrue(cx(at(s, "إيفرتون"), s) > cx(at(s, "ليفربول"), s), "$qualifiers: the home club name is right of the away club name")
        // Possession in the finished sample: home 34, away 66. Home value must be the right-hand one.
        s.details.selectTab(1); force(s)
        s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); s.layout(0, 0, w, h)
        force(s); s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); s.layout(0, 0, w, h)
        val homeValue = texts(s).first { it.text.toString() == "34%" }
        val awayValue = texts(s).first { it.text.toString() == "66%" }
        assertTrue(cx(homeValue, s) > cx(awayValue, s), "$qualifiers: home possession (34%) is right of away possession (66%)")
    }

    @Test fun homeIsRightWhenTheAppResolvesLtr() = check("en-w960dp-h540dp-land-tvdpi")
    @Test fun homeIsRightWhenTheAppResolvesRtl() = check("ar-w960dp-h540dp-land-tvdpi")
    /**
     * His television's own shape: 2560x1183 at density 1.625, which is 1575 x 728 dp. The direction must hold at the
     * density and the pixel size his screen actually has, not only on tvdpi.
     *
     * This used to run 1920x1080 at 640dp across and density 3.0, on the belief that the TV reports itself that way. It
     * does not, and on that shape both goal rows collapse to the full width and land on the same centre, so the
     * assertion could not tell a direction failure from that collapse. A shape his device cannot present proves nothing
     * about his device.
     */
    @Test fun homeIsRightOnHisTvShape() = check("ar-w1575dp-h728dp-260dpi", 2560, 1183)
}
