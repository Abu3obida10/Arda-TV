package com.uobidah.madridlauncher.feature.prayer.ui

import com.uobidah.madridlauncher.feature.prayer.AdhanEvent
import com.uobidah.madridlauncher.feature.prayer.AdhanSchedule
import com.uobidah.madridlauncher.feature.prayer.AdhkarReminder
import com.uobidah.madridlauncher.feature.prayer.AdhkarWindow
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
import kotlin.math.roundToInt

/** What the adhan card draws beside its sentence. NONE draws nothing. */
enum class PrayerArt { MOSQUE, NONE }

/** One sentence, the clock, and the drawing. No source line: a card does not name its source. */
data class AdhanCardText(
    val sentence: String,
    val clock: String,
    val progress: Float,
    val art: PrayerArt
)

/** What the reminder draws: the evening lantern or the morning sun. */
enum class AdhkarArt { LANTERN, SUN, NONE }

/** A short line that says what this is, and the drawing beside it. No source line. */
data class AdhkarCardText(val title: String, val art: AdhkarArt)

/**
 * One sentence of weather, the sky it describes. No source line.
 *
 * Null from the builder means there is nothing honest to show and no card is drawn.
 */
data class WeatherCardText(
    val sentence: String,
    val sky: Sky
)

/** The sky the card draws. UNKNOWN draws nothing: a wrong sky is worse than no sky. */
enum class Sky {
    CLEAR_DAY,
    CLEAR_NIGHT,
    PARTLY_DAY,
    PARTLY_NIGHT,
    CLOUDY,
    FOG,
    RAIN,
    SNOW,
    THUNDER,
    UNKNOWN
}

/**
 * Every word and number the three cards show, as plain strings.
 *
 * No Compose import here on purpose: this is the part of the cards that compiles and is checked
 * on a plain JVM, and verification/ does exactly that. The composables in PrayerCards.kt only
 * draw what comes out of here.
 *
 * Two rules the owner set, both held here: counts inside a sentence are Arabic words, not digits,
 * and no card carries a source line.
 */
object PrayerCardText {

    /**
     * The counted minutes after «بعد», with the number in Latin digits and the noun agreeing
     * with it. This is the one place the agreement is decided.
     */
    fun minutesPhrase(count: Int): String = when {
        count <= 0 -> ""
        count == 1 -> "دقيقة واحدة"
        count == 2 -> "دقيقتين"
        count in 3..10 -> "$count دقائق"
        count in 11..59 -> "$count دقيقة"
        else -> "ساعة"
    }

    fun clock(time: LocalTime): String = String.format(Locale.US, "%02d:%02d", time.hour, time.minute)

    fun clock(time: LocalDateTime): String = clock(time.toLocalTime())

    fun temperature(celsius: Double): String = celsius.roundToInt().toString() + "°"

    /**
     * «اقتراب وقت صلاة المغرب بعد 7 دقائق», and «دخل وقت صلاة المغرب» once it is in.
     *
     * Numbers are Latin everywhere in the app, so the count is a digit; only the counted noun
     * changes with it.
     */
    fun adhan(event: AdhanEvent, now: LocalDateTime): AdhanCardText {
        val left = Duration.between(now, event.at)
        val seconds = left.seconds
        val minutes = if (seconds <= 0L) 0 else ((seconds + 59L) / 60L).toInt()
        val lead = AdhanSchedule.LEAD.seconds.toDouble()
        val progress = if (lead <= 0.0) 0f else ((lead - seconds) / lead).coerceIn(0.0, 1.0).toFloat()
        val named = event.prayer.trim()
        val sentence = when {
            named.isEmpty() -> ""
            minutes <= 0 -> "دخل وقت صلاة " + named
            else -> "اقتراب وقت صلاة " + named + " بعد " + minutesPhrase(minutes)
        }
        return AdhanCardText(
            sentence = sentence,
            clock = clock(event.at),
            progress = progress,
            art = if (named.isEmpty()) PrayerArt.NONE else PrayerArt.MOSQUE
        )
    }

    /**
     * The card says «وقت أذكار المساء» once, and draws the hour: a lantern for the evening, a sun
     * for the morning. An unknown window draws nothing.
     */
    fun adhkar(reminder: AdhkarReminder): AdhkarCardText = AdhkarCardText(
        title = reminder.window.line,
        art = when (reminder.window) {
            AdhkarWindow.MORNING -> AdhkarArt.SUN
            AdhkarWindow.EVENING -> AdhkarArt.LANTERN
        }
    )

    /**
     * The weather card, in one sentence: «طقس اليوم، الكبرى 18°، الصغرى 9°».
     *
     * Only the day's two numbers the feed publishes, each from its own key. No current
     * temperature, no third number, nothing computed here. A missing number is dropped and the
     * other stays; if both are missing there is no card at all.
     */
    fun weather(
        maxC: Double?,
        minC: Double?,
        weatherCode: Int?,
        isDay: Boolean
    ): WeatherCardText? {
        if (maxC == null && minC == null) return null
        val parts = ArrayList<String>(2)
        if (maxC != null) parts.add("الكبرى " + temperature(maxC))
        if (minC != null) parts.add("الصغرى " + temperature(minC))
        return WeatherCardText(
            sentence = "طقس اليوم، " + parts.joinToString("، "),
            sky = skyFor(weatherCode, isDay)
        )
    }

    /**
     * The sky from Open-Meteo's WMO weather code, in the card's own vocabulary.
     *
     * A code this card does not know is UNKNOWN, and UNKNOWN draws nothing: a wrong sky is a lie
     * about the weather in the same way a wrong number would be.
     */
    fun skyFor(weatherCode: Int?, isDay: Boolean): Sky = when (weatherCode) {
        null -> Sky.UNKNOWN
        0 -> if (isDay) Sky.CLEAR_DAY else Sky.CLEAR_NIGHT
        1, 2 -> if (isDay) Sky.PARTLY_DAY else Sky.PARTLY_NIGHT
        3 -> Sky.CLOUDY
        45, 48 -> Sky.FOG
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> Sky.RAIN
        71, 73, 75, 77, 85, 86 -> Sky.SNOW
        95, 96, 99 -> Sky.THUNDER
        else -> Sky.UNKNOWN
    }

    /**
     * The reminder card shows one whole dhikr, never a piece of one.
     *
     * The chapter's items are whole units of text, so the card takes the first one short enough
     * to fit three lines and shows it entire. If nothing fits, it shows no text at all rather
     * than cutting a meaning in half: an empty quotation is a wrong quotation.
     */
}
