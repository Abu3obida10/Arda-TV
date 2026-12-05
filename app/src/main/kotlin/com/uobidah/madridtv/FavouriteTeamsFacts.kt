package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.screensettings.pages.Fixture
import com.uobidah.madridtv.screensettings.pages.FixtureState
import com.uobidah.madridtv.screensettings.pages.Scorer
import com.uobidah.madridtv.screensettings.pages.TeamPage
import com.uobidah.madridtv.screensettings.pages.TeamRef

/**
 * The favourites page's rows: each followed club with its last, current and next match. Runs off the main thread.
 *
 * The clubs are the ones the one store holds, so a star pressed on the all-matches screen shows up here. The matches
 * are the published cards, matched by the club's own slug. A club with no match in the window keeps null for that slot
 * and the page draws its own absent note; nothing is filled in from a guess.
 */
class FavouriteTeamsFacts(val teams: List<TeamPage>, val cards: Map<String, MatchCard>) {
    companion object {
        fun read(repo: FeedRepository, favourites: Set<String>, now: Long = System.currentTimeMillis()): FavouriteTeamsFacts {
            val feed = when (val r = repo.favorites()) {
                is DataResult.Ok -> r.value
                is DataResult.Failure -> r.fallback?.value
            }
            val names = feed?.teamNamesAr ?: emptyMap()
            val all = when (val r = repo.matchCards()) {
                is DataResult.Ok -> r.value
                is DataResult.Failure -> r.fallback?.value
            } ?: emptyList()
            // His own toggles decide the list; the published file only supplies the Arabic name for each slug.
            val slugs = if (favourites.isNotEmpty()) favourites.sorted() else feed?.teams ?: emptyList()
            val shown = LinkedHashMap<String, MatchCard>()
            val teams = slugs.map { slug ->
                val mine = all.filter { it.homeSlug == slug || it.awaySlug == slug }.sortedBy { it.kickoffUtcMs }
                val current = mine.firstOrNull { it.live?.status == LiveStatus.LIVE }
                val last = mine.lastOrNull { it.live?.status == LiveStatus.FINISHED }
                val next = mine.firstOrNull {
                    it.kickoffUtcMs > now && it.live?.status != LiveStatus.LIVE && it.live?.status != LiveStatus.FINISHED
                }
                listOfNotNull(last, current, next).forEach { shown[it.matchKey] = it }
                TeamPage(
                    TeamRef(slug, names[slug] ?: slug),
                    last?.let { fixture(it, slug, now) },
                    current?.let { fixture(it, slug, now) },
                    next?.let { fixture(it, slug, now) }
                )
            }
            return FavouriteTeamsFacts(teams, shown)
        }

        private fun fixture(c: MatchCard, slug: String, now: Long): Fixture {
            val atHome = c.homeSlug == slug
            val live = c.live
            // A card whose state the source did not publish is grouped by its kickoff time, and that is the only place a
            // time decides anything: the score, the minute and the scorers all stay exactly as published.
            val state = when {
                live?.status == LiveStatus.LIVE -> FixtureState.LIVE
                live?.status == LiveStatus.FINISHED -> FixtureState.FINISHED
                live?.status == LiveStatus.NOT_STARTED -> FixtureState.UPCOMING
                c.kickoffUtcMs <= now -> FixtureState.FINISHED
                else -> FixtureState.UPCOMING
            }
            return Fixture(
                id = c.matchKey,
                opponentId = (if (atHome) c.awaySlug else c.homeSlug) ?: "",
                opponentAr = (if (atHome) c.awayNameAr else c.homeNameAr) ?: "",
                competitionAr = c.competitionAr ?: "",
                kickoffEpochMs = c.kickoffUtcMs,
                isHome = atHome,
                state = state,
                homeGoals = live?.scoreHome,
                awayGoals = live?.scoreAway,
                liveMinute = live?.minute?.trim()?.toIntOrNull(),
                scorers = c.goals.map { Scorer(it.playerIdFilgoal ?: "", it.playerNameAr, it.minute, it.side == Side.HOME) },
                channelAr = c.pairs.firstOrNull()?.channel
            )
        }
    }
}
