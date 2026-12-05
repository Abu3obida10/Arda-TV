package com.uobidah.madridtv.browserplayer

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * Harness renders of the player at his TV window, 2560x1183, and at 1280x720. Robolectric drawings, not photos of a TV:
 * the harness has no video decoder, so each pane's picture rectangle is painted from its real laid-out bounds and the
 * footer says so on the image itself.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1559dp-h720dp-263dpi")
class RenderPlayerTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun force(v: View) { v.forceLayout(); if (v is ViewGroup) for (i in 0 until v.childCount) force(v.getChildAt(i)) }

    private fun lay(v: View, w: Int, h: Int) {
        force(v)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
    }

    private fun idle(ms: Long) = org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

    private fun shot(name: String, w: Int, h: Int, before: (BrowserPlayerView) -> Unit = {}, after: (BrowserPlayerView) -> Unit = {}) {
        val v = BrowserPlayerView(app, FakeHost()) { FakeEngine() }
        before(v)
        lay(v, w, h)
        after(v)
        lay(v, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        // What the launcher looks like behind a window or a tile, so the picture edge is visible in the preview.
        c.drawColor(Color.rgb(12, 26, 66))
        v.draw(c)
        paintPanes(v, c)
        over(v.controlBar(), c)
        over(v.bandViewForTest(), c)
        over(v.panelViewForTest(), c)
        footer(c, w, h)
        val dir = File(System.getProperty("render.dir") ?: "build/renders").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(w, bmp.width)
        assertEquals(h, bmp.height)
    }

    /** Robolectric does not clip a SurfaceView, so the video rectangle is painted where the pane really put it. */
    private fun paintPanes(v: BrowserPlayerView, c: Canvas) {
        val fill = Paint().apply { style = Paint.Style.FILL }
        val line = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.rgb(30, 52, 96) }
        for (i in 0 until v.paneCount()) {
            val p = v.paneAt(i)!!
            // surfaceBounds is the video rect the decoder asked for, not the part on screen: clip it to the pane,
            // or the painted picture lands outside the pane it belongs to.
            val b = p.surfaceBounds()
            val l = (p.left + b[0].coerceIn(0, p.width)).toFloat(); val t = (p.top + b[1].coerceIn(0, p.height)).toFloat()
            val r = (p.left + b[2].coerceIn(0, p.width)).toFloat(); val bt = (p.top + b[3].coerceIn(0, p.height)).toFloat()
            if (r <= l || bt <= t) continue
            c.save()
            c.clipRect(l, t, r, bt)
            fill.color = if (i == 0) Color.rgb(14, 34, 74) else Color.rgb(38, 20, 34)
            c.drawRect(l, t, r, bt, fill)
            var x = l
            while (x < r) { c.drawLine(x, t, x, bt, line); x += 96f }
            var y = t
            while (y < bt) { c.drawLine(l, y, r, y, line); y += 96f }
            fill.color = Color.argb(60, 255, 255, 255)
            c.drawOval(l + (r - l) * 0.22f, t + (bt - t) * 0.22f, r - (r - l) * 0.22f, bt - (bt - t) * 0.22f, fill)
            c.restore()
        }
        // The pane's frame is a view of the window, which the television composites above the video surface, so it is
        // drawn above the painted picture here too. In one pane there is no frame and nothing is drawn.
        for (i in 0 until v.paneCount()) {
            val p = v.paneAt(i) ?: continue
            val f = p.frameViewForTest()
            if (f.visibility != View.VISIBLE || f.width <= 0) continue
            c.save()
            c.translate((p.left + f.left).toFloat(), (p.top + f.top).toFloat())
            f.draw(c)
            c.restore()
        }
    }

    private fun absLeftIn(v: View, root: View): Int {
        var x = 0; var c: View? = v
        while (c != null && c !== root) { x += c.left; c = c.parent as? View }
        return x
    }

    private fun absTopIn(v: View, root: View): Int {
        var y = 0; var c: View? = v
        while (c != null && c !== root) { y += c.top; c = c.parent as? View }
        return y
    }

    private fun over(view: View, c: Canvas) {
        if (view.visibility != View.VISIBLE || view.width <= 0) return
        c.save()
        c.translate(view.left.toFloat(), view.top.toFloat())
        view.draw(c)
        c.restore()
    }

    private fun footer(c: Canvas, w: Int, h: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 255, 255, 255); textSize = 20f }
        c.drawText(
            "PREVIEW · harness render, not the app · browser player · sample data · the harness draws no video frame",
            28f, h - 18f, p
        )
    }

    private fun withStream(v: BrowserPlayerView, live: Boolean = false) {
        v.requestFocus()
        v.openStream("https://a.b/live.m3u8")
        v.paneAt(0)!!.setVideoSizeForTest(1280, 720)
        val state = if (live) PlaybackState(live = true, playing = true)
        else PlaybackState(positionMs = 94_000, durationMs = 252_000, playing = true)
        v.paneAt(0)!!.onState?.invoke(state)
    }

    @Test fun geometryReport() {
        val v = BrowserPlayerView(app, FakeHost()) { FakeEngine() }
        withStream(v)
        v.setTitle("ريال مدريد × برشلونة")
        lay(v, 2560, 1183)
        val d = app.resources.displayMetrics.density
        val bar = v.controlBar()
        println("GEOM density=$d frame=${v.width}x${v.height} bar=${bar.width}x${bar.height} barAt=${bar.left},${bar.top} barVisible=${bar.visibility}")
        println("GEOM barParent=${(bar.parent as View).javaClass.simpleName} parentSize=${(bar.parent as View).width}x${(bar.parent as View).height}")
        val g = bar as android.view.ViewGroup
        for (i in 0 until g.childCount) {
            val c = g.getChildAt(i)
            val name = c.javaClass.simpleName + "/" + (c.tag?.toString() ?: "-")
            println("GEOM barChild$i $name ${c.width}x${c.height} at ${c.left},${c.top}..${c.right},${c.bottom}")
        }
        for (i in 0 until v.childCount) {
            val c = v.getChildAt(i)
            println("GEOM rootChild$i ${c.javaClass.simpleName} ${c.width}x${c.height} at ${c.left},${c.top}")
        }
    }

    @Test fun fullScreenChromeHidden() {
        shot("player_full_2560x1183", 2560, 1183,
            before = { v ->
                withStream(v); v.setTitle("ريال مدريد × برشلونة")
                v.controlBar().let { (it as PlayerChrome).setMeta("beIN SPORTS 1 · استاد برنابيو · الجولة 12") }
            },
            after = { idle(3_300) })
    }

    @Test fun fullScreenChromeShown() {
        shot("player_chrome_2560x1183", 2560, 1183,
            before = { v ->
                withStream(v); v.setTitle("ريال مدريد × برشلونة")
                (v.controlBar() as PlayerChrome).setMeta("beIN SPORTS 1 · استاد برنابيو · الجولة 12")
            },
            after = { v -> v.showBar() })
    }

    @Test fun settingsPanelGeometry() {
        val v = BrowserPlayerView(app, FakeHost()) { FakeEngine() }
        withStream(v); v.showBar(); v.openSettingsForTest()
        lay(v, 2560, 1183)
        val p = v.panelViewForTest() as OptionsPanel
        println("GEOM panel ${p.width}x${p.height} at ${p.left},${p.top}..${p.right},${p.bottom}")
        val col = p.getChildAt(0) as android.view.ViewGroup
        println("GEOM card ${col.width}x${col.height} at ${col.left},${col.top}")
        for (i in 0 until col.childCount) {
            val c = col.getChildAt(i)
            println("GEOM cardChild$i ${c.javaClass.simpleName} h=${c.height} at ${c.top}..${c.bottom}")
        }
    }

    @Test fun chromeAt1080() {
        shot("player_chrome_1920x1080", 1920, 1080,
            before = { v ->
                withStream(v); v.setTitle("ريال مدريد × برشلونة")
                (v.controlBar() as PlayerChrome).setMeta("beIN SPORTS 1 · استاد برنابيو · الجولة 12")
            },
            after = { v -> v.showBar() })
    }

    @Test fun settingsAt1080() {
        shot("player_settings_1920x1080", 1920, 1080,
            before = { v ->
                withStream(v); v.setTitle("ريال مدريد × برشلونة")
                (v.controlBar() as PlayerChrome).setMeta("beIN SPORTS 1 · استاد برنابيو · الجولة 12")
            },
            after = { v -> v.showBar(); v.openSettingsForTest(); v.settingsFocusForTest(1) })
    }

    @Test fun settingsPanelOverTheChrome() {
        shot("player_settings_2560x1183", 2560, 1183,
            before = { v ->
                withStream(v); v.setTitle("ريال مدريد × برشلونة")
                (v.controlBar() as PlayerChrome).setMeta("beIN SPORTS 1 · استاد برنابيو · الجولة 12")
            },
            after = { v -> v.showBar(); v.openSettingsForTest(); v.settingsFocusForTest(1) })
    }

    @Test fun subtitlesOverThePicture() {
        shot("player_subs_2560x1183", 2560, 1183,
            before = { v -> withStream(v); v.setTitle("ريال مدريد × برشلونة") },
            after = { v ->
                v.showBar()
                v.paneAt(0)!!.onCues?.invoke(listOf("هدف ريال مدريد عن طريق فينيسيوس جونيور"))
            })
    }

    @Test fun windowOverTheLauncher() {
        shot("player_window_2560x1183", 2560, 1183,
            before = { v -> withStream(v); v.setTitle("ريال مدريد × برشلونة"); v.setDisplay(PlayerDisplay.WINDOW) })
    }

    @Test fun cornerTileOverTheLauncher() {
        shot("player_tile_2560x1183", 2560, 1183,
            before = { v -> withStream(v); v.setDisplay(PlayerDisplay.TILE) })
    }

    @Test fun theOptionsMenuSaysWhatTheStreamCarries() {
        shot("player_menu_2560x1183", 2560, 1183,
            before = { v -> withStream(v); v.setTitle("ريال مدريد × برشلونة") },
            after = { v -> v.clickChipForTest("الصوت والجودة") })
    }

    @Test fun chromeAndSubtitlesAtSevenTwenty() {
        shot("player_chrome_1280x720", 1280, 720,
            before = { v -> withStream(v); v.setTitle("ريال مدريد × برشلونة") },
            after = { v -> v.showBar() })
        shot("player_subs_1280x720", 1280, 720,
            before = { v -> withStream(v); v.setTitle("ريال مدريد × برشلونة") },
            after = { v ->
                v.showBar()
                v.paneAt(0)!!.onCues?.invoke(listOf("هدف ريال مدريد عن طريق فينيسيوس جونيور"))
            })
    }

    @Test fun aLiveStreamDrawsNoProgressLine() {
        shot("player_live_2560x1183", 2560, 1183,
            before = { v ->
                withStream(v, live = true); v.setTitle("الأهلي × الزمالك")
                (v.controlBar() as PlayerChrome).let {
                    it.setMeta("ON Sport 1 · استاد القاهرة · الدوري المصري")
                    it.setLive(true, "68'")
                }
            },
            after = { v -> v.showBar() })
    }

    /**
     * FILL has to leave no black edge at all, and he will look. So this measures it: the surface covers the pane, the
     * surface keeps the stream's ratio, and the painted picture reaches the edges away from the pane's own frame.
     */
    private fun fillLeavesNoBar(name: String, w: Int, h: Int) {
        val v = BrowserPlayerView(app, FakeHost()) { FakeEngine() }
        v.requestFocus()
        v.openStream("https://a.b/live.m3u8")
        v.paneAt(0)!!.setVideoSizeForTest(1280, 720)
        v.paneAt(0)!!.onState?.invoke(PlaybackState(positionMs = 94_000, durationMs = 252_000, playing = true))
        v.setTitle("\u0631\u064a\u0627\u0644 \u0645\u062f\u0631\u064a\u062f \u00d7 \u0628\u0631\u0634\u0644\u0648\u0646\u0629")
        v.setAspect(AspectMode.FILL)
        lay(v, w, h)
        v.showBar()
        lay(v, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)
        v.draw(c)
        paintPanes(v, c)
        over(v.controlBar(), c)
        over(v.bandViewForTest(), c)
        over(v.panelViewForTest(), c)
        footer(c, w, h)
        val dir = File(System.getProperty("render.dir") ?: "build/renders").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val pane = v.paneAt(0)!!
        val b = pane.surfaceBounds()
        assertTrue("FILL left a bar: surface ${b[2] - b[0]}x${b[3] - b[1]} in a ${pane.width}x${pane.height} pane",
            b[2] - b[0] >= pane.width && b[3] - b[1] >= pane.height)
        assertEquals("FILL bent the picture", 1280.0 / 720.0, (b[2] - b[0]).toDouble() / (b[3] - b[1]), 0.01)
        for ((x, y) in listOf(10 to h / 2, w - 11 to h / 2, w / 2 to 10)) {
            val px = bmp.getPixel(x, y)
            assertTrue("black edge at $x,$y: ${Integer.toHexString(px)}", px != Color.BLACK && px != Color.TRANSPARENT)
        }
    }

    @Test fun fillLeavesNoBarAtHisWindow() = fillLeavesNoBar("player_fill_2560x1183", 2560, 1183)

    @Test fun fillLeavesNoBarAtSevenTwenty() = fillLeavesNoBar("player_fill_1280x720", 1280, 720)

    /**
     * FILL next to FIT on the same 16:9 fixture at his window, so the difference is one glance and not an explanation.
     * Two panes, each half the image: FILL reaches every edge, FIT keeps the whole picture and shows the bars.
     */
    @Test fun fillNextToFit() {
        val w = 2560
        val h = 1183
        val half = w / 2
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)
        // Arabic reads right to left, so FILL, the default, sits on the right and FIT on the left.
        val order = listOf(AspectMode.FILL, AspectMode.FIT)
        order.forEachIndexed { i, mode ->
            val v = BrowserPlayerView(app, FakeHost()) { FakeEngine() }
            v.requestFocus()
            v.openStream("https://a.b/live.m3u8")
            v.paneAt(0)!!.setVideoSizeForTest(1280, 720)
            v.paneAt(0)!!.onState?.invoke(PlaybackState(positionMs = 94_000, durationMs = 252_000, playing = true))
            v.setAspect(mode)
            // Twice: the first pass applies the pane size, the second applies the surface rect the mode computed.
            lay(v, half, h)
            lay(v, half, h)
            idle(3_400)
            val sub = Bitmap.createBitmap(half, h, Bitmap.Config.ARGB_8888)
            val sc = Canvas(sub)
            sc.drawColor(Color.BLACK)
            v.draw(sc)
            paintPanes(v, sc)
            c.drawBitmap(sub, ((order.size - 1 - i) * half).toFloat(), 0f, null)
            // The geometry each half must show, asserted rather than assumed.
            val b = v.paneAt(0)!!.surfaceBounds()
            val ph = v.paneAt(0)!!.height
            if (mode == AspectMode.FILL) assertTrue("FILL left a bar in the pair", b[3] - b[1] >= ph)
            else assertTrue("FIT did not keep the whole picture", b[3] - b[1] < ph)
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 255, 255, 255); textSize = 22f }
        c.drawText(
            "PREVIEW \u00b7 harness render, not the app \u00b7 one 16:9 fixture at his window \u00b7 right: FILL, no bars, cropped \u00b7 left: FIT, whole picture, bars",
            28f, h - 18f, p
        )
        val dir = File(System.getProperty("render.dir") ?: "build/renders").apply { mkdirs() }
        File(dir, "player_fill_next_to_fit_2560x1183.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * The split as the app draws it: one player at his window with two panes and one bar, not two players side by side.
     * The FILL-next-to-FIT frame is a comparison fixture and is not this.
     */
    @Test fun theSplitAtHisWindow() {
        val w = 2560
        val h = 1183
        val v = BrowserPlayerView(app, FakeHost()) { FakeEngine() }
        v.setSplit(SplitMode.HALVES)
        lay(v, w, h)
        v.requestFocus()
        // No fixture title and no fixture meta: the bar says what the player itself knows, which is the stream's name
        // (else its host) and the kind it was read as, next to the pane the controls are on.
        v.paneAt(0)!!.setVideoSizeForTest(1280, 720)
        v.openStream("https://live.madridtv.tv/one.m3u8")
        v.paneAt(0)!!.onState?.invoke(PlaybackState(positionMs = 94_000, durationMs = 252_000, playing = true))
        // The remote's LEFT reaches the second pane, exactly as it does on the television.
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        v.paneAt(1)!!.setVideoSizeForTest(1280, 720)
        v.openStream("https://live.madridtv.tv/two.m3u8")
        v.paneAt(1)!!.onState?.invoke(PlaybackState(positionMs = 30_000, durationMs = 120_000, playing = true))
        lay(v, w, h)
        lay(v, w, h)
        idle(200)

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)
        v.draw(c)
        paintPanes(v, c)
        // The chrome and the band are drawn again over the painted picture, so the bar is not buried by it.
        for (child in listOf(v.controlBar(), v.bandViewForTest(), v.panelViewForTest())) {
            if (child.visibility != View.VISIBLE || child.width <= 0) continue
            c.save(); c.translate(child.left.toFloat(), child.top.toFloat()); child.draw(c); c.restore()
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 255, 255, 255); textSize = 22f }
        c.drawText(
            "PREVIEW \u00b7 harness render, not the app \u00b7 one player, two panes, his window \u00b7 the harness draws no video frame",
            28f, h - 18f, p
        )
        val dir = File(System.getProperty("render.dir") ?: "build/renders").apply { mkdirs() }
        File(dir, "player_split_2560x1183.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        assertEquals("the split did not make two panes", 2, v.paneCount())
        assertEquals("the bar does not span the frame", w, v.controlBar().width)

        // The frame is measured on the pixels: gold on the pane the remote is on, thin blue on the other. Before the
        // frame moved above the surface this pixel was video, which is why the active pane had no mark at all in FILL.
        val on = v.activeIndex()
        for (i in 0 until 2) {
            val p = v.paneAt(i)!!
            assertEquals("pane $i has no frame", View.VISIBLE, p.frameViewForTest().visibility)
            val px = bmp.getPixel(p.left + p.width / 2, p.top + 3)
            val want = if (i == on) BrowserTheme.accent else BrowserTheme.line
            assertEquals("pane $i is not the ${if (i == on) "gold" else "blue"} frame the controls say it should be: "
                + Integer.toHexString(px), want, px)
        }
    }

    /** What he sees when the stream dies: a reason, and one press that tries again. Never a black pane. */
    @Test fun theFailureStateAtHisWindow() {
        val engine = FakeEngine()
        val v = BrowserPlayerView(app, FakeHost()) { engine }
        v.requestFocus()
        v.openStream("https://a.b/live.m3u8")
        v.paneAt(0)!!.setVideoSizeForTest(1280, 720)
        v.setAspect(AspectMode.FILL)
        lay(v, 2560, 1183)
        engine.listener?.onFailed(false)
        lay(v, 2560, 1183)
        val bmp = Bitmap.createBitmap(2560, 1183, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)
        v.draw(c)
        paintPanes(v, c)
        footer(c, 2560, 1183)
        val dir = File(System.getProperty("render.dir") ?: "build/renders").apply { mkdirs() }
        File(dir, "player_failure_2560x1183.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(app.getString(R.string.bp_err_lost), v.paneAt(0)!!.errorTextForTest())
    }

    /** The diagnostic panel, so a screenshot he sends you carries facts. */
    @Test fun theDiagnosticsAtHisWindow() {
        val engine = FakeEngine()
        engine.diag = PaneDiagnostics(
            url = "https://a.b/live.m3u8", kind = "HLS", container = "application/x-mpegURL",
            videoCodec = "video/avc (avc1.64001f)", audioCodec = "audio/mp4a-latm", bufferedMs = 12_000,
            attempts = 2, lastError = "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"
        )
        val v = BrowserPlayerView(app, FakeHost()) { engine }
        v.requestFocus()
        v.openStream("https://a.b/live.m3u8")
        v.paneAt(0)!!.setVideoSizeForTest(1280, 720)
        v.paneAt(0)!!.onState?.invoke(PlaybackState(positionMs = 94_000, durationMs = 252_000, playing = true))
        lay(v, 2560, 1183)
        v.clickChipForTest("\u0627\u0644\u0635\u0648\u062a \u0648\u0627\u0644\u062c\u0648\u062f\u0629")
        lay(v, 2560, 1183)
        val bmp = Bitmap.createBitmap(2560, 1183, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)
        v.draw(c)
        paintPanes(v, c)
        over(v.panelViewForTest(), c)
        footer(c, 2560, 1183)
        val dir = File(System.getProperty("render.dir") ?: "build/renders").apply { mkdirs() }
        File(dir, "player_diagnostics_2560x1183.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The link entry he drives with the remote: no keyboard, no phone, no external browser. */
    @Test fun theLinkEntryAtHisWindow() {
        val v = BrowserPlayerView(app, FakeHost()) { FakeEngine() }
        v.requestFocus()
        // The real way in: the picker's first row opens the entry and closes the picker behind it.
        v.showPicker()
        assertTrue("the picker did not open the link entry", v.clickMenuRowForTest("\u0631\u0627\u0628\u0637 \u062c\u062f\u064a\u062f"))
        assertFalse("the picker stayed open under the entry", v.isPanelOpen())
        for (ch in "https://a.b/live") v.urlEntryForTest().pressKeyForTest(ch.toString())
        lay(v, 2560, 1183)
        val bmp = Bitmap.createBitmap(2560, 1183, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)
        v.draw(c)
        footer(c, 2560, 1183)
        val dir = File(System.getProperty("render.dir") ?: "build/renders").apply { mkdirs() }
        File(dir, "player_urllink_2560x1183.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals("https://a.b/live", v.urlEntryForTest().typedForTest())
    }

    /** The ring on one control in each cluster, at his window, with the ring measured on the pixels. */
    @Test fun theRingOnAControlInEachCluster() {
        val dir = File(System.getProperty("render.dir") ?: "build/renders").apply { mkdirs() }
        for ((name, pick) in listOf("left" to 0, "right" to 1)) {
            val v = BrowserPlayerView(app, FakeHost()) { FakeEngine() }
            withStream(v)
            v.setTitle("live.madridtv.tv")
            v.showBar()
            lay(v, 2560, 1183)
            val bar = v.controlBar() as PlayerChrome
            val target = if (pick == 0) bar.aspectButton else bar.playButton
            bar.showFocusForTest(target)
            lay(v, 2560, 1183)
            val bmp = Bitmap.createBitmap(2560, 1183, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(Color.BLACK)
            v.draw(c)
            paintPanes(v, c)
            over(v.controlBar(), c)
            over(v.bandViewForTest(), c)
            over(v.panelViewForTest(), c)
            footer(c, 2560, 1183)
            File(dir, "player_ring_${name}_2560x1183.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

            // The ring is the bright stroke over the gold fill, so both are looked for in the pixels.
            val x = absLeftIn(target, v) + target.width / 2
            val top = absTopIn(target, v)
            // The gold fill is the ring's body and is measured directly; the bright stroke is 2 x density px and
            // antialiased, so its rows are counted rather than matched to one exact value.
            // The transport's play disc is the one primary control, and the design gives it the deeper gold: the ring
            // on it is gold200, while the chips' ring is the accent gold. Two golds on purpose, so both are asserted.
            val gold = if (pick == 0) com.uobidah.madridtv.designkit.Palette.focus
                       else com.uobidah.madridtv.designkit.Palette.gold200
            val fillPx = bmp.getPixel(x.coerceIn(0, 2559), (top + target.height / 4).coerceIn(0, 1182))
            val notGold = (0 until 12).count { dy ->
                bmp.getPixel(x.coerceIn(0, 2559), (top + dy).coerceIn(0, 1182)) != gold
            }
            println("RING $name fill=" + Integer.toHexString(fillPx) + " strokeRows=$notGold")
            assertEquals("the focused $name control is not gold: " + Integer.toHexString(fillPx), gold, fillPx)
        }
    }

    /**
     * The two clipping checks he asked for, measured rather than eyeballed: the ring's 1.06 scale at the frame's ends,
     * and the meta line with a long competition and venue next to the screen label, at every window size.
     */
    @Test fun theRingAndTheMetaAtEveryWindow() {
        val dir = File(System.getProperty("render.dir") ?: "build/renders").apply { mkdirs() }
        val out = StringBuilder()
        for ((w, h) in listOf(1280 to 720, 1920 to 1080, 2560 to 1183)) {
            val v = BrowserPlayerView(app, FakeHost()) { FakeEngine() }
            withStream(v)
            v.setSplit(SplitMode.HALVES)
            v.showBar()
            lay(v, w, h)
            val bar = v.controlBar() as PlayerChrome
            val first = bar.aspectButton
            val play = bar.playButton
            val fl = absLeftIn(first, v)
            val pl = absLeftIn(play, v)
            // The ring scales the box by 1.06, so it grows 3% of its width on each side.
            val flScaled = fl - first.width * 0.03f
            val prScaled = pl + play.width * 1.03f
            out.append("frame ${w}x$h: left chip $fl..${fl + first.width} scaled ${flScaled.toInt()}; play $pl..${pl + play.width} scaled ${prScaled.toInt()}; frame $w\n")
            assertTrue("the ring hangs off the left edge at $w: ${flScaled.toInt()}", flScaled >= 0f)
            assertTrue("the ring hangs off the right edge at $w: ${prScaled.toInt()}", prScaled <= w.toFloat())

            bar.setMeta("beIN SPORTS 1 \u00b7 \u0627\u0633\u062a\u0627\u062f \u0628\u0631\u0646\u0627\u0628\u064a\u0648 \u00b7 \u0627\u0644\u062c\u0648\u0644\u0629 12 \u00b7 \u062a\u0639\u0644\u064a\u0642 \u0639\u0631\u0628\u064a \u00b7 4K HDR")
            lay(v, w, h)
            val meta = bar.metaView
            val need = meta.paint.measureText(meta.text.toString())
            val metaLeft = absLeftIn(meta, v)
            val label = bar.paneLabelView
            val labelLeft = if (label.visibility == View.VISIBLE) absLeftIn(label, v) else -1
            out.append("  meta '${meta.text}' width=${meta.width} need=${need.toInt()} left=$metaLeft label=${if (label.visibility == View.VISIBLE) "'${label.text}' at $labelLeft" else "on the meta line"}\n")
            assertTrue("the meta is cut at $w: ${meta.width} < $need", meta.width + 2 >= need)
            assertTrue("the meta runs off the frame at $w: $metaLeft", metaLeft >= 0)
            assertTrue("the label hangs off the right edge at $w: $labelLeft", labelLeft < 0 || labelLeft + label.width <= w)
        }
        File(dir, "clip_report.txt").writeText(out.toString())
        println("CLIP\n$out")
    }

    /**
     * The fallback that has to work the day the bar is given a competition and a venue: the screen label leaves the
     * meta line and becomes its own element at the bar's left end, and the competition name is never the thing cut.
     * This lives here because this class draws for real, so text is measured in pixels; the legacy-graphics tests
     * measure one pixel per character and cannot prove anything about a line's width.
     */
    @Test fun thePaneLabelLeavesTheMetaLineRatherThanCutTheMeta() {
        val w = 1920
        val h = 1080
        val v = BrowserPlayerView(app, FakeHost()) { FakeEngine() }
        withStream(v)
        v.setSplit(SplitMode.HALVES)
        lay(v, w, h)
        val bar = v.controlBar() as PlayerChrome
        val meta = "beIN SPORTS 1 \u00b7 \u0627\u0633\u062a\u0627\u062f \u0628\u0631\u0646\u0627\u0628\u064a\u0648 \u00b7 \u0627\u0644\u062c\u0648\u0644\u0629 12 \u00b7 \u062a\u0639\u0644\u064a\u0642 \u0639\u0631\u0628\u064a \u00b7 4K HDR"
        // The case the fallback exists for: the competition line fits on its own, and only the screen label tips it
        // over. A meta longer than the whole frame is a different problem and not what this proves.
        val tooLong = listOf(meta, meta).joinToString(" \u00b7 ")
        bar.setMeta(tooLong)
        lay(v, w, h)
        val room = bar.width - (bar.width / 24)
        val need = bar.metaView.paint.measureText(tooLong)
        val withLabel = need + bar.metaView.paint.measureText(" \u00b7 " + app.getString(R.string.bp_screen_n, "\u0661"))
        assertTrue("the premise: the meta alone must fit, $need against ${bar.width}", need <= room)
        assertTrue("the premise: the meta with the label must not fit, $withLabel against ${bar.width}", withLabel > room)
        assertEquals("the label stayed on a meta line with no room", View.VISIBLE, bar.paneLabelView.visibility)
        assertEquals("the competition name was not left whole", tooLong, bar.metaView.text.toString())
        assertEquals(app.getString(R.string.bp_screen_n, "\u0661"), bar.paneLabelView.text.toString())
        val labelLeft = absLeftIn(bar.paneLabelView, v)
        println("LABEL need=$need width=${bar.width} labelAt=$labelLeft..${labelLeft + bar.paneLabelView.width} " +
            "metaAt=${absLeftIn(bar.metaView, v)}..${absLeftIn(bar.metaView, v) + bar.metaView.width}")
        assertTrue("the label runs off the frame: $labelLeft", labelLeft >= 0 && labelLeft + bar.paneLabelView.width <= w)
        assertTrue("the meta is cut: ${bar.metaView.width} < $need", bar.metaView.width + 2 >= need)
    }
}
