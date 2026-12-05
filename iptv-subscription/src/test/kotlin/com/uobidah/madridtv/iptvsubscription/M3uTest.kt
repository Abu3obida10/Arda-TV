package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.IptvKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Playlist files as providers write them: attributes, groups, Arabic names, and the broken rows they also contain. */
class M3uTest {

    @Test fun oneRowBecomesOneChannelWithItsAttributes() {
        val body = """
            #EXTM3U
            #EXTINF:-1 tvg-id="bein1.qa" tvg-logo="http://logo/bein1.png" group-title="رياضة",beIN SPORTS 1 HD
            http://cdn.example.net/live/ahmed/123456/101.m3u8
        """.trimIndent()
        val l = M3u.parse(body)
        assertEquals(1, l.channels.size)
        val c = l.channels[0]
        assertEquals("beIN SPORTS 1 HD", c.name)
        assertEquals("http://cdn.example.net/live/ahmed/123456/101.m3u8", c.streamUrl)
        assertEquals("bein1.qa", c.tvgId)
        assertEquals("http://logo/bein1.png", c.logoUrl)
        assertEquals("رياضة", c.group)
        assertEquals(IptvKind.LIVE, c.kind)
        assertEquals(listOf("رياضة"), l.groups)
    }

    @Test fun theFileNameIsThePlaylistName() {
        val body = "#EXTM3U\n#PLAYLIST:قنوات أبو حمزة\n#EXTINF:-1,a\nhttp://cdn/1\n"
        assertEquals("قنوات أبو حمزة", M3u.parse(body).name)
        assertNull(M3u.parse("#EXTM3U\n#EXTINF:-1,a\nhttp://cdn/1").name)
    }

    @Test fun aRowWithoutAnAddressIsNotAChannel() {
        val body = "#EXTM3U\n#EXTINF:-1,بلا رابط\n#EXTINF:-1,لها رابط\nhttp://cdn/2\n"
        val l = M3u.parse(body)
        assertEquals(1, l.channels.size)
        assertEquals("لها رابط", l.channels[0].name)
    }

    @Test fun aBareAddressWithNoExtinfIsNotAChannel() {
        val l = M3u.parse("#EXTM3U\nhttp://cdn/orphan.m3u8\n")
        assertTrue(l.channels.isEmpty())
    }

    @Test fun extgrpSuppliesTheGroupWhenTheAttributeIsMissing() {
        val body = "#EXTM3U\n#EXTGRP:قرآن\n#EXTINF:-1,قناة الناس\nhttp://cdn/3\n"
        assertEquals("قرآن", M3u.parse(body).channels[0].group)
    }

    @Test fun aChannelWithNoGroupHasNoGroupRatherThanAnInventedOne() {
        val l = M3u.parse("#EXTM3U\n#EXTINF:-1,بلا تصنيف\nhttp://cdn/4\n")
        assertNull(l.channels[0].group)
        assertTrue(l.groups.isEmpty())
    }

    @Test fun blankAttributesBecomeNull() {
        val l = M3u.parse("#EXTM3U\n#EXTINF:-1 tvg-id=\"\" tvg-logo=\"  \",قناة\nhttp://cdn/5\n")
        assertNull(l.channels[0].tvgId)
        assertNull(l.channels[0].logoUrl)
    }

    @Test fun commentsBlankLinesAndCrlfAreIgnored() {
        val body = "#EXTM3U\r\n\r\n# a comment\r\n#EXTINF:-1,قناة\r\nhttp://cdn/6\r\n"
        val l = M3u.parse(body)
        assertEquals(1, l.channels.size)
        assertEquals("قناة", l.channels[0].name)
    }

    @Test fun aByteOrderMarkDoesNotBreakTheFirstLine() {
        val l = M3u.parse("\uFEFF#EXTM3U\n#EXTINF:-1,قناة\nhttp://cdn/7\n")
        assertEquals(1, l.channels.size)
    }

    @Test fun groupsAreInFileOrderWithoutDuplicates() {
        val body = """
            #EXTM3U
            #EXTINF:-1 group-title="رياضة",a
            http://cdn/1
            #EXTINF:-1 group-title="عربي",b
            http://cdn/2
            #EXTINF:-1 group-title="رياضة",c
            http://cdn/3
        """.trimIndent()
        assertEquals(listOf("رياضة", "عربي"), M3u.parse(body).groups)
    }

    @Test fun playlistOrderIsKept() {
        val body = "#EXTM3U\n#EXTINF:-1,z\nhttp://cdn/z\n#EXTINF:-1,a\nhttp://cdn/a\n"
        assertEquals(listOf("z", "a"), M3u.parse(body).channels.map { it.name })
    }

    @Test fun aMovieFileIsAMovieAndASeriesFolderIsASeries() {
        val body = """
            #EXTM3U
            #EXTINF:-1,فيلم
            http://cdn/movie/u/p/77.mp4
            #EXTINF:-1,حلقة
            http://cdn/series/u/p/88.mkv
            #EXTINF:-1,قناة
            http://cdn/live/u/p/99.m3u8
        """.trimIndent()
        val kinds = M3u.parse(body).channels.map { it.kind }
        assertEquals(listOf(IptvKind.MOVIE, IptvKind.SERIES, IptvKind.LIVE), kinds)
    }

    @Test fun anAddressWithAQueryIsStillPlayable() {
        val l = M3u.parse("#EXTM3U\n#EXTINF:-1,قناة\nhttp://cdn/watch.php?id=5\n")
        assertEquals(1, l.channels.size)
    }

    @Test fun aNonPlayableAddressLineIsNotAChannel() {
        val l = M3u.parse("#EXTM3U\n#EXTINF:-1,قناة\nnot-an-address\n")
        assertTrue(l.channels.isEmpty())
    }

    @Test fun theCapIsReportedAsTruncationNotAsAShortList() {
        val body = buildString {
            append("#EXTM3U\n")
            for (i in 1..10) append("#EXTINF:-1,قناة $i\nhttp://cdn/$i\n")
        }
        val l = M3u.parse(body, maxChannels = 4)
        assertEquals(4, l.channels.size)
        assertTrue(l.truncated)
    }

    @Test fun aListUnderTheCapIsNotMarkedTruncated() {
        val l = M3u.parse("#EXTM3U\n#EXTINF:-1,قناة\nhttp://cdn/1\n", maxChannels = 4)
        assertFalse(l.truncated)
    }

    @Test fun aWebPageIsNotAPlaylist() {
        assertFalse(M3u.looksLikePlaylist("<!DOCTYPE html><html><head><title>login</title></head></html>"))
        assertTrue(M3u.looksLikePlaylist("#EXTM3U\n#EXTINF:-1,a\nhttp://cdn/1\n"))
        assertTrue(M3u.looksLikePlaylist("#EXTINF:-1,a\nhttp://cdn/1\n"))
    }

    @Test fun anEmptyAnswerIsNotAPlaylistEither() {
        assertFalse(M3u.looksLikePlaylist(""))
    }

    @Test fun aNameWithArabicAndLatinTogetherSurvives() {
        val l = M3u.parse("#EXTM3U\n#EXTINF:-1,MBC Masr مصر\nhttp://cdn/1\n")
        assertEquals("MBC Masr مصر", l.channels[0].name)
    }
}
