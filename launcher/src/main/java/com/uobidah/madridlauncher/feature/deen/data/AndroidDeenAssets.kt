package com.uobidah.madridlauncher.feature.deen.data

import android.content.Context
import android.content.res.AssetManager
import java.io.IOException

/** The APK-asset implementation of [DeenAssetSource]. */
class AssetManagerDeenAssets(private val assets: AssetManager) : DeenAssetSource {
    constructor(context: Context) : this(context.assets)

    override fun read(path: String): ByteArray = try {
        assets.open(path).use { it.readBytes() }
    } catch (e: IOException) {
        throw DeenDataException("asset $path could not be read", e)
    }
}

/** True when the asset is present; lets the UI degrade instead of crashing on a missing font. */
fun AssetManager.hasDeenAsset(path: String): Boolean = try {
    open(path).close()
    true
} catch (e: IOException) {
    false
}
