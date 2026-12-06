package com.uobidah.madridlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The real /v1/file/news.json payload, captured 2026-12-06 22:06 UTC:
 * 40 Arabic sport headlines from 26 Telegram channels.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class NewsRepositoryTest {

    private fun resource(path: String): String =
        javaClass.classLoader!!.getResourceAsStream(path)!!.bufferedReader().readText()

    @Test
    fun readsTheTelegramTicker() {
        val feed = NewsRepository.parse(resource("feed/news.json"))!!
        val items = feed.items
        println("news items=${items.size} first=${items.first().take(40)}")
        assertEquals("ticker caps at 12 headlines", 12, items.size)
        assertTrue("first line is the Arabic headline", items.first().startsWith("سعد سمير"))
        assertTrue("no line is blank", items.none { it.isBlank() })
        assertTrue("no line carries a newline", items.none { it.contains('\n') })
    }
}
