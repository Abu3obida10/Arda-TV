package com.uobidah.madridtv.screenhome

import android.content.Context

/**
 * The home layouts the user chooses between, keyed by the id the host stores in its settings
 * ("madrid_settings_v3", key "look.layout"). The module owns no storage: the host passes the stored
 * string and [of] maps it, falling back to the shipped layout for a missing or unknown value.
 */
enum class HomeLayout(val id: String) {
    /** The shipped home: the match cards as the main body. */
    MATCH_CARDS("match_cards"),

    /** The hero home: one large match above a row of small ones. */
    CINEMATIC("cinematic");

    /** A view for this layout, ready to bind. */
    fun create(context: Context): AltHomeView = when (this) {
        MATCH_CARDS -> MatchesFirstHomeView(context)
        CINEMATIC -> HeroHomeView(context)
    }

    companion object {
        val DEFAULT = MATCH_CARDS

        /** The layout for a stored id. Null, empty, padded or unknown values all fall back to [DEFAULT]. */
        fun of(stored: String?): HomeLayout = entries.firstOrNull { it.id == stored?.trim() } ?: DEFAULT
    }
}
