package com.uobidah.madridtv.quran

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Type
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Harness renders of the module's own view. They are not screenshots of a TV.
 *
 * Every render carries a footer saying it is a harness render on fixture data. The player bar's 30-minute duration is
 * FakePlayer's fixture value (FakePlayer.kt sets durationMs = 1_800_000), not something the screen computes, and the
 * footer says so on the image so nobody reads a number as a claim about a real recording.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class QuranRenderTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val outDir = File(System.getProperty("am.renderDir") ?: "build/quran-renders").apply { mkdirs() }
    private val data by lazy { QuranEntry.loadData(ctx) }
    private var t = 100_000L

    private fun screen(p: FakePlayer = FakePlayer(), store: QuranStore = MemoryQuranStore(), photos: ReciterPhotos = NoPhotos) =
        QuranScreen(ctx, QuranController(data, store, p), photos) { t }

    private fun draw(s: QuranScreen, w: Int, h: Int, name: String): Bitmap {
        s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        s.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        s.draw(Canvas(bmp))
        // the المصحف defect: a box meant for one line took two and dropped a letter. Every drawn text records the line
        // count it was laid out for, so every frame this test draws is checked.
        for (d in s.drawn) assertTrue("$name: '${d.text}' took ${d.fit.lines} lines in a box of ${d.boxW}", d.fit.lines <= d.maxLines)
        stamp(bmp)
        File(outDir, "quran_${name}_${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }
    /** Marks the image itself as a harness render on fixture data, so no number in it reads as a claim. */
    private fun stamp(b: Bitmap) {
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8C99AA.toInt(); textSize = 13f }
        c.drawText("harness render · fixture data (player duration is a test value) · not a device screenshot", 12f, b.height - 8f, p)
    }

    private fun colours(b: Bitmap): Int { val set = HashSet<Int>(); for (y in 0 until b.height step 7) for (x in 0 until b.width step 7) set.add(b.getPixel(x, y)); return set.size }

    private fun fakePhoto(): Bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it); c.drawColor(Color.rgb(90, 140, 190)); val p = android.graphics.Paint(); p.color = Color.rgb(230, 200, 160)
        c.drawCircle(150f, 150f, 80f, p); p.color = Color.rgb(40, 50, 80); c.drawRect(60f, 260f, 240f, 400f, p)
    }

    private fun states(): List<Pair<String, QuranScreen>> {
        val out = ArrayList<Pair<String, QuranScreen>>()
        out += "surahs" to screen()
        val pl = FakePlayer(); val a = screen(pl); a.controller.key(QKey.LEFT); a.controller.key(QKey.DOWN); a.controller.key(QKey.OK); pl.at(754_000)
        out += "surahs_playing" to a
        val sc = screen(); repeat(12) { sc.controller.key(QKey.DOWN) }; out += "surahs_scrolled" to sc
        val mr = data.reciters.first { it.moshafs.size > 2 }
        val st = MemoryQuranStore().also { it.reciterId = mr.id }
        val sp = screen(store = st); sp.controller.key(QKey.UP); sp.controller.key(QKey.LEFT); out += "surahs_moshaf_focus" to sp
        val r = screen(); r.controller.key(QKey.UP); r.controller.key(QKey.OK); out += "reciters" to r
        val pr = FakePlayer(); val r2 = screen(pr); r2.controller.key(QKey.OK); r2.controller.key(QKey.UP); r2.controller.key(QKey.OK); r2.controller.key(QKey.RIGHT)
        r2.controller.key(QKey.LEFT); r2.controller.key(QKey.LEFT); out += "reciters_focus_marker" to r2
        val ph = screen(photos = object : ReciterPhotos { val b = fakePhoto(); override fun photo(reciterId: Int) = if (reciterId == data.reciters.first().id) b else null })
        ph.controller.key(QKey.UP); ph.controller.key(QKey.OK); out += "reciters_with_test_photo" to ph
        val bp = FakePlayer(); val b = screen(bp); b.controller.key(QKey.OK); bp.at(300_000)
        repeat(3) { b.controller.key(QKey.UP) }; b.controller.key(QKey.LEFT); b.controller.key(QKey.LEFT); out += "bar_focus_next" to b
        val bq = FakePlayer(); val b2 = screen(bq); b2.controller.key(QKey.OK); bq.at(120_000); b2.controller.key(QKey.UP); b2.controller.key(QKey.UP); b2.controller.key(QKey.UP)
        b2.controller.key(QKey.OK); repeat(4) { b2.controller.key(QKey.LEFT) }; b2.controller.key(QKey.OK); out += "bar_paused_repeat" to b2
        val se = screen(); se.controller.key(QKey.UP); se.controller.key(QKey.UP); se.controller.key(QKey.LEFT); se.controller.key(QKey.LEFT); out += "search_empty" to se
        val sq = screen(); sq.controller.key(QKey.UP); sq.controller.key(QKey.UP); sq.controller.key(QKey.LEFT); sq.controller.key(QKey.LEFT); sq.controller.typeText("محمد"); sq.controller.key(QKey.OK); out += "search_query" to sq
        val sg = screen(); sg.controller.key(QKey.UP); sg.controller.key(QKey.UP); sg.controller.key(QKey.LEFT); sg.controller.key(QKey.LEFT); sg.controller.typeText("ال"); sg.controller.key(QKey.OK)
        var gg = 0; while (sg.controller.zone != QZone.RESULTS && gg++ < 30) sg.controller.key(QKey.LEFT)
        sg.controller.key(QKey.DOWN); sg.controller.longOk(); out += "search_results_pinned" to sg
        val sn = screen(); sn.controller.key(QKey.UP); sn.controller.key(QKey.UP); sn.controller.key(QKey.LEFT); sn.controller.key(QKey.LEFT); sn.controller.typeText("zzz"); out += "search_none" to sn
        val fe = screen(); fe.controller.key(QKey.UP); fe.controller.key(QKey.UP); repeat(3) { fe.controller.key(QKey.LEFT) }; out += "favs_empty" to fe
        val ff = screen(); for (i in 0 until 3) { ff.controller.longOk(); ff.controller.key(QKey.DOWN) }
        out += "surahs_pinned" to ff
        val fv = screen(); val k = fv.controller
        k.longOk(); k.key(QKey.DOWN); k.longOk(); k.key(QKey.UP); k.key(QKey.UP); k.key(QKey.UP)       // two surahs pinned, focus on the tabs
        k.key(QKey.DOWN); k.key(QKey.OK); k.key(QKey.LEFT); k.longOk(); k.back()                            // a reciter pinned, back on the surah list
        k.key(QKey.UP); k.key(QKey.UP); repeat(3) { k.key(QKey.LEFT) }; k.key(QKey.DOWN); out += "favs_filled" to fv
        return out
    }

    @Test fun everyStateRendersAtBothSizes() {
        for ((n, s) in states()) for ((w, h) in listOf(1280 to 720, 1559 to 720, 2560 to 1183)) {
            val b = draw(s, w, h, n); assertTrue("$n has ${colours(b)} colours", colours(b) > 60)
            for (d in s.drawn) assertTrue("$n: ${d.text} at ${d.sp}sp", d.sp >= QuranText.FLOOR_SP)
            b.recycle()
        }
    }

    @Test fun playingStateAnimatesAndStoppedDoesNot() {
        val p = FakePlayer(); val s = screen(p); s.controller.key(QKey.OK)
        val a = draw(s, 1280, 720, "anim_a"); t += 85; val b = draw(s, 1280, 720, "anim_b")
        var diff = 0; for (y in 213 until 236) for (x in 898 until 929) if (a.getPixel(x, y) != b.getPixel(x, y)) diff++
        assertTrue("equaliser bars moved ($diff px)", diff > 20)
        p.toggle(); val c = draw(s, 1280, 720, "anim_c"); t += 85; val d = draw(s, 1280, 720, "anim_d")
        var same = true; for (y in 213 until 236) for (x in 898 until 929) if (c.getPixel(x, y) != d.getPixel(x, y)) same = false
        assertTrue("paused: no animation", same)
    }

    @Test fun placeholderIsShownWithoutPhotosAndPhotoWhenGiven() {
        val plain = draw(screen().also { it.controller.key(QKey.UP); it.controller.key(QKey.OK) }, 1280, 720, "ph_plain")
        val s2 = screen(photos = object : ReciterPhotos { val b = fakePhoto(); override fun photo(reciterId: Int) = b }).also { it.controller.key(QKey.UP); it.controller.key(QKey.OK) }
        val withP = draw(s2, 1280, 720, "ph_photo")
        // first card (right-most): the portrait's centre is the card's centre, 50 units below its top
        val px = withP.getPixel(1112, 182); val pl = plain.getPixel(1112, 182)
        assertTrue("photo shows the test colours", Color.blue(px) > 150 || Color.red(px) > 180)
        assertNotEquals(px, pl)
    }

    @Test fun longOkPinsAndShortOkActs() {
        val s = screen(); val c = android.view.KeyEvent.KEYCODE_DPAD_CENTER
        s.onKeyDown(c, android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, c)); assertTrue(s.onKeyLongPress(c, android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, c)))
        s.onKeyUp(c, android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, c))
        assertTrue(s.controller.isPinned(Item.S(data.surahs[0]))); assertFalse(s.controller.playerActive)
    }

    @Test fun backExitsFromSurahListAndKeysHaveHandlers() {
        val s = screen(); var exited = false; s.onExit = { exited = true }
        val dn = { code: Int -> s.onKeyDown(code, android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code)) }
        fun key(code: Int, a: Int) = android.view.KeyEvent(a, code).let { if (a == android.view.KeyEvent.ACTION_DOWN) s.onKeyDown(code, it) else s.onKeyUp(code, it) }
        assertTrue(key(android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.ACTION_DOWN)); assertTrue(key(android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.ACTION_UP)); assertTrue(s.controller.playerActive)
        assertTrue(dn(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)); assertEquals(PlayStatus.PAUSED, s.controller.state.status)
        assertTrue(dn(android.view.KeyEvent.KEYCODE_BACK)); assertTrue(exited)
    }

    /** The player bar is 84 tall (600..684); its two lines measure 76, so they have to sit inside it, not against its edge. */
    @Test fun thePlayerBarHoldsBothOfItsLines() {
        val ink = 0xFFFFFFFF.toInt()
        val tf = QuranText.fit("الفاتحة", 240, Type.LABEL, Type.MIN, 1, QuranFonts.kufi(ctx, true), ink)
        val sf = QuranText.fit("إبراهيم الأخضر", 240, Type.CAPTION, Type.MIN, 1, QuranFonts.kufi(ctx, false), ink)
        val stack = tf.height + sf.height
        println("PLAYER-BAR stack=$stack bar=84 room=${84 - stack}")
        assertTrue("player bar stack $stack does not fit 84 with 4 of padding top and bottom", stack <= 84 - 2 * Space.XS)
    }

    /**
     * The gold fill used to run under the time labels at a high position. This checks the geometry instead of the eye:
     * for every position and for the widest times the bar can show, the fill's box must not touch either label's box.
     */
    @Test fun theProgressFillNeverRunsUnderATimeLabel() {
        val tp = QuranText.paint(QuranFonts.cairo(ctx, 7), Type.CAPTION, 0xFFFFFFFF.toInt())
        var widest = 0f
        for (s in listOf("0:00", "59:59", "1:00:00", "-59:59", "-1:00:00")) widest = maxOf(widest, tp.measureText(s))
        for (boxRight in listOf(1280f - 24f, 1559f - 24f, 2560f - 24f)) {
            val el = QuranScreen.BarGeom.elapsedBox(boxRight, widest)
            val rem = QuranScreen.BarGeom.remainingBox(boxRight, widest)
            for (i in 0..100) {
                val frac = i / 100f
                val fillL = QuranScreen.BarGeom.trackLeft(boxRight, frac); val fillR = QuranScreen.BarGeom.trackRightEdge(boxRight)
                assertTrue("frac $frac: fill $fillL..$fillR touches elapsed ${el[0]}..${el[1]}", fillL > el[1] || fillR < el[0])
                assertTrue("frac $frac: fill $fillL..$fillR touches remaining ${rem[0]}..${rem[1]}", fillL > rem[1] || fillR < rem[0])
            }
            // the elapsed label sits to the right of the track, the remaining label to its left
            assertTrue("elapsed label ${el[0]}..${el[1]} is too close to the track's right end", el[0] - QuranScreen.BarGeom.trackRightEdge(boxRight) >= QuranScreen.BarGeom.CLEAR)
            assertTrue("track's left end ${QuranScreen.BarGeom.trackLeft(boxRight, 1f)} is too close to the remaining label ${rem[0]}..${rem[1]}", QuranScreen.BarGeom.trackLeft(boxRight, 1f) - rem[1] >= QuranScreen.BarGeom.CLEAR)
        }
        println("BAR-GEOM widest label=${widest}px")
    }

    /**
     * The track has to be visible end to end, not just where the gold fill reaches: at half alpha on a card of nearly the
     * same colour the bar read as an empty gap with a stray gold dash in it. This samples the pixels along the track.
     */
    @Test fun theTrackIsDrawnAcrossItsFullWidth() {
        val pl = FakePlayer()
        val s = screen(pl)
        s.controller.key(QKey.OK)   // starts the first surah, so the player bar is drawn
        pl.at(300_000)              // part way in, so the fill is short and the rest of the track is bare
        val bmp = draw(s, 1559, 720, "track_ink")
        val boxRight = 1559f - Space.XL
        val y = 640
        var samples = 0
        var x = QuranScreen.BarGeom.trackLeft(boxRight, 1f).toInt() + 10   // past the pill's rounded end
        while (x < QuranScreen.BarGeom.trackRightEdge(boxRight).toInt() - 2) {
            val onTrack = bmp.getPixel(x, y)
            val offTrack = bmp.getPixel(x, 625)
            val diff = Math.abs(Color.red(onTrack) - Color.red(offTrack)) + Math.abs(Color.green(onTrack) - Color.green(offTrack)) + Math.abs(Color.blue(onTrack) - Color.blue(offTrack))
            assertTrue("no track ink at x=$x (on ${Integer.toHexString(onTrack)} vs off ${Integer.toHexString(offTrack)})", diff >= 6)
            samples++
            x += 20
        }
        println("TRACK-INK samples=$samples")
        assertTrue("sampled only $samples points", samples > 10)
    }

    /**
     * The reader: a surah's ayahs with their tafsir. Every drawn line stays at or above the kit floor, no box takes more
     * lines than it was laid out for (checked inside draw), and the attribution lines come from the meta file.
     */
    @Test fun theReaderDrawsTheAyahsAndTheirTafsirAtBothWidths() {
        for ((w, h) in listOf(1559 to 720, 1280 to 720)) {
            val s = screen()
            // Robolectric cannot open a file descriptor, so the reader reads the same asset files from disk here
            s.tafsirSource = TafsirTest.DiskSource(TafsirTest.assetsRootForTest())
            s.openReader(data.surahs.first())
            val bmp = draw(s, w, h, "reader")
            assertTrue("reader drew nothing at $w", s.drawn.size > 3)
            for (d in s.drawn) assertTrue("${d.text.take(20)} sp ${d.sp} is under the floor", d.sp >= Type.MIN)
            assertTrue("reader drew no ayah", s.drawn.any { it.text.length > 10 })
            // the licence line is a legal claim: it must be drawn at least a step above the floor, not merely present
            val lic = s.drawn.firstOrNull { it.text.contains("creativecommons") }
            assertTrue("no licence line drawn at $w", lic != null)
            assertTrue("licence line at ${lic!!.sp} is not above the floor (needs ${Type.CAPTION})", lic.sp >= Type.CAPTION)
            assertTrue("licence line height ${lic.fit.height} is too small to read", lic.fit.height >= Type.CAPTION)
            // a long tafsir turns its own pages before the reader moves to the next ayah
            val before = s.readerPosition()
            s.readerNext(1)
            val after = s.readerPosition()
            assertTrue("down skipped to another ayah instead of turning the page: $before -> $after", after.first == before.first || after.first == before.first + 1)
            assertTrue("reader frame at $w has no ink", colours(bmp) > 8)
        }
        println("READER drawn")
    }

    /**
     * A tafsir longer than the page: the foot says it continues, and DOWN turns the tafsir's own page before the reader
     * moves to the next ayah. Drawn, not asserted from a state flag: the two frames are compared by their text.
     */
    @Test fun aLongTafsirTurnsItsOwnPageAndSaysItContinues() {
        for (w in listOf(1559, 1280)) {
            val s = screen()
            s.tafsirSource = TafsirTest.DiskSource(TafsirTest.assetsRootForTest())
            // البقرة carries the longest tafsirs; walk its ayahs until one does not fit a page.
            s.openReader(data.surahs.first { it.id == 2 })
            var found = false
            var guard = 0
            while (guard++ < 25) {
                draw(s, w, 720, "reader_scan_$w")
                if (s.drawn.any { it.text.contains("\u064A\u062A\u0628\u0639") }) { found = true; break }
                s.readerNext(1)
            }
            assertTrue("no ayah of \u0627\u0644\u0628\u0642\u0631\u0629 has a tafsir longer than one page at $w", found)
            val first = draw(s, w, 720, "reader_continue_1")
            val p1 = s.readerPosition()
            val t1 = s.drawn.map { it.text }
            s.readerNext(1)
            draw(s, w, 720, "reader_continue_2")
            val p2 = s.readerPosition()
            assertEquals("the page turn left the ayah: $p1 -> $p2", p1.first, p2.first)
            assertTrue("DOWN moved the ayah instead of turning the tafsir page: $p1 -> $p2", p2.second > p1.second)
            assertTrue("page two drew the same lines as page one", t1 != s.drawn.map { it.text })
            assertTrue("continued frame at $w has no ink", colours(first) > 8)
        }
        println("READER-CONTINUE drawn")
    }

    /**
     * The player bar's controls are children of the bar, and a bar can be the right width with a child hanging off its
     * end. The repeat chip did exactly that at 1280: the bar was inside the frame, the chip was not. So this checks the
     * children, at both widths: geometry from the same BarGeom the screen draws with, and pixels in the frame's own left
     * margin, where a hanging chip leaves its border and its letters.
     */
    @Test fun everyControlInThePlayerBarSitsInsideTheBar() {
        for (w in listOf(1559, 1280)) {
            val m = Space.XL.toFloat()
            val right = w - m
            // the elapsed label is four characters of CAPTION at most in these fixtures; its box is what the cluster
            // gives way to, so measure it the way the screen does rather than assuming a width
            val p = QuranText.paint(screen().kufiForTest, Type.CAPTION, 0)
            val elapsedW = p.measureText("12:34")
            val cl = QuranScreen.BarGeom.cluster(right, QuranScreen.BarGeom.elapsedBox(right, elapsedW)[0], m)
            assertTrue("$w: the repeat chip's left edge ${cl[0]} is outside the bar (left edge $m)", cl[0] >= m)
            assertTrue("$w: the repeat chip crosses the elapsed label", cl[0] + QuranScreen.BarGeom.REPEAT_W <= QuranScreen.BarGeom.elapsedBox(right, elapsedW)[0])
            for (i in 2..4) assertTrue("$w: control $i at ${cl[i]} is outside the bar", cl[i] - 20f >= m && cl[i] + 20f <= right)

            val pl = FakePlayer(); val s = screen(pl)
            s.controller.key(QKey.LEFT); s.controller.key(QKey.DOWN); s.controller.key(QKey.OK); pl.at(754_000)
            val bmp = draw(s, w, 720, "bar_fit")
            // the bar is 600..684; nothing of it may be drawn in the frame's left margin
            var ink = 0
            for (y in 602 until 682) {
                val bg = bmp.getPixel(1, y)
                for (x in 2 until m.toInt() - 1) {
                    val c = bmp.getPixel(x, y)
                    val d = Math.abs((c and 0xFF) - (bg and 0xFF)) + Math.abs((c shr 8 and 0xFF) - (bg shr 8 and 0xFF)) + Math.abs((c shr 16 and 0xFF) - (bg shr 16 and 0xFF))
                    if (d > 24) ink++
                }
            }
            assertEquals("$w: $ink pixels of the bar are drawn left of its own edge", 0, ink)
        }
        println("BAR-FIT drawn")
    }
    /**
     * The surahs view must not change one pixel when the tafsir assets and their read path come out. The first run
     * writes the baseline and passes; every run after it compares and fails on any difference, naming the pixel.
     */
    @Test fun theSurahsViewIsPixelIdenticalToTheSavedBaseline() {
        val b = draw(screen(), 2560, 1183, "surahs_baseline_check")
        val base = File("src/test/resources/quran-baseline-surahs-2560x1183.png")
        if (!base.exists()) {
            base.parentFile?.mkdirs()
            base.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("BASELINE written " + base.absolutePath)
            return
        }
        val saved = BitmapFactory.decodeFile(base.absolutePath)
        var diff = 0
        var first = ""
        for (y in 0 until minOf(b.height, saved.height)) for (x in 0 until minOf(b.width, saved.width)) {
            if (b.getPixel(x, y) != saved.getPixel(x, y)) {
                diff++
                if (first.isEmpty()) first = "first at " + x + "," + y
            }
        }
        println("BASELINE diffPixels=" + diff + " " + first)
        assertEquals("the surahs view changed: " + diff + " pixels differ (" + first + ")", 0, diff)
    }
}
