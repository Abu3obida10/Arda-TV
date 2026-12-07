package com.uobidah.madridlauncher

import com.uobidah.madridlauncher.feature.audio.data.RecitersRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The shipped list itself: read from the asset file the APK carries, parsed by
 * the same code the screen calls. No Robolectric, no render, no graphics - just
 * the count, the servers and the surah lists.
 */
class RecitersAssetTest {

    private fun raw(): String = File("src/main/assets/reciters.json").readText(Charsets.UTF_8)

    @Test
    fun assetParses() {
        val list = RecitersRepository.parse(raw())
        println("ASSET reciters=" + list.size + " moshafs=" + list.sumOf { it.moshafs.size })
        assertEquals(244, list.size)
        val withServer = list.count { r -> r.moshafs.any { it.server.isNotBlank() } }
        val withSurahs = list.count { r -> r.best?.surahList?.isNotEmpty() == true }
        println("ASSET withServer=" + withServer + " withSurahs=" + withSurahs)
        assertEquals(244, withServer)
        assertEquals(244, withSurahs)
        val ordered = RecitersRepository.inDisplayOrder(list)
        println("ASSET first=" + ordered.first().name + " id=" + ordered.first().id +
            " count=" + ordered.first().surahCount)
        val minshawi = ordered.first { it.id == 112 }
        println("ASSET minshawi server=" + minshawi.best?.server + " surahs=" + minshawi.surahCount +
            " url001=" + minshawi.urlFor(1))
        assertTrue(minshawi.urlFor(1)!!.endsWith("/001.mp3"))
    }
}
