package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.designkit.PageFit
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * His TV's window is shorter than the details page is tall, so the header left the screen and the page scrolled inside a
 * screen it should own. A page that is taller than the window is now scaled down until it fits, and the details
 * destination is drawn through that fit.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w960dp-h540dp-mdpi")
class DetailsFitsTheScreenTest {
    private val ctx = RuntimeEnvironment.getApplication()

    @Test
    fun aPageTallerThanTheWindowIsScaledDownToFit() {
        val page = FrameLayout(ctx)
        page.addView(View(ctx), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 2000))
        val fit = PageFit(ctx).apply { setContent(page) }
        fit.measure(
            View.MeasureSpec.makeMeasureSpec(960, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY)
        )
        fit.layout(0, 0, 960, 540)
        assertTrue("the page did not shrink: " + fit.scale, fit.scale < 1f)
        val drawn = page.measuredHeight * fit.scale
        assertTrue("the page still runs past the window: " + drawn, drawn <= 541f)
    }

    @Test
    fun theDetailsDestinationIsDrawnThroughTheFit() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val routerField = MainActivity::class.java.getDeclaredField("router").apply { isAccessible = true }
        val router = routerField.get(a)
        val open = MainActivity::class.java.getDeclaredMethod("openDetails", MatchCard::class.java).apply { isAccessible = true }
        open.invoke(a, card())
        val containerField = router.javaClass.getDeclaredField("container").apply { isAccessible = true }
        val container = containerField.get(router) as ViewGroup
        val drawn = container.getChildAt(0)
        assertTrue("the details page is not fitted to the window: " + drawn?.javaClass?.simpleName, drawn is PageFit)
    }

    private fun card() = MatchCard(
        "k1", 1_800_000_000_000L, "\u0627\u0644\u062f\u0648\u0631\u064a", "\u0627\u0644\u062c\u0648\u0644\u0629 1",
        "\u0631\u064a\u0627\u0644 \u0645\u062f\u0631\u064a\u062f", "\u0631\u064a\u0627\u0644 \u0633\u0648\u0633\u064a\u062f\u0627\u062f",
        "real-madrid", "real-sociedad", "1", "2", null, emptyList(), emptyList(), CommentatorState.ANNOUNCED, null, "confirmed"
    )
}
