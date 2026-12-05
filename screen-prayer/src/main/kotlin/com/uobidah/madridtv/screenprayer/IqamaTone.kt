package com.uobidah.madridtv.screenprayer

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.uobidah.madridtv.dataprayerweather.IqamaToneCatalog
import java.io.IOException

/**
 * The bundled iqama tone, played from the APK's assets. Same rules as the adhan: no network, no cache, and a failure
 * answers false instead of pretending a sound happened.
 */
object IqamaToneAudio {
    private var player: MediaPlayer? = null

    fun assetPath(id: String?): String = IqamaToneCatalog.byId(id).asset

    fun play(context: Context, id: String? = IqamaToneCatalog.DEFAULT_ID): Boolean {
        stop()
        val mp = MediaPlayer()
        return try {
            context.assets.openFd(assetPath(id)).use { fd ->
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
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
