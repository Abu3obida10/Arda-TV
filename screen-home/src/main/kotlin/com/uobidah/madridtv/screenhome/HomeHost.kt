package com.uobidah.madridtv.screenhome

import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import com.uobidah.madridtv.contracts.AyahSource
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.contracts.TickerItem
import com.uobidah.madridtv.contracts.WeatherForecast
import java.util.TimeZone
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

// The data the home needs, declared here so the module depends on no repository code. The app supplies implementations.
// Every call that returns data is blocking and is made off the main thread by [HomeHost], each with its own timeout.

interface MatchFeed { fun matches(): DataResult<List<MatchDay>> }

interface PrayerFeed {
    fun today(): DataResult<PrayerTimes>
    /** Tomorrow's times, or null. Read on every refresh so the countdown can roll to Fajr after Isha. */
    fun tomorrow(): PrayerTimes?
}

interface WeatherFeed {
    fun forecast(): DataResult<WeatherForecast>
    /** The place the forecast is for, or null when unknown (the chip then shows no place). */
    fun placeName(): String?
}

interface HeadlineFeed { fun headlines(): List<TickerItem> }

interface DockSource { fun tiles(): List<DockTile> }

/**
 * The keys one club can be found under in the crest file. [ysId] is the ysscores team id, the only key that names one
 * club; [fotmobId] is the second. There is deliberately no name here: five entries of the crest file are called الأهلي,
 * and a lookup that falls back to a name is how the Saudi crest lands on his Egyptian card.
 */
data class CrestKeys(
    val slug: String?,
    val fotmobId: String?,
    val ysId: String?,
    /**
     * The crest the publisher put on this fixture's own row. Asked first, because it is a statement about the row
     * itself rather than an inference from a club's identity: the row that carried the match also carried its picture.
     */
    val crestUrl: String? = null
)

/** A crest as a drawable for a team key, or null when there is none. Called on the main thread: serve from a cache. */
interface CrestArt {
    fun crest(teamKey: String): Drawable?

    /**
     * The keys a card's club can be found under, best first: the ysscores id, then the FotMob id. One rule, used by the
     * lookup and by the pass that fetches what the cards need, so the two can never disagree about which key is asked.
     */
    fun keysFor(keys: CrestKeys): List<String> =
        listOfNotNull(keys.ysId?.let { YS_PREFIX + it }, keys.fotmobId?.let { FOTMOB_PREFIX + it })

    /**
     * A card's crest, joined on the published ids. No id, no crest - a card that looks unfinished is better than a card
     * wearing another club's badge.
     */
    /** The row's own picture first, then the published ids. No id and no URL, no crest. */
    fun crestForCard(keys: CrestKeys): Drawable? =
        crestOfUrl(keys.crestUrl) ?: keysFor(keys).firstNotNullOfOrNull { crest(it) }

    /** A crest the publisher published on a row, by URL. Null while it is not in the cache. */
    fun crestOfUrl(url: String?): Drawable? = null

    companion object { const val YS_PREFIX = "ys:"; const val FOTMOB_PREFIX = "fotmob:" }
}

