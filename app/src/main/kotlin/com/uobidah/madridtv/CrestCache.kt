package com.uobidah.madridtv

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.datafeed.CrestIndex
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.feed.ByteFetcher
import com.uobidah.madridtv.feed.HttpByteFetcher
import com.uobidah.madridtv.screenallmatches.AmCrests
import com.uobidah.madridtv.screenhome.CrestArt
import com.uobidah.madridtv.screenhome.CrestKeys

/**
 * Club crests, one cache for every screen that draws one. The screens ask on the main thread, so the lookup here is a
 * map read and nothing else; the bytes are fetched on a worker thread by [warm], before or after a bind, never during
 * one.
 *
 * team_crests.json is keyed by "ys:<id>", "fotmob:<id>", the Arabic name and the Latin name, and a crest is looked up
 * by an id only, through [CrestArt.keysFor]. A lookup by a name is never made, not even as a last resort: five entries of
 * the file are called الأهلي, and the file's Latin names are slug-shaped ("newcastle"), so a slug lookup is a name
 * lookup wearing a different hat and it is the exact shape of the bug that put the Saudi crest on his Egyptian card. A
 * club with no id draws no crest at all: no monogram, no placeholder shape, no guess.
 */
class CrestCache(
    private val resources: Resources,
    private val repo: FeedRepository,
    private val http: ByteFetcher = HttpByteFetcher(),
    /** How many crests one pass may fetch. The schedule is long and the device has 1 GB of RAM. */
    private val maxPerPass: Int = 60,
    /** How long one pass may spend fetching, so a slow network delays a render by seconds and not by minutes. */
    private val passBudgetMs: Long = 4000L,
    /** A crest that failed is retried after this long, so an offline pass is not the last word on a club. */
    private val retryAfterMs: Long = 10 * 60 * 1000L
) : AmCrests, CrestArt {

    /**
     * Access-ordered, bounded: the oldest crest leaves when the cache is full, so the heap has a ceiling. The bitmap is
     * what is kept, because one caller wants a Drawable and another wants a Bitmap; the Drawable is made on demand.
     */
    private val byKey = object : LinkedHashMap<String, Bitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > MAX_CACHED
    }

    /**
     * The scorers' faces, keyed by their published URL. Same ceiling and the same one-pass budget as the crests: a page
     * of goals is a dozen small images, and the device has 1 GB of RAM.
     */
    private val photos = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > MAX_PHOTOS
    }

    /**
     * Crests fetched from the URL the publisher put on the fixture's own row, keyed by that URL. This is the first
     * source, before the index and the id join: a badge published on the match needs no lookup and no guess.
     */
    private val byUrl = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > MAX_CACHED
    }

    /**
     * When each key was last attempted, so a failure is not retried on every pass. Guarded by itself, and bounded: a
     * television that stays on for days sees a season's worth of clubs, and a map of every one of them that only ever
     * grows is a leak in a cache that is otherwise bounded. Dropping the oldest attempt means that club is tried again,
     * which is what a retry is for; it never means a crest is drawn wrong.
     */
    private val attempted = object : LinkedHashMap<String, Long>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > MAX_ATTEMPTS
    }

    /** The parsed index, read once. A later pass reuses it instead of downloading the file again. */
    @Volatile private var index: CrestIndex? = null

    /** How many attempt records the cache is holding. Exposed so a harness can check the map is bounded, as focusTarget is. */
    internal val attemptedCount: Int get() = synchronized(attempted) { attempted.size }

    /** Main thread. [teamKey] is a slug as a card carries it, or "fotmob:<id>". Null when no crest is known. */
    override fun crest(teamKey: String): Drawable? = bitmap(teamKey)?.let { BitmapDrawable(resources, it) }

    /** The same crest as pixels, for a page that draws it itself. */
    fun bitmap(teamKey: String): Bitmap? = synchronized(byKey) { byKey[teamKey] }

    /** Main thread. The scorer's face at [url], or null while it is not in the cache: no face is drawn, never a placeholder. */
    fun photo(url: String): Drawable? = synchronized(photos) { photos[url] }?.let { BitmapDrawable(resources, it) }

    /**
     * Off the main thread. Fetches one page's faces within the same budget as a crest pass, and returns how many it added,
     * so the host can decide whether redrawing the page would show anything new.
     */
    fun warmPhotos(urls: List<String>): Int {
        val started = System.currentTimeMillis()
        var added = 0
        for (u in urls.distinct()) {
            if (added >= maxPerPass || System.currentTimeMillis() - started > passBudgetMs) break
            if (synchronized(photos) { photos.containsKey(u) }) continue
            val now = System.currentTimeMillis()
            val last = synchronized(attempted) { attempted[u] } ?: 0L
            if (now - last < retryAfterMs) continue
            synchronized(attempted) { attempted[u] = now }
            val bytes = http.get(u) ?: continue
            // A face is drawn in a goal row, smaller than a crest: the same downsample keeps it from holding the page.
            val bmp = decodeCrest(bytes, FACE_MAX_PX) ?: continue
            synchronized(photos) { photos[u] = bmp }
            added++
        }
        return added
    }

    /**
     * The crest for a club, by the published ids and nothing else. The slug on [CrestKeys] is carried but never asked:
     * it is a name, and this file is not joined on names.
     */
    fun crestOf(keys: CrestKeys): Drawable? =
        crestOfUrl(keys.crestUrl) ?: keysFor(keys).firstNotNullOfOrNull { crest(it) }

    /**
     * Main thread. The crest the publisher published on this fixture's own row, or null while it is not in the cache.
     * The caller falls back to [crestOf] and then to its own monogram; this never guesses one for another club.
     */
    override fun crestOfUrl(url: String?): Drawable? {
        if (url == null) return null
        return synchronized(byUrl) { byUrl[url] }?.let { BitmapDrawable(resources, it) }
    }

    /**
     * Off the main thread. Fetches what the cards of one pass need, within [maxPerPass] and [passBudgetMs], and returns
     * how many crests it added, so a host can decide whether a rebind would show anything new.
     */
    fun warm(cards: List<MatchCard>): Int {
        val started = System.currentTimeMillis()
        var added = 0
        // The publisher's own crest for the fixture first: it is on the row, so it needs neither the index nor a join.
        for (url in wantedUrls(cards)) {
            if (added >= maxPerPass || System.currentTimeMillis() - started > passBudgetMs) break
            if (synchronized(byUrl) { byUrl.containsKey(url) }) continue
            val now = System.currentTimeMillis()
            val last = synchronized(attempted) { attempted[url] } ?: 0L
            if (now - last < retryAfterMs) continue
            synchronized(attempted) { attempted[url] = now }
            val bytes = http.get(url) ?: continue
            val bmp = decodeCrest(bytes) ?: continue
            synchronized(byUrl) { byUrl[url] = bmp }
            added++
        }
        val idx = index ?: readIndex()?.also { index = it } ?: return added
        for (keys in wanted(cards)) {
            if (added >= maxPerPass || System.currentTimeMillis() - started > passBudgetMs) break
            if (synchronized(byKey) { keys.any { byKey.containsKey(it) } }) continue
            val now = System.currentTimeMillis()
            val last = synchronized(attempted) { attempted[keys.first()] } ?: 0L
            if (now - last < retryAfterMs) continue
            synchronized(attempted) { attempted[keys.first()] = now }
            val url = keys.firstNotNullOfOrNull { idx.crestUrl(it) } ?: continue
            val bytes = http.get(url) ?: continue
            val bmp = decodeCrest(bytes) ?: continue
            synchronized(byKey) { keys.forEach { byKey[it] = bmp } }
            added++
        }
        return added
    }

    /** The crest URLs the cards carry, in card order, one entry each. */
    private fun wantedUrls(cards: List<MatchCard>): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        for (card in cards) for (url in listOf(card.homeCrest, card.awayCrest)) if (url != null && seen.add(url)) out.add(url)
        return out
    }

    /**
     * A crest decoded at the size it is drawn, never at the size it was published. A FotMob logo arrives as a few
     * hundred pixels across, and decoding it whole on a 1 GB device is memory the page never gets back. [maxPx] is the
     * largest edge kept; anything bigger is halved until it fits, which is what inSampleSize does at a power of two.
     * The sample follows the longest edge, so a wide banner is bounded by its width and not only by its height. A file
     * that cannot be decoded or allocated is a crest that is not cached, never a throw on the pass's thread.
     */
    private fun decodeCrest(bytes: ByteArray, maxPx: Int = CREST_MAX_PX): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        val largest = maxOf(bounds.outWidth, bounds.outHeight)
        while (largest / (sample * 2) >= maxPx) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (t: Throwable) {
        null
    }

    private fun readIndex(): CrestIndex? = when (val r = repo.crests()) {
        is DataResult.Ok -> r.value
        is DataResult.Failure -> r.fallback?.value
    }

    /**
     * The keys each club can be found under, best first: the ysscores team id, then the fotmob id. One entry per club, in
     * card order, so the first pass fills the cards that come first rather than a random slice of the schedule. The
     * ysscores id comes first because it is the only key team_crests.json names a single club by.
     *
     * The slug is not one of the keys and is never asked of the crest file: the file's Latin names are slug-shaped, so a
     * slug query is a name query, and a name query is how his Egyptian الأهلي ended up with the Saudi crest.
     */
    private fun wanted(cards: List<MatchCard>): List<List<String>> {
        val seen = HashSet<String>()
        val out = ArrayList<List<String>>()
        for (card in cards) {
            for (side in listOf(Triple(card.homeYsId, card.homeFotmobId, card.homeSlug), Triple(card.awayYsId, card.awayFotmobId, card.awaySlug))) {
                // The id keys come from the one rule the screens use, and there is no other kind of key.
                val keys = keysFor(CrestKeys(side.third, side.second, side.first))
                if (keys.isEmpty()) continue
                if (seen.add(keys.joinToString("|"))) out.add(keys)
            }
        }
        return out
    }

    private companion object {

        /** The largest edge a crest is decoded at: bigger than any place a crest is drawn, small enough for 1 GB of RAM. */

        const val CREST_MAX_PX = 192
        /** The largest edge a scorer's face is decoded at. */
        const val FACE_MAX_PX = 128
        /** A schedule's worth of crests, with room to spare, and small PNGs: a few megabytes at the very most. */
        const val MAX_CACHED = 240
        /** A page of goals, with room for the next few pages he opens. */
        const val MAX_PHOTOS = 24
        /** How many attempts are remembered: a few passes' worth, not every club the app will ever see. */
        const val MAX_ATTEMPTS = 512
    }
}
