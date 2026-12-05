package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A player row's rank belongs to the number beside it, so the distance between the two is a fixed small bound, not a
 * consequence of how much spare width the name field happened to take. Measured on the frame before this rule the chip
 * sat 654 px from its own name at 2532 wide; this is the assertion that stops it drifting back, on every player row and
 * at both of the windows the block is drawn for.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RankBesideValueTest {

    private val key = "2026-12-06|15:15|athletic-club|real-madrid"
    private val millis = java.time.Instant.parse("2026-12-06T15:15:00Z").toEpochMilli()

    private fun card() = Fixtures.card(
        Fixtures.live(LiveStatus.NOT_STARTED, null, null).copy(
            matchKey = key, date = "2026-12-06", kickoffUtcMs = millis,
            homeAr = "أتلتيك بلباو", awayAr = "ريال مدريد", competitionAr = "الدوري الإسباني"
        )
    ).copy(
        matchKey = key, kickoffUtcMs = millis, competitionAr = "الدوري الإسباني", roundAr = null,
        homeNameAr = "أتلتيك بلباو", awayNameAr = "ريال مدريد", homeSlug = "athletic-club", awaySlug = "real-madrid"
    )

    private fun walk(v: View, out: MutableList<TextView>) {
        if (v is TextView) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), out)
    }

    @Test
    fun everyRankHugsTheNumberItQualifies() {
        for ((w, h, q) in listOf(
            Triple(2532, 0, "w1575dp-h728dp-land-260dpi"),
            Triple(1280, 720, "w960dp-h540dp-tvdpi")
        )) {
            RuntimeEnvironment.setQualifiers(q)
            val ctx = ApplicationProvider.getApplicationContext<Application>()
            ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
            val v = DetailsView(ctx)
            v.bind(
                DetailsModel.build(
                    card(),
                    DataResult.Ok(Fixtures.bareDetails().copy(matchKey = key, kickoffUtcMs = millis)),
                    teamStats = TeamStatsFixtures.fullWithPenalties
                )
            )
            repeat(2) {
                v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST))
                v.layout(0, 0, w, v.measuredHeight)
            }
            val all = ArrayList<TextView>(); walk(v, all)
            val rect = Rect()
            val ranks = all.filter { it.text?.toString()?.startsWith("#") == true }
            val numbers = all.filter { t -> t.text?.toString()?.let { it.isNotEmpty() && it.all { c -> c.isDigit() } } == true }
            assertTrue("the frame draws ranks at $w", ranks.isNotEmpty())
            val bound = (24 * ctx.resources.displayMetrics.density).toInt()
            for (r in ranks) {
                r.getGlobalVisibleRect(rect)
                val rank = Rect(rect)
                val partner = numbers.filter { n ->
                    n.getGlobalVisibleRect(rect)
                    Math.abs((rect.top + rect.bottom) / 2 - (rank.top + rank.bottom) / 2) <= 4
                }.minByOrNull { n ->
                    n.getGlobalVisibleRect(rect)
                    Math.max(0, Math.max(rect.left, rank.left) - Math.min(rect.right, rank.right))
                }
                assertTrue("a rank has a number on its line at $w", partner != null)
                partner!!.getGlobalVisibleRect(rect)
                val gap = Math.max(0, Math.max(rect.left, rank.left) - Math.min(rect.right, rank.right))
                assertTrue("rank '${r.text}' sits ${gap}px from its number at ${w}px, bound ${bound}px", gap <= bound)
            }
        }
    }
}
