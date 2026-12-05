package com.uobidah.madridtv.screenallmatches

import android.graphics.drawable.Drawable

/**
 * Where the screen gets a club crest. Same shape as the home module's CrestArt: called on the main thread,
 * so the host serves it from a cache. [teamKey] is the team slug. Null means no crest is known, and the screen
 * then draws nothing in its place: no placeholder shape, no letter, no guess.
 */
fun interface AmCrests {
    fun crest(teamKey: String): Drawable?
}
