package com.uobidah.madridtv

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class FavouritesStoreTest {
    private val ctx: Context = RuntimeEnvironment.getApplication()
    private val name = "favourites-test"
    private fun prefs() = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
    private fun store() = FavouritesStore(ctx, prefs())

    @Test fun thePublishedFileSeedsOnceAndNeverAgain() {
        store().seed(listOf("real-madrid", "al-ahly", "man-utd"))
        assertEquals(setOf("real-madrid", "al-ahly", "man-utd"), store().slugs())
        store().seed(listOf("real-madrid", "al-ahly", "man-utd", "barcelona"))
        assertEquals(setOf("real-madrid", "al-ahly", "man-utd"), store().slugs())
    }

    @Test fun aToggleSurvivesARestart() {
        store().seed(listOf("real-madrid"))
        assertTrue(store().toggle("zamalek"))
        // A new instance over the same storage is what a restart looks like.
        assertTrue("zamalek" in store().slugs())
        assertFalse(store().toggle("zamalek"))
        assertFalse("zamalek" in store().slugs())
    }

    @Test fun aToggleSurvivesAPublishThatChangesTheSeededSet() {
        store().seed(listOf("real-madrid", "man-utd"))
        store().toggle("man-utd")                       // he drops United
        store().seed(listOf("real-madrid", "al-ahly"))  // the next publish gains Ahly and drops United
        assertEquals(setOf("real-madrid"), store().slugs())
    }
}
