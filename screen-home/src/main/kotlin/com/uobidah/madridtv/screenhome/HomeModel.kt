package com.uobidah.madridtv.screenhome

/**
 * What the home screen draws, and the only thing the seven styles read. Every field is a published value or null.
 * A null is drawn as "لسه" (or the section's own absent text), never as a number or a guess.
 */
data class HomeModel(
    val status: StatusModel,
    /** One card per favourite club, in the host's order (the row reads right to left in this order). */
    val cards: List<CardModel>,
    val prayer: PrayerModel,
    val weather: WeatherModel,
    val forecast: List<ForecastDay>,
    val verse: VerseModel?,
    val ticker: List<TickerEntry>,
    /** How old the news band is, so the band can say it instead of looking live. */
    val newsBand: NewsBand = NewsBand(),
    val radio: RadioModel?,
    /** The host's app tiles, in order (the dock reads right to left in this order). Empty means the dock shows only its all-apps button. Apps only: nothing else lives in the dock. */
    val dock: List<DockTile> = emptyList(),
    /** The place the weather is for, or null when the host has none: then the weather chip shows no place. */
    val placeName: String? = null
)

/** One app tile. [iconRes] is a drawable resource name (a kit `dk_ic_` or a local `hm_ic_` vector). */
/** An installed app shortcut. [icon] is the app's own icon when the host has it; otherwise [iconRes] names a kit vector, and with neither nothing is drawn. */
data class DockTile(
    val id: String,
    val label: String,
    val iconRes: String = "",
    val icon: android.graphics.drawable.Drawable? = null,
    /** The component to launch: package and activity of the installed app this tile stands for. */
    val pkg: String? = null,
    val cls: String? = null
)

data class StatusModel(
    /** Gregorian date in one line, for example "الأربعاء 2 ديسمبر". */
    val dateText: String,
    /** Hijri date in one line, for example "22 جمادى الآخرة 1448". Null when the prayer feed gave none. */
    val hijriText: String?,
    /** True when any match data on screen is an old cached copy. */
    val oldData: Boolean,
    /** 12-hour clock text such as "3:50 ص". */
    val clockText: String = "",
    /** The bar's own reading: 24-hour, seconds kept, no meridiem. The approved bar prints "09:45" and nothing else,
     *  and a 24-hour clock needs no marker to say which half of the day it is. */
    val clock24Text: String = ""
)

enum class CardState { LIVE, FINISHED, UPCOMING, DELAYED, NONE }
enum class SourceMark { SINGLE, CONFLICT }

/** One scorer, with the minute as the feed prints it ("45+2"). A cancelled goal is kept and marked, never dropped. */
data class ScorerModel(val name: String, val minute: String, val cancelled: Boolean = false, val unconfirmed: Boolean = false)

/**
 * One favourite club's card. Scores are separate numbers for the club and for its opponent: the view lays them out
 * right to left (club on the right), so a joined string never gets reordered by bidi.
 */
data class CardModel(
    val matchKey: String?,
    val clubName: String,
    val clubSlug: String?,
    val clubFotmobId: String?,
    val oppName: String?,
    val oppSlug: String?,
    val oppFotmobId: String?,
    val competition: String?,
    val round: String?,
    val state: CardState,
    /** The state word: the live minute, "انتهاء الشوط الأول", "انتهت المباراة", or the day word. Null for NONE. */
    val pill: String?,
    val clubScore: Int?,
    val oppScore: Int?,
    /** Kickoff time like "10:15 م", only for a match that has not started. */
    val kickoffText: String?,
    /** The day under the time, for example "الأربعاء 2 ديسمبر". */
    val dateText: String?,
    val channel: String?,
    val commentator: String?,
    val sourceMark: SourceMark?,
    val venue: String?,
    val clubScorers: List<ScorerModel>,
    val oppScorers: List<ScorerModel>,
    /** The ysscores team ids the crest is joined on. Null when the published ids do not carry them: then no crest. */
    val clubYsId: String? = null,
    val oppYsId: String? = null,
    /**
     * The crest the publisher put on this fixture's own row, for each side. Drawn first: it needs no id and no join,
     * and the ids are exactly what the Italian, Spanish and English rows do not carry.
     */
    val clubCrestUrl: String? = null,
    val oppCrestUrl: String? = null,
    /** The side's Latin name as the feed publishes it, drawn under the Arabic. Null when it has none: then no line. */
    val clubLatin: String? = null,
    val oppLatin: String? = null,
    /** The referee as the feed publishes him. Null when it has none: then the strip draws the two fields it always had. */
    val referee: String? = null
)

data class PrayerCell(val id: String, val name: String, val timeText: String, val next: Boolean)

sealed interface PrayerModel {
    /**
     * [countdown] is HH:MM:SS and is null when no prayer is left today and tomorrow's times were not read: a made-up
     * one would be a lie. [remaining] is the share of the wait still left (1 right after a prayer, 0 at the next).
     */
    data class Ready(
        val cells: List<PrayerCell>,
        val nextName: String,
        val countdown: String?,
        val remaining: Float?,
        val stale: Boolean
    ) : PrayerModel
    data object Absent : PrayerModel
}

enum class WeatherIcon { SUN, PARTLY, CLOUD, FOG, RAIN, SNOW, STORM }

sealed interface WeatherModel {
    /** [tempText] carries the degree mark. [word] and [icon] are null for a code outside the WMO table. */
    data class Ready(val tempText: String, val word: String?, val icon: WeatherIcon?, val stale: Boolean) : WeatherModel
    data object Absent : WeatherModel
}

data class ForecastDay(val label: String, val icon: WeatherIcon?, val maxText: String, val minText: String, val rainText: String?, val word: String? = null)

/** The verse exactly as the source prints it, never shortened. The host fills it. */
data class VerseModel(val text: String, val reference: String)

sealed interface TickerEntry {
    data class Match(
        val league: String?,
        /** The team shown first, which reads rightmost in the RTL track. The club side when this match has a card, so the
         *  ticker and the card cannot show the same match with the teams swapped; otherwise the home side. */
        val home: String,
        val away: String,
        /** The digit belongs to the team, not to the position: [homeScore] is [home]'s goals and [awayScore] is [away]'s,
         *  so reordering the two names without reordering these two numbers puts a score on the wrong club. */
        val homeScore: Int?,
        val awayScore: Int?,
        /** The minute, "انتهت المباراة" or the kickoff time. */
        val status: String,
        val live: Boolean,
        val finished: Boolean
    ) : TickerEntry
    data class Headline(val title: String, val source: String?) : TickerEntry
}

/** The station name on the bar's radio pill. Null means no station is loaded and the pill says "الراديو". */
data class RadioModel(val stationName: String?, val playing: Boolean)
