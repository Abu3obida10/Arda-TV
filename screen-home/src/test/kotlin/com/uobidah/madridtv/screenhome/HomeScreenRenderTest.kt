package com.uobidah.madridtv.screenhome

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Shared body. The two subclasses only set the density, so the same checks run at 1280x720 and 1920x1080. Harness renders, not a device. */
abstract class HomeRenderBase {
    protected val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val out = File(System.getProperty("home.out") ?: "build/home-shots").apply { mkdirs() }
    protected abstract val pxW: Int
    protected abstract val pxH: Int
    /** False when the window is scaled (density differs from the design), where pixel checks would sample the wrong places. */
    protected open val exactPixels: Boolean = true
    private val d get() = ctx.resources.displayMetrics.density

    private fun sc(vararg n: Pair<String, String>) = n.map { ScorerModel(it.first, it.second) }
    private val base = CardModel("a", "ريال مدريد", "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2", "الدوري الإسباني", "الجولة 23",
        CardState.LIVE, HomeModelBuilder.liveWord("51", false), 1, 0, null, "الجمعة 4 ديسمبر", "بي إن سبورت 1", "خليل البلوشي", null, null, sc("إدواردو كامافينجا" to "51"), emptyList())
    private val finished = base.copy(matchKey = "b", pill = HomeText.FULL_TIME, state = CardState.FINISHED, clubScore = 4, oppScore = 1, channel = "بي إن سبورت 3", commentator = "رؤوف خليف",
        clubName = "مانشستر يونايتد", oppName = "كوفنتري سيتي", competition = "الدوري الإنجليزي الممتاز",
        clubScorers = sc("برونو فرنانديز" to "12", "ماركوس راشفورد" to "45+2", "راسموس هويلوند" to "60", "ألخاندرو جارناتشو" to "80"), oppScorers = sc("هاجي رايت" to "30"))
    private val upcoming = base.copy(matchKey = "c", clubName = "الأهلي", oppName = "أسكو كارا", competition = "كأس الكونفيدرالية الأفريقية", state = CardState.UPCOMING,
        pill = HomeText.TOMORROW, dateText = "السبت 5 ديسمبر", clubScore = null, oppScore = null, kickoffText = "6:00 م", channel = "بي إن سبورت 2", commentator = "حفيظ دراجي", clubScorers = emptyList(), oppScorers = emptyList())

    protected val model = HomeModel(
        StatusModel("الجمعة 4 ديسمبر", "24 جمادى الآخرة 1448", false, "3:50:12 ص"),
        listOf(upcoming, finished, base),
        PrayerModel.Ready(listOf(
            PrayerCell("fajr", "الفجر", "5:04 ص", true), PrayerCell("dhuhr", "الظهر", "11:47 ص", false), PrayerCell("asr", "العصر", "2:41 م", false),
            PrayerCell("maghrib", "المغرب", "5:00 م", false), PrayerCell("isha", "العشاء", "6:21 م", false)), "الفجر", "01:13:48", 0.4f, false),
        WeatherModel.Ready("16°", "صافي", WeatherIcon.SUN, false),
        listOf(ForecastDay("غدا", WeatherIcon.CLOUD, "17°", "11°", null, "غائم"), ForecastDay("الأحد", WeatherIcon.RAIN, "16°", "10°", null, "مطر"), ForecastDay("الاثنين", WeatherIcon.PARTLY, "17°", "9°", null, "غائم جزئيا"), ForecastDay("الثلاثاء", WeatherIcon.SUN, "18°", "10°", null, "غالبا صافي"), ForecastDay("الأربعاء", WeatherIcon.STORM, "15°", "9°", null, "عاصفة رعدية")),
        null, listOf(
            TickerEntry.Match("الدوري الإسباني", "ريال مدريد", "ريال سوسيداد", 1, 0, HomeModelBuilder.liveWord("51", false), true, false),
            TickerEntry.Match("الدوري الإنجليزي الممتاز", "مانشستر يونايتد", "كوفنتري سيتي", 4, 1, HomeText.FULL_TIME, false, true),
            TickerEntry.Headline("قرعة كأس العالم للأندية تقام الأسبوع المقبل", null),
            TickerEntry.Match("كأس الكونفيدرالية الأفريقية", "الأهلي", "أسكو كارا", null, null, "6:00 م", false, false)), NewsBand(), null,
        emptyList(), // production passes the installed apps; the harness has none, so no stand-ins are drawn in the home renders
        "ساقولة")

    /** Stand-in for an installed app's own icon: a rounded colour square. The real icon comes from the host. */
    private fun app(id: String, label: String, color: Int) = DockTile(id, label, "", GradientDrawable().apply { cornerRadius = 12f; setColor(color) })

    private fun crest(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    private fun build(style: HomeStyle, withCrests: Boolean): HomeScreenView {
        val v = withHandlers(HomeScreenView(ctx))
        val crests = mapOf("real-madrid" to Color.rgb(230, 230, 240), "real-sociedad" to Color.rgb(40, 90, 200))
        v.bind(model, HomeSkins.of(style)) { keys -> if (withCrests) keys.slug?.let { crests[it] }?.let(::crest) else null }
        return v
    }

    private fun shoot(v: View, name: String): Bitmap {
        val bmp = HomeAudit.render(v, pxW, pxH)
        FileOutputStream(File(out, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    /** The topmost view above the bound home: the stage or the host that the window measured. */
    private fun outermost(v: View): View { var x = v; while (x.parent is View) x = x.parent as View; return x }

    private fun audit(style: HomeStyle) {
        val v = build(style, true)
        // Occupancy, which clipping and ink can never catch: the home must fill the window it was given, not sit in a box
        // inside it. That was half of his original complaint and no audit asserted it.
        // Nothing has measured the view yet, so measure and lay it out at the window size first. The size the test hands
        // in is not what is asserted: the home chooses its own design surface and scale in onMeasure, so what must hold is
        // that the surface it drew, at the scale it chose, covers the window in both axes.
        val bmp = shoot(v, "home_${style.id}_${pxW}x${pxH}_harness")
        val outer = outermost(v)
        assertEquals("the home must be laid out at the window it was given: " + outer.width + " of " + pxW, pxW, outer.width)
        assertEquals("and its height: " + outer.height + " of " + pxH, pxH, outer.height)
        val drawnW = Math.round(v.stage.width * v.stage.scaleX)
        val drawnH = Math.round(v.stage.height * v.stage.scaleY)
        assertTrue("the home must fill the window it was given: its surface draws " + drawnW + " of " + pxW, Math.abs(drawnW - pxW) <= 1)
        assertTrue("and its height: its surface draws " + drawnH + " of " + pxH, Math.abs(drawnH - pxH) <= 1)
        val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
        assertTrue("clipping: " + bad.joinToString("\n"), bad.isEmpty())
        if (!exactPixels) return
        val lowC = HomeAudit.contrast(v, bmp)
        assertTrue("contrast: " + lowC.joinToString("\n"), lowC.isEmpty())
        v.cardViews.forEachIndexed { i, c ->
            val share = HomeAudit.deadSpaceShare(bmp, HomeAudit.bounds(c))
            assertTrue("card $i dead space $share", share <= 0.28)
        }
    }

    @Test fun aTomorrowBadgeSitsOnTomorrowsDate() {
        // The model's own status date is Friday 4 December, so tomorrow is Saturday 5 December.
        val tomorrow = "السبت 5 ديسمبر"
        for (c in model.cards) if (c.pill == HomeText.TOMORROW) assertEquals("badge says tomorrow but the date is ${c.dateText}", tomorrow, c.dateText)
        // And the real builder derives both from the same kickoff value.
        val now = java.time.LocalDateTime.of(2026, 12, 4, 3, 50).toInstant(java.time.ZoneOffset.ofHours(2)).toEpochMilli()
        assertEquals(tomorrow, HomeModelBuilder.dateText(now + 86_400_000L, 120))
    }

    @Test fun royalAudit() = audit(HomeStyle.ROYAL)
    @Test fun emeraldAudit() = audit(HomeStyle.EMERALD)

    @Test fun noCrestsMeansNothingDrawnInTheirPlace() {
        val v = build(HomeStyle.ROYAL, false)
        shoot(v, "home_royal_${pxW}x${pxH}_nocrest_harness")
        val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun centreBandOfTheBarIsEmpty() {
        val v = build(HomeStyle.ROYAL, true)
        HomeAudit.render(v, pxW, pxH)
        val s = d
        // The island pill is ~192 wide and floats over the bar, so the left cluster needs its half-width plus air
        // clear at the centre, not 240 each side. The rest of the free bar is the left cluster's.
        val lo = v.designW / 2f - 100f; val hi = v.designW / 2f + 100f
        var end = 0f
        val sb = StringBuilder("BAR ${pxW}x${pxH} design=${v.designW.toInt()}x${v.designH.toInt()} islandLimit=$lo")
        for (i in 0 until v.stage.childCount) {
            val c = v.stage.getChildAt(i)
            if (c.top >= 64 * s) continue
            val l = c.left / s; val r = c.right / s
            if (l < lo) end = maxOf(end, r)
            sb.append(" | ").append(c.contentDescription ?: c.javaClass.simpleName).append(' ')
                .append(String.format(java.util.Locale.ROOT, "%.0f..%.0f w=%.0f", l, r, r - l))
            assertFalse("bar item $c at $l..$r crosses the reserved band $lo..$hi", r > lo && l < hi)
        }
        sb.append(String.format(java.util.Locale.ROOT, " | free to island=%.0f", lo - end))
        val sk = HomeSkins.of(HomeStyle.ROYAL)
        fun w(str: String, sp: Float, bold: Boolean) = HV.widthOf(HV.text(ctx, str, sp, sk.ink, bold), (400f * d).toInt()) / d
        sb.append(String.format(java.util.Locale.ROOT, " || label الراديو@11=%.0f راديو@11=%.0f الراديو@12=%.0f HDMI1@13=%.0f 1@13=%.0f", w("الراديو", 11f, false), w("راديو", 11f, false), w("الراديو", 12f, true), w("HDMI 1", 13f, true), w("1", 13f, true)))
        println(sb)
    }

    /**
     * The same screen inside a real activity window that resolves an RTL configuration.
     * The window decides the direction, the skin pins its own, and the bar keeps the order it was signed off in.
     */
    protected fun rtlWindowTest() {
        val v = build(HomeStyle.ROYAL, true)
        val a = HomeAudit.attach(v, pxW, pxH)
        assertEquals("this window must resolve an RTL configuration or the test proves nothing",
            View.LAYOUT_DIRECTION_RTL, a.resources.configuration.layoutDirection)
        val probe = View(a)
        (v.parent as ViewGroup).addView(probe, ViewGroup.LayoutParams(1, 1))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("a view that inherits inside this window resolves RTL", View.LAYOUT_DIRECTION_RTL, probe.layoutDirection)
        assertEquals("the skin pins its own direction, so the render is the device layout", View.LAYOUT_DIRECTION_LTR, v.layoutDirection)
        val bmp = HomeAudit.render(v, pxW, pxH)
        FileOutputStream(File(out, "home_royal_${pxW}x${pxH}_rtlwindow_harness.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals("the tree sits at the window origin", 0, HomeAudit.bounds(v).left)
        assertEquals("the tree sits at the window origin", 0, HomeAudit.bounds(v).top)
        fun find(t: String): TextView { var f: TextView? = null
            fun walk(x: View) { if (x is TextView && x.text.toString() == t && f == null) f = x; if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i)) }
            walk(v); return f!! }
        val clock = HomeAudit.bounds(find("3:50:12"))
        assertTrue("the clock must stay at the right end of the bar, it is at ${clock.centerX()} of $pxW", clock.centerX() > pxW * 3 / 4)
        var settings: View? = null
        fun walkDesc(x: View) { if (x.contentDescription?.toString() == HomeText.SETTINGS && settings == null) settings = x; if (x is ViewGroup) for (i in 0 until x.childCount) walkDesc(x.getChildAt(i)) }
        walkDesc(v)
        val sl = HomeAudit.bounds(settings!!).left
        assertTrue("the settings chip must stay at the left end of the bar, it is at $sl of $pxW", sl < pxW / 4)
        // The bare tree draws the same pixels: the pin, not the harness, decides the order.
        val bare = build(HomeStyle.ROYAL, true)
        val free = HomeAudit.render(bare, pxW, pxH)
        FileOutputStream(File(out, "home_royal_${pxW}x${pxH}_bare_harness.png")).use { free.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // The ticker's strip scrolls with time, so it is the one band that may differ; everything above it must not.
        var tick: View? = null
        fun walkTick(x: View) { if (x is TickerView && tick == null) tick = x; if (x is ViewGroup) for (i in 0 until x.childCount) walkTick(x.getChildAt(i)) }
        walkTick(v)
        val cut = HomeAudit.bounds(tick!!).top
        val pa = IntArray(pxW * pxH); bmp.getPixels(pa, 0, pxW, 0, 0, pxW, pxH)
        val pb = IntArray(pxW * pxH); free.getPixels(pb, 0, pxW, 0, 0, pxW, pxH)
        var diff = 0; var x0 = pxW; var y0 = pxH; var x1 = -1; var y1 = -1
        for (y in 0 until cut) for (x in 0 until pxW) if (pa[y * pxW + x] != pb[y * pxW + x]) {
            diff++; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        assertTrue("an attached RTL window draws $diff pixels differently above the ticker, inside $x0,$y0..$x1,$y1", diff == 0)
    }

    @Test fun clubScoreIsOnTheRightOfTheOpponentScore() {
        val v = build(HomeStyle.ROYAL, true)
        HomeAudit.render(v, pxW, pxH)
        val card = v.cardViews[1] // 4-1
        fun find(t: String): TextView { var f: TextView? = null
            fun walk(x: View) { if (x is TextView && x.text.toString() == t && f == null) f = x; if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i)) }
            walk(card); return f!! }
        assertTrue(HomeAudit.bounds(find("4")).left > HomeAudit.bounds(find("1")).left)
        assertEquals("the card hides no scorer at 16..., see report", 0, card.hiddenScorers)
    }

    /**
     * The strip and the card must answer one question the same way: which digit is the club's. They are drawn by
     * different code, and fixing one and not the other is exactly how a strip came to show four scorers and a score of 1.
     */
    @Test fun theStripAndTheCardAgreeOnWhichDigitIsTheClubs() {
        val hero = HeroHomeView(ctx)
        hero.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.render(hero, pxW, pxH)
        val home = build(HomeStyle.ROYAL, true)
        HomeAudit.render(home, pxW, pxH)
        assertTrue("the fixture must put a scored match in the strips", hero.stripScores.isNotEmpty())
        for (s in hero.stripScores) {
            val card = s.card
            assertEquals("strip: the right-hand digit is the club's score", card.clubScore.toString(), s.row.club.text.toString())
            assertEquals("strip: the left-hand digit is the opponent's score", card.oppScore.toString(), s.row.opp.text.toString())
            assertTrue("strip: the club's digit sits right of the opponent's", HomeAudit.bounds(s.row.club).left > HomeAudit.bounds(s.row.opp).left)
            // The same match on the card surface, from the same fixture.
            val cv = home.cardViews.first { it.contentDescription?.toString()?.contains(card.clubName.orEmpty()) == true }
            val digits = allText(cv).filter { it.text.toString().length == 1 && it.text[0].isDigit() }
            val cardClub = digits.filter { it.text.toString() == card.clubScore.toString() }.maxByOrNull { HomeAudit.bounds(it).left }
            val cardOpp = digits.filter { it.text.toString() == card.oppScore.toString() }.minByOrNull { HomeAudit.bounds(it).left }
            assertNotNull("card: no view for the club's digit on ${card.clubName}", cardClub)
            assertNotNull("card: no view for the opponent's digit on ${card.clubName}", cardOpp)
            assertTrue("card: the club's digit sits right of the opponent's", HomeAudit.bounds(cardClub!!).left > HomeAudit.bounds(cardOpp!!).left)
            assertEquals("the strip and the card disagree on the club's digit", cardClub.text.toString(), s.row.club.text.toString())
        }
    }

    /**
     * Arabic reads the time first and its meridiem after it, so the meridiem sits to the time's left. On the right a
     * kickoff read "م 6:00".
     */
    @Test fun theKickoffMeridiemSitsLeftOfItsTime() {
        val v = build(HomeStyle.ROYAL, true)
        HomeAudit.render(v, pxW, pxH)
        val card = v.cardViews.first { it.contentDescription?.toString()?.contains("أسكو كارا") == true }
        val time = allText(card).first { it.text.toString() == "6:00" }
        val mer = allText(card).first { it.text.toString() == "م" }
        assertTrue("the meridiem sits left of the time", HomeAudit.bounds(mer).left < HomeAudit.bounds(time).left)
    }

    @Test fun dockLabelsAreWholeInsideTheirTiles() {
        val v = HomeScreenView(ctx)
        v.bind(model.copy(dock = dockOf(4)), HomeSkins.of(HomeStyle.ROYAL)) { null }
        shoot(v, "home_tmp_dock")
        assertEquals(5, v.dockViews.size) // four stand-in apps and all-apps
        for (t in v.dockViews) {
            val tb = HomeAudit.bounds(t)
            fun walk(x: View) {
                if (x is TextView && x.text.isNotEmpty()) {
                    val b = HomeAudit.bounds(x)
                    val fm = x.paint.fontMetricsInt
                    // The label's line box (what the font really needs) lies inside the tile, ink included.
                    val inkTop = b.top + x.layout.getLineTop(0); val inkBottom = b.top + x.layout.getLineBottom(x.layout.lineCount - 1)
                    assertTrue("label ${x.text} line box ${inkTop}..$inkBottom outside tile ${tb.top}..${tb.bottom}", inkTop >= tb.top && inkBottom <= tb.bottom)
                    assertTrue("label ${x.text} needs ${fm.descent - fm.ascent}, has ${x.height}", x.layout.height <= x.height)
                }
                if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
            }
            walk(t)
        }
    }

    private fun dockOf(n: Int) = (1..n).map { app("app$it", if (it % 2 == 0) "تطبيق $it" else "App $it", 0xFF3060C0.toInt() + it * 0x101010) }

    @Test fun dockHandlesAnyNumberOfApps() {
        for (n in listOf(0, 1, 3, 8, 14)) {
            val v = HomeScreenView(ctx)
            v.bind(model.copy(dock = dockOf(n)), HomeSkins.of(HomeStyle.ROYAL)) { null }
            shoot(v, "home_royal_${pxW}x${pxH}_dock${n}_harness")
            val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
            assertTrue("dock $n clipping: " + bad.joinToString("\n"), bad.isEmpty())
            val tiles = v.dockViews.sortedBy { it.left }
            assertTrue("dock $n: all-apps is always there", tiles.isNotEmpty())
            assertTrue("dock $n: never more tiles than fit", tiles.size <= n + 1)
            for (i in 1 until tiles.size) assertTrue("dock $n: tiles overlap", tiles[i].left >= tiles[i - 1].right)
            if (n in 1..3) assertEquals("dock $n shows every app", n + 1, tiles.size)
        }
    }

    @Test fun candidateLayoutsFillAndDoNotClip() {
        val crests = mapOf("real-madrid" to Color.rgb(230, 230, 240), "real-sociedad" to Color.rgb(40, 90, 200))
        val lookup: (CrestKeys) -> android.graphics.drawable.Drawable? = { keys -> keys.slug?.let { crests[it] }?.let(::crest) }
        for ((name, v) in listOf("matchesfirst" to MatchesFirstHomeView(ctx), "hero" to HeroHomeView(ctx))) {
            v.bind(model, HomeSkins.of(HomeStyle.ROYAL), lookup)
            shoot(v, "layout_${name}_${pxW}x${pxH}_harness")
            val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
            assertTrue("$name clipping: " + bad.joinToString("\n"), bad.isEmpty())
            val low = v.stage.getChildAt(v.stage.childCount - 1)
            assertTrue("$name: ticker ends inside the stage", low.bottom <= v.stage.height)
        }
    }

    private fun withHandlers(v: HomeScreenView, hits: IntArray = IntArray(5)): HomeScreenView {
        v.onSettings = { hits[0]++ }; v.onSearch = { hits[1]++ }; v.onMenu = { hits[2]++ }; v.onRadio = { hits[3]++ }; v.onHdmi = { hits[4]++ }
        return v
    }

    @Test fun rowTwoRadioAndPrayerStripTickAndEveryControlHasAHandler() {
        val sk = HomeSkins.of(HomeStyle.ROYAL)
        for ((tag, playing, hms, nm) in listOf(listOf("fajr", false, "01:13:48", "الفجر"), listOf("isha8h", true, "08:21:00", "العشاء"))) {
            val prayer = model.prayer as PrayerModel.Ready
            val cells = prayer.cells.map { it.copy(next = it.name == nm) }
            val m = model.copy(
                status = model.status.copy(clockText = if (tag == "fajr") "3:50:12 ص" else "10:00:00 ص"),
                prayer = prayer.copy(cells = cells, nextName = nm as String, countdown = hms as String),
                radio = RadioModel(if (playing == true) "إذاعة القرآن الكريم من القاهرة" else null, playing == true))
            val hits = IntArray(5)
            val v = withHandlers(HomeScreenView(ctx), hits); v.bind(m, sk) { null }
            val bmp = HomeAudit.render(v, pxW, pxH)
            java.io.FileOutputStream(File(out, "bar_${tag}_${pxW}x${pxH}_harness.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
            assertTrue("bar $tag clipping: " + bad.joinToString("\n"), bad.isEmpty())
            // Every drawn control runs its handler.
            for (c in listOfNotNull(v.settingsChip, v.searchChip, v.menuChip, v.radioChip) + v.hdmiChips) assertTrue("control is clickable", c.performClick())
            assertEquals("each handler ran once, HDMI twice", listOf(1, 1, 1, 1, 2), hits.toList())
            assertEquals(2, v.hdmiChips.size)
            val hw = v.hdmiChips[0].width / d
            // The form follows the room the bar has: the words when they fit, the digit alone when they do not, and
            // never a cut word. With the left cluster using the whole free bar, more widths can keep the words.
            assertTrue("HDMI chip form at design=${v.designW}: $hw", hw > 70f || hw < 50f)
            // Left cluster stays left of the island band.
            val rightmost = (listOfNotNull(v.settingsChip, v.searchChip, v.radioChip) + v.hdmiChips).maxOf { it.right } / d
            assertTrue("controls end before the island band", rightmost <= v.designW / 2f - 100f)
            // One tick moves the seconds on the clock and the countdown in place, with no rebuild.
            val before = v.stage.childCount
            v.tickCountdown(m.copy(status = m.status.copy(clockText = if (tag == "fajr") "3:50:13 ص" else "10:00:01 ص"), prayer = prayer.copy(cells = cells, nextName = nm, countdown = hms.dropLast(1) + "9")))
            assertEquals(before, v.stage.childCount)
            fun texts(x: View, o: MutableList<String> = ArrayList()): List<String> { if (x is TextView) o.add(x.text.toString()); if (x is ViewGroup) for (i in 0 until x.childCount) texts(x.getChildAt(i), o); return o }
            assertTrue("clock ticked", texts(v).contains(if (tag == "fajr") "3:50:13" else "10:00:01"))
            assertEquals("countdown ticked", hms.dropLast(1) + "9", v.countdownShown())
        }
    }

    /**
     * The ticker's ends. A line longer than the band has to be bounded, and a hard clip slices whichever letter sits at
     * the edge. Its ends dissolve into the band instead: 26dp that no glyph is ever drawn in, then a 26dp fade. A line
     * that fits draws neither, so its first glyph is never dimmed.
     */
    @Test fun tickerEndsDissolveInsteadOfSlicingALetter() {
        val sk = HomeSkins.of(HomeStyle.ROYAL)
        val short = TickerView(ctx)
        short.bind(listOf(TickerEntry.Headline("خبر قصير", null)), sk, 1218f)
        assertFalse("a short line fits the band", short.scrolls)
        assertEquals("a line that fits draws its tag and its line and no dissolve", 2, short.childCount)

        val v = build(HomeStyle.ROYAL, true)
        val bmp = HomeAudit.render(v, pxW, pxH)
        val tk = v.ticker
        if (!tk.scrolls) return   // this width holds the whole line, so there is no edge to dissolve
        assertEquals("a scrolling line dissolves both ends: tag, line, and four edge bands", 6, tk.childCount)
        if (!exactPixels) return
        val s = ctx.resources.displayMetrics.density
        fun lum(c: Int) = 0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)
        val inkLum = lum(sk.ink)
        val x0 = tk.left + (12f * s).toInt(); val x1 = tk.left + ((12f + TickerView.CLEAR) * s).toInt()
        val y0 = tk.top + (6f * s).toInt(); val y1 = tk.top + ((TickerView.H - 6f) * s).toInt()
        var max = 0f; var at = ""
        for (x in x0 until x1) for (y in y0 until y1) {
            val l = lum(bmp.getPixel(x, y))
            if (l > max) { max = l; at = "$x,$y" }
        }
        assertTrue("the band's first ${TickerView.CLEAR.toInt()}dp must hold no ink: max $max at $at, ink $inkLum",
            max < inkLum * 0.5f)
    }

    private fun allText(v: View, o: MutableList<TextView> = ArrayList()): List<TextView> { if (v is TextView) o.add(v); if (v is ViewGroup) for (i in 0 until v.childCount) allText(v.getChildAt(i), o); return o }

    @Test fun eachSidesScoreAndScorersBelongToThatSide() {
        val v = build(HomeStyle.ROYAL, true)
        HomeAudit.render(v, pxW, pxH)
        model.cards.forEachIndexed { i, card ->
            if (card.clubScore == null || card.oppScore == null) return@forEachIndexed
            // Data: the number of scorers on a side equals that side's score; a side with 0 has none.
            assertEquals("card $i club scorers", card.clubScore, card.clubScorers.size)
            assertEquals("card $i opp scorers", card.oppScore, card.oppScorers.size)
            val cv = v.cardViews[i]
            val texts = allText(cv)
            val mid = HomeAudit.bounds(cv).let { (it.left + it.right) / 2 }
            // View: the club is on the right half, the opponent on the left, with their scorers and their digit.
            for (sc in card.clubScorers) { val t = texts.firstOrNull { it.text.toString().contains(sc.name) } ?: error("card $i no view for ${sc.name}; have ${texts.map { it.text }}"); assertTrue("club scorer ${sc.name} on the right", HomeAudit.bounds(t).let { (it.left + it.right) / 2 } > mid) }
            for (sc in card.oppScorers) { val t = texts.firstOrNull { it.text.toString().contains(sc.name) } ?: error("card $i no view for ${sc.name}"); assertTrue("opp scorer ${sc.name} on the left", HomeAudit.bounds(t).let { (it.left + it.right) / 2 } < mid) }
            val digits = texts.filter { it.text.toString().length == 1 && it.text[0].isDigit() }
            val clubD = digits.first { it.text.toString() == card.clubScore.toString() && HomeAudit.bounds(it).let { b -> (b.left + b.right) / 2 } > mid }
            val oppD = digits.first { it.text.toString() == card.oppScore.toString() && HomeAudit.bounds(it).let { b -> (b.left + b.right) / 2 } < mid }
            assertTrue("club digit right of opp digit", HomeAudit.bounds(clubD).left > HomeAudit.bounds(oppD).left)
        }
    }

    @Test fun nothingAboveTheDockMovesWithTheTileCount() {
        val icons = listOf("dk_ic_home", "dk_ic_star", "dk_ic_calendar", "dk_ic_search", "dk_ic_cloud", "dk_ic_bell")
        fun layout(n: Int): List<String> {
            val v = withHandlers(HomeScreenView(ctx))
            v.bind(model.copy(dock = (0 until n).map { DockTile("a$it", "تطبيق ${it + 1}", icons[it % icons.size]) }), HomeSkins.of(HomeStyle.ROYAL)) { null }
            shoot(v, "home_dock${n}_${pxW}x${pxH}_harness")
            return (0 until v.stage.childCount).map { v.stage.getChildAt(it) }.filter { it !in v.dockViews }
                .map { "${it.javaClass.simpleName} ${it.left},${it.top},${it.right},${it.bottom}" }
        }
        assertEquals("bar, cards, panels and ticker sit in the same place with 1 tile and with 6", layout(1), layout(6))
    }

    @Test fun beInChannelIsWrittenInOneScript() {
        assertEquals("بي إن سبورت 2", HomeModelBuilder.channelName("beIN SPORTS 2 HD"))
        assertEquals("بي إن سبورت 1", HomeModelBuilder.channelName("bein sport 1"))
        assertEquals("بي إن سبورت 3", HomeModelBuilder.channelName("بي إن سبورت 3"))
        assertEquals("MBC Masr", HomeModelBuilder.channelName("MBC Masr"))
    }

    @Test fun noHandlerNoControl() {
        val v = HomeScreenView(ctx); v.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { null }; HomeAudit.render(v, pxW, pxH)
        assertNull(v.settingsChip); assertNull(v.searchChip); assertNull(v.menuChip); assertNull(v.radioChip); assertTrue(v.hdmiChips.isEmpty())
    }

    @Test fun searchChipIsDrawnOnlyWithAHandlerAndPressRunsIt() {
        val none = HomeScreenView(ctx); none.bind(model, HomeSkins.of(HomeStyle.ROYAL)); HomeAudit.render(none, pxW, pxH)
        assertNull("no handler, no search chip", none.searchChip)
        var pressed = 0
        val v = HomeScreenView(ctx); v.onSearch = { pressed++ }
        v.bind(model, HomeSkins.of(HomeStyle.ROYAL)); shoot(v, "home_search_${pxW}x${pxH}_harness")
        val chip = v.searchChip!!
        assertTrue("search chip is focusable", chip.isFocusable)
        assertTrue("press is handled", chip.performClick())
        assertEquals(1, pressed)
        val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
        assertTrue("clipping: " + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun everyFocusableHasARing() {
        val v = build(HomeStyle.ROYAL, true)
        HomeAudit.render(v, pxW, pxH)
        var n = 0
        fun walk(x: View) { if (x.isFocusable) { n++; assertNotNull("focusable ${x.javaClass.simpleName} has no ring", x.foreground) }
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i)) }
        walk(v)
        // Every focus stop is a control the home knows about, and every control is a stop: the six bar chips this
        // fixture supplies (settings, search, HDMI 1, HDMI 2, radio, menu), the three cards, and the all-apps tile.
        // The weather tiles, the prayer cells and the next-prayer strip are readouts with nothing to open, so they are
        // neither stops nor counted here. A stop that is not in this list is a control the D-pad lands on for nothing,
        // which is why this is an equality and not a floor: a floor let twelve dead tiles count as proof of a home.
        val controls = listOfNotNull(v.settingsChip, v.searchChip, v.menuChip, v.radioChip).size + v.hdmiChips.size +
            v.cardViews.size + v.dockViews.size
        assertEquals("focus stops in the home, of " + controls + " controls", controls, n)
        // Draw one card and one dock tile focused.
        v.cardViews[0].foreground.state = intArrayOf(android.R.attr.state_focused)
        v.dockViews[0].foreground.state = intArrayOf(android.R.attr.state_focused)
        shoot(v, "home_royal_${pxW}x${pxH}_focus_harness")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class HomeScreenRender1280Test : HomeRenderBase() { override val pxW = 1280; override val pxH = 720 }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-hdpi-notouch")
class HomeScreenRender1920Test : HomeRenderBase() { override val pxW = 1920; override val pxH = 1080 }

/** A phone held landscape: 20:9. The design is wider than 1280 and the cards take the extra room. Same audits as the TV. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1600dp-h720dp-mdpi-notouch")
class HomeScreenRenderPhoneLandscapeTest : HomeRenderBase() { override val pxW = 1600; override val pxH = 720 }

/** A narrower window than 16:9 (4:3): the design is taller and the cards take the extra height. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h960dp-mdpi-notouch")
class HomeScreenRender4by3Test : HomeRenderBase() { override val pxW = 1280; override val pxH = 960 }

/** A real phone density: 2400x1080 at xxhdpi, so the stage is scaled by half. Layout audits only (pixel audits assume no scale). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-xxhdpi-notouch")
class HomeScreenRenderScaledPhoneTest : HomeRenderBase() { override val pxW = 2400; override val pxH = 1080; override val exactPixels = false }

/**
 * His TV as the device reports itself: 1920x1080 at 640dp across, density 3.0, so the stage is scaled by half. The home
 * sizes itself from pixel width and height, so every layout audit must hold here too, not only on the hdpi screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w640dp-h360dp-land-xxhdpi-notouch")
class HomeScreenRenderTv640Test : HomeRenderBase() { override val pxW = 1920; override val pxH = 1080; override val exactPixels = false }

/**
 * The home inside a real RTL window. Every audit above runs here too, so the checks are proved in the configuration the TV runs in.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-ldrtl-w1280dp-h720dp-mdpi-notouch")
class HomeScreenRenderRtlTest : HomeRenderBase() {
    override val pxW = 1280
    override val pxH = 720
    @Test fun barKeepsItsOrderInAnRtlWindow() = rtlWindowTest()
}
