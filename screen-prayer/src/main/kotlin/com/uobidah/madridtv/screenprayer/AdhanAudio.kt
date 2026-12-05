package com.uobidah.madridtv.screenprayer

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.uobidah.madridtv.dataprayerweather.PrayerAudioCatalog
import java.io.IOException

/**
 * The bundled adhan, played from the APK's own assets. No network, no cache, no streaming: the file the settings row
 * names is the file that plays, and it is inside the package before the first adhan can ring.
 *
 * The host calls [play] when its ADHAN alarm fires and [stop] when the owner dismisses it. [play] answers false rather
 * than throwing when the asset cannot be opened, so a broken package shows up as a silent adhan that reports itself.
 * Both bundled files are .ogg, which the build stores uncompressed, so [android.content.res.AssetFileDescriptor] is a
 * real file and MediaPlayer can read it in place.
 */
object AdhanAudio {
    private var player: MediaPlayer? = null

    /** The asset path inside the APK for a stored voice id. An id nothing ships under resolves to the default. */
    fun assetPath(id: String?): String = PrayerAudioCatalog.byId(id).asset

    fun play(context: Context, id: String?): Boolean {
        stop()
        val mp = MediaPlayer()
        return try {
            context.assets.openFd(assetPath(id)).use { fd ->
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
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

    fun stop() {
        player?.let { p ->
            runCatching { if (p.isPlaying) p.stop() }
            p.release()
        }
        player = null
    }
}
