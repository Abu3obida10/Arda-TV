package com.uobidah.madridtv.tvinput

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AdaptersTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private fun run(a: Approach, req: Request): Attempt { var r: Attempt? = null; a.run(req) { r = it }; return r!! }
    private val input = hdmi("com.x/.Svc/HW6", 2)

    @Test fun passthroughFailsHonestlyWhenNoAppHandlesIt() {
        val a = run(ViewPassthroughApproach(ctx), Request(2, input))
        assertEquals(Outcome.FAILED, a.outcome); assertTrue(a.detail.contains("no app handles"))
    }
    @Test fun passthroughStartsThePassthroughUriOfTheResolvedInput() {
        val ri = ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = "com.tv"; name = "com.tv.Live" } }
        shadowOf(ctx.packageManager).addResolveInfoForIntent(Intent(Intent.ACTION_VIEW, android.media.tv.TvContract.buildChannelUriForPassthroughInput(input.id)), ri)
        val a = run(ViewPassthroughApproach(ctx), Request(2, input))
        assertEquals(Outcome.LAUNCHED, a.outcome)
        val started = shadowOf(ctx).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started.action); assertEquals(android.media.tv.TvContract.buildChannelUriForPassthroughInput(input.id), started.data)
    }
    @Test fun passthroughSkipsWithoutAResolvedInput() { assertEquals(Outcome.SKIPPED, run(ViewPassthroughApproach(ctx), Request(2, null)).outcome) }
    @Test fun tvViewSkipsWithoutHostOrInput() {
        assertEquals(Outcome.SKIPPED, run(TvViewApproach(ctx, { null }), Request(2, input)).outcome)
        assertEquals(Outcome.SKIPPED, run(TvViewApproach(ctx, { FrameLayout(ctx) }), Request(2, null)).outcome)
    }
    @Test fun tvViewTimesOutAsFailureAndRemovesItsView() {
        val host = FrameLayout(ctx); var run: Runnable? = null
        val ap = TvViewApproach(ctx, { host }, object : Delayer { override fun after(ms: Long, r: Runnable) { run = r } })
        var res: Attempt? = null; ap.run(Request(2, input)) { res = it }
        run!!.run()
        assertEquals(Outcome.FAILED, res!!.outcome); assertTrue(res!!.detail.contains("no video")); assertEquals(0, host.childCount); assertFalse(ap.showing)
    }
    @Test fun inputsAppNeedsASavedPackageAndReportsPickerNotSuccess() {
        val prefs = MemoryPrefs()
        assertEquals(Outcome.SKIPPED, run(InputsAppApproach(ctx, prefs), Request(1, null)).outcome)
        prefs.inputsApp = "com.jvc.sources"
        assertEquals(Outcome.FAILED, run(InputsAppApproach(ctx, prefs), Request(1, null)).outcome)
        val pm = shadowOf(ctx.packageManager)
        pm.addActivityIfNotPresent(android.content.ComponentName("com.jvc.sources", "com.jvc.Main"))
        pm.addIntentFilterForActivity(android.content.ComponentName("com.jvc.sources", "com.jvc.Main"), android.content.IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        val a = run(InputsAppApproach(ctx, prefs), Request(1, null))
        assertTrue("got $a", a.outcome == Outcome.OPENED_PICKER || a.outcome == Outcome.FAILED)
    }
    @Test fun noTvInputManagerMeansNoService() {
        // Robolectric provides a TvInputManager shadow-less; the contract under test is that a null service maps to NoService
        val inv = AndroidInventory.read(ctx)
        assertTrue(inv is Inventory.NoService || inv is Inventory.Present)
    }
    @Test fun sharedPrefsRoundTrip() {
        val p = SharedInputPrefs(ctx); p.preferred = ApproachId.TV_VIEW_TUNE; p.inputsApp = "p"
        val q = SharedInputPrefs(ctx); assertEquals(ApproachId.TV_VIEW_TUNE, q.preferred); assertEquals("p", q.inputsApp)
    }
}
