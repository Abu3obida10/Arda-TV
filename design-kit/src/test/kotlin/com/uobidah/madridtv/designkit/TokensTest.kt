package com.uobidah.madridtv.designkit

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Plain-JVM checks on the theme sets, the icon files and the bundled fonts. No Robolectric here:
 * these are data and file assertions, so they run anywhere.
 *
 * The kit ships four themes, so the palette rules are per theme: purple is banned everywhere, teal,
 * mint, emerald and green are legitimate inside the themes that use them, and every theme has to
 * clear the same contrast floors.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TokensTest {

    @After
    fun resetTheme() {
        Themes.current = Themes.ROYAL
    }

    private fun rgb(c: Int) = Triple((c ushr 16) and 0xFF, (c ushr 8) and 0xFF, c and 0xFF)

    private fun hueSat(c: Int): Pair<Float, Float> {
        val (r, g, b) = rgb(c)
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val mx = maxOf(rf, gf, bf)
        val mn = minOf(rf, gf, bf)
        val d = mx - mn
        val s = if (mx == 0f) 0f else d / mx
        val h = when {
            d == 0f -> 0f
            mx == rf -> (60f * ((gf - bf) / d)).let { if (it < 0f) it + 360f else it }
            mx == gf -> 60f * ((bf - rf) / d) + 120f
            else -> 60f * ((rf - gf) / d) + 240f
        }
        return h to s
    }

    private fun hue(c: Int): Float = hueSat(c).first
    private fun sat(c: Int): Float = hueSat(c).second

    /** The hue families a theme is allowed to use. Purple is never in any of them. */
    private fun allowedFamilies(themeId: String): List<String> = when (themeId) {
        "ROYAL", "NAVY_GOLD_PATTERN", "DAY", "SILVER_GREY" -> listOf("blue", "gold", "neutral", "red")
        "TEAL_MINT" -> listOf("teal", "gold", "neutral", "red")
        "EMERALD_GOLD" -> listOf("emerald", "gold", "neutral", "red")
        else -> listOf("neutral", "red")
    }

    private fun family(c: Int): String {
        val h = hue(c)
        val s = sat(c)
        return when {
            s < 0.18f -> "neutral"
            h in 255f..330f -> "purple"
            h in 205f..250f -> "blue"
            h in 25f..58f -> "gold"
            h in 130f..166f -> "emerald"
            h in 166f..200f -> "teal"
            h >= 340f || h <= 15f -> "red"
            else -> "other"
        }
    }

    @Test
    fun dayIsReallyLightAndTheOthersAreDark() {
        for (t in Themes.ALL) {
            val light = Contrast.luminance(t.slots.bgDeep) > 0.5
            assertEquals(t.id, t.id == "DAY", light)
            if (light) assertTrue("day text is dark", Contrast.luminance(t.slots.textPrimary) < 0.1)
            else assertTrue("${t.id} text is light", Contrast.luminance(t.slots.textPrimary) > 0.5)
        }
    }

    @Test
    fun purpleIsNeverAllowedInAnyTheme() {
        for (t in Themes.ALL) for ((name, c) in t.slots.all()) {
            assertTrue("${t.id}.$name is purple (hue ${hue(c)})", family(c) != "purple")
        }
        for (t in Themes.ALL) for (g in t.gradients.all) for (s in g.stops) {
            assertTrue("${t.id}.${g.id} has a purple stop", family(s.color) != "purple")
        }
    }

    @Test
    fun everyThemeStaysInsideItsOwnHues() {
        for (t in Themes.ALL) {
            val allowed = allowedFamilies(t.id)
            for ((name, c) in t.slots.all()) {
                val f = family(c)
                assertTrue("${t.id}.$name is $f, not one of $allowed", allowed.contains(f))
                if (f == "red") assertTrue("${t.id}.$name is red but is not a status slot",
                    name == "live" || name == "liveText" || name == "liveSoft" || name == "error")
            }
            for (g in t.gradients.all) for (s in g.stops) {
                assertTrue("${t.id}.${g.id} stop is ${family(s.color)}", allowed.contains(family(s.color)))
            }
        }
    }

    @Test
    fun everyThemeClearsTheContrastFloors() {
        for (t in Themes.ALL) {
            val s = t.slots
            val surfaces = listOf("bgDeep" to s.bgDeep, "bgRaise" to s.bgRaise, "card" to s.card, "cardStrong" to s.cardStrong)
            // On a light theme the bright gold and light accent are fills, so their text forms are the deep steps.
            val light = Contrast.luminance(s.bgDeep) > 0.5
            val texts = listOf("textPrimary" to s.textPrimary, "textSecondary" to s.textSecondary, "textMuted" to s.textMuted,
                (if (light) "gold700" to s.gold700 else "gold400" to s.gold400),
                (if (light) "accent700" to s.accent700 else "accent300" to s.accent300), "liveText" to s.liveText)
            for ((bn, bg) in surfaces) {
                for ((fn, fg) in texts) {
                    val r = Contrast.ratio(fg, bg)
                    assertTrue("${t.id}: $fn on $bn is $r", r >= Contrast.TEXT_MIN)
                }
                assertTrue("${t.id}: stroke on $bn", Contrast.ratio(s.stroke, bg) >= Contrast.NON_TEXT_MIN)
                assertTrue("${t.id}: strokeHi on $bn", Contrast.ratio(s.strokeHi, bg) >= Contrast.NON_TEXT_MIN)
                assertTrue("${t.id}: focus ring on $bn", Contrast.ratio(s.focus, bg) >= Contrast.NON_TEXT_MIN)
            }
            assertTrue("${t.id}: textOnGold on gold400", Contrast.ratio(s.textOnGold, s.gold400) >= Contrast.TEXT_MIN)
            assertTrue("${t.id}: textOnAccent on accent500", Contrast.ratio(s.textOnAccent, s.accent500) >= Contrast.TEXT_MIN)
        }
    }

    @Test
    fun everyThemeShipsTheSameNineGradients() {
        val ids = listOf("hero", "card", "cardFocused", "cardStrong", "goldSheen", "goldFocus", "island", "ticker", "veil")
        for (t in Themes.ALL) {
            assertEquals("${t.id} gradient count", 9, t.gradients.all.size)
            assertEquals("${t.id} gradient ids", ids, t.gradients.all.map { it.id })
            for (g in t.gradients.all) {
                assertTrue("${t.id}.${g.id} needs two stops", g.stops.size >= 2)
                assertEquals("${t.id}.${g.id} starts at 0", 0f, g.stops.first().at, 0.0001f)
                assertEquals("${t.id}.${g.id} ends at 1", 1f, g.stops.last().at, 0.0001f)
                var last = -1f
                for (s in g.stops) {
                    assertTrue("${t.id}.${g.id} stops ascend", s.at > last)
                    last = s.at
                }
                assertTrue("${t.id}.${g.id} angle on the 45 grid", g.angleDeg % 45 == 0)
            }
        }
    }

    @Test
    fun eachThemeCarriesItsOwnLayoutVariantAndArt() {
        val variants = Themes.ALL.map { it.layout }
        assertEquals("six themes, six layout variants", 6, variants.toSet().size)
        assertEquals(6, Themes.ALL.size)
        val navy = Themes.NAVY_GOLD_PATTERN
        assertEquals(CornerStyle.CUT, navy.art.corner)
        assertEquals(PatternStyle.ISLAMIC_GEOMETRIC, navy.art.pattern)
        for (t in Themes.ALL) {
            if (t.id in listOf("ROYAL", "TEAL_MINT", "EMERALD_GOLD")) {
                assertEquals("${t.id} corners", CornerStyle.ROUND, t.art.corner)
                assertEquals("${t.id} pattern", PatternStyle.NONE, t.art.pattern)
            }
        }
        assertEquals(CornerStyle.SOFT, Themes.DAY.art.corner)
        assertEquals(CornerStyle.SQUARE, Themes.SILVER_GREY.art.corner)
        assertEquals(PatternStyle.DIAGONAL_HAIRLINE, Themes.SILVER_GREY.art.pattern)
        assertEquals("royal is the default main theme", "ROYAL", Themes.current.id)
        assertNotNull(Themes.byId("TEAL_MINT"))
        assertNull(Themes.byId("PURPLE_DREAM"))
    }

    @Test
    fun paletteAndGradientsFollowTheActiveTheme() {
        for (t in Themes.ALL) {
            Themes.current = t
            assertEquals(t.id, Palette.card, t.slots.card)
            assertEquals(t.id, Palette.textPrimary, t.slots.textPrimary)
            assertEquals(t.id, Palette.accent500, t.slots.accent500)
            assertEquals(t.id, Gradients.cardFocused.id, t.gradients.cardFocused.id)
            assertEquals(t.id, Gradients.hero.stops.first().color, t.gradients.hero.stops.first().color)
            assertEquals(t.id, Palette.ALL.size, t.slots.all().size)
        }
        Themes.current = Themes.ROYAL
    }

    @Test
    fun typeScaleNeverGoesBelowTheTenFootFloor() {
        assertEquals(Type.MIN, Type.CAPTION)
        assertTrue(Type.MIN >= 16f)
        var last = 0f
        for ((name, sp) in Type.SCALE) {
            assertTrue("$name is $sp", sp >= Type.MIN)
            assertTrue("$name breaks the scale order", sp > last)
            last = sp
        }
        assertTrue("eight steps or more", Type.SCALE.size >= 8)
    }

    @Test
    fun spacingIsOnTheFourGrid() {
        val all = listOf(Space.XS, Space.S, Space.M, Space.L, Space.GAP, Space.XL, Space.XXL, Space.XXXL, Space.SCREEN)
        for (v in all) assertEquals("$v", 0f, v % 4f, 0.0001f)
    }

    @Test
    fun iconsAreTwentyOneCanonicalPlusTwoLegacyInOneStroke() {
        val dir = File("src/main/res/drawable")
        val files = dir.listFiles { f -> f.name.startsWith(Icons.RES_PREFIX) }?.sortedBy { it.name } ?: emptyList()
        assertEquals("21 canonical plus 2 legacy", 23, files.size)

        val strokes = mutableSetOf<String>()
        val viewports = mutableSetOf<String>()
        for (ic in Icons.CANONICAL) {
            val f = File(dir, ic.resName + ".xml")
            assertTrue("missing ${f.name}", f.exists())
            val x = f.readText()
            assertTrue("${f.name} has no path", x.contains("android:pathData"))
            assertFalse("${f.name} draws text", x.contains("android:text"))
            assertFalse("${f.name} uses a raster", x.contains("<bitmap"))
            Regex("android:strokeWidth=\"([0-9.]+)\"").findAll(x).forEach { strokes.add(it.groupValues[1]) }
            Regex("android:viewportWidth=\"([0-9.]+)\"").findAll(x).forEach { viewports.add(it.groupValues[1]) }
        }
        assertEquals("one stroke weight across the set", setOf(Icons.STROKE.toString()), strokes)
        assertEquals("one grid", setOf(Icons.GRID.toInt().toString()), viewports)
        assertEquals("21 canonical", 21, Icons.CANONICAL.size)
        assertEquals("only the chevron mirrors", listOf(Icons.Icon.CHEVRON), Icons.MIRRORED)
        for (legacy in Icons.LEGACY) assertTrue("legacy $legacy kept", File(dir, Icons.RES_PREFIX + legacy + ".xml").exists())
        for (ic in Icons.CANONICAL) assertTrue("${ic.id} needs a label", ic.label.isNotBlank())
    }

    @Test
    fun nothingIsEverTruncated() {
        val txt = File("src/main/kotlin/com/uobidah/madridtv/designkit/Txt.kt").readText()
        assertFalse("Txt still sets an ellipsis", txt.contains("TruncateAt"))
        assertTrue("Txt clears the ellipsis", txt.contains("ellipsize = null"))
        File("src/main/kotlin/com/uobidah/madridtv/designkit").walkTopDown().filter { it.isFile }.forEach {
            assertFalse("${it.name} uses an ellipsis", it.readText().contains("\u2026"))
        }
    }

    @Test
    fun fontsShipWithTheirLicence() {
        val assets = File("src/main/assets/fonts")
        val text = File(assets, "kufi_v.ttf")
        val display = File(assets, "reemkufi_v.ttf")
        assertTrue("text face bundled", text.exists() && text.length() > 100_000)
        assertTrue("display face bundled", display.exists() && display.length() > 100_000)
        for (n in listOf("OFL-NotoKufiArabic.txt", "OFL-ReemKufi.txt")) {
            val f = File(assets, n)
            assertTrue("$n missing", f.exists())
            assertTrue("$n is not the OFL", f.readText().contains("SIL OPEN FONT LICENSE"))
        }
        assertEquals("SIL Open Font License 1.1", Fonts.LICENCE)
        assertEquals(Fonts.TEXT_FACE, "fonts/kufi_v.ttf")
        assertEquals(Fonts.DISPLAY_FACE, "fonts/reemkufi_v.ttf")
    }

    @Test
    fun rtlTokensNameNoSide() {
        val names = Palette.ALL.keys + Type.SCALE.keys + listOf("CARD", "CHIP", "HERO", "PANEL", "PILL", "CARD_S") +
            Icons.CANONICAL.map { it.id }
        for (n in names) assertFalse("$n names a physical side", n.contains("left") || n.contains("right"))
        assertTrue("chevron mirrors", Icons.Icon.CHEVRON.mirrorsInRtl)
        assertFalse("play never mirrors", Icons.Icon.PLAY.mirrorsInRtl)
    }

    @Test
    fun weightApiIsOnlyUsedFromApi28() {
        assertFalse("API 26 must not call Typeface.create(Typeface,int,boolean)", Kufi.usesWeightApi(26))
        assertFalse(Kufi.usesWeightApi(27))
        assertTrue(Kufi.usesWeightApi(28))
        assertEquals("'wght' 700", Kufi.variation(700))
    }

    @Test
    @Config(sdk = [26])
    fun boldFaceLoadsAtMinSdk() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        assertNotNull(Kufi.bold(ctx))
        assertNotNull(Kufi.displayHeavy(ctx))
    }
}
