package com.uobidah.madridlauncher.feature.deen.data

import com.uobidah.madridlauncher.feature.deen.model.AdhkarBook

/**
 * Holds the parsed content for the life of the process so navigation never re-reads an asset.
 * Call from a background thread: the first call does the work.
 */
object DeenContent {

    private var adhkar: AdhkarBook? = null
    private var quran: QuranText? = null

    @Synchronized
    fun adhkar(source: DeenAssetSource): AdhkarBook {
        val cached = adhkar
        if (cached != null) return cached
        val loaded = AdhkarRepository.load(source)
        adhkar = loaded
        return loaded
    }

    @Synchronized
    fun quran(source: DeenAssetSource): QuranText {
        val cached = quran
        if (cached != null) return cached
        val loaded = QuranRepository.load(source)
        quran = loaded
        return loaded
    }

    /** Drops the cache; useful if an asset is replaced at runtime or after a failed load. */
    @Synchronized
    fun clear() {
        adhkar = null
        quran = null
    }
}
