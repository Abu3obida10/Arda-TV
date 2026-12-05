package com.uobidah.madridtv.booster

import kotlin.test.*
import kotlin.test.Test

class BoostPlannerTest {
    private val now = 1_000_000_000L
    private fun app(p: String, sys: Boolean = false, cat: AppCategory = AppCategory.OTHER,
                    roles: Set<Role> = emptySet(), last: Long? = now - 3_600_000L) =
        AppInfo(p, p, sys, cat, roles, last)

    private fun input(vararg apps: AppInfo, fg: String? = null, media: Boolean = false,
                      usage: Boolean = true, prot: Set<String> = emptySet()) =
        PlanInput(apps.toList(), "com.madridtv.launcher", fg, media, usage, prot, now)

    private fun reason(a: AppInfo, i: PlanInput) = BoostPlanner.skipReason(a, i)

    @Test fun normalUserAppIsCandidate() {
        val p = BoostPlanner.plan(input(app("com.netflix.ninja")))
        assertEquals(listOf("com.netflix.ninja"), p.candidates.map { it.app.pkg })
    }
    @Test fun selfAndForegroundSkipped() {
        val i = input(app("com.madridtv.launcher"), app("com.x.player"), fg = "com.x.player")
        assertEquals(SkipReason.SELF, reason(i.apps[0], i))
        assertEquals(SkipReason.FOREGROUND, reason(i.apps[1], i))
    }
    @Test fun systemAndCriticalSkipped() {
        val i = input(app("com.foo", sys = true), app("com.google.android.gms"),
            app("com.android.vending"), app("com.mediatek.tv"), app("androidx.fake"))
        assertEquals(SkipReason.SYSTEM_APP, reason(i.apps[0], i))
        assertEquals(SkipReason.CRITICAL_PACKAGE, reason(i.apps[1], i))
        assertEquals(SkipReason.CRITICAL_PACKAGE, reason(i.apps[2], i))
        assertEquals(SkipReason.CRITICAL_PACKAGE, reason(i.apps[3], i))
        // "android" prefix must not swallow unrelated names like androidx.fake
        assertNull(reason(i.apps[4], i))
    }
    @Test fun rolesSkipped() {
        for (r in Role.values()) {
            val a = app("com.keyboard", roles = setOf(r))
            assertEquals(SkipReason.CRITICAL_ROLE, reason(a, input(a)))
        }
    }
    @Test fun mediaAppsProtectedOnlyWhileAudioActive() {
        val a = app("com.spotify", cat = AppCategory.AUDIO)
        assertEquals(SkipReason.MEDIA_PLAYING, reason(a, input(a, media = true)))
        assertNull(reason(a, input(a, media = false)))
        val g = app("com.game", cat = AppCategory.GAME)
        assertNull(reason(g, input(g, media = true)))
    }
    @Test fun recentlyUsedSkipped() {
        val a = app("com.recent", last = now - 30_000)
        assertEquals(SkipReason.RECENTLY_USED, reason(a, input(a)))
    }
    @Test fun notRecentOnlyWhenUsageDataAvailable() {
        val none = app("com.old", last = null)
        val stale = app("com.stale", last = now - 48 * 3_600_000L)
        assertEquals(SkipReason.NOT_RECENT, reason(none, input(none, usage = true)))
        assertEquals(SkipReason.NOT_RECENT, reason(stale, input(stale, usage = true)))
        assertNull(reason(none, input(none, usage = false)))
    }
    @Test fun userProtectedWins() {
        val a = app("com.keep")
        assertEquals(SkipReason.USER_PROTECTED, reason(a, input(a, prot = setOf("com.keep"))))
    }
    @Test fun duplicatesCollapsed() {
        val p = BoostPlanner.plan(input(app("com.a"), app("com.a")))
        assertEquals(1, p.candidates.size)
    }
    @Test fun classifyUnverifiedWhenProcessesInvisible() {
        val a = app("com.a")
        val r = BoostPlanner.classify(listOf(a), null, null, emptyMap())
        assertEquals(Outcome.REQUESTED_UNVERIFIED, r[0].outcome)
    }
    @Test fun classifyVerified() {
        val a = app("com.a"); val b = app("com.b"); val c = app("com.c"); val d = app("com.d")
        val r = BoostPlanner.classify(listOf(a, b, c, d), setOf("com.a", "com.b", "com.d"),
            setOf("com.b", "com.d"), mapOf("com.d" to "SecurityException"))
            .associate { it.app.pkg to it.outcome }
        assertEquals(Outcome.CONFIRMED_STOPPED, r["com.a"])
        assertEquals(Outcome.STILL_RUNNING, r["com.b"])
        assertEquals(Outcome.NOT_RUNNING, r["com.c"])
        assertEquals(Outcome.ERROR, r["com.d"])
    }
    @Test fun reportFreedIsMeasuredDelta() {
        val rep = BoostReport(MemSnapshot(1000, 200), MemSnapshot(1000, 350), emptyList(), emptyList(), false)
        assertEquals(150, rep.freedBytes)
        assertEquals(800, rep.before.usedBytes)
    }

    // ---- مسارات جديدة ----
    @Test fun systemAppCandidateOnlyWhenAllowed() {
        val a = app("com.vendor.adservice", sys = true)
        assertEquals(SkipReason.SYSTEM_APP, reason(a, input(a)))
        val i = input(a).copy(allowSystemApps = true)
        assertNull(reason(a, i))
    }
    @Test fun criticalStaysBlockedEvenWhenSystemAllowed() {
        val gms = app("com.google.android.gms", sys = true)
        val kb = app("com.x.keyboard", sys = true, roles = setOf(Role.IME))
        val i = input(gms, kb).copy(allowSystemApps = true)
        assertEquals(SkipReason.CRITICAL_PACKAGE, reason(gms, i))
        assertEquals(SkipReason.CRITICAL_ROLE, reason(kb, i))
    }
    @Test fun securityExceptionIsNeedsPermission() {
        val a = app("com.a.b")
        val r = BoostPlanner.classify(listOf(a), setOf("com.a.b"), setOf("com.a.b"), mapOf("com.a.b" to "SecurityException"), setOf("com.a.b"))
        assertEquals(Outcome.NEEDS_PERMISSION, r.single().outcome)
    }
    @Test fun confirmedOnlyWhenPidGone() {
        val a = app("com.a.b")
        assertEquals(Outcome.CONFIRMED_STOPPED, BoostPlanner.classify(listOf(a), setOf("com.a.b"), emptySet(), emptyMap()).single().outcome)
        assertEquals(Outcome.STILL_RUNNING, BoostPlanner.classify(listOf(a), setOf("com.a.b"), setOf("com.a.b"), emptyMap()).single().outcome)
        assertEquals(Outcome.REQUESTED_UNVERIFIED, BoostPlanner.classify(listOf(a), null, null, emptyMap()).single().outcome)
    }
    @Test fun hideWithoutDeviceOwnerNeverSaysHidden() {
        val a = app("com.a.b")
        val r = BoostPlanner.classifyHide(listOf(a), false, mapOf("com.a.b" to true), mapOf("com.a.b" to true), emptyMap())
        assertEquals(Outcome.NEEDS_PERMISSION, r.single().outcome)
    }
    @Test fun hiddenNeedsReadBackConfirmation() {
        val a = app("com.a.b")
        assertEquals(Outcome.HIDDEN, BoostPlanner.classifyHide(listOf(a), true, mapOf("com.a.b" to true), mapOf("com.a.b" to true), emptyMap()).single().outcome)
        assertEquals(Outcome.ERROR, BoostPlanner.classifyHide(listOf(a), true, mapOf("com.a.b" to true), mapOf("com.a.b" to false), emptyMap()).single().outcome)
        assertEquals(Outcome.ERROR, BoostPlanner.classifyHide(listOf(a), true, mapOf("com.a.b" to false), emptyMap(), emptyMap()).single().outcome)
    }

    // الأذان والراديو والمشغل كلهم جوه حزمة اللانشر (com.uobidah.madrid): لازم تفضل SELF حتى لو نظام وحتى لو allowSystemApps.
    @Test fun ownPackageNeverCandidateEvenWithSystemAllowed() {
        val self = "com.uobidah.madrid"
        val a = app(self, sys = true, cat = AppCategory.AUDIO)
        val i = PlanInput(listOf(a), self, null, false, true, emptySet(), now, allowSystemApps = true)
        assertEquals(SkipReason.SELF, reason(a, i))
        assertTrue(BoostPlanner.plan(i).candidates.isEmpty())
        assertEquals(SkipReason.SELF, SystemRisk.hardBlock(a, self, emptySet()))
    }

    @Test fun planNeverContainsForegroundOrSelfWhenMixed() {
        val self = "com.uobidah.madrid"
        val apps = listOf(app(self), app("com.x.player", cat = AppCategory.VIDEO), app("com.old.app"), app("com.mediatek.x"))
        val plan = BoostPlanner.plan(PlanInput(apps, self, "com.x.player", true, true, emptySet(), now))
        assertEquals(listOf("com.old.app"), plan.candidates.map { it.app.pkg })
        assertEquals(3, plan.skipped.size)
    }

    @Test fun nothingReportedClosedWhenProcessesInvisible() {
        val t = listOf(app("com.a"), app("com.b"))
        val r = BoostPlanner.classify(t, null, null, emptyMap())
        assertTrue(r.all { it.outcome == Outcome.REQUESTED_UNVERIFIED })
    }
}
