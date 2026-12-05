package com.uobidah.madridtv.screenprayer

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.uobidah.madridtv.dataprayerweather.PrayerAudioCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSoundCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSoundSlot
import java.io.IOException

/**
 * The bundled sounds, played from the APK's own assets. No network, no cache, no streaming: the file a settings row
 * names is the file that plays, and it is inside the package before the first alert can ring. The adhan and the two
 * short tones all play through here, so a preview is the same path the alarm uses and not a second one.
 *
 * The host calls [play] when its ADHAN alarm fires and [stop] when the owner dismisses it. [play] answers false rather
 * than throwing when the asset cannot be opened, so a broken package shows up as a silent adhan that reports itself.
 * Both bundled files are .ogg, which the build stores uncompressed, so [android.content.res.AssetFileDescriptor] is a
 * real file and MediaPlayer can read it in place.
 */
interface AdhanPlayer {
    /** Plays the recording with this id. False when it could not be opened, so a caller never claims a sound. */
    fun play(context: Context, id: String?): Boolean
    fun stop()

    /** The id that is sounding right now, or null. */
    fun playing(): String?

    /** Called when playback ends on its own, so a screen that says "playing" can stop saying it. */
    var onStateChanged: (() -> Unit)?
}

object AdhanAudio : AdhanPlayer {
    private var player: MediaPlayer? = null
    private var current: String? = null
    override var onStateChanged: (() -> Unit)? = null

    override fun playing(): String? = if (player?.isPlaying == true) current else null

    /** The asset path inside the APK for a stored sound id, whichever slot it belongs to. Absent answers the adhan. */
    fun assetPath(id: String?): String = PrayerSoundCatalog.byId(id)?.asset ?: PrayerAudioCatalog.default.asset

    /**
     * The assets to try, in order: the file he chose, then the default of the slot it belongs to. A recording that will
     * not open must not leave Fajr silent while a good one of the same kind is sitting in the APK. Never the TV's tone.
     */
    fun candidates(id: String?): List<String> {
        val chosen = PrayerSoundCatalog.byId(id)
        if (chosen == null) return listOf(PrayerAudioCatalog.default.asset)
        val slot = PrayerSoundSlot.ADHAN.takeIf { it in chosen.slots } ?: chosen.slots.firstOrNull()
        val fallback = slot?.let { PrayerSoundCatalog.default(it).asset } ?: PrayerAudioCatalog.default.asset
        return listOf(chosen.asset, fallback).distinct()
    }

    /** Replaced by a test, which is how the fallback is proven without a corrupt file on disk. */
    internal var openAsset: (Context, String) -> Boolean = { c, path -> openWithPlayer(c, path) }

    override fun play(context: Context, id: String?): Boolean {
        stop()
        // The file he chose first, then the default of its slot: only when neither opens is the alarm silent, and the
        // notification still goes up.
        for (path in candidates(id)) {
            if (openAsset(context, path)) {
                current = PrayerSoundCatalog.byId(id)?.id ?: PrayerAudioCatalog.default.id
                return true
            }
        }
        return false
    }

    private fun openWithPlayer(context: Context, path: String): Boolean {
        val mp = MediaPlayer()
        return try {
            context.assets.openFd(path).use { fd ->
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                mp.setOnCompletionListener { stop() }
                mp.prepare()
                mp.start()
            }
            player = mp
            true
        } catch (e: IOException) {
            mp.release()
            false
        }
    }

    override fun stop() {
        val had = player != null
        player?.let { p ->
            runCatching { if (p.isPlaying) p.stop() }
            p.release()
        }
        player = null
        current = null
        if (had) onStateChanged?.invoke()
    }
}
