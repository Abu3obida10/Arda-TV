package com.uobidah.madridtv.screenhome

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.contracts.WeatherForecast
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/** Turns one refresh into the HomeModel. Pure: no clock, no network, no Android. */
object HomeModelBuilder {
    private const val HOUR_MS = 3_600_000L
    /** The published data has no full-time stamp, so full time is two hours after kickoff. */
    private const val FULL_TIME_AFTER_KICKOFF_MS = 2 * HOUR_MS
    /** A finished match keeps its club's card for twelve hours after full time. */
    private const val RESULT_HOLD_MS = 12 * HOUR_MS
    /** A match that should have started this long ago and has no live row is not "next" any more. */
    private const val STALE_START_MS = 3 * HOUR_MS
    private const val TICKER_MAX_MATCHES = 12
    /** The dot the picture prints between a state and its number: «اليوم · ٥:٠٠ م». */
    private const val PILL_SEP = " · "

    /** A bound on the headlines in one strip: the three publishers can hand over a hundred rows in a pass. */
    /** The word he asked to be kept out of the band: a video tag is not a headline. */
private const val VIDEO_TAG = "\u0628\u0627\u0644\u0641\u064a\u062f\u064a\u0648"

private const val TICKER_MAX_HEADLINES = 24

    fun build(i: HomeInput): HomeModel {
        val days = i.matches.valueOrFallback()
        val oldData = i.matches.isOld()
        val cards = days?.value?.flatMap { it.cards }.orEmpty().distinctBy { it.matchKey }
        return HomeModel(
            status = StatusModel(dateBlock(i.nowMs, i.tzOffsetMinutes), hijri(i.prayer.valueOrFallback()?.value?.hijriDate), oldData, clockText(i.nowMs, i.tzOffsetMinutes), clock24(i.nowMs, i.tzOffsetMinutes)),
            cards = cards(cards, i),
            prayer = prayer(i),
            weather = weather(i.weather),
            forecast = forecast(i),
            verse = i.ayah?.let { VerseModel(it.textAr, it.referenceAr) },
            ticker = ticker(cards, i),
            radio = i.radio,
            dock = i.dock,
            placeName = i.placeName?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    // ---- result plumbing: a failure with a cached copy shows the copy, labelled old; nothing else is invented ----

    private fun <T> DataResult<T>.valueOrFallback(): DataResult.Ok<T>? = when (this) {
        is DataResult.Ok -> this
        is DataResult.Failure -> fallback
    }

    private fun <T> DataResult<T>.isOld(): Boolean = when (this) {
        is DataResult.Ok -> false
        is DataResult.Failure -> fallback != null
    }

    // ---- time ----

    private fun local(ms: Long, tz: Int) = Instant.ofEpochMilli(ms).atOffset(ZoneOffset.ofTotalSeconds(tz * 60))

    fun dateText(ms: Long, tz: Int): String {
        val t = local(ms, tz)
        // The block as his own approved bar draws it: the weekday, then the day, the month and the year, with the
        // Gregorian م after it, the way the hijri line carries its هـ. The digits are Arabic-Indic and are applied at
        // draw time on the bar's own digits path (HV.digits); the card's own date line is the short form, no year.
        return HomeText.WEEKDAYS[t.dayOfWeek.value - 1] + " " + t.dayOfMonth + " " + HomeText.MONTHS[t.monthValue - 1]
    }

    /** The bar's date block: the short date, its year, and the Gregorian م the picture prints after it. */
    fun dateBlock(ms: Long, tz: Int): String {
        val t = local(ms, tz)
        return dateText(ms, tz) + " " + t.year + " " + HomeText.GREGORIAN_SUFFIX
    }

    /**
     * The one 12-hour reading, written here instead of by a locale pattern: the device's Arabic locale prints the time
     * separator as a full stop, which is how three cards on his TV came to show "5.00" instead of "5:00". Digits are
     * Latin, the separator is one colon, and the hour and its marker come from the same reading of the same instant.
     */
    private fun h12(hour: Int): Int = if (hour % 12 == 0) 12 else hour % 12

    private fun two(v: Int): String = if (v < 10) "0" + v else v.toString()

    private fun hhmm(t: LocalTime): String = h12(t.hour).toString() + ":" + two(t.minute)

    private fun hhmmss(t: LocalDateTime): String = hhmm(t.toLocalTime()) + ":" + two(t.second)

    /** ص before noon, م after it, from the same reading the digits come from. The locale's own day-period text is not
     *  trusted for this: it is the one part of the reading that came out wrong while hour, minute and second agreed. */
    private fun period(t: java.time.LocalDateTime): String = if (t.hour < 12) HomeText.AM else HomeText.PM

    /** The bar's reading: 24-hour with a leading zero, seconds kept, no meridiem. The approved bar draws "09:45". */
    fun clock24(ms: Long, tz: Int): String {
        val t = local(ms, tz).toLocalDateTime()
        return two(t.hour) + ":" + two(t.minute) + ":" + two(t.second)
    }

    fun clockText(ms: Long, tz: Int): String {
        // One conversion, one reading: local() gives the instant in his zone, and the clock reads that same value.
        val t = local(ms, tz).toLocalDateTime()
        return hhmmss(t) + " " + period(t)
    }

    /** A scheduled time on the minute: a kickoff or a prayer, never a ticking second. */
    private fun clockMinute(ms: Long, tz: Int): String {
        val t = local(ms, tz).toLocalDateTime()
        return hhmm(t.toLocalTime()) + " " + period(t)
    }

    /** The same formatter applied to a wall-clock minute of the day, so a prayer cell and the header clock agree. */
    private fun clockTextOf(minutesOfDay: Int): String {
        val t = LocalTime.of(minutesOfDay / 60 % 24, minutesOfDay % 60)
        // A prayer time carries a leading zero on the hour, as the approved card prints it: ٠٥:١٤, ٠٣:٤٢. A kickoff
        // time does not: the card draws 5:00. Both come from the same 12-hour reading, they are just set differently.
        val hour = if (h12(t.hour) < 10) "0" + h12(t.hour) else h12(t.hour).toString()
        return hour + ":" + two(t.minute) + " " + if (t.hour < 12) HomeText.AM else HomeText.PM
    }

    private fun localDate(ms: Long, tz: Int): LocalDate = local(ms, tz).toLocalDate()

    private fun dayWord(kickoff: Long, now: Long, tz: Int): String {
        val d = localDate(kickoff, tz)
        val today = localDate(now, tz)
        return when (d) {
            today -> HomeText.TODAY
            today.plusDays(1) -> HomeText.TOMORROW
            else -> HomeText.WEEKDAYS[d.dayOfWeek.value - 1]
        }
    }

    /** "22-06-1448" to "22 جمادى الآخرة 1448 هـ". Null when it does not parse: absent, not guessed. */
    private fun hijri(s: String?): String? {
        val p = s?.split("-") ?: return null
        if (p.size != 3) return null
        val day = p[0].toIntOrNull() ?: return null
        val month = p[1].toIntOrNull()?.takeIf { it in 1..12 } ?: return null
        val year = p[2].toIntOrNull() ?: return null
        return toLatinDigits("$day ${HomeText.HIJRI_MONTHS[month - 1]} $year") + " " + HomeText.HIJRI_SUFFIX
    }

    fun toLatinDigits(s: String): String = buildString {
        for (c in s) append(
            when (c) {
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                else -> c
            }
        )
    }

    // ---- cards ----

    /**
     * The corner pill, built from the state so the number under the dot is always the one that state owns: live carries
     * the minute, today and tomorrow carry the kickoff time, finished carries no number at all. Never a loose string.
     */
    fun pillFor(state: CardState, minute: String?, stale: Boolean, kickoff: String?, day: String?): String? = when (state) {
        CardState.LIVE -> {
            val m = minute?.trim().orEmpty()
            when {
                stale -> HomeText.LIVE_BEHIND
                m.isEmpty() -> HomeText.LIVE
                m.contains("استراحة") || m.contains("انتهاء الشوط") || m.contains("نهاية الشوط") -> HomeText.HALF_TIME
                // No separator in the live pill: his launcher draws the minute, then مباشر, then the red dot, with
                // nothing between the word and the number.
                else -> listOfNotNull(HomeText.LIVE, printedMinute(m)).joinToString(" ")
            }
        }
        CardState.FINISHED -> HomeText.ENDED
        // The word takes the time's place: a delayed match owns no number, so there is nothing to join with the dot.
        CardState.DELAYED -> HomeText.DELAYED
        CardState.UPCOMING -> day?.let { statePill(it, kickoff) }
        CardState.NONE -> null
    }

    /** The state word and its number, joined by the dot the picture prints between them. No number, no dot. */
    fun statePill(word: String, number: String?): String =
        if (number.isNullOrEmpty()) word else word + PILL_SEP + number

    /** The minute as the pill prints it, in the bar's digits with its apostrophe; null when the feed printed no number. */
    private fun printedMinute(m: String): String? {
        val num = m.filter { it in '0'..'9' || it in '\u0660'..'\u0669' || it == '+' }
        return if (num.isEmpty()) null else toLatinDigits(num) + "'"
    }

    private fun isLive(c: MatchCard) = c.live?.status == LiveStatus.LIVE
    private fun isFinished(c: MatchCard) = c.live?.status == LiveStatus.FINISHED

    /**
     * The card's state from the row. Live and finished own their words. A row a source calls postponed or delayed is
     * its own state rather than a match waiting for its kickoff: the enum folds both words into UNKNOWN, so without
     * this the card printed a kickoff time that was never going to arrive. Everything else is upcoming.
     */
    fun cardStateOf(live: Boolean, fin: Boolean, statusRaw: String?): CardState = when {
        live -> CardState.LIVE
        fin -> CardState.FINISHED
        statusRaw != null && (statusRaw.equals("postponed", true) || statusRaw.equals("delayed", true)) -> CardState.DELAYED
        else -> CardState.UPCOMING
    }

    private fun holdsResult(c: MatchCard, now: Long) = now - (c.kickoffUtcMs + FULL_TIME_AFTER_KICKOFF_MS) < RESULT_HOLD_MS

    /** The live row's state word: the minute when printed, the half-time word at the break, never a period name. */
    fun liveWord(minute: String?, stale: Boolean): String {
        val m = minute?.trim().orEmpty()
        if (stale) return HomeText.LIVE_BEHIND
        if (m.isEmpty()) return HomeText.LIVE
        if (m.contains("استراحة") || m.contains("انتهاء الشوط") || m.contains("نهاية الشوط")) return HomeText.HALF_TIME
        // The word travels with the minute: a bare "51" on a card reads as a minute, a count or a shirt number.
        if (m.any { it in '0'..'9' || it in '\u0660'..'\u0669' }) return HomeText.LIVE + " " + toLatinDigits(m) + "'"
        return HomeText.LIVE
    }

    private fun cards(all: List<MatchCard>, i: HomeInput): List<CardModel> = i.favourites.map { fav ->
        // The club's match is found by slug, by its published Arabic name, or by the match key the favourites file
        // publishes - the same key match_channels uses. Slug alone was too narrow: when it did not match, the card fell
        // through to the favourites file, which carries no channel, and every card printed "لسه" under القناة while the
        // channel was published all along.
        val name = foldArabic(fav.name)
        val keys = i.favouriteFixtures
            .filter { foldArabic(it.home) == name || foldArabic(it.away) == name }
            .map { it.matchKey }.toSet()
        // The club's match is found by slug first, then by the published match key. The Arabic name alone is trusted only
        // when it names exactly one match: الأهلي is both the Egyptian club and the Saudi one, and a name-only join put a
        // finished Saudi match on his Egyptian card.
        val bySlug = all.filter { it.homeSlug == fav.slug || it.awaySlug == fav.slug }
        val byKey = all.filter { it.matchKey in keys }
        val byName = all.filter { foldArabic(it.homeNameAr ?: "") == name || foldArabic(it.awayNameAr ?: "") == name }
        val mine = when {
            bySlug.isNotEmpty() -> bySlug
            byKey.isNotEmpty() -> byKey
            byName.size == 1 -> byName
            else -> emptyList()
        }
        val live = mine.firstOrNull { isLive(it) }
        val finished = mine.filter { isFinished(it) }.maxByOrNull { it.kickoffUtcMs }
        val upcoming = mine.filter { !isLive(it) && !isFinished(it) && it.kickoffUtcMs >= i.nowMs - STALE_START_MS }.minByOrNull { it.kickoffUtcMs }
        val shown = live ?: finished?.takeIf { holdsResult(it, i.nowMs) } ?: upcoming ?: finished
        when {
            shown != null -> matchCard(shown, fav, i)
            else -> fromFixture(fav, i) ?: noneCard(fav)
        }
    }

    /**
     * A card built from the favourites file alone, joined on the club's own name because that file carries no slugs.
     * The fixture is real, so the teams and the kickoff show; anything the file does not publish stays null and the
     * card leaves it blank rather than printing a placeholder into every slot.
     */
    private fun fromFixture(fav: Favourite, i: HomeInput): CardModel? {
        // Compared folded, not by exact string: a hamza, an alef maqsura or a ta marbuta in either file must not lose a
        // real fixture and leave the card empty.
        val key = foldArabic(fav.name)
        val rows = i.favouriteFixtures.filter { foldArabic(it.home) == key || foldArabic(it.away) == key }
        val row = rows.filter { (it.kickoffUtcMs ?: 0L) >= i.nowMs - STALE_START_MS }.minByOrNull { it.kickoffUtcMs ?: Long.MAX_VALUE }
            ?: rows.maxByOrNull { it.kickoffUtcMs ?: 0L }
            ?: return null
        val isHome = foldArabic(row.home) == key
        val kick = row.kickoffUtcMs
        return CardModel(
            matchKey = row.matchKey, clubName = fav.name, clubSlug = fav.slug, clubFotmobId = null,
            oppName = if (isHome) row.away else row.home, oppSlug = null, oppFotmobId = null,
            competition = row.competition, round = null,
            state = CardState.UPCOMING,
            pill = kick?.let {
                pillFor(CardState.UPCOMING, null, false, clockMinute(it, i.tzOffsetMinutes), dayWord(it, i.nowMs, i.tzOffsetMinutes))
            },
            clubScore = null, oppScore = null,
            kickoffText = kick?.let { clockMinute(it, i.tzOffsetMinutes) },
            dateText = kick?.let { dateText(it, i.tzOffsetMinutes) },
            channel = null, commentator = null, sourceMark = null, venue = null,
            clubScorers = emptyList(), oppScorers = emptyList()
        )
    }

    /**
     * Arabic folded to a comparison form: alef with hamza, alef with madda and alef wasla all read as alef, alef
     * maqsura as yeh, ta marbuta as heh; diacritics, tatweel and spaces are dropped.
     */
    fun foldArabic(s: String): String = buildString {
        for (ch in s) {
            val c = when (ch) {
                '\u0623', '\u0625', '\u0622', '\u0671' -> '\u0627'
                '\u0649' -> '\u064A'
                '\u0629' -> '\u0647'
                '\u0640' -> ' '
                in '\u064B'..'\u065F', '\u0670' -> ' '
                else -> ch
            }
            if (c != ' ') append(c)
        }
    }

    private fun noneCard(fav: Favourite) = CardModel(
        matchKey = null, clubName = fav.name, clubSlug = fav.slug, clubFotmobId = null,
        oppName = null, oppSlug = null, oppFotmobId = null, competition = null, round = null,
        state = CardState.NONE, pill = null, clubScore = null, oppScore = null, kickoffText = null, dateText = null,
        channel = null, commentator = null, sourceMark = null, venue = null, clubScorers = emptyList(), oppScorers = emptyList()
    )

    /** One script for the channel field: the beIN family is written in Arabic, "beIN SPORTS 2 HD" becomes "بي إن سبورت 2". Other names stay as given. */
    internal fun channelName(raw: String): String {
        val m = Regex("^\\s*be\\s*in\\s*sports?\\s*(\\d+)?(\\s*hd)?\\s*$", RegexOption.IGNORE_CASE).find(raw) ?: return raw
        val n = m.groupValues[1]
        return if (n.isEmpty()) "بي إن سبورت" else "بي إن سبورت $n"
    }

    private fun clean(s: String?): String? = s?.trim()?.takeIf { it.isNotEmpty() }

    private fun matchCard(c: MatchCard, fav: Favourite, i: HomeInput): CardModel {
        // Which side the club is on. The slug decides when either side carries it. A card the join found by the published
        // Arabic name or by the match key has a slug that is not the match's own, and comparing it to the home slug alone
        // called every such club the away side: the club and the opponent came out swapped, scores included. Then the
        // club's name decides, against the match's own names and against the favourites file's row for the same key.
        val favName = foldArabic(fav.name)
        val isHome = when {
            c.homeSlug == fav.slug -> true
            c.awaySlug == fav.slug -> false
            foldArabic(c.homeNameAr ?: c.live?.homeAr ?: "") == favName -> true
            foldArabic(c.awayNameAr ?: c.live?.awayAr ?: "") == favName -> false
            else -> i.favouriteFixtures.any { it.matchKey == c.matchKey && foldArabic(it.home) == favName }
        }
        val l = c.live
        val live = isLive(c)
        val fin = isFinished(c)
        val own = if (isHome) l?.scoreHome else l?.scoreAway
        val other = if (isHome) l?.scoreAway else l?.scoreHome
        val hasScore = (live || fin) && own != null && other != null
        val pair = c.pairs.firstOrNull()
        val channel = (clean(pair?.channel) ?: clean(l?.channelAr))?.let(::channelName)
        val commentator = clean(pair?.commentator) ?: clean(l?.commentatorAr)
        val clubName = clean(if (isHome) c.homeNameAr ?: l?.homeAr else c.awayNameAr ?: l?.awayAr) ?: fav.name
        val oppName = clean(if (isHome) c.awayNameAr ?: l?.awayAr else c.homeNameAr ?: l?.homeAr)
        val state = cardStateOf(live, fin, l?.statusRaw)
        return CardModel(
            matchKey = c.matchKey,
            clubName = clubName,
            clubSlug = fav.slug,
            clubFotmobId = if (isHome) c.homeFotmobId else c.awayFotmobId,
            clubYsId = if (isHome) c.homeYsId else c.awayYsId,
            oppYsId = if (isHome) c.awayYsId else c.homeYsId,
            clubCrestUrl = if (isHome) c.homeCrest else c.awayCrest,
            oppCrestUrl = if (isHome) c.awayCrest else c.homeCrest,
            oppName = oppName,
            oppSlug = if (isHome) c.awaySlug else c.homeSlug,
            oppFotmobId = if (isHome) c.awayFotmobId else c.homeFotmobId,
            // The Latin line under the Arabic comes from the host's own map, keyed by slug. No entry, no line: the card
            // never transliterates a name itself.
            clubLatin = i.teamLatin[fav.slug],
            oppLatin = (if (isHome) c.awaySlug else c.homeSlug)?.let { i.teamLatin[it] },
            competition = clean(c.competitionAr),
            round = clean(c.roundAr),
            referee = clean(c.live?.refereeAr),
            state = state,
            pill = pillFor(
                state, l?.minute, l?.minuteStale == true,
                if (state == CardState.UPCOMING) clockMinute(c.kickoffUtcMs, i.tzOffsetMinutes) else null,
                dayWord(c.kickoffUtcMs, i.nowMs, i.tzOffsetMinutes)
            ),
            clubScore = if (hasScore) own else null,
            oppScore = if (hasScore) other else null,
            // No clock on a delayed card: the time it would print is the one that is not happening.
            kickoffText = if (state == CardState.UPCOMING) clockMinute(c.kickoffUtcMs, i.tzOffsetMinutes) else null,
            dateText = dateText(c.kickoffUtcMs, i.tzOffsetMinutes),
            channel = channel,
            commentator = commentator,
            sourceMark = when (c.sourceStatus) {
                "single-source" -> SourceMark.SINGLE
                "conflict" -> SourceMark.CONFLICT
                else -> null
            },
            venue = clean(l?.stadiumAr),
            clubScorers = scorers(c.goals, if (isHome) Side.HOME else Side.AWAY),
            oppScorers = scorers(c.goals, if (isHome) Side.AWAY else Side.HOME)
        )
    }

    /**
     * One side's scorers from the published goal rows. A goal whose side is unknown is never placed on a side (a wrong
     * side is worse than a missing name). A row the feed repeated shows once: (name, minute) identifies a goal.
     */
    private fun scorers(goals: List<Goal>, side: Side): List<ScorerModel> = goals
        .filter { it.side == side }
        .distinctBy { it.playerNameAr to it.minute }
        .sortedBy { it.minute }
        .map { g ->
            val minute = g.added?.takeIf { it > 0 }?.let { "${g.minute}+$it" } ?: "${g.minute}"
            ScorerModel(g.playerNameAr, minute, cancelled = g.state == GoalState.CANCELLED, unconfirmed = g.state == GoalState.UNCONFIRMED)
        }

    // ---- prayer ----

    private fun minutesOf(hhmm: String): Int? {
        val p = hhmm.split(":")
        val h = p.getOrNull(0)?.toIntOrNull() ?: return null
        val m = p.getOrNull(1)?.toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun prayer(i: HomeInput): PrayerModel {
        val ok = i.prayer.valueOrFallback() ?: return PrayerModel.Absent
        val stale = i.prayer.isOld()
        val p: PrayerTimes = ok.value
        val rows = listOf("fajr" to p.fajr, "dhuhr" to p.dhuhr, "asr" to p.asr, "maghrib" to p.maghrib, "isha" to p.isha)
            .mapNotNull { (id, v) -> minutesOf(v)?.let { Triple(id, v, it * 60) } }
        if (rows.size != 5) return PrayerModel.Absent
        val t = local(i.nowMs, i.tzOffsetMinutes)
        val nowSec = t.hour * 3600 + t.minute * 60 + t.second
        val next = rows.firstOrNull { it.third > nowSec }
        // Exactly one chip is lit at every hour. After Isha nothing of today is still to come, so the lit chip is
        // tomorrow's Fajr: it carries the prayer's own time and the countdown above it runs to its next occurrence.
        // A dark rail under the name الفجر read as a screen that had lost track of the day.
        val lit = next?.first ?: "fajr"
        val cells = rows.map { (id, _, sec) ->
            PrayerCell(id, HomeText.PRAYER_NAMES.getValue(id), clockTextOf(sec / 60), id == lit)
        }
        val lastPassed = rows.filter { it.third <= nowSec }.maxOfOrNull { it.third }
        if (next == null) {
            // After Isha the wait belongs to tomorrow's Fajr when tomorrow's times were read. It is still named, and
            // no countdown is invented when they were not.
            val fajrTomorrow = i.prayerNextDay?.fajr?.let { minutesOf(it) }?.times(60)
                ?: return PrayerModel.Ready(cells, HomeText.PRAYER_NAMES.getValue("fajr"), null, null, stale)
            val left = DAY_SEC - nowSec + fajrTomorrow
            val span = DAY_SEC + fajrTomorrow - (lastPassed ?: rows.last().third)
            return PrayerModel.Ready(cells, HomeText.PRAYER_NAMES.getValue("fajr"), hms(left), frac(left, span), stale)
        }
        val left = next.third - nowSec
        // before Fajr the previous prayer is yesterday's Isha, today's Isha time minus a day
        val prev = lastPassed ?: (rows.last().third - DAY_SEC)
        return PrayerModel.Ready(cells, HomeText.PRAYER_NAMES.getValue(next.first), hms(left), frac(left, next.third - prev), stale)
    }

    private const val DAY_SEC = 24 * 3600
    private fun hms(sec: Int) = "%02d:%02d:%02d".format(sec / 3600, (sec / 60) % 60, sec % 60)
    private fun frac(left: Int, span: Int): Float = if (span <= 0) 0f else (left.toFloat() / span).coerceIn(0f, 1f)

    // ---- weather ----

    fun iconFor(code: Int?): WeatherIcon? = when (code) {
        0, 1 -> WeatherIcon.SUN
        2 -> WeatherIcon.PARTLY
        3 -> WeatherIcon.CLOUD
        45, 48 -> WeatherIcon.FOG
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> WeatherIcon.RAIN
        71, 73, 75, 77, 85, 86 -> WeatherIcon.SNOW
        95, 96, 99 -> WeatherIcon.STORM
        else -> null
    }

    private fun deg(v: Double) = Math.round(v).toInt().toString() + HomeText.DEGREE

    private fun weather(r: DataResult<WeatherForecast>): WeatherModel {
        val ok = r.valueOrFallback() ?: return WeatherModel.Absent
        val now = ok.value.now
        val temp = now.tempC ?: return WeatherModel.Absent
        return WeatherModel.Ready(deg(temp), HomeText.weatherWord(now.code), iconFor(now.code), r.isOld())
    }

    private fun forecast(i: HomeInput): List<ForecastDay> {
        val w = i.weather.valueOrFallback()?.value ?: return emptyList()
        val today = localDate(i.nowMs, i.tzOffsetMinutes)
        return w.days.filter { runCatching { LocalDate.parse(it.date) }.getOrNull()?.let { d -> !d.isBefore(today) } == true }
            .take(3).map { d ->
                val date = LocalDate.parse(d.date)
                val label = when (date) {
                    today -> HomeText.TODAY
                    today.plusDays(1) -> HomeText.TOMORROW
                    else -> HomeText.WEEKDAYS[date.dayOfWeek.value - 1]
                }
                ForecastDay(label, iconFor(d.code), deg(d.maxC), deg(d.minC), d.rainPct?.takeIf { it > 0 }?.let(HomeText::rain), HomeText.weatherWord(d.code))
            }
    }

    // ---- ticker: matches lead, headlines follow and wait while any match is live ----

    private fun ticker(all: List<MatchCard>, i: HomeInput): List<TickerEntry> {
        val readable = all.filter { clean(it.homeNameAr ?: it.live?.homeAr) != null && clean(it.awayNameAr ?: it.live?.awayAr) != null }
        val live = readable.filter { isLive(it) }.sortedBy { it.kickoffUtcMs }
        val done = readable.filter { isFinished(it) }.sortedByDescending { it.kickoffUtcMs }
        val next = readable.filter { !isLive(it) && !isFinished(it) && it.kickoffUtcMs >= i.nowMs - STALE_START_MS }.sortedBy { it.kickoffUtcMs }
        val matches = (live + done + next.take(2)).take(TICKER_MAX_MATCHES).map { c ->
            val l = c.live
            val started = isLive(c) || isFinished(c)
            // The card puts the club on the right; where a card exists the ticker does the same, so one screen cannot
            // show the same match twice with the teams swapped. With no card, home first as before.
            val clubIsAway = i.favourites.any { it.slug == c.awaySlug } && i.favourites.none { it.slug == c.homeSlug }
            TickerEntry.Match(
                league = clean(c.competitionAr),
                home = clean(if (clubIsAway) c.awayNameAr ?: l?.awayAr else c.homeNameAr ?: l?.homeAr).orEmpty(),
                away = clean(if (clubIsAway) c.homeNameAr ?: l?.homeAr else c.awayNameAr ?: l?.awayAr).orEmpty(),
                homeScore = if (started) (if (clubIsAway) l?.scoreAway else l?.scoreHome) else null,
                awayScore = if (started) (if (clubIsAway) l?.scoreHome else l?.scoreAway) else null,
                status = when {
                    isFinished(c) -> HomeText.FULL_TIME
                    isLive(c) -> liveWord(l?.minute, l?.minuteStale == true)
                    else -> clockMinute(c.kickoffUtcMs, i.tzOffsetMinutes)
                },
                live = isLive(c),
                finished = isFinished(c)
            )
        }
        // The strip is the news strip, so the publishers' headlines always run: they used to be dropped whenever any
        // match was live, which is how his TV came to show nothing but league, club, score across the whole width.
        // The band draws a headline, never a credit: it takes the title, and an item whose title is missing falls back to
        // the raw line only so the strip is not emptied on a producer that has not been converted yet. Anything carrying
        // the video tag is not a headline he asked for, and is dropped here rather than shortened.
        val news = i.newsBand.rows.ifEmpty { i.headlines }
            .mapNotNull { h -> (h.title?.trim()?.takeIf { it.isNotEmpty() } ?: h.text.trim().takeIf { it.isNotEmpty() })?.let { line -> h to line } }
            .filter { (_, line) -> !line.contains(VIDEO_TAG) }
            .take(TICKER_MAX_HEADLINES)
            .map { (h, line) -> TickerEntry.Headline(line, h.source) }
        // News leads, and match rows are a minority: at most one match row for every three headlines, so whatever moment
        // he looks at the band he is reading news rather than a scoreboard. His words, twice: "عايزها أخبار شاملة كل حاجة".
        val band = ArrayList<TickerEntry>(matches.size + news.size)
        var mi = 0
        var ni = 0
        while (ni < news.size || mi < matches.size) {
            var taken = 0
            while (taken < 3 && ni < news.size) { band.add(news[ni]); ni++; taken++ }
            if (mi < matches.size) { band.add(matches[mi]); mi++ }
        }
        return band
    }
}
