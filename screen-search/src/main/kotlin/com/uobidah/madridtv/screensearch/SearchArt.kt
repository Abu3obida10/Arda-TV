package com.uobidah.madridtv.screensearch

import android.graphics.drawable.Drawable

/**
 * Where the screen gets real art: a club crest by its slug, a channel logo by its name. The host serves it on the main
 * thread from its own cache, the same way the all-matches screen takes its crests.
 *
 * Null means nothing is known for that key, and the row draws nothing rather than a drawn placeholder: a fake crest on a
 * real club is worse than a row with no crest.
 */
fun interface SearchArt {
    fun art(kind: SearchKind, key: String): Drawable?
}
