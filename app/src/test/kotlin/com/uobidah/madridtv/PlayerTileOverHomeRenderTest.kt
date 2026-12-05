package com.uobidah.madridtv

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.uobidah.madridtv.browserplayer.BrowserPlayerHost
import com.uobidah.madridtv.browserplayer.BrowserPlayerView
import com.uobidah.madridtv.browserplayer.PaneEngine
import com.uobidah.madridtv.browserplayer.PaneTracks
import com.uobidah.madridtv.browserplayer.PlaybackState
import com.uobidah.madridtv.browserplayer.PlayerDisplay
import com.uobidah.madridtv.browserplayer.StreamEntry
import com.uobidah.madridtv.browserplayer.StreamRequest
import com.uobidah.madridtv.screenhome.CardModel
import com.uobidah.madridtv.screenhome.CardState
import com.uobidah.madridtv.screenhome.DockTile
import com.uobidah.madridtv.screenhome.ForecastDay
import com.uobidah.madridtv.screenhome.HomeModel
import com.uobidah.madridtv.screenhome.HomeScreenView
import com.uobidah.madridtv.screenhome.HomeSkins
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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The player at the sizes it shrinks to, drawn over the real home instead of an empty field.
 *
 * A tile is a picture sitting on a screen, so the only useful preview is the one with the screen behind it: this draws
 * the app's own home first, then the player over it. Robolectric drawings, not photos of a TV, and the harness has no
 * video decoder, so each picture rectangle is painted from the pane's real laid-out bounds and the footer says so.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1559dp-h720dp-263dpi")
class PlayerTileOverHomeRenderTest {

    private val ctx: Application get() = RuntimeEnvironment.getApplication()
    private val out = File(System.getProperty("player.out") ?: "build/player-over-home").apply { mkdirs() }

    private fun sc(vararg n: Pair<String, String>) = n.map { ScorerModel(it.first, it.second) }

    private val card = CardModel(
        "a", "ريال مدريد", "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2",
        "الدوري الإسباني", "الجولة 23", CardState.LIVE, "51", 1, 0, null, "الجمعة 4 ديسمبر",
        "بي إن سبورت 1", "خليل البلوشي", null, null, sc("إدواردو كامافينجا" to "51"), emptyList()
    )

    private val model = HomeModel(
        status = StatusModel("الجمعة 4 ديسمبر", "24 جمادى الآخرة 1448", false, "6:52 م"),
        cards = listOf(
            card,
            card.copy(matchKey = "b", clubName = "مانشستر يونايتد", clubSlug = "man-utd", oppName = "كوفنتري سيتي",
                oppSlug = "coventry", clubScore = 4, oppScore = 1, state = CardState.FINISHED,
                pill = HomeText.FULL_TIME, channel = "بي إن سبورت 3"),
            card.copy(matchKey = "c", clubName = "الأهلي", clubSlug = "al-ahly", oppName = "أسكو كارا", oppSlug = "asco-kara",
                clubScore = null, oppScore = null, state = CardState.UPCOMING, pill = HomeText.TOMORROW,
                kickoffText = "6:00 م", channel = "beIN SPORTS 2")
        ),
        prayer = PrayerModel.Ready(
            listOf(
                PrayerCell("fajr", "الفجر", "5:04 ص", false), PrayerCell("dhuhr", "الظهر", "11:47 ص", false),
                PrayerCell("asr", "العصر", "2:41 م", false), PrayerCell("maghrib", "المغرب", "5:00 م", true),
                PrayerCell("isha", "العشاء", "6:21 ص", false)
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
        dock = listOf(
            DockTile("p1", "تطبيق 1", "dk_ic_football"), DockTile("p2", "تطبيق 2", "dk_ic_tv_live"),
            DockTile("p3", "تطبيق 3", "dk_ic_radio"), DockTile("p4", "تطبيق 4", "dk_ic_quran"),
            DockTile("p5", "تطبيق 5", "dk_ic_adhkar")
        ),
        placeName = "ساقولة"
    )

    private fun crest(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    private class Host : BrowserPlayerHost {
        var exited = 0
        var display: PlayerDisplay? = null
        override fun onExit() { exited++ }
        override fun onDisplayChanged(display: PlayerDisplay) { this.display = display }
        override fun onSave(title: String, url: String) {}
        override fun library(): List<StreamEntry> = emptyList()
    }

    private class Engine : PaneEngine {
        override var listener: PaneEngine.Listener? = null
        private var playingState = false
        override val isPlaying: Boolean get() = playingState
        override fun attach(surface: android.view.SurfaceView?) {}
        override fun play(req: StreamRequest) { playingState = true }
        override fun setPlaying(playing: Boolean) { playingState = playing }
        override fun setMuted(muted: Boolean) {}
        override fun release() { playingState = false }
        override fun tracks(): PaneTracks = PaneTracks()
    }

    private fun force(v: View) {
        v.forceLayout()
        if (v is ViewGroup) for (i in 0 until v.childCount) force(v.getChildAt(i))
    }

    private fun lay(v: View, w: Int, h: Int) {
        force(v)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
    }

    private fun idle(ms: Long) = org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

    /** The home the launcher really draws, with the player over it, at his TV window. */
    private fun shot(name: String, display: PlayerDisplay) {
        val w = 2560
        val h = 1183
        val home = HomeScreenView(ctx)
        val crests = mapOf("real-madrid" to Color.rgb(230, 230, 240), "real-sociedad" to Color.rgb(40, 90, 200))
        home.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { keys -> keys.slug?.let { crests[it] }?.let(::crest) }

        val wrap = FrameLayout(ctx)
        wrap.addView(home, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val player = BrowserPlayerView(ctx, Host()) { Engine() }
        wrap.addView(player, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        lay(wrap, w, h)
        player.requestFocus()
        player.openStream("https://a.b/live.m3u8")
        player.paneAt(0)!!.setVideoSizeForTest(1280, 720)
        player.paneAt(0)!!.onState?.invoke(PlaybackState(positionMs = 94_000, durationMs = 252_000, playing = true))
        player.setDisplay(display)
        lay(wrap, w, h)
        idle(300)

        // The home is the real screen at full size behind the player, which is the point of this render.
        assertEquals("the home is not the full window", w, home.width)
        assertEquals("the home is not the full window", h, home.height)
        assertEquals("the player is not drawn over the whole window", w, player.width)

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        wrap.draw(c)

        // Robolectric does not clip a SurfaceView, so the picture rectangle is painted where the pane really put it.
        val p = player.paneAt(0)!!
        // surfaceBounds is the video rectangle the decoder asked for, not the part of it on screen: a letterboxed
        // picture hangs past its pane on every side. The visible picture is that rectangle clipped to the pane, and
        // the pane's own position in the frame is what says where it sits.
        val b = p.surfaceBounds()
        val l = (p.left + b[0].coerceIn(0, p.width)).toFloat(); val t = (p.top + b[1].coerceIn(0, p.height)).toFloat()
        val r = (p.left + b[2].coerceIn(0, p.width)).toFloat(); val bt = (p.top + b[3].coerceIn(0, p.height)).toFloat()
        if (r > l && bt > t) {
            val fill = Paint().apply { style = Paint.Style.FILL; color = Color.rgb(14, 34, 74) }
            val line = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.rgb(30, 52, 96) }
            c.save()
            c.clipRect(l, t, r, bt)
            c.drawRect(l, t, r, bt, fill)
            var x = l
            while (x < r) { c.drawLine(x, t, x, bt, line); x += 96f }
            var y = t
            while (y < bt) { c.drawLine(l, y, r, y, line); y += 96f }
            fill.color = Color.argb(60, 255, 255, 255)
            c.drawOval(l + (r - l) * 0.22f, t + (bt - t) * 0.22f, r - (r - l) * 0.22f, bt - (bt - t) * 0.22f, fill)
            c.restore()
        }
        for (v in listOf(player.controlBar(), player.bandViewForTest(), player.panelViewForTest())) {
            if (v.visibility != View.VISIBLE || v.width <= 0) continue
            c.save(); c.translate(v.left.toFloat(), v.top.toFloat()); v.draw(c); c.restore()
        }

        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 255, 255, 255); textSize = 20f }
        c.drawText(
            "PREVIEW · harness render, not the app · the real home with the player over it · the harness draws no video frame",
            28f, h - 18f, footer
        )

        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        when (display) {
            PlayerDisplay.TILE -> {
                // A corner tile belongs in a corner, not floating in the middle of the screen.
                assertTrue("the tile is not in the bottom half", t > h / 2)
                assertTrue("the tile is not in the left half", r < w / 2)
            }
            PlayerDisplay.WINDOW -> {
                // The window's own placement is the designer's; what this render has to prove is that it is smaller
                // than the frame and inside it, so the picture is a window and not a second full screen.
                assertTrue("the window is not smaller than the screen", r - l < w)
                assertTrue("the window runs off the frame", l >= 0f && r <= w.toFloat())
                assertTrue("the window runs off the frame", t >= 0f && bt <= h.toFloat())
                assertTrue("the window fills the frame height", p.height < h)
            }
            PlayerDisplay.FULL -> Unit
        }
    }

    @Test fun theCornerTileSitsOverTheHome() = shot("player_tile_over_home_2560x1183", PlayerDisplay.TILE)

    @Test fun theWindowSitsOverTheHome() = shot("player_window_over_home_2560x1183", PlayerDisplay.WINDOW)
}
