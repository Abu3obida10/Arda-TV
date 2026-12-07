package com.uobidah.madridlauncher.feature.deen.data

/**
 * Reads the deen content that ships inside the APK.
 *
 * The interface has no Android types so the whole data layer can be built and exercised on a
 * plain JVM; the app-facing implementation lives in AndroidDeenAssets.kt.
 */
interface DeenAssetSource {
    fun read(path: String): ByteArray
}

/** Raised when an asset is missing or does not have the shape this feature expects. */
class DeenDataException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The asset paths, relative to the APK's assets root. */
object DeenAssets {
    const val ADHKAR = "hisn_al_muslim.json"
    const val QURAN = "quran_hafs.json"
    const val QURAN_FONT = "fonts/AmiriQuran.ttf"
}
