package com.uobidah.madridtv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Harness renders of the side menu over the home. Robolectric draws the menu and the home in one bitmap, but it does
 * not apply a RenderEffect, so the home in these shots is unblurred even though the app blurs it on the device.
 * Nothing here is a device or GPU result.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-hdpi-notouch")
class SideMenuRenderTest {

    private val ctx = RuntimeEnvironment.getApplication()
    private val out = File(System.getProperty("menu.out") ?: "build/menu-shots").apply { mkdirs() }
    private val d get() = ctx.resources.displayMetrics.density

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

    private class Host : SideMenu.Host {
        var last: String? = null
        override fun openHisn() { last = "hisn" }
        override fun openAllMatches() { last = "all-matches" }
        override fun openPlayer() {}
        override fun openChannels() {}
        override fun openIptv() {}
override fun openQuran() {}
    }

    private fun crest(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    private fun root(): Triple<FrameLayout, HomeScreenView, SideMenu> {
        val home = HomeScreenView(ctx)
        val crests = mapOf("real-madrid" to Color.rgb(230, 230, 240), "real-sociedad" to Color.rgb(40, 90, 200))
        home.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { keys -> keys.slug?.let { crests[it] }?.let(::crest) }
        val wrap = FrameLayout(ctx)
        wrap.addView(home, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val menu = SideMenu(ctx, Host())
        wrap.addView(menu, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        return Triple(wrap, home, menu)
    }

    private fun shoot(v: View, name: String) {
        val w = 1920; val h = 1080
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        FileOutputStream(File(out, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun texts(v: View): List<String> {
        val acc = ArrayList<String>()
        fun walk(x: View) {
            if (x is TextView && x.text.isNotEmpty()) acc.add(x.text.toString())
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        return acc
    }

    @Test fun menuOverlaysTheHomeWithoutMovingIt() {
        val (wrap, home, menu) = root()
        shoot(wrap, "home_apps_only_dock_1920x1080_harness")
        val before = intArrayOf(home.left, home.top, home.right, home.bottom, home.width, home.height)
        menu.open(home)
        wrap.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
        wrap.layout(0, 0, 1920, 1080)
        val after = intArrayOf(home.left, home.top, home.right, home.bottom, home.width, home.height)
        assertEquals("the menu pushed the home aside", before.toList(), after.toList())
        assertTrue("menu is not open", menu.isOpen)
        assertEquals("menu is not visible", View.VISIBLE, menu.visibility)
        assertEquals("menu is not the last child, so it cannot draw on top", menu, wrap.getChildAt(wrap.childCount - 1))
        val panel = menu.panel
        assertEquals("panel width is not 360dp", (360f * d).toInt(), panel.width)
        // Only rows that reach a real destination: a row that closes the menu and does nothing is the failure he reported.
        assertEquals(
            "menu items",
            listOf("القائمة", "الأذكار", "القرآن الكريم", "كل المباريات", "المشغل", "قنوات الاشتراك", "اشتراك IPTV"),
            texts(panel)
        )
        shoot(wrap, "menu_open_over_home_1920x1080_harness")
        menu.close()
        assertTrue("menu did not close", !menu.isOpen)
        assertEquals("menu still visible after close", View.GONE, menu.visibility)
        assertEquals("menu still open after close", false, menu.isOpen)
    }

    @Test fun theFirstRowTakesFocusWhenTheMenuOpens() {
        val (wrap, home, menu) = root()
        menu.open(home)
        wrap.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
        wrap.layout(0, 0, 1920, 1080)
        val panel = menu.panel
        // The row after the title and its spacer: focus must land on a row, never on the home underneath.
        val row = (0 until panel.childCount).map { panel.getChildAt(it) }.firstOrNull { it.isFocusable && it.isClickable }
        assertTrue("no focusable row in the menu", row != null)
        // Robolectric grants no window focus, so the harness checks the target by identity rather than isFocused.
        assertTrue("open() did not target the first real row", menu.focusTarget === row)
    }
}

/** One focus stop per top-bar chip: the frame is the stop and the child is inert. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-hdpi-notouch")
class MenuChipStopTest {
    private val ctx = RuntimeEnvironment.getApplication()

    @Test fun theMenuChipIsOneStopAndPresses() {
        var opened = 0
        val home = HomeHost(ctx, object : HomeHost.Host {
            override fun openMatch(matchKey: String?) {}
        override fun openFavourites() {}
            override fun openSettings() {}
            override fun openHisn() {}
            override fun openIptv() {}
            override fun openMenu() { opened++ }
        override fun openRadio() {}
        override fun openHdmi(port: Int) {}
        override fun canSwitchInput(port: Int) = false
            override fun openApp(tile: com.uobidah.madridtv.screenhome.DockTile) {}
            override fun openAllApps() {}
        }, NoCrest)
        val card = com.uobidah.madridtv.screenhome.CardModel(
            "a", "ريال مدريد", "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2", "الدوري", "الجولة",
            com.uobidah.madridtv.screenhome.CardState.LIVE, "51", 1, 0, null, null, null, null, null, null, emptyList(), emptyList()
        )
        val model = com.uobidah.madridtv.screenhome.HomeModel(
            com.uobidah.madridtv.screenhome.StatusModel("الجمعة 4 ديسمبر", null, false, "6:52 م"),
            listOf(card),
            com.uobidah.madridtv.screenhome.PrayerModel.Absent,
            com.uobidah.madridtv.screenhome.WeatherModel.Absent,
            emptyList(), null, emptyList(), NewsBand(), null, emptyList(), null
        )
        home.bind(com.uobidah.madridtv.HomeLoader.Loaded(model, null))
        val view = home.getChildAt(0) as android.view.ViewGroup
        val screen = view.getChildAt(0) as android.view.ViewGroup
        fun find(v: android.view.View): android.view.View? {
            if (v.contentDescription?.toString() == com.uobidah.madridtv.screenhome.HomeText.MENU) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        // The name sits on the inner frame and the focus stop is the frame around it, exactly like the settings chip.
        // The D-pad lands on the stop; the named child must stay inert so a press cannot be swallowed by a child.
        val named = find(screen)
        assertTrue("menu chip not found", named != null)
        assertTrue("the named child of the chip is itself a focus stop", !named!!.isFocusable && !named.isClickable)
        var stop: android.view.View? = named
        while (stop != null && !(stop.isFocusable && stop.isClickable)) stop = stop.parent as? android.view.View
        assertTrue("the chip has no focus stop around it", stop != null && stop !== named)
        val box = stop as android.view.ViewGroup
        for (i in 0 until box.childCount) {
            assertTrue("child $i of the chip is a second focus stop", !box.getChildAt(i).isFocusable)
            assertTrue("child $i of the chip is clickable", !box.getChildAt(i).isClickable)
        }
        stop.performClick()
        assertEquals("pressing the chip did not open the menu", 1, opened)
    }
}
