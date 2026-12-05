package com.uobidah.madridtv.screendetails

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.designkit.Type
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertTrue

/**
 * The kit has a floor: Type.MIN, 16sp. A string may shrink to it and then wraps; nothing is drawn under it. This test
 * measures every visible string on the page at four windows and reports any that is drawn under the floor, so a local
 * `floorSp = 6` cannot quietly defeat the kit's rule again.
 *
 * It measures the laid-out size, which is what he reads, not the size the code asked for.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class UnderFloorTextTest {

    private val nothing = object : DetailsImages {
        override fun crest(side: com.uobidah.madridtv.contracts.Side, header: HeaderUi) = null
        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String) = null
    }

    private data class Window(val w: Int, val h: Int, val q: String)

    private val windows = listOf(
        Window(2560, 1183, "w1575dp-h728dp-land-260dpi"),
        Window(1920, 1080, "w1280dp-h720dp-hdpi"),
        Window(1280, 720, "w960dp-h540dp-tvdpi"),
        Window(960, 540, "w480dp-h270dp-hdpi")
    )

    @Test fun nothingIsDrawnUnderTheKitsFloor() {
        val bad = ArrayList<String>()
        for (win in windows) {
            RuntimeEnvironment.setQualifiers(win.q)
            val ctx = ApplicationProvider.getApplicationContext<Application>()
            ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
            val density = ctx.resources.displayMetrics.density
            val v = DetailsView(ctx)
            v.bind(
                DetailsModel.build(
                    Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)),
                    DataResult.Ok(Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("finished")))),
                    nowMs = 1_795_953_600_000L + 100 * 60_000L,
                    teamStats = TeamStatsFixtures.full
                ),
                nothing
            )
            repeat(2) {
                v.measure(View.MeasureSpec.makeMeasureSpec(win.w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(win.h, View.MeasureSpec.EXACTLY))
                v.layout(0, 0, win.w, win.h)
            }
            fun walk(x: View) {
                if (x is TextView && x.visibility == View.VISIBLE && x.text.isNotBlank()) {
                    val sp = x.textSize / density
                    if (sp < Type.MIN - 0.6f) bad += "${win.w}x${win.h}: '${x.text}' drawn at ${sp.toInt()}sp"
                }
                if (x is ViewGroup && x.visibility == View.VISIBLE) for (i in 0 until x.childCount) walk(x.getChildAt(i))
            }
            walk(v)
        }
        assertTrue(bad.isEmpty(), "under the kit's floor:\n" + bad.joinToString("\n"))
    }
}
