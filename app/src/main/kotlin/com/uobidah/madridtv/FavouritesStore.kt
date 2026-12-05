package com.uobidah.madridtv

import android.content.Context
import android.content.SharedPreferences

/**
 * The clubs he follows. One instance, held by the app and handed to every screen that shows a favourite.
 *
 * The published favorites_fixtures.json seeds it once, on first run. After that his own toggles are authoritative: a
 * later publish that gains or loses a club never overwrites them, because a heart that reverts on the next data refresh
 * is worse than a heart that was never there.
 */
class FavouritesStore(
    context: Context,
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("madrid_favourites_v3", Context.MODE_PRIVATE)
) {
    /** Writes the published slugs only when nothing has been stored yet. Later calls change nothing. */
    @Synchronized fun seed(published: List<String>) {
        if (prefs.contains(KEY_SEEDED)) return
        prefs.edit().putStringSet(KEY_SLUGS, published.toSet()).putBoolean(KEY_SEEDED, true).apply()
    }

    /** A copy: SharedPreferences forbids mutating the set it returns. */
    @Synchronized fun slugs(): Set<String> = prefs.getStringSet(KEY_SLUGS, null)?.toSet() ?: emptySet()

    @Synchronized fun isFavourite(slug: String): Boolean = slug in slugs()

    /** Flips [slug] and returns true when it is a favourite afterwards. */
    @Synchronized fun toggle(slug: String): Boolean {
        val now = slugs().toMutableSet()
        val added = if (!now.add(slug)) { now.remove(slug); false } else true
        prefs.edit().putStringSet(KEY_SLUGS, now).apply()
        return added
    }

    private companion object {
        const val KEY_SLUGS = "slugs"
        const val KEY_SEEDED = "seeded"
    }
}
