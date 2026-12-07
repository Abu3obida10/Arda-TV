package com.uobidah.madridlauncher.feature.audio

import android.content.Context

/**
 * The sounds the build actually ships, read from the packaged resources.
 *
 * No file name is written in this file, and none is written anywhere else: the names come from
 * the resources themselves. A build with no sounds yet reports an empty library, the settings
 * screen shows nothing to pick, and every slot stays on the app's built-in sound. That is the
 * honest state, and it is why nothing here invents a name.
 *
 * A sound the user brings from the device is not in this library: it is an [AlertSound.File], it
 * is stored as a URI in the same settings, and it is read through the content resolver.
 */
class AlertAudioLibrary(private val context: Context) {

    /** The resource id of one sound, or null when the build does not carry it. */
    fun resourceIdFor(name: String): Int? {
        if (name.isBlank()) return null
        val id = context.resources.getIdentifier(name, "raw", context.packageName)
        return if (id == 0) null else id
    }

    /**
     * Every sound in the library, sorted, as the sound it resolves to.
     *
     * The R class is read by name rather than through R.raw directly: a build with no raw
     * resources at all has no R.raw class, and referring to it would not compile.
     */
    fun available(): List<AlertSound.Resource> = runCatching {
        val rawClass = Class.forName("${context.packageName}.R\$raw")
        rawClass.fields
            .filter { it.type == Int::class.javaPrimitiveType }
            .map { AlertSound.Resource(it.name) }
            .sortedBy { it.name }
    }.getOrDefault(emptyList())
}
