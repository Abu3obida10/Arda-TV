package com.uobidah.madridlauncher.feature.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns

/**
 * The sound files the user brings from the device.
 *
 * A file chosen in the settings is read through the content resolver, never through `R.raw`, and
 * its grant has to be taken as persistable: a one-shot grant dies with the picker, and the sound
 * would be unreadable after the next restart. [isReadable] is the check that catches a file that
 * was deleted or whose grant was revoked, so the slot can fall back to the built-in sound and log
 * why instead of failing at prayer time.
 */
object AlertAudioFiles {

    /** Keeps the grant across restarts. False when the provider does not offer one. */
    fun takePersistable(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        true
    }.getOrDefault(false)

    /** Opens the file just far enough to know it can be opened. */
    fun isReadable(context: Context, uri: String): Boolean = runCatching {
        // opening it is the test: an AssetFileDescriptor's length is -1 for a pipe and says nothing
        context.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
    }.getOrDefault(false)

    /** The name the file has on the device, or null when the provider does not give one. */
    fun displayName(context: Context, uri: String): String? = runCatching {
        context.contentResolver
            .query(Uri.parse(uri), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) null
                else cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
            }
    }.getOrNull()?.takeIf { it.isNotBlank() }
}
