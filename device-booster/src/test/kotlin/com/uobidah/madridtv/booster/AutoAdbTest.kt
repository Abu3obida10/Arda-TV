package com.uobidah.madridtv.booster

import kotlin.test.*
import kotlin.test.Test

class AutoAdbTest {
    private val on = AutoConfig()
    private fun d(c: AutoConfig = on, t: AutoTrigger = AutoTrigger.LAUNCHER_OPENED, last: Long? = null, now: Long = 10_000_000L,
                  usage: Boolean = true, media: Boolean = false, avail: Long = 900 * MB, total: Long = 2000 * MB) =
        AutoPolicy.decide(c, t, last, now, usage, media, avail, total)
    private val MB = 1048576L

    @Test fun runsOnOpen() = assertTrue(d() is AutoPolicy.Decision.Run)
    @Test fun offMeansSkip() = assertTrue(d(on.copy(enabled = false)) is AutoPolicy.Decision.Skip)
    @Test fun defaultsAre30MinAndThresholds() {
        assertEquals(30, on.everyMinutes); assertEquals(15, on.lowRamPct); assertEquals(400, on.lowRamMb); assertTrue(on.enabled)
    }
    @Test fun lowRamByMbOrPct() {
        assertTrue(AutoPolicy.isLowRam(300 * MB, 2000 * MB, on))   // < 400MB
        assertTrue(AutoPolicy.isLowRam(450 * MB, 4000 * MB, on))   // < 15% of 4000MB = 600MB
        assertFalse(AutoPolicy.isLowRam(900 * MB, 2000 * MB, on))
    }
    @Test fun lowRamTriggerOnlyWhenLow() {
        assertTrue(d(t = AutoTrigger.LOW_RAM, avail = 900 * MB) is AutoPolicy.Decision.Skip)
        assertTrue(d(t = AutoTrigger.LOW_RAM, avail = 300 * MB) is AutoPolicy.Decision.Run)
        assertTrue(d(t = AutoTrigger.LOW_RAM, avail = 300 * MB, usage = false) is AutoPolicy.Decision.Skip)
    }
    @Test fun openRateLimitedTo5Min() {
        assertTrue(d(last = 10_000_000L - 4 * 60_000L) is AutoPolicy.Decision.Skip)
        assertTrue(d(last = 10_000_000L - 6 * 60_000L) is AutoPolicy.Decision.Run)
    }
    @Test fun timerIntervalOptions() {
        for (m in listOf(15, 30, 60)) assertEquals(m, on.copy(everyMinutes = m).timerMinutes)
        assertEquals(0, on.copy(everyMinutes = 0).timerMinutes)
    }
    @Test fun timerNeedsUsageAccess() {
        assertTrue(d(t = AutoTrigger.TIMER, usage = false) is AutoPolicy.Decision.Skip)
        assertTrue(d(t = AutoTrigger.TIMER, usage = true) is AutoPolicy.Decision.Run)
    }
    @Test fun openAllowedWithoutUsageAccess() = assertTrue(d(usage = false) is AutoPolicy.Decision.Run)
    @Test fun mediaSkips() = assertTrue(d(media = true) is AutoPolicy.Decision.Skip)

    @Test fun adbRejectsInjection() {
        assertNull(AdbHelper.disableCommand("com.a.b; rm -rf /"))
        assertNull(AdbHelper.disableCommand("com.a.b && x"))
        assertNull(AdbHelper.enableCommand("nodots"))
        assertEquals("adb shell pm disable-user --user 0 com.vendor.ads", AdbHelper.disableCommand("com.vendor.ads"))
        assertEquals("adb shell pm enable --user 0 com.vendor.ads", AdbHelper.enableCommand("com.vendor.ads"))
        assertEquals("com.a.b", AdbHelper.script(listOf("bad pkg", "com.a.b")).substringAfterLast(' '))
    }

    @Test fun riskClassification() {
        assertEquals(Risk.DANGEROUS, SystemRisk.riskOf("com.mediatek.tvinput"))
        assertEquals(Risk.DANGEROUS, SystemRisk.riskOf("com.vendor.hdmicec"))
        assertEquals(Risk.DANGEROUS, SystemRisk.riskOf("com.x.audioservice"))
        assertEquals(Risk.DANGEROUS, SystemRisk.riskOf("com.x.tuner"))
        assertEquals(Risk.DANGEROUS, SystemRisk.riskOf("com.x.leanbackshortcuts"))
        assertEquals(Risk.DANGEROUS, SystemRisk.riskOf("com.x.plain", setOf("com.x.plain")))
        assertEquals(Risk.SAFE, SystemRisk.riskOf("com.vendor.adservice"))
    }
    @Test fun hardBlocksNeverUnlockedByConfirm() {
        val self = AppInfo("com.madrid.launcher", "L", true)
        val player = AppInfo("com.madrid.player", "P", true)
        val gms = AppInfo("com.google.android.gms", "G", true)
        val kb = AppInfo("com.x.kb", "K", true, roles = setOf(Role.IME))
        val host = setOf("com.madrid.player")
        assertEquals(SkipReason.SELF, SystemRisk.hardBlock(self, self.pkg, host))
        assertEquals(SkipReason.HOST_PROTECTED, SystemRisk.hardBlock(player, self.pkg, host))
        assertEquals(SkipReason.CRITICAL_PACKAGE, SystemRisk.hardBlock(gms, self.pkg, host))
        assertEquals(SkipReason.CRITICAL_ROLE, SystemRisk.hardBlock(kb, self.pkg, host))
        val e = SystemAppEntry(player, Risk.SAFE, null, null, false, SkipReason.HOST_PROTECTED)
        assertEquals(Outcome.PROTECTED, SystemRisk.gate(e, setOf(player.pkg)))
    }
    @Test fun dangerousNeedsExplicitConfirm() {
        val a = AppInfo("com.x.tvinput", "T", true)
        val e = SystemAppEntry(a, Risk.DANGEROUS, null, null, false, null)
        assertEquals(Outcome.CONFIRM_NEEDED, SystemRisk.gate(e, emptySet()))
        assertNull(SystemRisk.gate(e, setOf("com.x.tvinput")))
        assertNull(SystemRisk.gate(e.copy(risk = Risk.SAFE), emptySet()))
    }
}
