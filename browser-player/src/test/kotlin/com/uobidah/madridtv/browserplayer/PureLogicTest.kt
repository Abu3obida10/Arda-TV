package com.uobidah.madridtv.browserplayer

import org.junit.Assert.*
import org.junit.Test

class PureLogicTest {
    private val panes = listOf(1920 to 1080, 957 to 1080, 1920 to 1010, 640 to 360)
    private val videos = listOf(1920 to 1080, 1280 to 720, 720 to 576, 640 to 480, 1080 to 1920)

    @Test fun fitNeverExceedsPaneAndKeepsRatio() {
        for ((cw, ch) in panes) for ((vw, vh) in videos) {
            val (w, h) = AspectMode.targetSize(AspectMode.FIT, cw, ch, vw, vh).let { it[0] to it[1] }
            assertTrue(w <= cw && h <= ch)
            assertTrue(w == cw || h == ch)
            assertEquals(vw.toDouble() / vh, w.toDouble() / h, 0.02)
        }
    }

    @Test fun zoomCoversPane() {
        for ((cw, ch) in panes) for ((vw, vh) in videos) {
            val t = AspectMode.targetSize(AspectMode.ZOOM, cw, ch, vw, vh)
            assertTrue(t[0] >= cw - 1 && t[1] >= ch - 1)
            assertEquals(vw.toDouble() / vh, t[0].toDouble() / t[1], 0.02)
        }
    }

    @Test fun stretchIsExactlyThePane() {
        for ((cw, ch) in panes) for ((vw, vh) in videos)
            assertArrayEquals(intArrayOf(cw, ch), AspectMode.targetSize(AspectMode.STRETCH, cw, ch, vw, vh))
    }

    @Test fun fillCropsAtMostTwelvePercent() {
        for ((cw, ch) in panes) for ((vw, vh) in videos) {
            val t = AspectMode.targetSize(AspectMode.FILL, cw, ch, vw, vh)
            val fit = AspectMode.targetSize(AspectMode.FIT, cw, ch, vw, vh)
            assertTrue(t[0] >= fit[0] && t[1] >= fit[1])
            val visible = minOf(t[0], cw).toDouble() * minOf(t[1], ch) / (t[0].toDouble() * t[1])
            assertTrue("visible=$visible", visible >= 1 - AspectMode.FILL_MAX_CROP - 0.01)
        }
    }

    @Test fun originalIsDecodedPixels() {
        assertArrayEquals(intArrayOf(1280, 720), AspectMode.targetSize(AspectMode.ORIGINAL, 1920, 1080, 1280, 720))
    }

    @Test fun unknownVideoSizeFillsPane() {
        for (m in AspectMode.entries) assertArrayEquals(intArrayOf(960, 1080), AspectMode.targetSize(m, 960, 1080, 0, 0))
    }

    @Test fun degeneratePaneDoesNotCrash() {
        for (m in AspectMode.entries) {
            val t = AspectMode.targetSize(m, 0, 0, 1920, 1080)
            assertEquals(0, t[0]); assertEquals(0, t[1])
        }
    }

    @Test fun nextCyclesThroughAllFive() {
        var m = AspectMode.FIT
        val seen = HashSet<AspectMode>()
        repeat(5) { seen += m; m = m.next() }
        assertEquals(5, seen.size)
        assertEquals(AspectMode.FIT, m)
    }

    @Test fun halvesDoNotOverlapAndStayOnScreen() {
        for (rtl in listOf(true, false)) {
            val a = SplitMode.rect(SplitMode.HALVES, 0, 1920, 1080, 6, rtl)
            val b = SplitMode.rect(SplitMode.HALVES, 1, 1920, 1080, 6, rtl)
            for (r in listOf(a, b)) { assertTrue(r[0] >= 0 && r[2] <= 1920 && r[1] == 0 && r[3] == 1080 && r[2] > r[0]) }
            assertTrue(a[2] <= b[0] || b[2] <= a[0])
        }
    }

    @Test fun rtlPaneZeroIsOnTheRight() {
        val a = SplitMode.rect(SplitMode.HALVES, 0, 1920, 1080, 6, true)
        val b = SplitMode.rect(SplitMode.HALVES, 1, 1920, 1080, 6, true)
        assertTrue(a[0] > b[0])
        val l = SplitMode.rect(SplitMode.HALVES, 0, 1920, 1080, 6, false)
        assertEquals(0, l[0])
    }

    @Test fun fullIsWholeContainer() {
        assertArrayEquals(intArrayOf(0, 0, 1920, 1080), SplitMode.rect(SplitMode.FULL, 0, 1920, 1080, 6, true))
    }

    @Test fun neverMoreSlotsThanDecoders() {
        for (m in SplitMode.entries) assertTrue(m.slotCount <= SplitMode.MAX_DECODERS)
    }

    @Test fun urlKinds() {
        assertEquals(StreamKind.HLS, StreamUrl.kind("https://a.b/x/live.m3u8?t=1"))
        assertEquals(StreamKind.DASH, StreamUrl.kind("http://a.b/x.MPD"))
        assertEquals(StreamKind.MP4, StreamUrl.kind("https://a.b/x.mp4#f"))
        assertEquals(StreamKind.HLS, StreamUrl.kind("https://a.b/p?u=live.m3u8"))
        assertNull(StreamUrl.kind("https://a.b/page"))
        assertNull(StreamUrl.kind(null))
        assertNull(StreamUrl.kind("file:///x.m3u8"))
    }

    @Test fun onlyWebSchemesMayLoad() {
        val bad = listOf("intent://x#Intent;end", "market://details?id=a", "file:///sdcard/a.mp4", "javascript:alert(1)",
            "vnd.youtube:abc", "content://a/b", "INTENT://x", "", "  ")
        for (u in bad) assertFalse(u, StreamUrl.allowedToLoad(StreamUrl.normalize(u)))
        assertTrue(StreamUrl.allowedToLoad("https://a.b/x"))
        assertTrue(StreamUrl.allowedToLoad(StreamUrl.normalize("a.b/x")))
        assertTrue(StreamUrl.allowedToLoad("HTTP://a.b"))
    }

    @Test fun reconnectBacksOffAndStops() {
        val p = ReconnectPolicy(maxAttempts = 6)
        val d = generateSequence { p.nextDelayMs() }.toList()
        assertEquals(listOf(1000L, 2000L, 4000L, 8000L, 8000L, 8000L), d)
        assertNull(p.nextDelayMs())
        p.reset()
        assertEquals(1000L, p.nextDelayMs())
    }

    @Test fun oneSoundAtATime() {
        assertFalse(AudioFocus.mutedFor(0, 0))
        assertTrue(AudioFocus.mutedFor(1, 0))
        assertEquals(1, (0..1).count { !AudioFocus.mutedFor(it, 1) })
    }
}
