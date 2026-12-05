package com.uobidah.madridtv.screenhome

import com.uobidah.madridtv.contracts.Ayah
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.contracts.TickerItem
import com.uobidah.madridtv.contracts.WeatherForecast

/** One club the user follows. [name] is the user's own name for it, used when the feed carries no Arabic name. */
data class Favourite(val slug: String, val name: String)

/**
 * One fixture from the favourites file. That file publishes no slugs, only Arabic names and a match key built from
 * them, so a card for one of his clubs has to be buildable from names alone when the broadcast file has no row.
 */
data class FavFixture(
    val matchKey: String,
    val home: String,
    val away: String,
    val kickoffUtcMs: Long? = null,
    val competition: String? = null
)

/**
 * What the news band draws and how old it is. A strip that has not refreshed must say so rather than look live:
 * [stale] is the strip's own verdict and [lastRefreshAgeMs] is the time since its last successful read.
 */
data class NewsBand(val rows: List<TickerItem> = emptyList(), val stale: Boolean = false, val lastRefreshAgeMs: Long? = null)

/** Everything one refresh knows. The host fills the verse (AyahSource), headlines (TickerItem feed) and radio; the rest are repository results. */
data class HomeInput(
    val nowMs: Long,
    /** Local zone offset in minutes from UTC (Cairo is 120 in winter). */
    val tzOffsetMinutes: Int,
    val favourites: List<Favourite>,
    val matches: DataResult<List<MatchDay>>,
    val prayer: DataResult<PrayerTimes>,
    /** Tomorrow's times, read only once Isha has passed, so the countdown can roll to Fajr. */
    val prayerNextDay: PrayerTimes? = null,
    val weather: DataResult<WeatherForecast>,
    /** The verse of the day from the host's AyahSource. Null when it has none: the verse band shows nothing. */
    val ayah: Ayah? = null,
    val headlines: List<TickerItem> = emptyList(),
    /** The band's rows with their age. [headlines] is kept for callers that only have rows. */
    val newsBand: NewsBand = NewsBand(),
    val radio: RadioModel? = null,
    val favouriteFixtures: List<FavFixture> = emptyList(),
    val dock: List<DockTile> = emptyList(),
    /** Latin club names by slug, when the host has them: the card draws one under the Arabic name. No entry, no line. */
    val teamLatin: Map<String, String> = emptyMap(),
    val placeName: String? = null
)
