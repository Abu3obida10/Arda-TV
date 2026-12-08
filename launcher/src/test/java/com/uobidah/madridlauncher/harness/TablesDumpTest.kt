package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.feature.tables.ScorersSection
import com.uobidah.madridlauncher.feature.tables.StandingsSection
import com.uobidah.madridlauncher.feature.tables.TablesRepository
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** ترتيب البطولات and الهدافون, drawn from the feed's own two files. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class TablesDumpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
    }

    private fun settle() {
        repeat(35) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            Thread.sleep(50)
        }
    }

    private fun dump(name: String) {
        settle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    private fun screen(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.fillMaxSize().background(com.uobidah.madridlauncher.ui.theme.NavyDeep)) { content() }
                }
            }
        }
    }

    private fun standingsRaw(): String =
        RuntimeEnvironment.getApplication().assets.open("competition_standings.json")
            .use { it.reader(Charsets.UTF_8).readText() }

    private fun scorersRaw(): String =
        RuntimeEnvironment.getApplication().assets.open("competition_scorers.json")
            .use { it.reader(Charsets.UTF_8).readText() }

    @Test
    fun standingsTable() {
        val all = TablesRepository.parseStandings(standingsRaw())
        // A league table, not a cup group: the widest one the feed carries.
        val pick = all.flatMap { c -> c.tables.map { c to it } }
            .filter { it.second.kind == "league" }
            .maxByOrNull { it.second.rows.size }!!
        println("STANDINGS competitions=" + all.size + " pick=" + pick.first.nameAr +
            " rows=" + pick.second.rows.size)
        screen {
            StandingsSection(
                onExit = {},
                load = { listOf(pick.first) },
            )
        }
        settle()
        compose.onNodeWithText(pick.first.nameAr).performClick()
        dump("screen-standings")
    }

    @Test
    fun scorersList() {
        val all = TablesRepository.parseScorers(scorersRaw())
        val pick = all.maxByOrNull { it.scorers.size }!!
        println("SCORERS competitions=" + all.size + " pick=" + pick.nameAr +
            " rows=" + pick.scorers.size + " assists=" + pick.assists.size)
        screen {
            ScorersSection(
                onExit = {},
                load = { listOf(pick) },
            )
        }
        settle()
        compose.onNodeWithText(pick.nameAr).performClick()
        dump("screen-scorers")
    }

    /**
     * The feed's own crest files, decoded from disk and put in the image cache so
     * the first frame draws them. The bytes are the real PNGs the URLs return.
     */
    private fun installCrests(rows: List<com.uobidah.madridlauncher.feature.tables.StandingRow>) {
        var n = 0
        for (r in rows) {
            val url = r.crest ?: continue
            val id = url.substringAfterLast('/').substringBefore('?')
            val f = java.io.File("src/test/resources/crests/$id.png")
            if (!f.isFile) continue
            val bmp = android.graphics.BitmapFactory.decodeFile(f.absolutePath) ?: continue
            com.uobidah.madridlauncher.data.RemoteImages.prime(url, bmp)
            n++
        }
        println("CREST files primed=" + n)
    }

    /** Which of the owner's competitions land in which state, by name. */
    @Test
    fun statusCounts() {
        val all = TablesRepository.parseStandings(standingsRaw())
        println("HISLIST competitions=" + all.size + " " +
            all.groupingBy { it.status }.eachCount().toSortedMap())
        for (st in listOf("league", "groups", "no_table", "unreachable", "bad_feed_string", "no_competition")) {
            println("HISLIST " + st + " = " + all.filter { it.status == st }.map { it.nameAr })
        }
    }

    @Test
    fun standingsGrid() {
        val all = TablesRepository.parseStandings(standingsRaw())
        println("GRID competitions=" + all.size + " withTable=" + all.count { it.tables.isNotEmpty() })
        screen { StandingsSection(onExit = {}, load = { all }) }
        dump("screen-standings-grid")
    }

    @Test
    fun standingsCrests() {
        val all = TablesRepository.parseStandings(standingsRaw())
        val comp = all.first { it.nameAr == "الدوري الإسباني" }
        installCrests(comp.tables[0].rows)
        println("CRESTS competition=" + comp.nameAr + " rows=" + comp.tables[0].rows.size +
            " withCrest=" + comp.tables[0].rows.count { it.crest != null })
        screen { StandingsSection(onExit = {}, load = { listOf(comp) }) }
        settle()
        compose.onNodeWithText(comp.nameAr).performClick()
        dump("screen-standings-crest")
    }

    private fun stateShot(status: String) {
        val all = TablesRepository.parseStandings(standingsRaw())
        val comp = all.first { it.status == status }
        println("STATE $status -> " + comp.nameAr + " tables=" + comp.tables.size)
        screen { StandingsSection(onExit = {}, load = { listOf(comp) }) }
        settle()
        compose.onNodeWithText(comp.nameAr).performClick()
        dump("screen-table-" + status)
    }

    @Test fun tableStateNoTable() = stateShot("no_table")

    @Test fun tableStateNoCompetition() = stateShot("no_competition")
}
