package com.uobidah.madridtv.matchnotifications.ui

import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.matchnotifications.Moment
import com.uobidah.madridtv.matchnotifications.MomentKind
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Not a behaviour test: it writes the frames of the four card states to a file so the harness renderer draws exactly
 * what the layout produces. Kept in the suite because a render that is not produced by the real layout proves nothing.
 */
class CardHarnessTest {
    private val widths = mapOf(
        "2 - 1" to 215.7, "90+5'" to 249.1,
        "ريال مدريد — أتلتيكو بيلباو" to 1168.9,
        "فينيسيوس جونيور" to 785.9, "محمود صلاح" to 529.2, "هدف" to 235.7
    )

    private val metrics = object : TextMetrics {
        override fun width(text: String, size: Float, role: PlacedText.Role): Float =
            (widths[text] ?: 500.0).toFloat() * size / 100f
    }

    private fun goal(name: String) = Goal(name, Side.HOME, 67, null, "normal", null, null, GoalState.CONFIRMED)

    private fun moment(goals: List<Goal>, minute: String?, homeSlug: String?, awaySlug: String?) = Moment(
        key = "k|END", kind = MomentKind.END, matchKey = "k",
        homeAr = "ريال مدريد", awayAr = "أتلتيكو بيلباو", competitionAr = null,
        homeSlug = homeSlug, awaySlug = awaySlug, kickoffUtcMs = 1_800_000_000_000L,
        scoreHome = 2, scoreAway = 1, minuteAr = minute, goals = goals
    )

    private fun text(t: PlacedText?) = t?.let {
        """{"text":"${it.text}","size":${it.size},"x":${it.x},"y":${it.y},"align":"${it.align}"}"""
    } ?: "null"

    private fun frameJson(name: String, f: CardFrame): String {
        val crests = f.crests.joinToString(",") {
            """{"side":"${it.side}","cx":${it.cx},"cy":${it.cy},"r":${it.r}}"""
        }
        val people = f.people.joinToString(",") { p ->
            val photo = p.photo?.let { """{"cx":${it.cx},"cy":${it.cy},"r":${it.r}}""" } ?: "null"
            """{"photo":$photo,"name":${text(p.name)},"tag":${text(p.tag)}}"""
        }
        val divider = f.divider?.let { """{"x1":${it.x1},"y":${it.y},"x2":${it.x2}}""" } ?: "null"
        return """{"name":"$name","width":${f.width},"height":${f.height},"radius":${f.radius},"stroke":${f.stroke},""" +
            """"accent":{"x":${f.accent.x},"y":${f.accent.y},"w":${f.accent.w},"h":${f.accent.h},"r":${f.accent.radius}},""" +
            """"score":${text(f.score)},"minute":${text(f.minute)},"crests":[$crests],""" +
            """"clubs":${text(f.clubs)},"divider":$divider,"more":${text(f.more)},"people":[$people]}"""
    }

    @Test fun writesTheFourCardStatesForTheHarness() {
        val one = listOf(goal("فينيسيوس جونيور"))
        val two = listOf(goal("فينيسيوس جونيور"), goal("محمود صلاح"))
        val states = listOf(
            "default" to moment(one, "90+5'", "real-madrid", "atletico-bilbao"),
            "no-crest" to moment(one, "90+5'", null, null),
            "no-minute" to moment(one, null, "real-madrid", "atletico-bilbao"),
            "two-scorers" to moment(two, "90+5'", "real-madrid", "atletico-bilbao"),
            "three-scorers" to moment(two + goal("لوكاس فاسكيز"), "90+5'", "real-madrid", "atletico-bilbao")
        )
        val json = states.joinToString(",\n") { (name, m) ->
            frameJson(name, CardLayout.layout(m, "2 - 1", 1.5f, metrics))
        }
        val out = File("/tmp/card-frames.json")
        out.writeText("[\n$json\n]\n")
        assertTrue(out.length() > 100)
    }
}
