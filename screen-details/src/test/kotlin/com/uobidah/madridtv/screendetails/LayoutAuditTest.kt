package com.uobidah.madridtv.screendetails

import com.uobidah.madridtv.designkit.dp
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.StatsState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertTrue

/** Clipping audit at 1280x720 TV and 1080x2336 phone, plus PNG renders written to build/renders (harness renders). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LayoutAuditTest {
    private data class Screen(val name: String, val w: Int, val h: Int, val qualifiers: String)
    private val screens = listOf(
        // His TV as it reports itself: 1920x1080 at 640dp across, density 3.0. The hdpi screen below is 1280dp across the
        // same pixels, so it took the wide branch while the real device takes the narrow one. Both stay in the list.
        Screen("tv1920x1080dp640", 1920, 1080, "w640dp-h360dp-xxhdpi"),
        Screen("tv1920x1080", 1920, 1080, "w1280dp-h720dp-hdpi"),
        Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi"),
        // His TV's own window: 2560x1183 pixels, a 2.16:1 screen that lays the page out 1558.5 wide. No density bucket
        // is 1.6425, so 260dpi (1.625) is the closest and the layout comes out 1575dp rather than 1558.5 - close enough
        // to reproduce the shape that matters here, which is a wide, short window.
        // His TV's other window, the one the stats block was rendered at when its heading went missing: 1559x720, the
        // same layout wider than 1280x720. Both are audited, because a block can look right at one and not the other.
        Screen("tv1559x720", 1559, 720, "w1169dp-h540dp-tvdpi"),
        Screen("tv2560x1183", 2560, 1183, "w1575dp-h728dp-land-260dpi"),
        Screen("phone1080x2336", 1080, 2336, "w411dp-h890dp-420dpi")
    )

    private fun scenarios(): Map<String, DetailsUi> = mapOf(
        "full" to DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)), DataResult.Ok(Fixtures.fullDetails())),
        "bare" to DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.NOT_STARTED, null, null)), DataResult.Ok(Fixtures.bareDetails())),
        "statsLive" to DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.LIVE, 0, 0, "35'")), DataResult.Ok(Fixtures.fullDetails().copy(goals = emptyList(), stats = Fixtures.stats(Fixtures.sample("live")))),
            statsAsOfMs = LIVE_NOW - 20 * 60_000L, nowMs = LIVE_NOW),
        "statsFinished" to DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)), DataResult.Ok(Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("finished")))),
            statsAsOfMs = NOW, nowMs = NOW),
        // A finished match still carrying the snapshot the stats file took before kickoff: the block has to read as
        // unavailable, not as a page of numbers that are not this match's.
        "statsPreKickoffSnapshot" to DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)),
            DataResult.Ok(Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("not_started")), statsState = StatsState.NOT_STARTED)),
            statsAsOfMs = NOW, nowMs = NOW),
        "statsBeforeKickoff" to DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.NOT_STARTED, null, null)), DataResult.Ok(Fixtures.bareDetails().copy(stats = Fixtures.stats(Fixtures.sample("not_started")))), nowMs = NOW),
        "loading" to DetailsModel.loading(Fixtures.card(Fixtures.live(LiveStatus.LIVE, 1, 2, "70'"))),
        "live" to DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.LIVE, 1, 2, "70'")), DataResult.Ok(Fixtures.fullDetails()), nowMs = LIVE_NOW),
        "staleLive" to DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.LIVE, 0, 0, "35'")), DataResult.Ok(Fixtures.fullDetails()), nowMs = NOW + 5 * 86_400_000L),
        "notfound" to DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.LIVE, 1, 2, "70'")), DataResult.Failure(FailureReason.NOT_FOUND, "x")),
        "offline" to DetailsModel.build(Fixtures.card(), DataResult.Failure(FailureReason.OFFLINE, "x")),
        "oldcopy" to DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.LIVE, 1, 2, "70'")),
            DataResult.Failure(FailureReason.STALE_CACHE, "old", fallback = DataResult.Ok(Fixtures.fullDetails(), true, null, 9999)))
    )

    private val NOW = 1_796_000_000_000L
    /** Fixture kickoff is 1_795_953_600_000: live scenarios are drawn 35 minutes in, so they are not stale. */
    private val LIVE_NOW = 1_795_953_600_000L + 35 * 60_000L

    @Test fun noClippingAndRenders() {
        val out = File("build/renders").apply { mkdirs() }
        val problems = ArrayList<String>()
        for (s in screens) {
            RuntimeEnvironment.setQualifiers(s.qualifiers)
            val ctx = ApplicationProvider.getApplicationContext<Application>()
            ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
            for ((name, ui) in scenarios()) {
                val v = DetailsView(ctx)
                v.bind(ui, HarnessImages)
                fun lay() {
                    v.measure(View.MeasureSpec.makeMeasureSpec(s.w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(s.h, View.MeasureSpec.EXACTLY))
                    v.layout(0, 0, s.w, s.h)
                }
                lay()   // the first layout builds the content (width is unknown before it)
                val steps = (0 until maxOf(1, v.tabCount)).map { it to false } + (if (v.tabCount > 1) listOf((v.tabCount - 1) to true) else emptyList())
                // The app draws this page through PageFit - MainActivity: PageFit(this).setContent(screen) - so the fit is
                // part of what he sees, and an audit that measures the page directly cannot see a defect in it. This pass
                // puts the same page in the same wrapper at the same window and asks what it actually draws.
                fun auditThroughTheFit() {
                    val fit = com.uobidah.madridtv.designkit.PageFit(ctx)
                    // The details page scrolls, so it is fitted to the width and allowed to run past the bottom. Its
                    // height is the scroll's business; the width is what he sees as empty margins when it is wrong.
                    fit.setContent(v, scrolls = true)
                    fit.measure(
                        View.MeasureSpec.makeMeasureSpec(s.w, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(s.h, View.MeasureSpec.EXACTLY)
                    )
                    fit.layout(0, 0, s.w, s.h)
                    val drawnW = v.width * fit.scale
                    val drawnH = v.height * fit.scale
                    if (drawnW < s.w - ctx.dp(24f)) problems.add("${s.name}/$name: through PageFit the page draws " + drawnW.toInt() + " of " + s.w + " wide at scale " + fit.scale)
                    if (!fit.scrolls && drawnH > s.h + 1f) problems.add("${s.name}/$name: through PageFit the page draws " + drawnH.toInt() + " tall in a window of " + s.h)
                }
                for ((t, open) in steps) {
                    v.selectTab(t); v.setExtraOpen(open)
                    forceAll(v); lay(); forceAll(v); lay()
                    val tag = "t$t" + (if (open) "x" else "")
                    val col = v.content
                    // Occupancy, which the clipping audit never checked: a page that fills its window is the requirement, and
                    // a column that shrank to its content passed every clipping check while sitting in a strip at one side.
                    if (col.width < s.w - ctx.dp(24f)) problems.add("${s.name}/$name/$tag: the page does not span the window: " + col.width + " of " + s.w)
                    if (col.right != s.w) problems.add("${s.name}/$name/$tag: the page is not anchored to the window's edge: right=" + col.right + " window=" + s.w)
                    audit(col, "${s.name}/$name/$tag", s.w, problems)
                    audit(v.overlayView, "${s.name}/$name/$tag/overlay", s.w, problems)
                    if (name == "full" && t == 0) goalSides(col, s.name, problems)
                    val bmp = Bitmap.createBitmap(s.w, col.height.coerceAtLeast(s.h), Bitmap.Config.ARGB_8888)
                    val c = Canvas(bmp)
                    c.drawColor(com.uobidah.madridtv.designkit.Palette.bgDeep)
                    v.drawFullPage(c)
                    heights["${s.name}-$name-$tag"] = col.height
                    if (name == "full" && !open) {
                        v.pinToContent(); lay()
                        val pb = Bitmap.createBitmap(s.w, s.h, Bitmap.Config.ARGB_8888)
                        v.draw(Canvas(pb))
                        File(out, "${s.name}-$name-$tag-pinned.png").outputStream().use { pb.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        audit(v.overlayView, "${s.name}/$name/$tag/pinned", s.w, problems)
                        v.scrollPageTo(0); lay()
                    }
                    File(out, "${s.name}-$name-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
                auditThroughTheFit()
            }
        }
        File(out, "heights.txt").writeText(heights.entries.joinToString("\n") { "${it.key} ${it.value}" })
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    private val heights = LinkedHashMap<String, Int>()

    private fun absX(v: View): Float { var x = 0f; var p: View? = v; while (p != null) { x += p.left; p = p.parent as? View }; return x + v.width / 2f }
    /** The same for the vertical axis: a view's own top is relative to its parent, so it says nothing about where it is drawn. */
    private fun absY(v: View): Float { var y = 0f; var p: View? = v; while (p != null) { y += p.top; p = p.parent as? View }; return y }
    private fun findText(v: View, needle: String): TextView? {
        if (v is TextView && v.text.contains(needle)) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), needle)?.let { return it }
        return null
    }
    /** Each team's goals sit on its own side: home (Everton) right of away (Liverpool) in RTL, on the phone stacked home first. */
    private fun goalSides(col: ViewGroup, screen: String, out: MutableList<String>) {
        val home = findText(col, "لوين") ?: return out.let { it += "$screen: home scorer missing" }
        val away = findText(col, "صلاح") ?: return out.let { it += "$screen: away scorer missing" }
        // The branch decides the shape and the shape decides the order: a one-row header puts the home club's goals on the
        // right of the away club's in RTL, and a stacked one puts them first, above. Keying this on the screen's name
        // asserted a property of a name rather than of a layout: a 640-unit page is narrow and stacks its goals, which is
        // correct, and the old rule called that a failure.
        val homeY = absY(home)
        val awayY = absY(away)
        val sameRow = homeY < awayY + away.height && awayY < homeY + home.height
        if (sameRow) {
            if (absX(home) <= absX(away)) out += "$screen: on a one-row header the home goals are not right of the away goals"
        } else if (homeY > awayY) {
            out += "$screen: stacked, the home goals are below the away goals"
        }
    }

    /** Harness pictures: plain coloured discs, only so the layout around real pictures can be seen. Not real crests or faces. */
    private object HarnessImages : DetailsImages {
        private fun disc(color: Int) = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(color) }
        /** HARNESS ONLY: a plain neutral disc, not a real crest. */
        override fun crest(side: com.uobidah.madridtv.contracts.Side, header: HeaderUi) = disc(0xFF3D6FE0.toInt())
        // The first two scorers have a photo, the third (cancelled) has none: the row must simply have no circle.
        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String) = disc(0xFFA8C0FA.toInt())
    }

    private fun forceAll(v: View) {
        v.forceLayout()
        if (v is ViewGroup) for (i in 0 until v.childCount) forceAll(v.getChildAt(i))
    }

    private fun audit(v: View, path: String, rootW: Int, out: MutableList<String>) {
        if (v.right > rootW + 1 || v.left < -1) out += "$path: ${v.javaClass.simpleName} outside width l=${v.left} r=${v.right} root=$rootW"
        if (v.visibility == View.GONE) return
        if (v is TextView) {
            val l = v.layout
            val label = "$path '${v.text.toString().take(30)}'"
            if (l == null) out += "$label: no layout"
            else {
                for (i in 0 until l.lineCount) if (l.getEllipsisCount(i) > 0) out += "$label: ellipsized line $i"
                val avail = v.width - v.paddingLeft - v.paddingRight
                for (i in 0 until l.lineCount) if (l.getLineRight(i) - l.getLineLeft(i) > avail + 1) out += "$label: line $i wider than box"
                if (v.height < l.height) out += "$label: height ${v.height} < text ${l.height}"
                if (v.width <= 0 && v.text.isNotEmpty()) out += "$label: zero width"
            }
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) {
            val ch = v.getChildAt(i)
            if (ch.visibility == View.VISIBLE && v.width > 0 && (ch.right > v.width + 1 || ch.left < -1)) out += "$path: child ${ch.javaClass.simpleName} escapes parent ${v.javaClass.simpleName}"
            audit(ch, path, rootW, out)
        }
    }

    /** Focus scrolling a card into view must leave it clear of the pinned strip and tab chips (the scroll margin). */
    @Test fun focusedCardStaysBelowPinnedStrip() {
        RuntimeEnvironment.setQualifiers("w960dp-h540dp-tvdpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val v = DetailsView(ctx)
        v.bind(scenarios().getValue("full"), HarnessImages)
        fun lay() { v.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1280, 720) }
        lay(); v.selectTab(2); forceAll(v); lay(); forceAll(v); lay()
        val card = v.content.let { col -> (0 until col.childCount).map { col.getChildAt(it) }.last() } as ViewGroup
        val top = card.top + (card.getChildAt(0) as View).top
        val r = android.graphics.Rect(0, top, 1280, top + 250)
        v.scroll.requestChildRectangleOnScreen(v.content, r, true)
        val inViewport = top - v.scroll.scrollY
        val edge = v.scroll.edgePx
        assertTrue(edge > 0, "scroll margin not set")
        assertTrue(inViewport >= edge - 1, "card top $inViewport is under the pinned area ($edge px)")
    }
}
