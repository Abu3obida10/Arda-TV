package com.uobidah.madridtv.screenhome

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Where the home's text is cut, element by element, instead of by scale. The home is already drawn at design size, so a
 * clipped club name or scorer line is a text box narrower than the string it holds, not a scaled page.
 *
 * His shape: 1559x720 design units, the surface the home draws at on his 2560x1183 TV, at mdpi where one design unit is
 * one pixel. For each text on the live card: the width the box gives the string, the width the string needs at its own
 * type size, and whether it ellipsised.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1559dp-h720dp-260dpi-notouch")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeTextMeasurementTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    // His density: 1.625, so the home's 1559x720 design units are 2533x1170 px.
    private val pxW = 2533
    private val pxH = 1170

    private fun sc(vararg n: Pair<String, String>) = n.map { ScorerModel(it.first, it.second) }
    private val base = CardModel("a", "ريال مدريد", "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2", "الدوري الإسباني", "الجولة 23",
        CardState.LIVE, HomeModelBuilder.pillFor(CardState.LIVE, "51", false, null, null), 1, 0, null, "الجمعة 4 ديسمبر", "بي إن سبورت 1", "خليل البلوشي", null, null, sc("إدواردو كامافينجا" to "51"), emptyList())
    private val finished = base.copy(matchKey = "b", pill = HomeText.ENDED, state = CardState.FINISHED, clubScore = 4, oppScore = 1, channel = "بي إن سبورت 3", commentator = "رؤوف خليف",
        clubName = "مانشستر يونايتد", clubSlug = "man-utd", oppName = "كوفنتري سيتي", oppSlug = "coventry-city", competition = "الدوري الإنجليزي الممتاز",
        clubScorers = sc("برونو فرنانديز" to "12", "ماركوس راشفورد" to "45+2"), oppScorers = sc("هاجي رايت" to "30"))
    private val upcoming = base.copy(matchKey = "c", clubName = "الأهلي", clubSlug = "al-ahly", oppName = "أسكو كارا", oppSlug = "asko-kara", competition = "كأس الكونفيدرالية الأفريقية", state = CardState.UPCOMING,
        pill = HomeText.TOMORROW + " · 6:30 م", dateText = "السبت 5 ديسمبر", clubScore = null, oppScore = null, kickoffText = "6:00 م", channel = "بي إن سبورت 2", commentator = "حفيظ دراجي", clubScorers = emptyList(), oppScorers = emptyList())

    private val model = HomeModel(
        StatusModel("الجمعة 4 ديسمبر 2026 م", "24 جمادى الآخرة 1448 هـ", false, "3:50:12 ص", "03:50:12"),
        listOf(upcoming, finished, base),
        PrayerModel.Ready(listOf(
            PrayerCell("fajr", "الفجر", "05:04 ص", true), PrayerCell("dhuhr", "الظهر", "11:47 ص", false), PrayerCell("asr", "العصر", "02:41 م", false),
            PrayerCell("maghrib", "المغرب", "05:00 م", false), PrayerCell("isha", "العشاء", "06:21 ص", false)), "الفجر", "01:13:48", 0.4f, false),
        WeatherModel.Ready("16°", "صافي", WeatherIcon.SUN, false),
        listOf(ForecastDay("غدا", WeatherIcon.CLOUD, "17°", "11°", null, "غائم")),
        null, listOf(TickerEntry.Match("الدوري الإسباني", "ريال مدريد", "ريال سوسيداد", 1, 0, HomeModelBuilder.liveWord("51", false), true, false)),
        NewsBand(), null, emptyList(), "ساقولة")

    @Test
    fun oneCardAtHisWindowShowsWhereItsTextIsCut() {
        val v = HomeScreenView(ctx)
        v.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.render(v, pxW, pxH)

        fun walk(x: View, out: MutableList<TextView>) {
            if (x is TextView) out.add(x)
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i), out)
        }
        val texts = ArrayList<TextView>()
        for ((i, card) in v.cardViews.withIndex()) {
        texts.clear()
        walk(card, texts)
        println("TEXTBOX card=" + i + " " + model.cards[i].clubName + " | " + model.cards[i].oppName + " | texts=" + texts.size + " cardW=" + card.width)
        for (t in texts) {
            val s = t.text?.toString() ?: ""
            if (s.isBlank()) continue
            val box = (t.width - t.paddingLeft - t.paddingRight).toFloat()
            val needed = t.paint.measureText(s)
            val ell = t.layout?.getEllipsisCount(0) ?: 0
            println("TEXTBOX text=\"" + s + "\" box=" + box + " needed=" + needed +
                " over=" + (needed - box) + " ellipsis=" + ell + " lines=" + (t.layout?.lineCount ?: 0) + " sp=" + t.textSize)
        }
        }
    }
    @Test
    fun everyTextOnTheHomeThatIsWiderThanItsBox() {
        val v = HomeScreenView(ctx)
        v.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.render(v, pxW, pxH)

        fun walk(x: View, out: MutableList<TextView>) {
            if (x is TextView) out.add(x)
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i), out)
        }
        val texts = ArrayList<TextView>()
        walk(v, texts)
        var over = 0
        var zero = 0
        var shrunk = 0
        var worst = 0f
        for (t in texts) {
            val s = t.text?.toString() ?: ""
            if (s.isBlank()) continue
            val box = (t.width - t.paddingLeft - t.paddingRight).toFloat()
            val needed = t.paint.measureText(s)
            val ell = t.layout?.getEllipsisCount(0) ?: 0
            // The designed size the label was built at, before the measure pass shrank it.
            val base = try {
                val f = t.javaClass.getDeclaredField("baseSp").apply { isAccessible = true }
                f.getFloat(t)
            } catch (e: Exception) { t.textSize }
            // The home draws on its own design surface, so ArdaText was given sizePx: baseSp is the designed size in
            // PIXELS, the same unit as textSize. Comparing it against sp invents a shrink that is not there.
            val drawn = t.textSize
            if (needed - box > 0.5f) {
                over++
                println("BARBOX OVER text=\"" + s + "\" box=" + box + " needed=" + needed + " over=" + (needed - box) + " ellipsis=" + ell + " base=" + base + " drawn=" + drawn)
            } else if (Math.abs(needed - box) <= 0.5f) zero++
            if (base - drawn > 0.6f) {
                shrunk++
                if (base - drawn > worst) worst = base - drawn
                println("BARBOX SHRUNK text=\"" + s + "\" base=" + base + " drawn=" + drawn + " lost=" + (base - drawn) + " box=" + box + " needed=" + needed)
            }
        }
        println("BARBOX total=" + texts.size + " over=" + over + " fittedToTheBox=" + zero + " shrunk=" + shrunk + " worstLostSp=" + worst)
    }
}
