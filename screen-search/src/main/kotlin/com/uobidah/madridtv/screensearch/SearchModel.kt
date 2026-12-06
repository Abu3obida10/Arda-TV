package com.uobidah.madridtv.screensearch

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.MatchCard

/** One installed app, as the host hands it over. [pkg] and [cls] are what the host launches. */
data class SearchApp(val id: String, val label: String, val pkg: String? = null, val cls: String? = null)

/**
 * One row of the settings screen, as the host hands it over. [key] is opaque to this module: the host maps it back to
 * the row it named, so the search screen never learns the settings tree and a new setting is searchable the day it exists.
 */
data class SearchSetting(val key: String, val labelAr: String, val groupAr: String)

/** One broadcast channel the launcher's own schedule names, with how many fixtures it carries. */
data class SearchChannel(val name: String, val matchCount: Int)

/** Everything the search may look in. The host reads it; this module never fetches. */
data class SearchData(
    val matches: DataResult<List<MatchCard>> = DataResult.Failure(FailureReason.NO_DATA, "not loaded"),
    val channels: List<SearchChannel> = emptyList(),
    val apps: List<SearchApp> = emptyList(),
    val settings: List<SearchSetting> = emptyList(),
    /** The club slugs the launcher follows, so the empty screen can suggest them without asking. */
    val favourites: Set<String> = emptySet()
) {
    val matchCards: List<MatchCard>
        get() = when (matches) {
            is DataResult.Ok -> matches.value
            is DataResult.Failure -> matches.fallback?.value ?: emptyList()
        }

    /** True when the fixture read failed and nothing cached stands in for it: the screen says so instead of pretending. */
    val matchesMissing: Boolean
        get() = matches is DataResult.Failure && matches.fallback == null

    val isEmpty: Boolean
        get() = matchCards.isEmpty() && channels.isEmpty() && apps.isEmpty() && settings.isEmpty()
}

/** One thing the search found. [title] is the line the row draws; the rest of the row is built from the payload. */
sealed interface SearchResult {
    val title: String

    data class Match(val card: MatchCard) : SearchResult {
        override val title: String
            get() = listOfNotNull(card.homeNameAr, card.awayNameAr).joinToString(" - ").ifEmpty { "" }
    }

    data class Channel(val channel: SearchChannel) : SearchResult {
        override val title: String get() = channel.name
    }

    data class App(val app: SearchApp) : SearchResult {
        override val title: String get() = app.label
    }

    data class Setting(val setting: SearchSetting) : SearchResult {
        override val title: String get() = setting.labelAr
    }
}

/** Which of the four kinds a row is, so the row can say it without looking at the payload twice. */
enum class SearchKind { MATCH, CHANNEL, APP, SETTING }
