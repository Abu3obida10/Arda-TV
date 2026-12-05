package com.uobidah.madridtv.hisn

import org.junit.Assert.*
import org.junit.Test

class HisnLogicTest {
    private val book by lazy { HisnParser.parse(javaClass.classLoader!!.getResourceAsStream("hisn_almuslim.json")!!.bufferedReader().readText()) }

    @Test fun dataIs132ChaptersAnd267Dhikr() {
        assertEquals(132, book.chapters.size); assertEquals(267, book.dhikrCount)
    }

    @Test fun searchIgnoresHarakat() {
        val s = HisnSearch(book)
        val hits = s.search("الملك")
        assertTrue(hits.isNotEmpty())
        val h = hits.first()
        val shown = h.dhikr.text.substring(h.start, h.end)
        assertEquals("الملك", ArabicNormalizer.normalize(shown))
        assertTrue(shown.any { it in '\u064B'..'\u0652' } || shown == "الملك")
        assertEquals(s.search("الْمُلْكُ").map { it.dhikr.key }, hits.map { it.dhikr.key })
    }

    @Test fun counterRulesAndPersistence() {
        val store = MemoryHisnStore()
        val c = HisnController(book, store)
        val ch = book.chapters.first { it.items.size in 2..6 && it.items.any { d -> d.repeat >= 3 } }
        c.openChapter(ch.id)
        var t = 0L
        val d0 = ch.items[0]
        c.okDown(t); c.okUp(t)
        assertEquals(d0.repeat - 1, c.remaining(d0))
        repeat(d0.repeat - 1) { c.okDown(t); c.okUp(t) }
        assertTrue(c.isDone(d0))
        c.okDown(t); c.okUp(t)                         // OK on a done row does not count below zero
        assertEquals(0, c.remaining(d0))
        t += 500; c.tick(t); assertEquals(1, c.rowIndex); c.key(HKey.UP, t) // focus moved on after 400ms; go back
        // short press does not reset, early release cancels
        c.okDown(t); t += 1000; c.tick(t); c.okUp(t); t += 1000; c.tick(t)
        assertTrue(c.isDone(d0))
        // 1.5s hold resets
        c.okDown(t); t += 1600; c.tick(t); c.okUp(t)
        assertEquals(d0.repeat, c.remaining(d0))
        // complete everything, overlay after 400ms
        for (i in ch.items.indices) {
            while (!c.isDone(ch.items[i])) { c.okDown(t); c.okUp(t) }
            t += 500; c.tick(t)
        }
        assertTrue(c.overlay)
        c.back(); c.back()
        val again = HisnController(book, store)
        assertTrue(ch.items.all { again.isDone(it) })
    }

    @Test fun starIsItsOwnFocusStopAndOkOnRowNeverPins() {
        val store = MemoryHisnStore()
        val c = HisnController(book, store)
        c.openChapter(book.chapters[0].id)
        c.okDown(0); c.okUp(0)
        assertTrue(store.pins().isEmpty())
        c.key(HKey.RIGHT, 0); assertTrue(c.starFocus)
        c.okDown(0); c.okUp(0)
        assertEquals(1, store.pins().size)
        assertEquals(1, HisnController(book, store).pinnedDhikr.size)
    }

    @Test fun gridScrollsOneRowPerPress() {
        val c = HisnController(book, MemoryHisnStore())
        var prev = c.gridTopRow
        repeat(30) { c.key(HKey.DOWN, 0); assertTrue(c.gridTopRow - prev <= 1); prev = c.gridTopRow }
        assertTrue(c.gridTopRow > 0)
    }
}
