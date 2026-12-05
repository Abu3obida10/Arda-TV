package com.uobidah.madridtv.screenhome

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A club's crest is looked up by its published ids and by nothing else: five entries of the crest file are called الأهلي,
 * and a name step would put the Saudi crest on his Egyptian card.
 *
 * Written as the assertions that go red if a name or a slug ever becomes a key: the ids in order, and no key at all for
 * a club that has neither.
 */
class CrestKeysTest {
    private val art = object : CrestArt { override fun crest(teamKey: String) = null }

    @Test
    fun theIdsAreTheKeysInOrder() {
        assertEquals(listOf("ys:101745", "fotmob:2530"), art.keysFor(CrestKeys("al-ahly-egypt", "2530", "101745")))
    }

    @Test
    fun aClubWithNoIdHasNoKeyEvenWhenItsSlugIsKnown() {
        assertEquals("a slug must never become a crest key", emptyList<String>(), art.keysFor(CrestKeys("al-ahly-egypt", null, null)))
    }

    @Test
    fun theFotmobIdIsTheSecondKeyWhenThereIsNoYsId() {
        assertEquals(listOf("fotmob:2530"), art.keysFor(CrestKeys(null, "2530", null)))
    }
}
