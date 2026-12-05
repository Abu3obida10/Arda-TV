package com.uobidah.madridtv.booster

import kotlin.test.*

class BoostEngineTest {
    private val self = "com.uobidah.madridtv"
    private val now = 1_000_000_000L
    private fun a(p: String, sys: Boolean = false, cat: AppCategory = AppCategory.OTHER, roles: Set<Role> = emptySet()) =
        AppInfo(p, p, sys, cat, roles, now - 3_600_000L)

    private class Fake(
        val apps: List<AppInfo>, var running: Set<String>?, var fg: String? = null, var media: Boolean = false,
        var memBefore: MemSnapshot? = MemSnapshot(1000L shl 20, 100L shl 20), val freeAfterKill: Long = 150L shl 20,
        val denyAll: Boolean = false, val stayAlive: Set<String> = emptySet(), val hideProcs: Boolean = false,
    ) : AppSource, ProcessProbe, MemoryProbe, Killer, PlayState {
        val killed = mutableListOf<String>()
        override fun installedApps() = apps
        override fun runningPackages() = if (hideProcs) null else running
        override fun snapshot() = if (killed.isEmpty()) memBefore else memBefore?.copy(availBytes = freeAfterKill)
        override fun kill(pkg: String): KillCall {
            if (denyAll) return KillCall.Denied("no perm")
            killed += pkg; if (pkg !in stayAlive) running = running?.minus(pkg); return KillCall.Sent
        }
        override fun foregroundPackage() = fg
        override fun mediaActive() = media
        override fun usageAccess() = true
    }

    private fun engine(f: Fake) = BoostEngine(self, f, f, f, f, f) { now }

    @Test fun protectedPackagesNeverReachKiller() {
        val f = Fake(listOf(a(self), a("com.android.settings"), a("com.google.android.gms"), a("com.mediatek.x"),
            a("com.p.player", cat = AppCategory.VIDEO), a("com.kb", roles = setOf(Role.IME)), a("com.fg"), a("com.mine"), a("com.junk")),
            running = setOf("com.junk", "com.fg"), fg = "com.fg", media = true)
        val run = engine(f).boost(setOf("com.mine"))
        assertTrue(run is BoostRun.Done)
        assertEquals(listOf("com.junk"), f.killed)
    }

    @Test fun freedIsMeasuredAndVerifiedWhenProcessesVisible() {
        val f = Fake(listOf(a("com.junk"), a("com.idle")), running = setOf("com.junk"))
        val r = (engine(f).boost(emptySet()) as BoostRun.Done).report
        assertTrue(r.verified)
        assertEquals(50L shl 20, r.freedBytes)
        assertEquals(Outcome.CONFIRMED_STOPPED, r.results.first { it.app.pkg == "com.junk" }.outcome)
        assertEquals(Outcome.NOT_RUNNING, r.results.first { it.app.pkg == "com.idle" }.outcome)
    }

    @Test fun neverClaimsClosedWhenProcessesHidden() {
        val f = Fake(listOf(a("com.junk")), running = setOf("com.junk"), hideProcs = true)
        val r = (engine(f).boost(emptySet()) as BoostRun.Done).report
        assertFalse(r.verified)
        assertTrue(r.results.all { it.outcome == Outcome.REQUESTED_UNVERIFIED })
        val ui = BoosterUiMapper.map(BoostRun.Done(r))
        assertTrue(ui.closedRows.none { it.closed })
        assertNotNull(ui.verifyNote)
    }

    @Test fun stillRunningIsReportedHonestly() {
        val f = Fake(listOf(a("com.stubborn")), running = setOf("com.stubborn"), stayAlive = setOf("com.stubborn"))
        val r = (engine(f).boost(emptySet()) as BoostRun.Done).report
        assertEquals(Outcome.STILL_RUNNING, r.results.single().outcome)
    }

    @Test fun deniedMapsToNeedsPermission() {
        val f = Fake(listOf(a("com.junk")), running = setOf("com.junk"), denyAll = true)
        val r = (engine(f).boost(emptySet()) as BoostRun.Done).report
        assertEquals(Outcome.NEEDS_PERMISSION, r.results.single().outcome)
    }

    @Test fun noMemoryReadingKillsNothingAndShowsAbsent() {
        val f = Fake(listOf(a("com.junk")), running = setOf("com.junk"), memBefore = null)
        val run = engine(f).boost(emptySet())
        assertTrue(run is BoostRun.NoMemoryReading)
        assertTrue(f.killed.isEmpty())
        val ui = BoosterUiMapper.map(run)
        assertNull(ui.numbers.freedMb)
    }

    @Test fun nothingToCloseWhenOnlyProtected() {
        val f = Fake(listOf(a(self), a("com.android.x")), running = emptySet())
        assertEquals(BoostRun.NothingToClose, engine(f).boost(emptySet()))
    }

    @Test fun freedNeverNegativeOnScreen() {
        val f = Fake(listOf(a("com.junk")), running = setOf("com.junk"), freeAfterKill = 50L shl 20)
        val ui = BoosterUiMapper.map(engine(f).boost(emptySet()))
        assertEquals("0", ui.numbers.freedMb)
    }

    @Test fun everyAppListedNoTruncation() {
        val apps = (1..40).map { a("com.junk.app$it") } + listOf(a("com.android.x"), a(self))
        val f = Fake(apps, running = apps.map { it.pkg }.toSet())
        val ui = BoosterUiMapper.map(engine(f).boost(emptySet()))
        assertEquals(40, ui.closedRows.size)
        assertEquals(2, ui.skippedRows.size)
        assertTrue(ui.closedRows.all { it.status.isNotBlank() && it.title.isNotBlank() })
    }

    @Test fun adhanWindowStopsAutoRun() {
        val d = AutoPolicy.decide(AutoConfig(), AutoTrigger.LAUNCHER_OPENED, null, now, true, false, 10, 1000, noRunWindow = true)
        assertTrue(d is AutoPolicy.Decision.Skip)
    }

    @Test fun lateForegroundChangeIsRespected() {
        val f = object : PlayState by Fake(emptyList(), null) {
            var calls = 0
            override fun foregroundPackage() = if (++calls > 1) "com.junk" else null
        }
        val base = Fake(listOf(a("com.junk")), running = setOf("com.junk"))
        val e = BoostEngine(self, base, base, base, base, f) { now }
        e.boost(emptySet())
        assertTrue(base.killed.isEmpty())
    }
}
