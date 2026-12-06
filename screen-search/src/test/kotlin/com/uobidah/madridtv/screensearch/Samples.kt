package com.uobidah.madridtv.screensearch

import com.uobidah.madridtv.contracts.ChannelPair
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.Origin
import java.time.ZonedDateTime

/**
 * Fixed data for the tests: the screen's clock is 5 December 2026, 12:00 in Cairo, so every "upcoming" rule below has
 * one known answer. Nothing here is invented for the screen: it is the shape the published feed has, with names he
 * actually sees (his three clubs, beIN, an app row, the settings rows).
 */
object Samples {

    val now: Long = ZonedDateTime.parse("2026-12-05T12:00:00+02:00").toInstant().toEpochMilli()

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        ZonedDateTime.parse(
            "2026-12-${day.toString().padStart(2, '0')}T${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}:00+02:00"
        ).toInstant().toEpochMilli()

    fun pair(channel: String, commentator: String? = null) =
        ChannelPair(channel, commentator, "satellite", Origin.YS, setOf(Origin.YS), "ys", 1)

    fun live(key: String, status: LiveStatus, home: Int? = null, away: Int? = null, minute: String? = null) = LiveScore(
        key, null, "2026-12-05", 0L, "", "", null, status, minute, home, away,
        null, null, null, null, "two_source_agree", null, now, false
    )

    fun card(
        key: String,
        kickoff: Long,
        home: String?,
        away: String?,
        homeSlug: String? = null,
        awaySlug: String? = null,
        competition: String? = null,
        pairs: List<ChannelPair> = emptyList(),
        live: LiveScore? = null
    ) = MatchCard(
        matchKey = key,
        kickoffUtcMs = kickoff,
        competitionAr = competition,
        roundAr = null,
        homeNameAr = home,
        awayNameAr = away,
        homeSlug = homeSlug,
        awaySlug = awaySlug,
        homeFotmobId = null,
        awayFotmobId = null,
        live = live,
        goals = emptyList(),
        pairs = pairs,
        commentatorState = CommentatorState.ANNOUNCED,
        commentatorNote = null
    )

    fun matches(): List<MatchCard> = listOf(
        card(
            "m-ahly", at(5, 20), "الأهلي", "الزمالك", "al-ahly", "zamalek", "الدوري المصري",
            listOf(pair("أون تايم سبورتس", "مدحت شلبي")), live("m-ahly", LiveStatus.LIVE, 2, 1, "67'")
        ),
        card(
            "m-real", at(6, 21), "ريال مدريد", "برشلونة", "real-madrid", "barcelona", "الدوري الإسباني",
            listOf(pair("بي إن سبورت 1 HD", "عصام الشوالي"))
        ),
        card(
            "m-united", at(7, 18, 30), "مانشستر يونايتد", "ليفربول", "man-united", "liverpool", "الدوري الإنجليزي",
            listOf(pair("بي إن سبورت 2 HD", "حفيظ دراجي"))
        ),
        card(
            "m-pyramids", at(4, 19), "بيراميدز", "سيراميكا كليوباترا", "pyramids", "ceramica", "الدوري المصري",
            listOf(pair("أون تايم سبورتس")), live("m-pyramids", LiveStatus.FINISHED, 3, 1)
        ),
        // A row the feed publishes with no teams: it can be found by its competition and by nothing else.
        card("m-bare", 0L, null, null, null, null, "كأس مصر")
    )

    fun channels(): List<SearchChannel> = listOf(
        SearchChannel("بي إن سبورت 1 HD", 12),
        SearchChannel("أون تايم سبورتس", 9),
        SearchChannel("بي إن سبورت 2 HD", 6),
        SearchChannel("MBC 2", 4)
    )

    fun apps(): List<SearchApp> = listOf(
        SearchApp("com.google.android.youtube.tv/Player", "YouTube", "com.google.android.youtube.tv", "Player"),
        SearchApp("com.netflix.ninja/.Main", "نتفليكس", "com.netflix.ninja", ".Main"),
        SearchApp("com.shahid.app/.Main", "شاهد", "com.shahid.app", ".Main"),
        SearchApp("com.spotify.tv/.Main", "Spotify", "com.spotify.tv", ".Main")
    )

    fun settings(): List<SearchSetting> = listOf(
        SearchSetting("choice:look.layout", "التخطيط", "المظهر والتخطيط"),
        SearchSetting("choice:look.font_family", "خط الواجهة", "المظهر والتخطيط"),
        SearchSetting("switch:home.prayer_card", "بطاقة مواقيت الصلاة", "الشاشة الرئيسية"),
        SearchSetting("switch:prayer.adhan", "رفع الأذان", "مواقيت الصلاة"),
        SearchSetting("dest:FAVOURITE_TEAMS", "تعديل الفرق المفضلة", "الفرق المفضلة"),
        SearchSetting("dest:DEVICE_DIAGNOSTICS", "تشخيص الجهاز", "حول الجهاز والتشخيص")
    )

    fun data(): SearchData = SearchData(
        matches = DataResult.Ok(matches()),
        channels = channels(),
        apps = apps(),
        settings = settings(),
        favourites = setOf("al-ahly", "real-madrid", "man-united")
    )

    /** The fixture read failed and nothing was cached: the screen must say so and keep the other three kinds. */
    fun dataWithoutMatches(): SearchData = data().copy(
        matches = DataResult.Failure(com.uobidah.madridtv.contracts.FailureReason.OFFLINE, "offline")
    )

    /** Nothing at all: the empty state. */
    fun noData(): SearchData = SearchData()
}
