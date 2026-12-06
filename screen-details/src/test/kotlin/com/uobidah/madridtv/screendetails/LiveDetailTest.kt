package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.designkit.Palette
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The two blocks the detail payload feeds: cards and substitutions.
 *
 * The rule this file exists for: a row whose `name_state` is `pending` is still drawn, with its minute and its kind, and
 * only the name and the face are absent. A row that vanishes says nothing happened, which is the worse error.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-tvdpi")
class LiveDetailTest {

    private fun ctx() = ApplicationProvider.getApplicationContext<Application>()

    private fun detail(cardsJson: String, subsJson: String) = JSONObject(
        """{"coverage":"full","cards":$cardsJson,"subs":$subsJson}"""
    )

    @Test
    fun aPendingCardIsDrawnWithoutItsName() {
        val o = detail(
            """[
              {"seq":1,"minute":23,"added":0,"team":"home","type":"yellow","player_id":"11","player_name":null,"player_photo":null,"name_state":"pending"},
              {"seq":2,"minute":45,"added":2,"team":"away","type":"second_yellow","player_id":"7","player_name":"أليكس بيرينغر","player_photo":"https://x/y.png","name_state":"matched"}
            ]""",
            """[{"seq":1,"minute":60,"added":0,"team":"away","in":{"id":"9","name":"كيليان مبابي","photo":null},"out":{"id":"8","name":"جود بيلينغهام","photo":null},"player_name":"كيليان مبابي","player_photo":null,"name_state":"matched"}]"""
        )
        val cards = LiveDetailReader.cards(o)
        assertEquals(2, cards.size)
        assertEquals(CardKind.YELLOW, cards[0].kind)
        assertTrue("a pending card carries no name", cards[0].pending && cards[0].name == null)
        assertEquals("23'", cards[0].minute)
        assertEquals("45+2'", cards[1].minute)
        assertEquals(CardKind.SECOND_YELLOW, cards[1].kind)
        assertEquals("أليكس بيرينغر", cards[1].name)
        assertEquals(Side.HOME, cards[0].side)

        val subs = LiveDetailReader.subs(o)
        assertEquals(1, subs.size)
        assertEquals("كيليان مبابي", subs[0].inName)
        assertEquals("جود بيلينغهام", subs[0].outName)
    }

    @Test
    fun aPendingSubstitutionKeepsItsMinuteAndLosesOnlyTheNames() {
        val o = detail("""[]""",
            """[{"seq":1,"minute":70,"added":0,"team":"home","in":{"id":"14","name":null,"photo":null},"out":{"id":"4","name":null,"photo":null},"player_name":null,"player_photo":null,"name_state":"pending"}]""")
        val subs = LiveDetailReader.subs(o)
        assertEquals(1, subs.size)
        assertTrue(subs[0].pending)
        assertEquals("70'", subs[0].minute)
        assertEquals(null, subs[0].inName)
        assertEquals(null, subs[0].outName)
    }

    @Test
    fun anUnknownCardTypeIsDroppedRatherThanGuessed() {
        val o = detail("""[{"minute":12,"team":"home","type":"orange","name_state":"matched"}]""", "[]")
        assertTrue(LiveDetailReader.cards(o).isEmpty())
    }

    @Test
    fun theBlocksAppearOnlyWhenThePayloadCarriesThem() {
        val o = detail(
            """[{"minute":23,"team":"home","type":"yellow","player_name":"أردا غولر","name_state":"matched"}]""", """[]"""
        )
        val ui = DetailsModel.build(
            Fixtures.card(),
            DataResult.Ok(Fixtures.bareDetails()),
            teamStats = TeamStatsFixtures.full,
            cards = LiveDetailReader.cards(o),
            subs = LiveDetailReader.subs(o)
        )
        val blocks = (ui.sections.filterIsInstance<SectionUi.TeamStats>().first()).blocks
        assertTrue("the cards block is drawn", blocks.any { it is TeamBlockUi.Cards })
        // No subs in the payload, so the substitutions block stays the waiting note rather than an empty list.
        assertTrue(blocks.any { it is TeamBlockUi.Note && it.title == Ar.BLOCK_SUBS })
    }

    @Test
    fun theCardsAndSubsAreDrawnAndThePendingRowKeepsItsMinute() {
        val o = detail(
            """[
              {"minute":23,"team":"home","type":"yellow","player_name":"أردا غولر","name_state":"matched"},
              {"minute":38,"team":"away","type":"yellow","player_name":null,"player_photo":null,"name_state":"pending"},
              {"minute":55,"team":"away","type":"red","player_name":"يان ديوماندي","name_state":"matched"}
            ]""",
            """[{"minute":60,"team":"home","in":{"id":"9","name":"كيليان مبابي","photo":null},"out":{"id":"8","name":"جود بيلينغهام","photo":null},"player_name":"كيليان مباعي","name_state":"matched"}]"""
        )
        val ui = DetailsModel.build(
            Fixtures.card(),
            DataResult.Ok(Fixtures.bareDetails()),
            teamStats = TeamStatsFixtures.full,
            cards = LiveDetailReader.cards(o),
            subs = LiveDetailReader.subs(o)
        )
        val v = DetailsView(ctx())
        v.bind(ui, DetailsImages.None)
        val s = 1559 to 720
        v.measure(View.MeasureSpec.makeMeasureSpec(s.first, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(s.second, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, s.first, s.second)
        v.selectTab(0)
        forceAll(v)
        v.measure(View.MeasureSpec.makeMeasureSpec(s.first, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(s.second, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, s.first, s.second)
        forceAll(v)

        val col = v.content
        assertNotNull("the cards block has a heading", findText(col, Ar.BLOCK_CARDS))
        assertNotNull("the subs block has a heading", findText(col, Ar.BLOCK_SUBS))
        assertNotNull("the pending card still shows its minute", findText(col, "38'"))
        assertNotNull("the pending card shows its kind", findText(col, Ar.YELLOW))
        assertNotNull("a matched card shows its name", findText(col, "أردا غولر"))
        assertEquals("the page is laid out at the window this render names", s.first, v.width)

        val bmp = Bitmap.createBitmap(s.first, col.height.coerceAtLeast(s.second), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        v.background?.let { it.setBounds(0, 0, bmp.width, bmp.height); it.draw(canvas) }
        v.drawFullPage(canvas)
        val out = File("build/renders").apply { mkdirs() }
        File(out, "team-block-cards-subs-1559.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun theFormPillsRenderAtHisWindow() {
        val ui = DetailsModel.build(
            Fixtures.card(),
            DataResult.Ok(Fixtures.bareDetails()),
            teamStats = TeamStatsFixtures.full
        )
        val v = DetailsView(ctx())
        v.bind(ui, DetailsImages.None)
        val s = 1559 to 720
        v.measure(View.MeasureSpec.makeMeasureSpec(s.first, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(s.second, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, s.first, s.second)
        v.selectTab(0)
        forceAll(v)
        v.measure(View.MeasureSpec.makeMeasureSpec(s.first, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(s.second, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, s.first, s.second)
        forceAll(v)
        val col = v.content
        val head = findText(col, Ar.BLOCK_FORM)
        assertNotNull("the form block is drawn", head)
        // The marker words are the pill's own copy and must be on the laid-out page, not only in the model.
        assertNotNull("a pill does not say its side on the page", findText(col, Ar.FORM_AT_HOME) ?: findText(col, Ar.FORM_AWAY))
        val bmp = Bitmap.createBitmap(s.first, col.height.coerceAtLeast(s.second), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        v.background?.let { it.setBounds(0, 0, bmp.width, bmp.height); it.draw(canvas) }
        v.drawFullPage(canvas)
        val out = File("build/renders").apply { mkdirs() }
        File(out, "form-pills-1559.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // The block alone, 1:1, so the pill is judged at the size it is drawn and not in a downscaled page.
        val marker = findText(col, Ar.FORM_AT_HOME) ?: findText(col, Ar.FORM_AWAY)
        var node: android.view.View = (marker ?: head!!) as android.view.View
        repeat(2) { node = (node.parent as? android.view.View) ?: node }
        while (node.parent != null && node.parent !== col) node = node.parent as android.view.View
        val top = (node.top - 8).coerceAtLeast(0)
        val bottom = (node.bottom + 8).coerceAtMost(bmp.height)
        if (bottom > top) {
            val crop = Bitmap.createBitmap(bmp, 0, top, bmp.width, bottom - top)
            File(out, "form-pills-1to1.png").outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun forceAll(v: View) {
        if (v is ViewGroup) for (i in 0 until v.childCount) forceAll(v.getChildAt(i))
        v.measure(View.MeasureSpec.makeMeasureSpec(v.width.coerceAtLeast(1), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(v.left, v.top, v.left + v.width, v.top + v.height)
    }

    private fun findText(v: View, needle: String): TextView? {
        if (v is TextView && v.text.toString().trim() == needle) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), needle)?.let { return it }
        return null
    }
}
