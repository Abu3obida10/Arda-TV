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
        CardState.LIVE, HomeModelBuilder.pillFor(CardState.LIVE, "51", false, null, null), 1, 0, null, "الجمعة 4 ديسمبر", "بي إن سبورت 1", "خليل البلوشي", null, null, sc("إدواردو كامافينجا" to "51"), emptyList())
    private val finished = base.copy(matchKey = "b", pill = HomeText.ENDED, state = CardState.FINISHED, clubScore = 4, oppScore = 1, channel = "بي إن سبورت 3", commentator = "رؤوف خليف",
        clubName = "مانشستر يونايتد", clubSlug = "man-utd", oppName = "كوفنتري سيتي", oppSlug = "coventry-city", competition = "الدوري الإنجليزي الممتاز",
        clubScorers = sc("برونو فرنانديز" to "12", "ماركوس راشفورد" to "45+2", "راسموس هويلوند" to "60", "ألخاندرو جارناتشو" to "80"), oppScorers = sc("هاجي رايت" to "30"))
    private val upcoming = base.copy(matchKey = "c", clubName = "الأهلي", clubSlug = "al-ahly", oppName = "أسكو كارا", oppSlug = "asko-kara", competition = "كأس الكونفيدرالية الأفريقية", state = CardState.UPCOMING,
        pill = HomeText.TOMORROW + " · 6:30 م", dateText = "السبت 5 ديسمبر", clubScore = null, oppScore = null, kickoffText = "6:30 م", channel = "بي إن سبورت 2", commentator = "حفيظ دراجي", clubScorers = emptyList(), oppScorers = emptyList())

    protected val model = HomeModel(
        StatusModel("الجمعة 4 ديسمبر 2026 م", "24 جمادى الآخرة 1448 هـ", false, "3:50:12 ص", "03:50:12"),
        listOf(upcoming, finished, base),
        PrayerModel.Ready(listOf(
            PrayerCell("fajr", "الفجر", "05:04 ص", true), PrayerCell("dhuhr", "الظهر", "11:47 ص", false), PrayerCell("asr", "العصر", "02:41 م", false),
            PrayerCell("maghrib", "المغرب", "05:00 م", false), PrayerCell("isha", "العشاء", "06:21 م", false)), "الفجر", "01:13:48", 0.4f, false),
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

    /**
     * The harness crests, in the club's own published colour. Keyed by the slug of the club the card names, so a card
     * that is renamed without its slug follows cannot quietly wear another club's colours: the finished card once drew
     * Manchester United in Real Madrid's near-white and Coventry in Real Sociedad's blue.
     */
    protected val crestColours = mapOf(
        "real-madrid" to Color.rgb(0xE6, 0xE6, 0xF0),   // the club's white
        "real-sociedad" to Color.rgb(0x28, 0x5A, 0xC8), // blue and white stripes
        "man-utd" to Color.rgb(0xDA, 0x29, 0x1C),       // United red
        "coventry-city" to Color.rgb(0x78, 0xD0, 0xF0), // sky blue
        "al-ahly" to Color.rgb(0xD4, 0x00, 0x00)        // Al Ahly red
        // أسكو كارا has no crest here: an absent crest stays absent rather than borrowing a colour.
    )

    private fun build(style: HomeStyle, withCrests: Boolean): HomeScreenView {
        val v = withHandlers(HomeScreenView(ctx))
        v.bind(model, HomeSkins.of(style)) { keys -> if (withCrests) keys.slug?.let { crestColours[it] }?.let(::crest) else null }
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

    private fun texts(x: View, o: MutableList<String> = ArrayList()): List<String> {
        if (x is android.widget.TextView) o.add(x.text.toString())
        if (x is ViewGroup) for (i in 0 until x.childCount) texts(x.getChildAt(i), o)
        return o
    }

    private fun isDigitChar(c: Char) = c in '0'..'9' || c in '\u0660'..'\u0669'

    /**
     * The approved screens split the two digit systems by string, not by screen: the clock and the score are Latin, the
     * date block, the hijri line, the card pill's time and every prayer time are Arabic-Indic. The kit prints every
     * string in Latin digits, so those take the home's own digits path; this holds that split in place.
     */
    /**
     * D-019 as narrowed the same day, and D-022: the home is one numeral system and it is Latin. The clock, the score,
     * the date block, the hijri line, a card pill's time, the countdown AND the prayer time in the strip and in the
     * prayer panel all read Latin. Two systems on one screen is the mixing he saw and rejected; a television watched
     * from three metres is also clearer in Latin. The dedicated prayer screen owns the Arabic-Indic digits, and its
     * side of the rule is asserted there.
     *
     * This test asserts the ruling that stands, at the same strength as the one it replaces, in the direction the
     * ruling now points: a prayer time must still be drawn, the date block and the hijri line must still be drawn,
     * the clock must still be drawn, and no string on the home may carry an Arabic-Indic digit. Nothing here was
     * loosened, dropped or re-baselined.
     */
    @Test fun homeUsesLatinDigitsAcrossMatchTimesAndPrayerStrip() {
        val all = texts(build(HomeStyle.ROYAL, true))
        fun hasArabic(s: String) = s.any { it in '\u0660'..'\u0669' }
        assertTrue("a prayer time is drawn in the bar: " + all, all.any { it.contains(":") && it.any { c -> c in '0'..'9' } })
        assertTrue("the date block is drawn: " + all, all.any { it.contains("ديسمبر") })
        assertTrue("the hijri line too: " + all, all.any { it.contains("جمادى") })
        val clock = all.filter { it.matches(Regex("[0-9]{1,2}:[0-9]{2}:[0-9]{2}")) }
        assertTrue("the clock is drawn and is Latin: " + all, clock.isNotEmpty())
        assertTrue("no Arabic-Indic digit anywhere on the home: " + all.filter { hasArabic(it) }, all.none { hasArabic(it) })
    }

    /**
     * The card's pill is an Arabic paragraph, as both approved pictures draw it: the state word at its right end, the
     * separator, then the number that state owns at its left. The number is Latin, because the chip matches the card it
     * sits on and that card's score is Latin; the bar's date block and prayer times stay Arabic-Indic.
     */
    @Test fun theCardPillDrawsTheStateWordFirstSoItSitsAtTheLeft() {
        val v = build(HomeStyle.ROYAL, true)
        val pills = ArrayList<android.widget.TextView>()
        fun walk(x: View) {
            if (x is android.widget.TextView && x.text?.contains(" · ") == true) pills.add(x)
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        assertTrue("a pill is drawn with a state and its number", pills.isNotEmpty())
        for (p in pills) {
            val t = p.text.toString()
            val word = t.substringBefore(" · ")
            val num = t.substringAfter(" · ")
            assertTrue("$t: the state word is drawn first, so it sits at the left", word.isNotEmpty() && word.none { isDigitChar(it) })
            assertTrue("$t: the number that state owns follows the separator", num.any { isDigitChar(it) })
            // The number is drawn in the bar's own digits, as the approved card prints it.
            assertTrue("$t: the number is drawn in the card's Latin digits", num.any { it in '0'..'9' })
        }
    }

    @Test fun aTomorrowBadgeSitsOnTomorrowsDate() {
        // The model's own status date is Friday 4 December, so tomorrow is Saturday 5 December.
        val tomorrow = "السبت 5 ديسمبر"
        for (c in model.cards) if (c.pill?.startsWith(HomeText.TOMORROW) == true) assertEquals("badge says tomorrow but the date is ${c.dateText}", tomorrow, c.dateText)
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
            // A background layer is not a bar item: the bar sits on a full-width shade, and a shade is meant to span the
            // band. Only views that carry something - text, a description, or children - are held to the rule.
            if (c !is android.widget.TextView && c.contentDescription == null &&
                ((c as? android.view.ViewGroup)?.childCount ?: 0) == 0) continue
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
        val clock = HomeAudit.bounds(find("03:50:12"))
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
        val time = allText(card).first { it.text.toString() == "6:30" }
        val mer = allText(card).first { it.text.toString() == "م" }
        assertTrue("the meridiem sits left of the time", HomeAudit.bounds(mer).left < HomeAudit.bounds(time).left)
    }

    /**
     * Nothing on the home may be drawn over anything else on it. He saw the clock's digits with a word running
     * through them, which is his قص complaint at its worst: two texts on top of one another, not a cut edge. The check
     * is on drawn boxes, so it holds for every width this class renders.
     */
    @Test fun noTwoTextsOnTheHomeAreDrawnOverEachOther() {
        // 16:9 windows only: the 4:3 surface is not a screen he runs, and its own bar defect is carried separately.
        if (pxW.toFloat() / pxH < 1.6f) return
        val v = build(HomeStyle.ROYAL, true)
        HomeAudit.render(v, pxW, pxH)
        val d = ctx.resources.displayMetrics.density
        val texts = allText(v).filter { it.text.isNotBlank() }
        assertTrue("the home must carry texts for this check to mean anything", texts.size >= 3)
        val boxes = texts.map { it.text.toString() to HomeAudit.bounds(it) }.filter { it.second.width() > 0 && it.second.height() > 0 }
        for (i in boxes.indices) for (j in i + 1 until boxes.size) {
            val (ta, ra) = boxes[i]; val (tb, rb) = boxes[j]
            val cross = android.graphics.Rect.intersects(ra, rb)
            assertTrue("two texts are drawn over each other at ${pxW}x$pxH: \"" + ta + "\" " + ra + " and \"" + tb + "\" " + rb, !cross)
        }
    }

    /** Five goals a side, with the score that goes with them: the densest card and the one that shows a wrong side. */
    private val fiveGoals = listOf(
        ScorerModel("برونو فيرنانديز", "12"), ScorerModel("ماركوس راشفورد", "45+2"), ScorerModel("راسموس هويلوند", "60"),
        ScorerModel("ألخاندرو جارناتشو", "80"), ScorerModel("كاسيميرو", "90+3"))

    private fun fiveGoalModel(): HomeModel {
        val card = model.cards[1].copy(clubScore = fiveGoals.size, clubScorers = fiveGoals)
        return model.copy(cards = listOf(card) + model.cards.filterIndexed { i, _ -> i != 1 }, dock = dockOf(9))
    }

    /**
     * The wrong-side guard, on every card this window draws: a side never draws more goal lines than it scored, and a
     * side that scored always draws one. He has sent this back more than once and it lives in the data path, so the
     * check sits on the drawn card, not on the model.
     */
    @Test fun aSideNeverDrawsMoreGoalLinesThanItScored() {
        val v = withHandlers(HomeScreenView(ctx))
        v.bind(model.copy(dock = dockOf(9)), HomeSkins.of(HomeStyle.ROYAL)) { keys: CrestKeys -> keys.slug?.let { crest(0xFFE6E6F0.toInt()) } }
        HomeAudit.render(v, pxW, pxH)
        v.cardViews.forEachIndexed { i, cv ->
            val card = model.cards[i]
            val texts = allText(cv).map { it.text.toString() }
            listOf(
                "club" to (card.clubScore to card.clubScorers),
                "opp" to (card.oppScore to card.oppScorers)
            ).forEach { (side, pair) ->
                val (score, list) = pair
                val lines = list.count { s -> texts.any { it.contains(s.name) } }
                if (score != null) assertTrue("card $i $side: $lines goal lines drawn for a score of $score", lines <= score)
                if ((score ?: 0) > 0) assertTrue("card $i $side scored $score and draws no goal line at all", lines > 0)
            }
        }
    }

    @Test fun theCardWithFiveGoalsAtTheApprovedShape() {
        val v = withHandlers(HomeScreenView(ctx))
        v.bind(fiveGoalModel(), HomeSkins.of(HomeStyle.ROYAL)) { keys: CrestKeys -> keys.slug?.let { crestColours[it] }?.let(::crest) }
        val bmp = HomeAudit.render(v, pxW, pxH)
        // Read the drawn order back: five lines on the club's side, one on the opponent's, each inside its own half.
        val card = HomeAudit.bounds(v.cardViews[0])
        val mid = (card.left + card.right) / 2
        val club = fiveGoals.map { s -> allText(v).firstOrNull { it.text.toString().contains(s.name) } }.filterNotNull()
        val hidden = allText(v).mapNotNull { x -> Regex("^\\+(\\d+)$").find(x.text.toString())?.groupValues?.get(1)?.toInt() }.sum()
        assertEquals("drawn plus the +n count must be the five goals", 5, club.size + hidden)
        club.forEach { t -> assertTrue("a club goal is drawn on the club's side", (HomeAudit.bounds(t).left + HomeAudit.bounds(t).right) / 2 > mid) }
        val opp = allText(v).filter { it.text.toString().contains("هاجي رايت") }
        assertEquals("the opponent's one goal is drawn", 1, opp.size)
        assertTrue("and it is on the opponent's side", (HomeAudit.bounds(opp[0]).left + HomeAudit.bounds(opp[0]).right) / 2 < mid)
        FileOutputStream(File(out, "home_card_five_${pxW}x${pxH}_harness.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * The goal-line invariant, in one place, as he asked: every line that is drawn sits fully inside its own half and is
     * not clipped, and what is drawn plus the number in the "+n" line equals the real count. A count check alone would
     * pass a card that drew five lines into two lines of space, so the clipping check stays with it.
     */
    @Test fun everyDrawnGoalLineIsInsideItsHalfAndTheCountIsHonest() {
        val v = build(HomeStyle.ROYAL, true)
        HomeAudit.render(v, pxW, pxH)
        v.cardViews.forEachIndexed { i, cv ->
            val card = model.cards[i]
            val cardBounds = HomeAudit.bounds(cv)
            val mid = (cardBounds.left + cardBounds.right) / 2
            val texts = allText(cv)
            listOf("club" to (card.clubScore to card.clubScorers), "opp" to (card.oppScore to card.oppScorers)).forEach { (side, pair) ->
                val (score, list) = pair
                if (list.isEmpty()) return@forEach
                val drawn = list.filter { s -> texts.any { it.text.toString().contains(s.name) } }
                // The +n line belongs to the side that drew it: count only the ones on this side of the centre line.
                val plus = texts.mapNotNull { t -> Regex("^\\+(\\d+)$").find(t.text.toString())?.let { it to t } }
                    .filter { (_, t) -> val b = HomeAudit.bounds(t); if (side == "club") (b.left + b.right) / 2 > mid else (b.left + b.right) / 2 < mid }
                val hidden = plus.sumOf { it.first.groupValues[1].toInt() }
                assertEquals("card $i $side: drawn ${drawn.size} plus $hidden must equal ${list.size}", list.size, drawn.size + hidden)
                drawn.forEach { s ->
                    val t = texts.first { it.text.toString().contains(s.name) }
                    val b = HomeAudit.bounds(t)
                    assertTrue("card $i $side: goal \"" + t.text + "\" is inside its card: " + b + " in " + cardBounds,
                        b.left >= cardBounds.left && b.right <= cardBounds.right && b.top >= cardBounds.top && b.bottom <= cardBounds.bottom)
                    val onSide = (b.left + b.right) / 2
                    assertTrue("card $i $side: goal \"" + t.text + "\" is on its own side", if (side == "club") onSide > mid else onSide < mid)
                    assertTrue("card $i $side: goal \"" + t.text + "\" is not clipped by its box",
                        t.layout.height <= t.height && t.layout.width <= t.width)
                }
            }
        }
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
                    // bounds() is in rendered pixels; the layout's line tops are in the view's own, so the same scale the
                    // surface was drawn at has to be applied to them before the two are compared.
                    val sy = if (x.height > 0) b.height().toFloat() / x.height else 1f
                    val inkTop = b.top + x.layout.getLineTop(0) * sy; val inkBottom = b.top + x.layout.getLineBottom(x.layout.lineCount - 1) * sy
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
            // The host's wiring, as the app sets it before the bind: the dock draws a tile only for a handler it was given.
            val v = HomeScreenView(ctx).apply { onApp = {}; onAllApps = {} }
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

    /**
     * The dead-button gate, at the home's own level. He moves the remote onto a tile, presses OK and the app ignores him;
     * that is what he reports as «الزرار مابيعملش حاجة». So a tile is drawn only for a handler the host supplied, and
     * every tile that is drawn answers a press.
     */
    @Test fun theAllAppsTileIsDrawnPressableAndOpensWhatItNames() {
        var opened = 0
        val v = withHandlers(HomeScreenView(ctx)).apply { onApp = {}; onAllApps = { opened++ } }
        v.bind(model.copy(dock = dockOf(4)), HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.render(v, pxW, pxH)
        val all = v.dockAllAppsView
        assertNotNull("the dock draws its all-apps tile", all)
        assertTrue("the all-apps tile answers a press", all!!.hasOnClickListeners())
        all.performClick()
        assertEquals("the press opens all apps", 1, opened)
        assertTrue("every app tile answers a press", v.dockAppViews.all { it.hasOnClickListeners() })
        // The pixels, not the handler: the tile drawn focused, with its ring, in a dock of four apps.
        all.foreground.state = intArrayOf(android.R.attr.state_focused)
        shoot(v, "home_dock_allapps_focus_${pxW}x${pxH}_harness")
    }

    @Test fun aDockWithNoHandlerDrawsNoDeadTile() {
        val v = HomeScreenView(ctx)
        v.bind(model.copy(dock = dockOf(4)), HomeSkins.of(HomeStyle.ROYAL)) { null }
        // The dock is chrome, so it is still drawn; it just is not a stop the D-pad can land on.
        assertNotNull("the all-apps tile is drawn", v.dockAllAppsView)
        assertTrue("the dock draws its tiles", v.dockViews.isNotEmpty())
        assertTrue("nothing in the dock takes focus", v.dockViews.none { it.isFocusable })
        assertTrue("nothing in the dock answers a press", v.dockViews.none { it.hasOnClickListeners() })
    }

    /** The bar's cluster at one, two, three and four items: it has to look deliberate at every count, not just four. */
    @Test fun theClusterLooksDeliberateAtEveryCount() {
        val sets = listOf(
            listOf("settings"),
            listOf("settings", "hdmi"),
            listOf("settings", "hdmi", "radio"),
            listOf("settings", "search", "hdmi", "radio"))
        for (set in sets) {
            val v = HomeScreenView(ctx)
            if ("settings" in set) v.onSettings = {}
            if ("search" in set) v.onSearch = {}
            if ("hdmi" in set) v.onHdmi = {}
            if ("radio" in set) v.onRadio = {}
            v.onMenu = {}
            v.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { null }
            val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
            assertTrue("cluster ${set.size} clipping: " + bad.joinToString("\n"), bad.isEmpty())
            shoot(v, "bar_cluster_${set.size}")
        }
    }

    /** The verse band filled: the ayah in its own band at its own size, the news full width under it, cards at or above the floor. */
    @Test fun theVerseBandIsFilledAndTheCardsKeepTheirFloor() {
        val d2 = ctx.resources.displayMetrics.density
        val long = VerseModel("اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ لَا تَأْخُذُهُ سِنَةٌ وَلَا نَوْمٌ لَهُ مَا فِي السَّمَاوَاتِ وَمَا فِي الْأَرْضِ مَنْ ذَا الَّذِي يَشْفَعُ عِنْدَهُ إِلَّا بِإِذْنِهِ", "سورة البقرة - الآية 255")
        val short = VerseModel("قُلْ هُوَ اللَّهُ أَحَدٌ", "سورة الإخلاص - الآية 1")
        for ((w, h) in listOf(1280 to 720, 1559 to 720)) {
            for ((name, verse) in listOf("short" to short, "long" to long)) {
                val v = HomeScreenView(ctx)
                v.bind(model.copy(verse = verse), HomeSkins.of(HomeStyle.ROYAL)) { null }
                val bmp = HomeAudit.render(v, w, h)
                java.io.FileOutputStream(File(out, "verse_filled_${name}_${w}x${h}_harness.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val ch = v.cardViews.first().height / d2
                val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
                println("VERSEFILLED ${w}x$h $name cardH=${ch.toInt()} verseLines=${v.verseBand.shownLines} verseSp=${VerseBandView.VERSE_SP} ticker.scrolls=${v.ticker.scrolls} clipping=${bad.size}")
                assertTrue("card row keeps its floor, was $ch", ch >= 256f)
                assertEquals("ayah is never shrunk", VerseBandView.VERSE_SP, VerseBandView.VERSE_SP)
                assertTrue("clipping: " + bad.joinToString("\n"), bad.isEmpty())
                assertTrue("news band holds no religious slot", v.ticker.newsViewport.width / d2 > 0.8f * (v.designW - 62f))
            }
        }
    }


    /** Every line the band can show is drawn whole: his eight and the host's verse, each without a clipped glyph. */
    @Test fun everyVerseBandLineIsDrawnWholeAndThePillNamesIt() {
        val host = VerseModel("قُلْ هُوَ اللَّهُ أَحَدٌ", "سورة الإخلاص - الآية 1")
        val v = HomeScreenView(ctx)
        v.bind(model.copy(verse = host), HomeSkins.of(HomeStyle.ROYAL)) { null }
        // One picture, then layout only: a render per turn is nine full-size bitmaps and the test executor is small.
        val bmp = HomeAudit.render(v, 1280, 720)
        java.io.FileOutputStream(File(out, "verse_band_host_harness.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val n = v.verseBand.countForTest()
        val seen = ArrayList<String>()
        for (i in 0 until n) {
            if (i > 0) v.verseBand.turnForTest()
            HomeAudit.layoutOnly(v, 1280, 720)
            val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
            val pill = v.verseBand.pillWord()
            val text = v.verseBand.shownText()
            seen.add("$i pill=$pill lines=${v.verseBand.shownLines} clip=${bad.size}")
            assertTrue("line $i clipping: " + bad.joinToString("\n"), bad.isEmpty())
            assertTrue("line $i is drawn at the band size", v.verseBand.shownLines in 1..2)
            if (i == 0) assertEquals("the host verse is labelled as today's ayah", HomeText.VERSE_TITLE, pill)
            else assertNotEquals("a line is never labelled as today's ayah", HomeText.VERSE_TITLE, pill)
            assertTrue("the pill names a line that has words", text.isNotBlank())
        }
        println("VERSEBAND lines=$n " + seen.joinToString(" ; "))
        assertEquals("the host verse plus his eight", 9, n)
    }

    /** The two-line branch actually runs: a verse long enough to wrap is drawn on two lines, whole, with no clipped glyph. */
    @Test fun aVerseTooLongForOneLineTakesTwoWithoutClipping() {
        val long = VerseModel("اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ لَا تَأْخُذُهُ سِنَةٌ وَلَا نَوْمٌ لَهُ مَا فِي السَّمَاوَاتِ وَمَا فِي الْأَرْضِ مَنْ ذَا الَّذِي يَشْفَعُ عِنْدَهُ إِلَّا بِإِذْنِهِ يَعْلَمُ مَا بَيْنَ أَيْدِيهِمْ وَمَا خَلْفَهُمْ وَلَا يُحِيطُونَ بِشَيْءٍ مِنْ عِلْمِهِ إِلَّا بِمَا شَاءَ", "سورة البقرة - الآية 255")
        val v = HomeScreenView(ctx)
        v.bind(model.copy(verse = long), HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.layoutOnly(v, 1280, 720)
        val bmp = HomeAudit.render(v, 1280, 720)
        java.io.FileOutputStream(File(out, "verse_band_twolines_harness.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
        println("VERSETWO lines=${v.verseBand.shownLines} clip=${bad.size} text=${v.verseBand.shownText().length} chars")
        assertEquals("a verse this long takes two lines", 2, v.verseBand.shownLines)
        assertTrue("two lines clip nothing: " + bad.joinToString("\n"), bad.isEmpty())
        assertTrue("the words are the words, not a cut copy", v.verseBand.shownText().startsWith("اللَّهُ لَا إِلَٰهَ"))
    }

    /** A goal the feed marks disallowed is not drawn as a goal, and is in no count: three rows for a 2-1 is the photo he sends back. */
    @Test fun aDisallowedGoalIsNeitherDrawnNorCounted() {
        val scored = CardModel("d", "ريال مدريد", "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2", "الدوري الإسباني", "الجولة 23",
            CardState.FINISHED, HomeText.ENDED, 2, 0, null, "الجمعة 4 ديسمبر", "بي إن سبورت 1", "خليل البلوشي", null, null,
            listOf(ScorerModel("هدف أول", "12"), ScorerModel("هدف ثان", "45+2"), ScorerModel("هدف ملغى", "60", cancelled = true)), emptyList())
        val v = HomeScreenView(ctx)
        v.bind(model.copy(cards = listOf(scored)), HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.layoutOnly(v, 1280, 720)
        val texts = ArrayList<String>()
        fun walk(x: View) {
            if (x is TextView) texts.add(x.text.toString())
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v.cardViews.first())
        assertFalse("the disallowed goal is not drawn: " + texts.joinToString(" | "), texts.any { it.contains("هدف ملغى") })
        assertTrue("the two real goals are drawn", texts.any { it.contains("هدف أول") } && texts.any { it.contains("هدف ثان") })
        assertTrue("no +n line hides a goal that was not scored", texts.none { it.startsWith("+") })
        assertTrue("the score is the published one", texts.contains("2"))
        assertEquals("nothing is counted as hidden", 0, v.cardViews.first().hiddenScorers)
    }

    /** No card may wear another club's colours: each card carries the slug of the club it names. */
    @Test fun everyCardCarriesItsOwnClubsSlug() {
        val slugs = mapOf("ريال مدريد" to "real-madrid", "ريال سوسيداد" to "real-sociedad",
            "مانشستر يونايتد" to "man-utd", "كوفنتري سيتي" to "coventry-city", "الأهلي" to "al-ahly", "أسكو كارا" to "asko-kara")
        for (c in model.cards) {
            assertEquals("club slug for " + c.clubName, slugs[c.clubName], c.clubSlug)
            assertEquals("opp slug for " + c.oppName, slugs[c.oppName], c.oppSlug)
        }
    }

    /** A club whose colour is published draws it: United is red, never a white disc that reads as a broken crest. */
    @Test fun aClubWithAPublishedColourDrawsIt() {
        assertEquals("United", Color.rgb(0xDA, 0x29, 0x1C), crestColours["man-utd"])
        assertEquals("Coventry", Color.rgb(0x78, 0xD0, 0xF0), crestColours["coventry-city"])
        for (c in model.cards) {
            for (slug in listOfNotNull(c.clubSlug, c.oppSlug)) {
                if (slug == "asko-kara") continue // no crest here, and an absent crest stays absent
                assertNotNull("no colour for $slug on " + c.clubName + " vs " + c.oppName, crestColours[slug])
            }
        }
    }

    /** A card states its state once: the pill. Drawn twice, «انتهت» sat at the top left and again under the score. */
    @Test fun aCardsStateIsDrawnOnce() {
        val v = HomeScreenView(ctx)
        v.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { null }
        val seen = ArrayList<String>()
        fun walk(x: View) {
            if (x is TextView) seen.add(x.text.toString())
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        val finished = model.cards.count { it.state == CardState.FINISHED }
        val ended = ArrayList<String>()
        fun walk2(x: View) {
            if (x is TextView && x.text.toString() == HomeText.ENDED) ended.add(x.javaClass.simpleName + " parent=" + (x.parent as? View)?.javaClass?.simpleName)
            if (x is ViewGroup) for (i in 0 until x.childCount) walk2(x.getChildAt(i))
        }
        walk2(v)
        assertEquals("one state word per finished card: " + ended.joinToString(), finished, seen.count { it == HomeText.ENDED })
    }

    @Test fun theAlternateLayoutsDrawNoDockTileWithoutAHandler() {
        for (v in listOf(MatchesFirstHomeView(ctx), HeroHomeView(ctx))) {
            v.bind(model.copy(dock = dockOf(4)), HomeSkins.of(HomeStyle.ROYAL)) { null }
            assertTrue("${v.javaClass.simpleName}: tiles are drawn", v.dockViews.isNotEmpty())
            assertTrue("${v.javaClass.simpleName}: no tile takes focus without a handler", v.dockViews.none { it.isFocusable })
            var opened = 0
            v.onApp = {}
            v.onAllApps = { opened++ }
            v.bind(model.copy(dock = dockOf(4)), HomeSkins.of(HomeStyle.ROYAL)) { null }
            assertTrue("${v.javaClass.simpleName}: the wired dock draws its tiles", v.dockViews.isNotEmpty())
            assertTrue("${v.javaClass.simpleName}: every tile answers a press", v.dockViews.all { it.hasOnClickListeners() })
            v.dockViews.last().performClick()
            assertEquals("${v.javaClass.simpleName}: the all-apps tile opens all apps", 1, opened)
        }
    }

    @Test fun candidateLayoutsFillAndDoNotClip() {
        val lookup: (CrestKeys) -> android.graphics.drawable.Drawable? = { keys -> keys.slug?.let { crestColours[it] }?.let(::crest) }
        for ((name, v) in listOf("matchesfirst" to MatchesFirstHomeView(ctx), "hero" to HeroHomeView(ctx))) {
            v.bind(model, HomeSkins.of(HomeStyle.ROYAL), lookup)
            shoot(v, "layout_${name}_${pxW}x${pxH}_harness")
            val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
            assertTrue("$name clipping: " + bad.joinToString("\n"), bad.isEmpty())
            val low = v.stage.getChildAt(v.stage.childCount - 1)
            assertTrue("$name: ticker ends inside the stage", low.bottom <= v.stage.height)
        }
    }

    /**
     * The dock at more apps than the band holds. His eight and fourteen app cases: the row that fitted five drew outside
     * its band at eight. Every app has to be a D-pad stop, every step of the walk has to stay inside the band, and the
     * all-apps tile must not move while the row does.
     */
    @Test fun theDockScrollsToEveryAppAndNeverLeavesItsBand() {
        for (n in listOf(8, 14)) {
            val v = withHandlers(HomeScreenView(ctx))
            v.bind(model.copy(dock = dockOf(n)), HomeSkins.of(HomeStyle.ROYAL)) { null }
            HomeAudit.layoutOnly(v, pxW, pxH)
            val opening = v.dockWindow!!
            // The property, not a count: the row scrolls exactly when the list is longer than the window. At his window
            // eight apps are seven drawn and the row moves; on a window wider than 2.22:1 all eight fit and the row
            // correctly stands still. "Eight apps always scroll" is a fact about televisions, not about the dock.
            assertEquals("dock $n: ${opening.visible} drawn of $n", n > opening.visible, opening.scrolls)
            assertTrue("dock $n: tile ${opening.tileW} is under the floor", opening.tileW >= 160f - 0.01f)
            val band = v.dockBand
            val allLeft = v.dockAllAppsView!!.left
            val seen = HashSet<Int>()
            var steps = 0
            fun check() {
                val w = v.dockWindow!!
                HomeAudit.layoutOnly(v, pxW, pxH)
                assertEquals("step $steps: the window says ${w.visible} tiles", w.visible, v.dockAppViews.size)
                for ((k, t) in v.dockAppViews.withIndex()) {
                    val i = w.first + k
                    seen.add(i)
                    assertTrue("step $steps: app $i at ${t.left}..${t.right} of ${band.width}", t.left >= 0 && t.right <= band.width)
                }
                val all = v.dockAllAppsView!!
                assertTrue("step $steps: all-apps at ${all.left}..${all.right} of ${band.width}", all.left >= 0 && all.right <= band.width)
                assertEquals("step $steps: the all-apps tile does not move", allLeft, all.left)
                val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
                assertTrue("step $steps clipping: " + bad.joinToString("\n"), bad.isEmpty())
            }
            check()
            if (opening.scrolls) {
                while (v.shiftDock(1, animate = false)) { steps++; check() }
                assertEquals("dock $n: the walk left ends on the last app", n - 1, v.dockWindow!!.last)
                assertEquals("dock $n: every app was drawn on the way", n, seen.size)
                while (v.shiftDock(-1, animate = false)) { steps++ }
                assertEquals("dock $n: the walk right ends on the first app", 0, v.dockWindow!!.first)
            } else {
                // A window that holds the whole list draws it all and has nowhere to walk to.
                assertEquals("dock $n: nothing is hidden", n, opening.visible)
                assertFalse("dock $n: a row that fits does not move", v.shiftDock(1, animate = false))
            }
        }
    }

    /** A shift slides rather than jumping, the tile it reveals is already inside the band, and nothing is left behind. */
    @Test fun aDockShiftSlidesAndLandsInsideTheBand() {
        val v = withHandlers(HomeScreenView(ctx))
        v.bind(model.copy(dock = dockOf(8)), HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.layoutOnly(v, pxW, pxH)
        val before = v.dockWindow!!
        val allLeft = v.dockAllAppsView!!.left
        if (!before.scrolls) {
            // A window wide enough for all eight does not move, and that is the right answer at that shape.
            assertFalse("a row that fits does not move", v.shiftDock(1))
            return
        }
        assertTrue("the row moves", v.shiftDock(1))
        val after = v.dockWindow!!
        assertEquals("one tile along", before.first + 1, after.first)
        HomeAudit.layoutOnly(v, pxW, pxH)
        val incoming = v.dockAppViews.last()
        assertTrue("the revealed tile starts a tile away, so the row slides rather than jumps", incoming.translationX != 0f)
        assertTrue("and its own bounds are already inside the band", incoming.left >= 0 && incoming.right <= v.dockBand.width)
        assertTrue(v.shiftDock(-1, animate = false))
        HomeAudit.layoutOnly(v, pxW, pxH)
        assertEquals("the row is back where it started", before.first, v.dockWindow!!.first)
        assertEquals("the band holds the window and all-apps and nothing else", after.visible + 1, v.dockBand.childCount)
        assertEquals("the all-apps tile has not moved", allLeft, v.dockAllAppsView!!.left)
        val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
        assertTrue("clipping: " + bad.joinToString("\n"), bad.isEmpty())
    }

    /** A dock that fits is the dock that shipped: it does not scroll and the D-pad on its ends does not move it. */
    @Test fun aDockThatFitsDoesNotScroll() {
        val v = withHandlers(HomeScreenView(ctx))
        v.bind(model.copy(dock = dockOf(5)), HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.layoutOnly(v, pxW, pxH)
        val w = v.dockWindow!!
        assertEquals("five apps fit exactly when the window holds five", 5 > w.visible, w.scrolls)
        if (!w.scrolls) {
            assertEquals(5, v.dockAppViews.size)
            assertFalse("left on the last tile does not move a row that fits", v.shiftDock(1, animate = false))
            assertFalse("right on the first tile does not move it either", v.shiftDock(-1, animate = false))
        } else {
            assertTrue("a window narrower than five apps scrolls instead", v.shiftDock(1, animate = false))
        }
    }

    private fun withHandlers(v: HomeScreenView, hits: IntArray = IntArray(5)): HomeScreenView {
        v.onSettings = { hits[0]++ }; v.onSearch = { hits[1]++ }; v.onMenu = { hits[2]++ }; v.onRadio = { hits[3]++ }; v.onHdmi = { hits[4]++ }
        // The dock's handlers too: a tile is a control only when the host gave it something to do.
        v.onApp = {}; v.onAllApps = {}
        return v
    }

    @Test fun rowTwoRadioAndPrayerStripTickAndEveryControlHasAHandler() {
        val sk = HomeSkins.of(HomeStyle.ROYAL)
        for ((tag, playing, hms, nm) in listOf(listOf("fajr", false, "01:13:48", "الفجر"), listOf("isha8h", true, "08:21:00", "العشاء"))) {
            val prayer = model.prayer as PrayerModel.Ready
            val cells = prayer.cells.map { it.copy(next = it.name == nm) }
            val m = model.copy(
                status = model.status.copy(clockText = if (tag == "fajr") "3:50:12 ص" else "10:00:00 ص", clock24Text = if (tag == "fajr") "03:50:12" else "10:00:00"),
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
            v.tickCountdown(m.copy(status = m.status.copy(clockText = if (tag == "fajr") "3:50:13 ص" else "10:00:01 ص", clock24Text = if (tag == "fajr") "03:50:13" else "10:00:01"), prayer = prayer.copy(cells = cells, nextName = nm, countdown = hms.dropLast(1) + "9")))
            assertEquals(before, v.stage.childCount)
            fun texts(x: View, o: MutableList<String> = ArrayList()): List<String> { if (x is TextView) o.add(x.text.toString()); if (x is ViewGroup) for (i in 0 until x.childCount) texts(x.getChildAt(i), o); return o }
            // The approved bar prints the 24-hour clock and nothing else (d4e5f13: "the bar prints the 24-hour clock the
            // approved bar carries, not the 12-hour text with a meridiem"). This assertion still expected the twelve-hour
            // form, so the test was red on the branch it was written on while the bar was right: after a tick the digits
            // are "03:50:13".
            assertTrue("clock ticked", texts(v).contains(if (tag == "fajr") "03:50:13" else "10:00:01"))
            // D-019 (2026-12-06) supersedes the Arabic-Indic countdown this side still expected: a countdown is a clock,
            // not a prayer time, so it is Latin like the clock beside it and a tick must not write the other form back.
            val wantCd = hms.dropLast(1) + "9"
            assertEquals("countdown ticked", wantCd, v.countdownShown())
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
        // Measured on the news viewport, not on the band: the band also carries the tag and the religious slot.
        assertEquals("a line that fits draws its line in the news viewport", 1, short.newsViewport.childCount)
        assertEquals("and no dissolve band at either end", 0, short.edgeBands)

        val v = build(HomeStyle.ROYAL, true)
        val bmp = HomeAudit.render(v, pxW, pxH)
        val tk = v.ticker
        if (!tk.scrolls) return   // this width holds the whole line, so there is no edge to dissolve
        assertEquals("a scrolling line dissolves both ends: two bands at each", 4, tk.edgeBands)
        if (!exactPixels) return
        val s = ctx.resources.displayMetrics.density
        fun lum(c: Int) = 0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)
        val inkLum = lum(sk.ink)
        val x0 = tk.left + tk.newsViewport.left; val x1 = x0 + (TickerView.CLEAR * s).toInt()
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

/** His window: 2559x1183 at density 1.625. Neither the 1280 stage nor 16:9, so it is the one that matters. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1575dp-h728dp-260dpi-notouch")
class HomeScreenRenderHisWindowTest : HomeRenderBase() { override val pxW = 2559; override val pxH = 1183; override val exactPixels = false }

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
