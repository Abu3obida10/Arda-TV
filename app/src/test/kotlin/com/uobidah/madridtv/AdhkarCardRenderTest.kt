package com.uobidah.madridtv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import com.uobidah.madridtv.adhkarui.AdhkarController
import com.uobidah.madridtv.adhkarui.AdhkarPrefs
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.screenhome.CardModel
import com.uobidah.madridtv.screenhome.CardState
import com.uobidah.madridtv.screenhome.ForecastDay
import com.uobidah.madridtv.screenhome.HomeModel
import com.uobidah.madridtv.screenhome.NewsBand
import com.uobidah.madridtv.screenhome.HomeScreenView
import com.uobidah.madridtv.screenhome.HomeSkins
import com.uobidah.madridtv.screenhome.DockTile
import com.uobidah.madridtv.screenhome.HomeStyle
import com.uobidah.madridtv.screenhome.HomeText
import com.uobidah.madridtv.screenhome.PrayerCell
import com.uobidah.madridtv.screenhome.PrayerModel
import com.uobidah.madridtv.screenhome.ScorerModel
import com.uobidah.madridtv.screenhome.StatusModel
import com.uobidah.madridtv.screenhome.TickerEntry
import com.uobidah.madridtv.screenhome.WeatherIcon
import com.uobidah.madridtv.screenhome.WeatherModel
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId

/** Harness renders of the adhkar card over a home with matches loaded. Not a device or GPU result. */

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-hdpi-notouch")
class AdhkarCardRender1080Test {
    private val ctx = RuntimeEnvironment.getApplication()
    private val out = File(System.getProperty("adhkar.out") ?: "build/adhkar-shots").apply { mkdirs() }
    private val zone = ZoneId.of("Africa/Cairo")
    private val d = LocalDate.parse("2026-12-04")
    private val t = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val days = mapOf(d.minusDays(1) to t, d to t, d.plusDays(1) to t)
    private fun ms(h: Int, m: Int) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun sc(vararg n: Pair<String, String>) = n.map { ScorerModel(it.first, it.second) }

    private val card = CardModel(
        "a", "ريال مدريد", "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2",
        "الدوري الإسباني", "الجولة 23", CardState.LIVE, "51", 1, 0, null, "الجمعة 4 ديسمبر",
        "بي إن سبورت 1", "خليل البلوشي", null, null, sc("إدواردو كامافينجا" to "51"), emptyList()
    )

    private val model = HomeModel(
        status = StatusModel("الجمعة 4 ديسمبر", "24 جمادى الآخرة 1448", false, "6:52 م"),
        // The real home draws one card per favourite club, three of them here, so a render shows the row as it ships.
        cards = listOf(
            card,
            card.copy(matchKey = "b", clubName = "مانشستر يونايتد", clubSlug = "man-utd", oppName = "كوفنتري سيتي", oppSlug = "coventry",
                clubScore = 4, oppScore = 1, state = CardState.FINISHED, pill = HomeText.FULL_TIME, channel = "بي إن سبورت 3"),
            card.copy(matchKey = "c", clubName = "الأهلي", clubSlug = "al-ahly", oppName = "أسكو كارا", oppSlug = "asco-kara",
                clubScore = null, oppScore = null, state = CardState.UPCOMING, pill = HomeText.TOMORROW, kickoffText = "6:00 م", channel = "beIN SPORTS 2")
        ),
        prayer = PrayerModel.Ready(
            listOf(
                PrayerCell("fajr", "الفجر", "5:04 ص", false), PrayerCell("dhuhr", "الظهر", "11:47 ص", false),
                PrayerCell("asr", "العصر", "2:41 م", false), PrayerCell("maghrib", "المغرب", "5:00 م", true),
                PrayerCell("isha", "العشاء", "6:21 م", false)
            ), "المغرب", "00:08:20", 0.55f, false
        ),
        weather = WeatherModel.Ready("16°", "صافي", WeatherIcon.SUN, false),
        forecast = listOf(
            ForecastDay("غدا", WeatherIcon.CLOUD, "17°", "11°", null, "غائم"),
            ForecastDay("الأحد", WeatherIcon.RAIN, "16°", "10°", null, "مطر"),
            ForecastDay("الاثنين", WeatherIcon.PARTLY, "17°", "9°", null, "غائم جزئيا")
        ),
        verse = null,
        ticker = listOf(
            TickerEntry.Match("الدوري الإسباني", "ريال مدريد", "ريال سوسيداد", 1, 0, "51", true, false),
            TickerEntry.Headline("قرعة كأس العالم للأندية تقام الأسبوع المقبل", null)
        ),
        radio = null,
        // Harness placeholders: the real row is filled from the TV's installed apps with their own icons.
        dock = listOf(
            DockTile("p1", "تطبيق 1", "dk_ic_football"), DockTile("p2", "تطبيق 2", "dk_ic_tv_live"),
            DockTile("p3", "تطبيق 3", "dk_ic_radio"), DockTile("p4", "تطبيق 4", "dk_ic_quran"),
            DockTile("p5", "تطبيق 5", "dk_ic_adhkar")
        ),
        placeName = "ساقولة"
    )

    private fun crest(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    private fun scene(): Triple<FrameLayout, AdhkarController, HomeScreenView> {
        ctx.getSharedPreferences("madrid_adhkar", 0).edit().clear().commit()
        val home = HomeScreenView(ctx)
        val crests = mapOf("real-madrid" to Color.rgb(230, 230, 240), "real-sociedad" to Color.rgb(40, 90, 200))
        home.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { keys -> keys.slug?.let { crests[it] }?.let(::crest) }
        val wrap = FrameLayout(ctx)
        wrap.addView(home, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val c = AdhkarController(ctx, AdhkarPrefs(ctx), { zone }, { days }, {})
        wrap.addView(c.view, c.view.params())
        return Triple(wrap, c, home)
    }

    private fun shoot(v: View, name: String): Bitmap {
        val w = 1920; val h = 1080
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        FileOutputStream(File(out, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun inside(c: AdhkarController, wrap: FrameLayout) {
        val v = c.view
        assertTrue("card not visible", v.showing)
        assertTrue("card leaves the window: ${v.left},${v.top},${v.right},${v.bottom}", v.left >= 0 && v.top >= 0 && v.right <= wrap.width && v.bottom <= wrap.height)
        for (tv in listOf(v.title, v.body, v.hint)) {
            // Every line the text needs is drawn: the layout holds the whole string, nothing past maxLines, no ellipsis.
            val lay = tv.layout
            assertTrue("text cut at ${tv.text}", lay.lineCount <= tv.maxLines && (0 until lay.lineCount).none { lay.getEllipsisCount(it) > 0 })
            assertTrue("text taller than its box", tv.height >= lay.height)
        }
    }

    @Test fun dueCard() {
        val (wrap, c, _) = scene()
        c.tick(ms(16, 50))
        shoot(wrap, "card_due_1920x1080")
        inside(c, wrap)
    }

    @Test fun missedNote() {
        val (wrap, c, _) = scene()
        c.onLaunch(ms(7, 30))
        shoot(wrap, "card_missed_1920x1080")
        inside(c, wrap)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class AdhkarCardRender720Test {
    private val ctx = RuntimeEnvironment.getApplication()
    private val out = File(System.getProperty("adhkar.out") ?: "build/adhkar-shots").apply { mkdirs() }
    private val zone = ZoneId.of("Africa/Cairo")
    private val d = LocalDate.parse("2026-12-04")
    private val t = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val days = mapOf(d.minusDays(1) to t, d to t, d.plusDays(1) to t)
    private fun ms(h: Int, m: Int) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun sc(vararg n: Pair<String, String>) = n.map { ScorerModel(it.first, it.second) }

    private val card = CardModel(
        "a", "ريال مدريد", "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2",
        "الدوري الإسباني", "الجولة 23", CardState.LIVE, "51", 1, 0, null, "الجمعة 4 ديسمبر",
        "بي إن سبورت 1", "خليل البلوشي", null, null, sc("إدواردو كامافينجا" to "51"), emptyList()
    )

    private val model = HomeModel(
        status = StatusModel("الجمعة 4 ديسمبر", "24 جمادى الآخرة 1448", false, "6:52 م"),
        // The real home draws one card per favourite club, three of them here, so a render shows the row as it ships.
        cards = listOf(
            card,
            card.copy(matchKey = "b", clubName = "مانشستر يونايتد", clubSlug = "man-utd", oppName = "كوفنتري سيتي", oppSlug = "coventry",
                clubScore = 4, oppScore = 1, state = CardState.FINISHED, pill = HomeText.FULL_TIME, channel = "بي إن سبورت 3"),
            card.copy(matchKey = "c", clubName = "الأهلي", clubSlug = "al-ahly", oppName = "أسكو كارا", oppSlug = "asco-kara",
                clubScore = null, oppScore = null, state = CardState.UPCOMING, pill = HomeText.TOMORROW, kickoffText = "6:00 م", channel = "beIN SPORTS 2")
        ),
        prayer = PrayerModel.Ready(
            listOf(
                PrayerCell("fajr", "الفجر", "5:04 ص", false), PrayerCell("dhuhr", "الظهر", "11:47 ص", false),
                PrayerCell("asr", "العصر", "2:41 م", false), PrayerCell("maghrib", "المغرب", "5:00 م", true),
                PrayerCell("isha", "العشاء", "6:21 م", false)
            ), "المغرب", "00:08:20", 0.55f, false
        ),
        weather = WeatherModel.Ready("16°", "صافي", WeatherIcon.SUN, false),
        forecast = listOf(
            ForecastDay("غدا", WeatherIcon.CLOUD, "17°", "11°", null, "غائم"),
            ForecastDay("الأحد", WeatherIcon.RAIN, "16°", "10°", null, "مطر"),
            ForecastDay("الاثنين", WeatherIcon.PARTLY, "17°", "9°", null, "غائم جزئيا")
        ),
        verse = null,
        ticker = listOf(
            TickerEntry.Match("الدوري الإسباني", "ريال مدريد", "ريال سوسيداد", 1, 0, "51", true, false),
            TickerEntry.Headline("قرعة كأس العالم للأندية تقام الأسبوع المقبل", null)
        ),
        radio = null,
        // Harness placeholders: the real row is filled from the TV's installed apps with their own icons.
        dock = listOf(
            DockTile("p1", "تطبيق 1", "dk_ic_football"), DockTile("p2", "تطبيق 2", "dk_ic_tv_live"),
            DockTile("p3", "تطبيق 3", "dk_ic_radio"), DockTile("p4", "تطبيق 4", "dk_ic_quran"),
            DockTile("p5", "تطبيق 5", "dk_ic_adhkar")
        ),
        placeName = "ساقولة"
    )

    private fun crest(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    private fun scene(): Triple<FrameLayout, AdhkarController, HomeScreenView> {
        ctx.getSharedPreferences("madrid_adhkar", 0).edit().clear().commit()
        val home = HomeScreenView(ctx)
        val crests = mapOf("real-madrid" to Color.rgb(230, 230, 240), "real-sociedad" to Color.rgb(40, 90, 200))
        home.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { keys -> keys.slug?.let { crests[it] }?.let(::crest) }
        val wrap = FrameLayout(ctx)
        wrap.addView(home, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val c = AdhkarController(ctx, AdhkarPrefs(ctx), { zone }, { days }, {})
        wrap.addView(c.view, c.view.params())
        return Triple(wrap, c, home)
    }

    private fun shoot(v: View, name: String): Bitmap {
        val w = 1280; val h = 720
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        FileOutputStream(File(out, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun inside(c: AdhkarController, wrap: FrameLayout) {
        val v = c.view
        assertTrue("card not visible", v.showing)
        assertTrue("card leaves the window: ${v.left},${v.top},${v.right},${v.bottom}", v.left >= 0 && v.top >= 0 && v.right <= wrap.width && v.bottom <= wrap.height)
        for (tv in listOf(v.title, v.body, v.hint)) {
            // Every line the text needs is drawn: the layout holds the whole string, nothing past maxLines, no ellipsis.
            val lay = tv.layout
            assertTrue("text cut at ${tv.text}", lay.lineCount <= tv.maxLines && (0 until lay.lineCount).none { lay.getEllipsisCount(it) > 0 })
            assertTrue("text taller than its box", tv.height >= lay.height)
        }
    }

    @Test fun dueCard() {
        val (wrap, c, _) = scene()
        c.tick(ms(16, 50))
        shoot(wrap, "card_due_1280x720")
        inside(c, wrap)
    }

    @Test fun missedNote() {
        val (wrap, c, _) = scene()
        c.onLaunch(ms(7, 30))
        shoot(wrap, "card_missed_1280x720")
        inside(c, wrap)
    }
}
