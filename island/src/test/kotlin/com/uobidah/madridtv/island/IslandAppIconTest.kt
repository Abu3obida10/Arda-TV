package com.uobidah.madridtv.island

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * He reported the circle as empty. The audio face now leads with the icon of the app the sound comes from, and a host
 * that cannot name the app still gets a glyph in the same circle, so no rung draws an empty ring.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class IslandAppIconTest {

    private val act: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun audio(pkg: String?) = IslandState.Audio("سورة الإخلاص", "مشاري العفاسي", 754_000, 2_710_000, true, pkg)

    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)

    private fun circles(v: View): List<CircleIconView> = all(v).filterIsInstance<CircleIconView>()

    @Test fun theAudioFaceLeadsWithTheAppIconWhenTheHostNamesTheApp() {
        val row = Face.ladder(audio("com.example.radio"), false).first()
        assertTrue("the audio face does not lead with an app icon", row.first() is Piece.AppIcon)
        assertEquals("com.example.radio", (row.first() as Piece.AppIcon).pkg)
    }

    @Test fun withoutAnAppNameTheFaceKeepsItsGlyph() {
        val row = Face.ladder(audio(null), false).first()
        assertTrue("an unnamed app must not empty the circle", row.first() is Piece.Icon)
    }

    @Test fun theCircleIsNeverEmptyEvenWhenTheHostHasNoIcon() {
        val v = IslandView(act, IslandSize.MEDIUM).apply {
            appIcons = { null }
            maxWidthPx = 1280
            bind(audio("com.example.radio"))
        }
        val circle = circles(v).single()
        assertNotNull("the circle draws as an empty ring when the host has no icon", circle.fallback)
    }

    @Test fun theHostIconReachesTheCircle() {
        val icon = ColorDrawable(Color.RED)
        val v = IslandView(act, IslandSize.MEDIUM).apply {
            appIcons = { icon }
            maxWidthPx = 1280
            bind(audio("com.example.radio"))
        }
        assertSame("the app icon the host supplied did not reach the circle", icon, circles(v).single().icon)
    }

    @Test fun theControllerPassesThePlayingAppThrough() {
        val c = IslandController({ 0L }, java.time.ZoneId.of("UTC"))
        c.playback = PlaybackSnapshot("سورة الإخلاص", null, 1_000, 5_000, true, "com.example.radio")
        val s = c.state() as IslandState.Audio
        assertEquals("the controller dropped the playing app", "com.example.radio", s.sourcePackage)
    }
}
