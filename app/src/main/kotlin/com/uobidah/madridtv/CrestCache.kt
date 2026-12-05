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
    /**
     * A crest that failed is retried after this long, so an offline pass is not the last word on a club. Two minutes, not
     * ten: his card sat with three clubs missing for ten minutes after one slow pass, and a crest is a few kilobytes.
     */
    private val retryAfterMs: Long = 2 * 60 * 1000L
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

    /** When each key was last attempted, so a failure is not retried on every pass. Guarded by itself. */
    private val attempted = HashMap<String, Long>()

    /** The parsed index, read once. A later pass reuses it instead of downloading the file again. */
    @Volatile private var index: CrestIndex? = null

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
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
            synchronized(photos) { photos[u] = bmp }
            added++
        }
        return added
    }

    /**
     * The crest for a club, by the published ids and nothing else. The slug on [CrestKeys] is carried but never asked:
     * it is a name, and this file is not joined on names.
     */
    fun crestOf(keys: CrestKeys): Drawable? = keysFor(keys).firstNotNullOfOrNull { crest(it) }

    /**
     * Off the main thread. Fetches what the cards of one pass need, within [maxPerPass] and [passBudgetMs], and returns
     * how many crests it added, so a host can decide whether a rebind would show anything new.
     */
    fun warm(cards: List<MatchCard>): Int {
        val idx = index ?: readIndex()?.also { index = it } ?: return 0
        val started = System.currentTimeMillis()
        var added = 0
        for (keys in wanted(cards)) {
            if (added >= maxPerPass || System.currentTimeMillis() - started > passBudgetMs) break
            if (synchronized(byKey) { keys.any { byKey.containsKey(it) } }) continue
            val now = System.currentTimeMillis()
            val last = synchronized(attempted) { attempted[keys.first()] } ?: 0L
            if (now - last < retryAfterMs) continue
            synchronized(attempted) { attempted[keys.first()] = now }
            val url = keys.firstNotNullOfOrNull { idx.crestUrl(it) } ?: continue
            val bytes = http.get(url) ?: continue
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
            synchronized(byKey) { keys.forEach { byKey[it] = bmp } }
            added++
        }
        return added
    }

    /**
     * Off the main thread. The same pass as [warm], for a screen that holds its clubs as crest keys ("ys:8633") rather
     * than as cards. Same budget, same retry gate, same cache, so a crest fetched here is the one the cards draw.
     */
    fun warmKeys(keys: List<String>): Int {
        val idx = index ?: readIndex()?.also { index = it } ?: return 0
        val started = System.currentTimeMillis()
        var added = 0
        for (k in keys) {
            if (added >= maxPerPass || System.currentTimeMillis() - started > passBudgetMs) break
            if (synchronized(byKey) { byKey.containsKey(k) }) continue
            val now = System.currentTimeMillis()
            val last = synchronized(attempted) { attempted[k] } ?: 0L
            if (now - last < retryAfterMs) continue
            synchronized(attempted) { attempted[k] = now }
            val url = idx.crestUrl(k) ?: continue
            val bytes = http.get(url) ?: continue
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
            synchronized(byKey) { byKey[k] = bmp }
            added++
        }
        return added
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
        /** A schedule's worth of crests, with room to spare, and small PNGs: a few megabytes at the very most. */
        const val MAX_CACHED = 240
        /** A page of goals, with room for the next few pages he opens. */
        const val MAX_PHOTOS = 24
    }
}
