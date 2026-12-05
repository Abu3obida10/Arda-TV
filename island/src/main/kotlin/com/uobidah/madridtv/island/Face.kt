package com.uobidah.madridtv.island

/** A colour by role. The view maps a role to a theme slot, so no hex lives here and a theme change reaches the island. */
enum class Role { PRIMARY, SECONDARY, MUTED, GOLD, LIVE }

/** What a strip face is made of, right to left in reading order. */
sealed interface Piece {
    /** [icon] is a design-kit icon id (Icons.Icon.id). */
    data class Icon(val icon: String, val role: Role) : Piece

    /**
     * The source app's own icon, drawn in the island's leading circle. [pkg] is null when the host cannot say which app
     * is playing; the circle then draws the fallback glyph, so it is never an empty ring.
     */
    data class AppIcon(val pkg: String?) : Piece
    data class Dot(val role: Role) : Piece
    /**
     * The score as two numbers laid out in the row's own order, so each number sits next to its club in an RTL row and
     * no bidi rule decides it. [home] is the club on the right.
     */
    data class Score(val home: Int, val away: Int, val role: Role) : Piece

    /** [ltr] is for numbers and times, which keep their left-to-right order inside the Arabic line. */
    data class Text(val text: String, val role: Role, val bold: Boolean = false, val ltr: Boolean = false) : Piece
}

/**
 * The expanded card the audio pill opens into on focus, as data so a test can read it without a view. It carries only
 * what the snapshot has: no subtitle and no total means those lines are absent, not empty boxes, and the bar is then a
 * track with nothing filled.
 */
data class AudioCard(
    val sourcePackage: String?,
    val title: String,
    val subtitle: String?,
    /** Elapsed and total in one LTR run, total written first so the elapsed lands on the right in an RTL card. */
    val times: String?,
    /** How far through, 0..1. Zero when the source has published no total, never a guessed one. */
    val progress: Float,
    val playing: Boolean,
    /** A live stream: no clock and no track, because it has no position to show and nothing to fill towards. */
    val live: Boolean = false
)

/**
 * The faces of the strip as ladders: the richest face first, then leaner ones. The view takes the first rung that fits
 * the room the host gives and never wraps or cuts. A leaner rung drops optional words and uses the first word of a
 * club's own published name; it never invents a short form.
 */
object Face {
    private fun first(name: String): String = name.trim().split(Regex("\\s+")).first()
    private fun score(h: Int?, a: Int?, role: Role = Role.GOLD): Piece.Score? = if (h != null && a != null) Piece.Score(h, a, role) else null

    fun ladder(s: IslandState, focused: Boolean): List<List<Piece>> = when (s) {
        is IslandState.Goal -> goal(s)
        is IslandState.Moment -> moment(s)
        is IslandState.LiveScore -> live(s, focused)
        is IslandState.Audio -> audio(s, focused)
        is IslandState.PrayerNow -> listOf(
            listOf(Piece.Icon("prayer", Role.GOLD), Piece.Text("حان الآن موعد صلاة ${s.prayerName}", Role.PRIMARY, true), Piece.Text(s.timeText, Role.GOLD, true, ltr = true)),
            listOf(Piece.Icon("prayer", Role.GOLD), Piece.Text("صلاة ${s.prayerName}", Role.PRIMARY, true), Piece.Text(s.timeText, Role.GOLD, true, ltr = true))
        )
        is IslandState.PrayerSoon -> {
            val clock = clock(s.remainingMs)
            listOf(
                listOf(Piece.Icon("prayer", Role.GOLD), Piece.Text("باقي على صلاة ${s.prayerName}", Role.PRIMARY, true), Piece.Text(clock, Role.GOLD, true, ltr = true)),
                listOf(Piece.Icon("prayer", Role.GOLD), Piece.Text("صلاة ${s.prayerName}", Role.PRIMARY, true), Piece.Text(clock, Role.GOLD, true, ltr = true))
            )
        }
    }

    fun clock(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        return "%02d:%02d".format(total / 60, total % 60)
    }

    /**
     * The expanded card's content, by the same rule as a face: a field the snapshot did not give stays absent. The
     * progress is the snapshot's own elapsed over its own total, so the bar can never show more than it was told.
     */
    fun card(s: IslandState.Audio): AudioCard {
        val elapsed = clock(s.elapsedMs)
        val total = s.totalMs?.takeIf { it > 0 }
        return AudioCard(
            sourcePackage = s.sourcePackage,
            title = s.title,
            subtitle = s.subtitle?.takeIf { it.isNotBlank() },
            // A live stream has no position: no clock, not a zero one. The subtitle already says it is live.
            times = if (s.live) null else if (total != null) "${clock(total)} / $elapsed" else elapsed,
            progress = if (!s.live && total != null) (s.elapsedMs.toFloat() / total).coerceIn(0f, 1f) else 0f,
            playing = s.playing,
            live = s.live
        )
    }

    private fun goal(s: IslandState.Goal): List<List<Piece>> {
        val sc = score(s.scoreHome, s.scoreAway)!!
        fun row(team: String, scorer: Boolean, minute: Boolean): List<Piece> = buildList {
            add(Piece.Icon("football", Role.GOLD))
            add(Piece.Text(team, Role.PRIMARY, true))
            add(sc)
            if (minute) s.minute?.let { add(Piece.Text(it, Role.GOLD, false, ltr = true)) }
            if (scorer) s.scorer?.let { add(Piece.Text(it, Role.SECONDARY)) }
        }
        return listOf(row(s.scoringTeamName, true, true), row(s.scoringTeamName, false, true), row(first(s.scoringTeamName), false, false))
    }

    private fun moment(s: IslandState.Moment): List<List<Piece>> {
        val title = if (s.kind == IslandState.Moment.Kind.KICKOFF) "انطلقت المباراة" else "نهاية المباراة"
        val sc = score(s.scoreHome, s.scoreAway)
        fun row(h: String, a: String, withTitle: Boolean): List<Piece> = buildList {
            add(Piece.Icon("football", Role.GOLD))
            if (withTitle) add(Piece.Text(title, Role.GOLD, true))
            add(Piece.Text(h, Role.PRIMARY, true)); sc?.let { add(it) }; add(Piece.Text(a, Role.PRIMARY, true))
        }
        return listOf(row(s.homeName, s.awayName, true), row(s.homeName, s.awayName, false), row(first(s.homeName), first(s.awayName), false))
    }

    private fun live(s: IslandState.LiveScore, focused: Boolean): List<List<Piece>> {
        val mark: Piece = if (s.offline) Piece.Icon("wifi-off", Role.GOLD) else Piece.Dot(Role.LIVE)
        val sc = score(s.scoreHome, s.scoreAway)!!
        fun row(h: String, a: String, minute: Boolean, extra: Boolean): List<Piece> = buildList {
            add(mark)
            add(Piece.Text(h, Role.PRIMARY, true)); add(sc); add(Piece.Text(a, Role.PRIMARY, true))
            if (minute) s.minute?.let { add(Piece.Text(it, Role.GOLD, false, ltr = true)) }
            if (extra && focused) {
                if (s.offline) s.lastReadText?.let { add(Piece.Text("آخر تحديث $it", Role.MUTED)) }
                else s.competition?.let { add(Piece.Text(it, Role.MUTED)) }
            }
        }
        return listOf(
            row(s.homeName, s.awayName, true, true),
            row(s.homeName, s.awayName, true, false),
            row(first(s.homeName), first(s.awayName), true, false),
            row(first(s.homeName), first(s.awayName), false, false)
        )
    }

    private fun audio(s: IslandState.Audio, focused: Boolean): List<List<Piece>> {
        fun mmss(ms: Long) = clock(ms)
        // The circle carries the app that is playing when the host names it, and the play state glyph when it cannot.
        val icon: Piece = if (s.sourcePackage != null) Piece.AppIcon(s.sourcePackage) else Piece.Icon(if (s.playing) "volume" else "pause", Role.GOLD)
        val times = if (focused) listOfNotNull(
            // one LTR text, total written first so the elapsed lands on the right and leads in RTL reading,
            // the same order as the player bars
            Piece.Text(if (s.totalMs != null) "${mmss(s.totalMs)} / ${mmss(s.elapsedMs)}" else mmss(s.elapsedMs), Role.GOLD, false, ltr = true)
        ) else emptyList()
        // At rest the island is the small capsule his render shows: the app's circle and nothing else. The title and the
        // clock belong to the card a press opens, not to a strip that must stay out of the top bar's way - at his window
        // a radio title turned it into a bar half the screen wide.
        if (!focused) return listOf(listOf(icon))
        return listOf(
            listOf(icon, Piece.Text(s.title, Role.PRIMARY, true)) + (s.subtitle?.let { listOf(Piece.Text(it, Role.SECONDARY)) } ?: emptyList()) + times,
            listOf(icon, Piece.Text(s.title, Role.PRIMARY, true)) + times,
            listOf(icon, Piece.Text(s.title, Role.PRIMARY, true))
        )
    }
}
