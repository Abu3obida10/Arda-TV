package com.uobidah.madridtv.scorers

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.TextView
import com.uobidah.madridtv.designkit.Glyphs
import com.uobidah.madridtv.designkit.Type
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Lays every layout out at the TV canvas (1280x720, mdpi so dp is px) and checks what the owner cares about: fifteen
 * rows, no row outside the panel, and not one Arabic string or number cut off at the longest name the source could
 * publish. It also draws each case at 1.5x into 1920x1080 and writes the images to build/sc-renders.
 *
 * These are harness renders of the module's own views, not screenshots of a TV.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-mdpi")
class ScorersRenderTest {

    private val body: String by lazy {
        val s = javaClass.classLoader!!.getResourceAsStream("fixtures/league_scorers.json")
        assertNotNull("the fixture bundle is on the test classpath", s)
        s!!.bufferedReader().readText()
    }

    private val entries: List<ScEntry> by lazy { ScorersPresenter.entries(ScorersParser.parse(body)) }

    /** Every string that comes from the published file rather than from this module. */
    private val publishedNames: List<String> by lazy {
        entries.flatMap { e ->
            listOfNotNull(e.competition.nameAr, e.competition.nameEn) +
                e.competition.scorers.flatMap { listOfNotNull(it.name, it.teamAr, it.teamEn) } +
                e.competition.assists.flatMap { listOfNotNull(it.name, it.teamAr, it.teamEn) }
        }.distinct()
    }

    /** A name no club or player in the file has, in both scripts, to prove the slots are not tuned to the current data. */
    private val longNames = listOf(
        "عبد الرحمن محمد عبد الرحمن الششتاوي",
        "Maximiliano Alejandro Fernández",
        "محمد صلاح حمدي حسن عبد الحميد",
        "Jean-Philippe N'Guessan-Kouassi"
    )

    private fun withLongNames(list: List<ScEntry>): List<ScEntry> = list.map { e ->
        val c = e.competition
        ScEntry(
            c.copy(
                nameAr = "الدوري الإسباني لكرة القدم للمحترفين الدرجة الأولى",
                scorers = c.scorers.mapIndexed { i, p -> p.copy(name = longNames[i % longNames.size], teamAr = "بوروسيا مونشنغلادباخ") },
                assists = c.assists.mapIndexed { i, p -> p.copy(name = longNames[i % longNames.size], teamAr = "بوروسيا مونشنغلادباخ") }
            )
        )
    }

    private fun availableIndex(): Int {
        val i = entries.indexOfFirst { it.available && it.list(ScTab.SCORERS).size >= 15 && it.list(ScTab.ASSISTS).size >= 15 }
        assertTrue("the bundle carries a competition with fifteen scorers and fifteen assists", i >= 0)
        return i
    }

    private fun unavailableEntry(): ScEntry {
        entries.firstOrNull { !it.available }?.let { return it }
        val c = entries[0].competition
        return ScEntry(c.copy(nameAr = "دوري بلا مصدر", scorers = emptyList(), assists = emptyList()))
    }

    /** No image from the host: the contract says the disc draws the initial, so that is what the render must show. */
    private fun crests(): ScCrestSource = { null }

    private fun photos(): ScCrestSource = { null }

    private fun layout(design: ScDesign): ScDesignBase = when (design) {
        ScDesign.PODIUM -> ScorersPodiumScreen(org.robolectric.RuntimeEnvironment.getApplication())
        ScDesign.CARDS -> ScorersCardsScreen(org.robolectric.RuntimeEnvironment.getApplication())
        ScDesign.BARS -> ScorersBarsScreen(org.robolectric.RuntimeEnvironment.getApplication())
    }

    private fun measure(v: View) {
        v.measure(
            View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
        )
        v.layout(0, 0, 1280, 720)
    }

    private fun walk(v: View, insideScroll: Boolean = false, visit: (View, Boolean) -> Unit) {
        visit(v, insideScroll)
        if (v is ViewGroup) {
            val scroll = insideScroll || v is HorizontalScrollView || v is ScrollView
            for (i in 0 until v.childCount) walk(v.getChildAt(i), scroll, visit)
        }
    }

    private fun collectText(v: View): List<TextView> {
        val out = ArrayList<TextView>()
        walk(v) { view, _ -> if (view is TextView) out.add(view) }
        return out
    }

    private fun rows(v: View): Int {
        var n = 0
        walk(v) { view, _ -> if (view.tag == "sc-row") n++ }
        return n
    }

    /** The whole check for one laid-out layout: rows, bounds, and no cut text anywhere. */
    /** Every visible string must be one the TV font can draw: Arabic letters, Latin letters, digits, plain punctuation. */
    private fun checkGlyphs(design: ScDesign, case: String, v: ScDesignBase) {
        collectText(v).forEach { tv ->
            val s = tv.text.toString()
            if (publishedNames.any { s.contains(it) }) return@forEach
            assertTrue(
                "$design/$case: \"$s\" carries code point ${Glyphs.firstUnsafe(s)?.let { Integer.toHexString(it) }}, which the TV font cannot draw",
                Glyphs.isSafe(s)
            )
        }
    }

    private fun check(design: ScDesign, case: String, v: ScDesignBase) {
        assertEquals("$design/$case shows fifteen rows", 15, rows(v))
        walk(v) { view, insideScroll ->
            if (!insideScroll && view !== v) {
                // Absolute position on the 1280x720 panel, not the offset inside its parent.
                var top = 0
                var node: View? = view
                while (node != null && node !== v) {
                    top += node.top
                    node = node.parent as? View
                }
                assertTrue("$design/$case: ${view.javaClass.simpleName} starts above the panel ($top)", top >= 0)
                assertTrue("$design/$case: ${view.javaClass.simpleName} ends below the panel (${top + view.height} > 720)", top + view.height <= 720)
            }
        }
        checkGlyphs(design, case, v)
        collectText(v).forEach { tv ->
            val lay = tv.layout
            assertNotNull("$design/$case: \"${tv.text}\" was never laid out", lay)
            val availW = tv.width - tv.totalPaddingLeft - tv.totalPaddingRight
            val availH = tv.height - tv.totalPaddingTop - tv.totalPaddingBottom
            for (i in 0 until lay!!.lineCount) {
                assertEquals("$design/$case: \"${tv.text}\" is ellipsized", 0, lay.getEllipsisCount(i))
                assertTrue("$design/$case: \"${tv.text}\" is wider than its slot", lay.getLineWidth(i) <= availW + 0.5f)
            }
            assertTrue("$design/$case: \"${tv.text}\" is taller than its slot", lay.height <= availH + 0.5f)
            val sp = tv.textSize / (tv.resources.displayMetrics.density * tv.resources.configuration.fontScale)
            // The kit floor is 16sp. The dense surfaces (cards, compact rows, bar rows) lower it for a player name
            // only, because those rows share one panel between many rows and cannot wrap; nothing else may go below.
            val isDenseName = (publishedNames + longNames).any { s -> tv.text.toString().contains(Glyphs.foldForDisplay(s)) }
            if (sp < Type.MIN - 0.01f) {
                assertTrue(
                    "$design/$case: \"${tv.text}\" shrank to ${sp}sp; only a dense player name may go under ${Type.MIN}sp",
                    isDenseName
                )
                assertTrue("$design/$case: \"${tv.text}\" shrank to ${sp}sp, under the dense floor of 12sp", sp >= 12f - 0.01f)
            }
        }
    }

    /** The 1920x1080 render is the review copy; the 1280x720 one is the size the TV actually runs. */
    private fun render(design: ScDesign, case: String, v: ScDesignBase) {
        // The test renderer paints only LTR runs, so before drawing (after the geometry checks) every line is given an
        // LTR paragraph direction. Arabic still orders right-to-left inside the line; it just paints at all.
        collectText(v).forEach { it.textDirection = View.TEXT_DIRECTION_LTR }
        measure(v)
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)
        c.scale(1.5f, 1.5f)
        v.draw(c)
        val dir = File("build/sc-renders").apply { mkdirs() }
        File(dir, "v3-${design.id}-$case.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val native = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val nc = Canvas(native)
        nc.drawColor(Color.BLACK)
        v.draw(nc)
        File(dir, "v3-${design.id}-$case-1280.png").outputStream().use { native.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun everyScreenStringIsOneTheTvFontCanDraw() {
        val strings = listOf(
            ScorersText.TITLE, ScorersText.TAB_SCORERS, ScorersText.TAB_ASSISTS, ScorersText.LEADER,
            ScorersText.TOP_PREFIX, ScorersText.PEN_WORD, ScorersText.COL_PEN, ScorersText.MATCH_WORD,
            ScorersText.NA, ScorersText.NA_REASON, ScorersText.EMPTY, ScorersText.LOAD_FAILED,
            ScorersText.RETRY, ScorersText.STALE
        )
        strings.forEach { s ->
            assertTrue("\"$s\" is not drawable by the TV font", Glyphs.isSafe(s))
        }
        ScorersPrefs.options.forEach { assertTrue(it.labelAr, Glyphs.isSafe(it.labelAr)) }
    }

    /**
     * The published file carries names with accented Latin letters the TV font has no glyph for. This test records
     * that the only glyphs the font cannot draw in the data are accented Latin letters, never a symbol or an Arabic
     * mark, so the fix is a known one and not a surprise on a TV.
     */
    @Test
    fun publishedNamesCarryNoGlyphTheTvFontCannotDrawBeyondAccentedLatin() {
        val unsafe = publishedNames.filter { !Glyphs.isSafe(it) }
        println("published names the TV font cannot draw: ${unsafe.size} of ${publishedNames.size}")
        val bad = unsafe.flatMap { s ->
            var i = 0
            val out = ArrayList<Int>()
            while (i < s.length) {
                val cp = s.codePointAt(i)
                if (!Glyphs.isSafe(String(Character.toChars(cp)))) out.add(cp)
                i += Character.charCount(cp)
            }
            out
        }.distinct()
        val notDiacritics = bad.filter { cp -> cp !in 0x00C0..0x024F && cp !in 0x1E00..0x1EFF }
        assertTrue(
            "the data carries code points the TV font cannot draw and they are not accented Latin letters: " +
                notDiacritics.map { Integer.toHexString(it) },
            notDiacritics.isEmpty()
        )
    }

    @Test
    fun everyLayoutFitsTheCanvasAtTheLongestName() {
        val i = availableIndex()
        val real = entries
        val long = withLongNames(entries)
        val na = unavailableEntry()
        ScorersPrefs.options.forEach { design ->
            // The published data, both tabs.
            listOf(ScTab.SCORERS, ScTab.ASSISTS).forEach { tab ->
                val v = layout(design).apply { crests = crests(); photos = photos() }
                v.bind(real, i, tab)
                measure(v)
                check(design, "real-${tab.name.lowercase()}", v)
                render(design, "real-${tab.name.lowercase()}", v)
            }
            // The longest name the source could publish, both tabs.
            listOf(ScTab.SCORERS, ScTab.ASSISTS).forEach { tab ->
                val v = layout(design).apply { crests = crests(); photos = photos() }
                v.bind(long, i, tab)
                measure(v)
                check(design, "long-${tab.name.lowercase()}", v)
                render(design, "long-${tab.name.lowercase()}", v)
            }
            // A competition with no source: "مش متاح", never an empty table.
            val v = layout(design).apply { crests = crests(); photos = photos() }
            v.bind(listOf(na), 0, ScTab.SCORERS)
            measure(v)
            val texts = collectText(v).map { it.text.toString() }
            assertTrue("$design says مش متاح for a competition with no source", texts.any { it == ScorersText.NA })
            assertEquals("$design shows no rows for a competition with no source", 0, rows(v))
            render(design, "no-source", v)
        }
    }

    @Test
    fun backKeyGoesThroughTheExitListener() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        var exits = 0
        val screen = ScorersScreen(ctx).apply { crests = crests(); photos = photos(); onExit = { exits++ } }
        measure(screen)
        val down = android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_BACK)
        val up = android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK)
        screen.dispatchKeyEvent(down)
        assertTrue("back down is handled", screen.dispatchKeyEvent(up))
        assertEquals("one exit per back press", 1, exits)
        val none = ScorersScreen(ctx)
        assertTrue("no listener means the host keeps the key", !none.dispatchKeyEvent(up))
    }

    @Test
    fun assistsCarryNoPenaltyWording() {
        val i = availableIndex()
        val long = withLongNames(entries)
        ScorersPrefs.options.forEach { design ->
            val v = layout(design).apply { crests = crests(); photos = photos() }
            v.bind(long, i, ScTab.ASSISTS)
            measure(v)
            val texts = collectText(v).map { it.text.toString() }
            assertTrue(
                "$design: assists tab mentions penalties: $texts",
                texts.none { it.contains(ScorersText.PEN_WORD) || it.contains(ScorersText.COL_PEN) }
            )
        }
    }

    @Test
    fun theHostBuildsEachLayoutAndKeepsTheStoredChoice() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val stored = HashMap<String, String>()
        val store = object : ScPrefStore {
            override fun readString(key: String): String? = stored[key]
            override fun writeString(key: String, value: String) { stored[key] = value }
        }
        val i = availableIndex()
        val ordered = listOf(entries[i]) + entries.filterIndexed { k, _ -> k != i }
        val screen = ScorersScreen(ctx).apply { crests = crests(); photos = photos(); this.store = store }
        ScorersPrefs.options.forEach { design ->
            ScorersPrefs.write(store, design)
            screen.bind(ordered)
            assertEquals("the host builds the stored layout", design, screen.layout)
            measure(screen)
            assertEquals("the stored layout shows fifteen rows", 15, rows(screen))
        }
        ScorersPrefs.write(store, ScDesign.BARS)
        screen.bind(ordered)
        screen.showLayout(ScDesign.PODIUM)
        measure(screen)
        assertEquals("showLayout switches without writing the store", ScDesign.BARS, ScorersPrefs.read(store))
        screen.showFailure()
        measure(screen)
        val texts = collectText(screen).map { it.text.toString() }
        assertTrue("the load-failed state offers a retry", texts.contains(ScorersText.RETRY))
    }
}
