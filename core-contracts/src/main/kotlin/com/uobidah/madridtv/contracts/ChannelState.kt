package com.uobidah.madridtv.contracts

/**
 * What the published feed says about a match's channel, as one value on the match.
 *
 * The field is on the match and not on the channel: the published table carries it per row (402 rows: 270 announced,
 * 98 not yet, 16 expected, and the rest carrying nothing), and a match with no channel at all is a different fact from
 * a match whose channel is announced. Reading it off a channel row, or off `ChannelPair`, would have made a match with
 * two channels answer twice and a match with none answer not at all.
 *
 * The names are the published values with the words the app uses: `announced` -> [ANNOUNCED], `expected` ->
 * [EXPECTED], `not_yet` -> [NOT_YET], and a missing value -> [NONE]. An unknown string from the publisher is [NONE]
 * and is not guessed at, the same rule every other published field in this module follows.
 */
enum class ChannelState {
    /** The publisher names a channel for this match. */
    ANNOUNCED,

    /** The publisher says a channel is expected and has not named one. */
    EXPECTED,

    /** The publisher has not decided yet. */
    NOT_YET,

    /** The row carries no state at all, or carries one this build does not know. */
    NONE;

    companion object {
        /** The published string as a state, never throwing: an unknown value is [NONE], not a guess. */
        fun of(published: String?): ChannelState = when (published?.trim()?.lowercase()) {
            "announced" -> ANNOUNCED
            "expected" -> EXPECTED
            "not_yet" -> NOT_YET
            else -> NONE
        }
    }
}
