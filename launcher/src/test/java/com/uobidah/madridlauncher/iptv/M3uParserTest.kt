package com.uobidah.madridlauncher.iptv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parser against the variants real providers emit. Every case here is one
 * this app will meet in the wild; if a rule changes, one of these fails.
 */
class M3uParserTest {

    private fun ok(text: String, sourceUrl: String? = null): Playlist {
        val r = M3uParser.parse(text, sourceUrl)
        if (r is ParseResult.Failure) throw AssertionError("expected success, got ${r.failure.kind}: ${r.failure.detail}")
        return (r as ParseResult.Success).playlist
    }

    private fun fail(text: String, sourceUrl: String? = null): ParseFailure {
        val r = M3uParser.parse(text, sourceUrl)
        if (r is ParseResult.Success) throw AssertionError("expected failure, got ${r.playlist.count} channels")
        return (r as ParseResult.Failure).failure
    }

    @Test
    fun fullAttributesAreRead() {
        val p = ok(
            """
            #EXTM3U url-tvg="http://epg.example/guide.xml"
            #EXTINF:-1 tvg-id="ahly.tv" tvg-name="Al Ahly TV" tvg-logo="http://cdn.example/ahly.png" group-title="رياضة",الأهلي
            http://provider.example:8080/live/ahly/index.m3u8
            """.trimIndent(),
        )
        assertEquals(PlaylistFormat.M3U, p.format)
        assertEquals(1, p.count)
        val c = p.channels.single()
        assertEquals("الأهلي", c.name)
        assertEquals("رياضة", c.group)
        assertEquals("http://cdn.example/ahly.png", c.logoUrl)
        assertEquals("ahly.tv", c.tvgId)
        assertEquals("http://provider.example:8080/live/ahly/index.m3u8", c.url)
    }

    @Test
    fun singleQuotedAndUnquotedAttributesAreRead() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 tvg-logo='http://cdn.example/a.png' group-title='أخبار',قناة أ
            http://h.example/a.m3u8
            #EXTINF:-1 tvg-logo=http://cdn.example/b.png group-title=أخبار,قناة ب
            http://h.example/b.m3u8
            """.trimIndent(),
        )
        assertEquals(2, p.count)
        assertEquals("http://cdn.example/a.png", p.channels[0].logoUrl)
        assertEquals("http://cdn.example/b.png", p.channels[1].logoUrl)
        assertEquals(1, p.groups.size)
        assertEquals("أخبار", p.groups[0].name)
    }

    @Test
    fun nameWithACommaInsideItSurvives() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 group-title="أفلام",قناة, فيها فاصلة
            http://h.example/film.m3u8
            """.trimIndent(),
        )
        assertEquals("قناة, فيها فاصلة", p.channels.single().name)
    }

    @Test
    fun commaInsideAQuotedAttributeIsNotTheSeparator() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 tvg-name="Ahly, TV" group-title="رياضة",الأهلي
            http://h.example/ahly.m3u8
            """.trimIndent(),
        )
        assertEquals("الأهلي", p.channels.single().name)
        assertEquals("رياضة", p.channels.single().group)
    }

    @Test
    fun entryWithNoAttributesFallsBackToTvgNameThenUrl() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1,قناة بسيطة
            http://h.example/simple.m3u8
            #EXTINF:-1 tvg-name="From Attr"
            http://h.example/attr.m3u8
            #EXTINF:-1,
            http://h.example/unnamed_channel.m3u8
            """.trimIndent(),
        )
        assertEquals(3, p.count)
        assertEquals("قناة بسيطة", p.channels[0].name)
        assertEquals("From Attr", p.channels[1].name)
        assertEquals("unnamed channel", p.channels[2].name)
    }

    @Test
    fun extGrpSuppliesTheGroupAndPlayerOptionsAreSkipped() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 tvg-id="one",قناة واحدة
            #EXTGRP:وثائقي
            #EXTVLCOPT:http-user-agent=Mozilla/5.0
            #KODIPROP:inputstream.adaptive.license_type=clearkey
            http://h.example/one.m3u8
            """.trimIndent(),
        )
        assertEquals("وثائقي", p.channels.single().group)
        assertEquals(1, p.count)
    }

    @Test
    fun bareUrlListIsAccepted() {
        val p = ok(
            """
            http://h.example/live/one.m3u8
            https://h.example/live/two.m3u8?token=abc
            """.trimIndent(),
        )
        assertEquals(PlaylistFormat.BARE_URLS, p.format)
        assertEquals(2, p.count)
        assertEquals(UNGROUPED, p.groups.single().name)
        assertEquals("one", p.channels[0].name)
    }

    @Test
    fun crlfBomAndBlankLinesAreTolerated() {
        val p = ok("\uFEFF#EXTM3U\r\n\r\n#EXTINF:-1 group-title=\"G\",قناة\r\nhttp://h.example/x.m3u8\r\n")
        assertEquals(1, p.count)
        assertEquals("G", p.channels.single().group)
    }

    @Test
    fun duplicateUrlsCollapseWithAWarning() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 group-title="G",أ
            http://h.example/same.m3u8
            #EXTINF:-1 group-title="G",ب
            http://h.example/same.m3u8
            """.trimIndent(),
        )
        assertEquals(1, p.count)
        assertTrue(p.warnings.any { it.contains("مكررة") })
    }

    @Test
    fun entryWithoutAUrlIsDroppedWithAWarning() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 group-title="G",من غير رابط
            #EXTINF:-1 group-title="G",ليها رابط
            http://h.example/ok.m3u8
            """.trimIndent(),
        )
        assertEquals(1, p.count)
        assertTrue(p.warnings.any { it.contains("من غير رابط") })
    }

    @Test
    fun groupsKeepProviderOrderAndEachChannelItsGroup() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 group-title="أخبار",أ1
            http://h.example/1.m3u8
            #EXTINF:-1 group-title="رياضة",ر1
            http://h.example/2.m3u8
            #EXTINF:-1 group-title="أخبار",أ2
            http://h.example/3.m3u8
            """.trimIndent(),
        )
        assertEquals(listOf("أخبار", "رياضة"), p.groups.map { it.name })
        assertEquals(2, p.groups[0].channels.size)
        assertEquals(1, p.groups[1].channels.size)
    }

    @Test
    fun hlsManifestWithASourceUrlBecomesOneChannel() {
        val p = ok(
            """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:6
            #EXT-X-MEDIA-SEQUENCE:0
            #EXTINF:6.0,
            segment0.ts
            """.trimIndent(),
            sourceUrl = "http://h.example/live/bein1/index.m3u8",
        )
        assertEquals(PlaylistFormat.HLS_SINGLE, p.format)
        assertEquals(1, p.count)
        assertEquals("index", p.channels.single().name)
    }

    @Test
    fun hlsManifestWithNoSourceUrlIsNamedAsNotAPlaylist() {
        assertEquals(ParseErrorKind.NOT_A_PLAYLIST, fail("#EXTM3U\n#EXT-X-TARGETDURATION:6\nsegment0.ts").kind)
    }

    @Test
    fun emptyAndJunkInputFailWithNamedReasons() {
        assertEquals(ParseErrorKind.EMPTY, fail("   \n\n").kind)
        assertEquals(ParseErrorKind.NO_CHANNELS, fail("<html><body>404</body></html>").kind)
    }

    @Test
    fun xtreamJsonWithCategoriesIsGrouped() {
        val json = """
            {
              "channels": [
                {"name":"الأهلي","stream_id":11,"stream_icon":"http://cdn/ahly.png","category_id":"2","url":"http://p.example/ahly.m3u8"},
                {"name":"بي إن سبورت","stream_id":12,"stream_icon":"","category_id":"3","url":"http://p.example/bein.m3u8"}
              ],
              "categories": [
                {"category_id":"2","category_name":"رياضة"},
                {"category_id":"3","category_name":"قنوات"}
              ]
            }
        """.trimIndent()
        val p = ok(json)
        assertEquals(PlaylistFormat.XTREAM_JSON, p.format)
        assertEquals(listOf("رياضة", "قنوات"), p.groups.map { it.name })
        assertEquals("http://cdn/ahly.png", p.channels[0].logoUrl)
        assertNull(p.channels[1].logoUrl)
    }

    @Test
    fun plainJsonArrayOfObjectsIsAccepted() {
        val p = ok(
            """
            [
              {"title":"One","url":"http://p.example/1.m3u8","group":"G","logo":"http://cdn/1.png"},
              {"title":"Two","stream_url":"http://p.example/2.m3u8"}
            ]
            """.trimIndent(),
        )
        assertEquals(2, p.count)
        assertEquals("G", p.channels[0].group)
        assertEquals(UNGROUPED, p.channels[1].group)
    }

    @Test
    fun xtreamCatalogWithoutStreamUrlsIsNamedAsSuch() {
        // Exactly what player_api.php?action=get_live_streams returns.
        val json = """
            [{"num":1,"name":"MBC 1","stream_type":"live","stream_id":101,"stream_icon":"http://cdn/mbc.png","epg_channel_id":"mbc1","category_id":"1","direct_source":""}]
        """.trimIndent()
        assertEquals(ParseErrorKind.JSON_WITHOUT_URLS, fail(json).kind)
    }

    @Test
    fun brokenJsonIsNamedAsMalformed() {
        assertEquals(ParseErrorKind.MALFORMED_JSON, fail("""{"channels": [{"name": }]}""").kind)
    }

    @Test
    fun mixedSchemePlaylistKeepsEveryStream() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 group-title="G",hls
            https://h.example/a.m3u8
            #EXTINF:-1 group-title="G",rtsp
            rtsp://h.example/cam
            #EXTINF:-1 group-title="G",udp
            udp://239.0.0.1:1234
            """.trimIndent(),
        )
        assertEquals(3, p.count)
    }

    // ------------------------------------------------ streaming entry point

    private fun readerOf(text: String) = java.io.BufferedReader(java.io.StringReader(text))

    @Test
    fun streamingReaderGivesTheSameResultAsTheStringPath() {
        val text = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="http://cdn/a.png" group-title="رياضة",الأهلي
            http://h.example/a.m3u8
            #EXTINF:-1 group-title="أخبار",قناة خبر
            http://h.example/b.m3u8
        """.trimIndent()
        val fromString = ok(text)
        val fromReader = M3uParser.parse(readerOf(text))
        if (fromReader is ParseResult.Failure) throw AssertionError("reader path failed: ${fromReader.failure.kind}")
        val p = (fromReader as ParseResult.Success).playlist
        assertEquals(fromString.count, p.count)
        assertEquals(fromString.groups.map { it.name }, p.groups.map { it.name })
        assertEquals("http://cdn/a.png", p.channels[0].logoUrl)
    }

    @Test
    fun streamingReaderHandlesFiftyThousandChannels() {
        val sb = StringBuilder("#EXTM3U\n")
        repeat(50_000) { i ->
            sb.append("#EXTINF:-1 group-title=\"مجموعة ").append(i % 50).append("\",قناة ").append(i).append("\n")
            sb.append("http://h.example/live/").append(i).append(".m3u8\n")
        }
        val r = M3uParser.parse(readerOf(sb.toString()))
        if (r is ParseResult.Failure) throw AssertionError("failed: ${r.failure.kind}")
        val p = (r as ParseResult.Success).playlist
        assertEquals(50_000, p.count)
        assertEquals(50, p.groups.size)
    }

    @Test
    fun streamingReaderDetectsJsonAndHls() {
        val json = M3uParser.parse(readerOf("""
            [{"title":"One","url":"http://p.example/1.m3u8"}]
        """.trimIndent()))
        assertEquals(PlaylistFormat.XTREAM_JSON, (json as ParseResult.Success).playlist.format)

        val hls = M3uParser.parse(readerOf("#EXTM3U\n#EXT-X-TARGETDURATION:6\nsegment0.ts\n"), "http://h.example/live/bein.m3u8")
        assertEquals(PlaylistFormat.HLS_SINGLE, (hls as ParseResult.Success).playlist.format)
    }

    @Test
    fun aLargeChannelCountIsNotAFileSizeLimit() {
        // 200k channels: the ceiling is on channels held in memory, and this is
        // well under it, so a list of this size must simply work.
        val sb = StringBuilder("#EXTM3U\n")
        repeat(20_000) { i ->
            sb.append("#EXTINF:-1,قناة ").append(i).append("\nhttp://h.example/").append(i).append(".m3u8\n")
        }
        val r = M3uParser.parse(readerOf(sb.toString()))
        assertEquals(20_000, (r as ParseResult.Success).playlist.count)
    }

    @Test
    fun extvlcoptUserAgentIsRead() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 group-title="G",قناة
            #EXTVLCOPT:http-user-agent=Mozilla/5.0 (Linux; Android 11)
            http://h.example/a.m3u8
            """.trimIndent(),
        )
        assertEquals("Mozilla/5.0 (Linux; Android 11)", p.channels.single().userAgent)
        assertNull(p.channels.single().referrer)
    }

    @Test
    fun extvlcoptReferrerIsRead() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 group-title="G",قناة
            #EXTVLCOPT:http-referrer=https://provider.example/
            http://h.example/a.m3u8
            """.trimIndent(),
        )
        assertEquals("https://provider.example/", p.channels.single().referrer)
        assertNull(p.channels.single().userAgent)
    }

    @Test
    fun bothHeadersOnOneChannel() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 group-title="G",قناة
            #EXTVLCOPT:http-user-agent=VLC/3.0.20 LibVLC/3.0.20
            #EXTVLCOPT:http-referrer=https://provider.example/live
            #EXTVLCOPT:http-origin=https://provider.example
            http://h.example/a.m3u8
            """.trimIndent(),
        )
        val c = p.channels.single()
        assertEquals("VLC/3.0.20 LibVLC/3.0.20", c.userAgent)
        assertEquals("https://provider.example/live", c.referrer)
        assertEquals("https://provider.example", c.origin)
    }

    @Test
    fun kodipropStreamHeadersAreRead() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 group-title="G",قناة
            #KODIPROP:inputstream.adaptive.stream_headers=User-Agent=Mozilla/5.0 (Windows NT 10.0)&Referer=https://provider.example/
            http://h.example/a.m3u8
            """.trimIndent(),
        )
        val c = p.channels.single()
        assertEquals("Mozilla/5.0 (Windows NT 10.0)", c.userAgent)
        assertEquals("https://provider.example/", c.referrer)
    }

    @Test
    fun headersBelongToTheNextChannelOnly() {
        val p = ok(
            """
            #EXTM3U
            #EXTINF:-1 group-title="G",أولى
            #EXTVLCOPT:http-user-agent=Agent-One
            http://h.example/one.m3u8
            #EXTINF:-1 group-title="G",تانية
            http://h.example/two.m3u8
            """.trimIndent(),
        )
        assertEquals("Agent-One", p.channels[0].userAgent)
        assertNull(p.channels[1].userAgent)
    }

    @Test
    fun headersBeforeTheExtInfStillApply() {
        val p = ok(
            """
            #EXTM3U
            #EXTVLCOPT:http-user-agent=Agent-Two
            #EXTINF:-1 group-title="G",قناة
            http://h.example/two.m3u8
            """.trimIndent(),
        )
        assertEquals("Agent-Two", p.channels.single().userAgent)
    }
}
