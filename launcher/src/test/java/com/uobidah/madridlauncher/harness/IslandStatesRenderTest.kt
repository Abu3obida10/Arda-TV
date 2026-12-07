package com.uobidah.madridlauncher.harness

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.uobidah.madridlauncher.data.Goal
import com.uobidah.madridlauncher.data.IslandState
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.MatchJson
import com.uobidah.madridlauncher.data.Scorer
import com.uobidah.madridlauncher.data.TeamSide
import com.uobidah.madridlauncher.ui.sections.IslandCard
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import com.uobidah.madridlauncher.ui.sections.scoreText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The island's ten states, one PNG each, drawn from the served feed.
 *
 * Every number and name here comes from `/downloads/match_center.json` and a
 * live tick shaped like the publisher's (`events[]`, `type: goal`, `assist_name`).
 * The two states the feed cannot produce yet (substitution, card) are drawn from
 * the reference cards so the shape can be reviewed; they are never reachable in
 * the app until the feed sends those event types.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class IslandStatesRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out = File("/downloads/madrid-launcher/launcher/build/screenshots")

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
        com.uobidah.madridlauncher.ui.theme.Tokens.install(
            File("/downloads/madrid-launcher/design/tokens.json").readText(),
        )
        out.mkdirs()
    }

    private fun info(): MatchInfo {
        val rows = MatchJson.matchList(File("/downloads/match_center.json").readText())
        assertTrue("no rows in the served centre", rows.isNotEmpty())
        // Prefer a live row with scorers on both sides: the island's bodies are
        // built from them.
        return rows.firstOrNull { r ->
            r.status == "live" && r.scorersHome.isNotEmpty() && r.scorersAway.isNotEmpty()
        } ?: rows.first { it.scorersHome.isNotEmpty() && it.scorersAway.isNotEmpty() }
    }

    private fun tickJson(info: MatchInfo, withAssist: Boolean): String {
        val homePhoto = info.scorersHome.firstOrNull()?.photo
        val awayPhoto = info.scorersAway.firstOrNull()?.photo
        val assist = if (withAssist) "\"assist_name\":\"${info.scorersAway.first().name}\"" else "\"assist_name\":null"
        return """
        {"matches":{"${info.key}":{
          "status":"LIVE","minute":90,"minute_text":"90'","home_goals":2,"away_goals":1,
          "events":[
            {"seq":1,"type":"goal","minute":12,"team":"home",
             "player_name":"${info.scorersHome.first().name}","player_photo":"${homePhoto ?: ""}",
             "assist_name":null},
            {"seq":2,"type":"goal","minute":67,"team":"away",
             "player_name":"${info.scorersAway.first().name}","player_photo":"${awayPhoto ?: ""}",
             "assist_name":null},
            {"seq":3,"type":"goal","minute":90,"team":"home",
             "player_name":"${info.scorersHome.last().name}","player_photo":"${info.scorersHome.last().photo ?: ""}",
             $assist}
          ]}}}
        """.trimIndent()
    }

    private val current = androidx.compose.runtime.mutableStateOf<IslandState?>(null)

    private fun mount() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(
                        Modifier.fillMaxSize().background(Color(0xFF060A14)),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        val s = current.value
                        if (s != null) Box(Modifier.padding(top = 8.dp)) { IslandCard(s) }
                    }
                }
            }
        }
    }

    private fun render(name: String, state: IslandState) {
        current.value = state
        compose.waitForIdle()
        Thread.sleep(350)
        compose.waitForIdle()
        val bmp = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        val crop = Bitmap.createBitmap(bmp, 420, 0, 1080, 620)
        val f = File(out, "island-$name.png")
        f.outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("ISLAND $name -> ${f.absolutePath} ${f.length()} bytes")
    }

    @Test
    fun tenStates() {
        val info = info()
        val tick = MatchJson.liveTick(tickJson(info, withAssist = true), info.key)
            ?: error("the live tick did not parse")
        mount()
        println("ISLAND match=${info.home.name} vs ${info.away.name} key=${info.key} goals=${tick.goals.size}")

        // 1 goal, with the assist the feed names
        val goal = tick.goals.last()
        render("1-goal", IslandState.GoalMoment(info, tick, goal))
        // 1b goal before the scorer's name lands (the feed's real order)
        render("1b-goal-pending", IslandState.GoalMoment(info, tick, goal.copy(player = null, photo = null, assist = null)))
        // 2 collapsed
        render("2-collapsed", IslandState.Collapsed(info, tick))
        // 3 kickoff
        render("3-kickoff", IslandState.Pre(info))
        // 4 half time: not produced by the feed yet, shape only
        render("4-halftime", IslandState.HalfTime(info, tick.copy(status = "HT", minute = 45)))
        // 5 full time
        render("5-fulltime", IslandState.FullTime(info, tick.copy(status = "FT", minute = 90)))
        // 5b the feed names three goals for a side the score says has two: the
        // card shows what the score permits and the extra stays out of it.
        val crowded = tick.copy(
            goals = tick.goals + tick.goals.first().copy(minute = 30, player = info.scorersHome.last().name),
        )
        render("5b-log-cap", IslandState.FullTime(info, crowded.copy(status = "FT", minute = 90)))
        // 6 substitution: shape only, no source
        val outPlayer = info.scorersHome.first()
        val inPlayer = (info.scorersHome.drop(1) + info.scorersAway).first { it.name != outPlayer.name }
        render(
            "6-substitution",
            IslandState.Substitution(
                info = info, home = true, minute = 78,
                outName = outPlayer.name, outPhoto = outPlayer.photo,
                inName = inPlayer.name, inPhoto = inPlayer.photo,
            ),
        )
        // 7 full time with the scorer list
        render("7-summary", IslandState.Summary(info, tick.copy(status = "FT", minute = 90)))
        // 9 prayer
        render("9-prayer", IslandState.Prayer("حان الآن وقت صلاة الفجر", "أذان الفجر"))
        // 10 card: shape only, no source
        render(
            "10-card",
            IslandState.Caution(
                info = info, home = true, minute = 71,
                player = info.scorersHome.first().name, photo = info.scorersHome.first().photo,
            ),
        )
    }

    @Test
    fun stateEightTopStrip() {
        // The strip the island shares: the clock, the countdown and the radio
        // sit in it too, so the pill must not own the row.
        val info = info()
        val tick = MatchJson.liveTick(tickJson(info, withAssist = false), info.key)!!
        mount()
        render("8-strip-collapsed", IslandState.Collapsed(info, tick))
    }

    /**
     * The number beside each crest is that team's own goals. The row is drawn
     * left to right with the away crest on the left, so the score text has to
     * carry the away goals first; if it ever flips, this fails instead of the
     * frame going out.
     */
    @Test
    fun scoreSitsBesideItsTeam() {
        // Half time in the harness fixture: home named one goal by 45, away none.
        assertEquals("0 - 1", scoreText(1, 0))
        // Full time: home two, away one.
        assertEquals("1 - 2", scoreText(2, 1))
        // An unknown side removes the field rather than drawing a dash.
        assertEquals("", scoreText(null, 1))
        assertEquals("", scoreText(2, null))
    }
}
