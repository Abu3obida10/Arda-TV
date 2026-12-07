package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.LauncherMode
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The same home screen on a phone held in landscape: 800x360dp at xxhdpi,
 * which is 2400x1080 px. The activity is locked to sensorLandscape and the
 * composition is drawn once in a 1920x1080 design space then scaled to fit, so
 * this render proves the same picture, smaller, with letterboxing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w800dp-h360dp-xxhdpi")
class PhoneLayoutTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun phoneHome() = render("10-phone-home") {
        HomeScreen(apps = demoApps, mode = LauncherMode.REPLACEMENT_HOME)
    }

    private val real: List<com.uobidah.madridlauncher.data.MatchInfo> by lazy {
        com.uobidah.madridlauncher.data.CrestBook.set(java.io.File("/downloads/team_crests.json").readText())
        com.uobidah.madridlauncher.data.StatsBook.rawOverride = java.io.File("/downloads/match_stats.json").readText()
        com.uobidah.madridlauncher.data.MatchJson.matchList(java.io.File("/downloads/match_center.json").readText())
    }
    private fun upcoming() = real.filter { it.kickoff?.isAfter(java.time.Instant.now().minusSeconds(10800)) == true }
        .sortedBy { it.kickoff ?: java.time.Instant.MAX }

    @Test fun drawer() = render("11-phone-drawer") { HomeScreen(apps = demoApps, initialOverlay = com.uobidah.madridlauncher.ui.Overlay.DRAWER) }
    @Test fun apps() = render("12-phone-apps") { HomeScreen(apps = demoApps, initialOverlay = com.uobidah.madridlauncher.ui.Overlay.APPS) }
    @Test fun allMatches() = render("13-phone-all-matches") { HomeScreen(apps = demoApps, allMatches = real, initialScreen = "كل المباريات") }
    @Test fun allMatchesEmpty() = render("13b-phone-all-matches-empty") { HomeScreen(apps = demoApps, initialScreen = "كل المباريات") }
    @Test fun detail() = render("14-phone-detail") { HomeScreen(apps = demoApps, allMatches = real, initialScreen = "كل المباريات", initialDetail = real.firstOrNull { it.scorersHome.size + it.scorersAway.size >= 3 && it.status == "finished" } ?: upcoming().first()) }
    @Test fun iptv() = render("15-phone-iptv") { HomeScreen(apps = demoApps, allMatches = real, initialScreen = "IPTV") }
    @Test fun empty() = render("16-phone-empty-hisn") { HomeScreen(apps = demoApps, initialScreen = "حصن المسلم") }
    @Test fun homeWithFeed() = render("17-phone-home-feed") {
        val slots = com.uobidah.madridlauncher.data.followedSlots(real, java.time.Instant.now())
        println("SLOTS " + slots.joinToString { "${it.clubId}:${it.match?.home?.name}-${it.match?.away?.name}:${it.match?.status}" })
        HomeScreen(apps = demoApps, slots = slots, allMatches = real)
    }
    @Test fun homeEmptyClub() = render("18-phone-home-empty-club") {
        val noReal = real.filter { it.home.fotmobId != 8633 && it.away.fotmobId != 8633 }
        val slots = com.uobidah.madridlauncher.data.followedSlots(noReal, java.time.Instant.now())
        HomeScreen(apps = demoApps, slots = slots, allMatches = noReal)
    }
    @Test fun crestMisses() {
        val teams = real.flatMap { listOf(it.home, it.away) }.distinctBy { it.ysId }
        val miss = teams.filter { it.crestUrl == null }
        println("CRESTS teams=${teams.size} miss=${miss.size} " + miss.take(6).joinToString { it.name })
    }
    @Test fun detailWithStats() = render("19-phone-detail-stats") {
        val m = real.first { it.status == "finished" && it.scorersHome.isNotEmpty() && com.uobidah.madridlauncher.data.StatsBook.parse(com.uobidah.madridlauncher.data.StatsBook.rawOverride!!, com.uobidah.madridlauncher.data.StatsBook.key(it)).size >= 5 }
        HomeScreen(apps = demoApps, allMatches = real, initialScreen = "كل المباريات", initialDetail = m)
    }
    @Test fun detailNoStats() = render("20-phone-detail-nostats") {
        val m = real.first { com.uobidah.madridlauncher.data.StatsBook.parse(com.uobidah.madridlauncher.data.StatsBook.rawOverride!!, com.uobidah.madridlauncher.data.StatsBook.key(it)).isEmpty() && it.status != "not_started" }
        HomeScreen(apps = demoApps, allMatches = real, initialScreen = "كل المباريات", initialDetail = m)
    }
    @Test fun slotsAreThePinnedClubs() {
        val slots = com.uobidah.madridlauncher.data.followedSlots(real, java.time.Instant.now())
        org.junit.Assert.assertEquals(listOf(101745, 10260, 8633), slots.map { it.clubId })
        slots.forEach { sl ->
            val m = sl.match!!
            org.junit.Assert.assertTrue(m.home.fotmobId == sl.clubId || m.away.fotmobId == sl.clubId)
        }
        org.junit.Assert.assertEquals(3, slots.map { it.match!!.key }.distinct().size)
        val noReal = real.filter { it.home.fotmobId != 8633 && it.away.fotmobId != 8633 }
        val s2 = com.uobidah.madridlauncher.data.followedSlots(noReal, java.time.Instant.now())
        org.junit.Assert.assertEquals(3, s2.size)
        org.junit.Assert.assertNull(s2[2].match)
    }

    private fun render(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    content()
                }
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 2400, 1080)
        RenderHarness.assertRendered(bitmap, name)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    private val demoApps = listOf(
        AppEntry("com.example.one", "شاهد"),
        AppEntry("com.example.two", "نتفليكس"),
        AppEntry("com.example.three", "يوتيوب"),
        AppEntry("com.example.four", "المتصفح"),
    )
}
