package com.uobidah.madridtv.screensettings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BaselineTest {
    private data class B(val section: String, val part: String, val toggle: String?)

    /**
     * One baseline, one path. There used to be a second copy at the module's parent, and it had drifted: it was missing a
     * toggle and named a part the board no longer has, so whichever copy the working directory happened to pick decided
     * whether this test told the truth.
     */
    private fun baselineFile(): File = File("src/test/resources/settings-baseline-v2.txt")

    /** Baseline toggles replaced by a multi-value setting: the big-island switch is now the ISLAND_SIZE choice. */
    private val superseded = setOf("الحجم الكبير")

    private fun parse(): List<B> {
        var s = ""; var p = ""
        val out = ArrayList<B>()
        baselineFile().readLines(Charsets.UTF_8).filter { it.isNotBlank() }.forEach { l ->
            val t = l.trim()
            when {
                t.startsWith("section ") -> s = t.removePrefix("section ")
                t.startsWith("part ") -> { p = t.removePrefix("part "); out.add(B(s, p, null)) }
                t.startsWith("toggle ") -> out.add(B(s, p, t.removePrefix("toggle ")))
                else -> error("unparsed baseline line: $l")
            }
        }
        return out
    }

    @Test fun boardHasEveryBaselineSectionPartAndToggleInOrder() {
        val want = parse().filter { it.toggle !in superseded }
        val got = ArrayList<B>()
        Board.sections.forEach { s ->
            s.parts.forEach { p ->
                got.add(B(s.id.name.lowercase(), p.titleAr, null))
                p.entries.filterIsInstance<Entry.Switch>().forEach { got.add(B(s.id.name.lowercase(), p.titleAr, it.key.labelAr)) }
            }
        }
        assertEquals(want, got)
    }

    @Test fun baselineToggleCountIsMatchedByKeyCount() {
        assertEquals(parse().count { it.toggle != null && it.toggle !in superseded }, SettingKey.values().size)
    }

    @Test fun everyKeyHasAUniqueIdAndANamedReader() {
        val ids = SettingKey.values().map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        SettingKey.values().forEach { k ->
            assertTrue("${k.name} has no reader symbol", k.reader.symbol.isNotBlank())
            assertTrue("${k.name} id is not section.name", k.id.matches(Regex("[a-z]+\\.[a-z_]+")))
        }
        ChoiceKey.values().forEach { k ->
            assertTrue("${k.name} has no reader symbol", k.reader.symbol.isNotBlank())
            assertTrue("${k.name} needs at least two values", k.values.size >= 2)
            assertEquals(k.values.size, k.values.map { it.id }.toSet().size)
            assertTrue(k.default in k.values)
        }
        assertEquals((SettingKey.values().map { it.id } + ChoiceKey.values().map { it.id }).size, (SettingKey.values().map { it.id } + ChoiceKey.values().map { it.id }).toSet().size)
        val symbols = SettingKey.values().map { it.reader.consumer to it.reader.symbol } + ChoiceKey.values().map { it.reader.consumer to it.reader.symbol }
        assertEquals("two keys point at the same reader symbol", symbols.size, symbols.toSet().size)
    }

    @Test fun everyDestinationPartIsOnTheBoard() {
        val onBoard = Board.sections.flatMap { s -> s.parts.flatMap { p -> p.entries.filterIsInstance<Entry.Open>().map { it.destination } } }
        assertEquals(Destination.values().toSet(), onBoard.toSet())
    }

    /**
     * Scans sibling modules for `SettingKey.<NAME>` outside this module. Off by default because modules land one by one:
     * the integrator sets SETTINGS_REQUIRE_READERS=1 once every screen module is in the tree, and then an unread key fails the build.
     * Either way the unread keys are printed.
     */
    @Test fun everyKeyIsReadOutsideThisModuleWhenAllModulesArePresent() {
        val root = File("..").canonicalFile
        val mine = File(".").canonicalFile
        val used = HashSet<String>()
        root.walkTopDown().onEnter { it.name != "build" && it.name != ".git" && it.canonicalFile != mine }
            .filter { it.isFile && it.extension == "kt" && "/src/main/" in it.path }
            .forEach { f -> Regex("(?:SettingKey|ChoiceKey)\\.([A-Z_]+)").findAll(f.readText()).forEach { used.add(it.groupValues[1]) } }
        val unread = (SettingKey.values().map { it.name } + ChoiceKey.values().map { it.name }).filter { it !in used }
        println("UNREAD KEYS (${unread.size}/${SettingKey.values().size + ChoiceKey.values().size}): $unread")
        if (System.getenv("SETTINGS_REQUIRE_READERS") == "1") assertTrue("keys without a reader outside screen-settings: $unread", unread.isEmpty())
    }
}
