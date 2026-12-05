package com.uobidah.madridtv.screenallmatches

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screen opens on the table, قائمة عمودية, which is the approved default. A layout he chose himself beats that default
 * on every later bind, so the default only ever decides a screen nobody has chosen on yet. Pinned by a test because a
 * default is exactly what a later merge flips back without anyone noticing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmLayoutDefaultTest {
    private val d = Harness.tv

    private fun make(): AllMatchesScreen {
        RuntimeEnvironment.setQualifiers("+" + d.qualifiers)
        RuntimeEnvironment.setFontScale(1f)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        return AllMatchesScreen(ctx, Samples.cairo, clock = { Samples.nowMs })
    }

    @Test fun aFreshScreenOpensOnTheTable() {
        val s = make()
        // No layout passed: this is the screen's own default, the one the host falls back to.
        s.bind(DataResult.Ok(Samples.days()), Samples.favourites)
        Harness.settle(s, d)
        assertEquals("the first open did not land on the table", AmLayout.LIST, s.currentState.layout)
    }

    @Test fun aChosenLayoutBeatsTheDefaultOnEveryLaterBind() {
        val s = make()
        s.bind(DataResult.Ok(Samples.days()), Samples.favourites, AmLayout.GRID)
        Harness.settle(s, d)
        assertEquals(AmLayout.GRID, s.currentState.layout)
        // The next bind carries no layout, as a host that only remembers what he chose would send it.
        s.bind(DataResult.Ok(Samples.days()), Samples.favourites)
        Harness.settle(s, d)
        assertEquals("a rebind threw away the layout he chose", AmLayout.GRID, s.currentState.layout)
    }
}
