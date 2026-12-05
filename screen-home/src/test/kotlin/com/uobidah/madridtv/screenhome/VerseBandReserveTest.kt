package com.uobidah.madridtv.screenhome

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The band reserves what it draws at the narrowest shape it is likely to meet. It lives in its own file so the check
 * never depends on where another test sits in HomeScreenRenderTest: a new file applies to any tree, an anchor into a
 * moving one does not.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class VerseBandReserveTest : HomeRenderBase() {
    override val pxW = 1280
    override val pxH = 720

    /** 4:3: the band reserves the lines the words really take there, and nothing clips. */
    @Test fun theVerseBandAtFourByThreeReservesWhatItDraws() {
        val longestOfHis = Religious.LINES.maxBy { it.text.length }
        val worst = VerseModel(longestOfHis.text, longestOfHis.source ?: "")
        val huge = VerseModel("اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ لَا تَأْخُذُهُ سِنَةٌ وَلَا نَوْمٌ لَهُ مَا فِي السَّمَاوَاتِ وَمَا فِي الْأَرْضِ مَنْ ذَا الَّذِي يَشْفَعُ عِنْدَهُ إِلَّا بِإِذْنِهِ يَعْلَمُ مَا بَيْنَ أَيْدِيهِمْ وَمَا خَلْفَهُمْ وَلَا يُحِيطُونَ بِشَيْءٍ مِنْ عِلْمِهِ إِلَّا بِمَا شَاءَ وَسِعَ كُرْسِيُّهُ السَّمَاوَاتِ وَالْأَرْضَ", "سورة البقرة - الآية 255")
        for ((name, verse) in listOf("longestOfHis" to worst, "huge" to huge)) {
            val v = HomeScreenView(ctx)
            v.bind(model.copy(verse = verse), HomeSkins.of(HomeStyle.ROYAL)) { null }
            HomeAudit.layoutOnly(v, 960, 720)
            val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
            val h = v.verseBand.height / ctx.resources.displayMetrics.density
            println("VERSE43 $name chars=${verse.text.length} lines=${v.verseBand.shownLines} bandH=$h cap=${VerseBandView.MAX_LINES} clip=${bad.size}")
            assertTrue("4:3 clips nothing ($name): " + bad.joinToString("\n"), bad.isEmpty())
            assertTrue("the reserve never asks for more lines than the draw can render", v.verseBand.shownLines <= VerseBandView.MAX_LINES)
        }
    }

    /** The band at his own window shape: 1558 units of width, 720 tall, the longest of his eight on one line. */
    @Test fun theVerseBandAtHisWindowShapeKeepsTheTypeSize() {
        val longestOfHis = Religious.LINES.maxBy { it.text.length }
        val v = HomeScreenView(ctx)
        v.bind(model.copy(verse = VerseModel(longestOfHis.text, longestOfHis.source ?: "")), HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.layoutOnly(v, 1558, 720)
        val bad = HomeAudit.clipping(v).filter { it.kind != "text-below-floor" && !it.where.contains("TickerView") }
        println("VERSE1558 chars=${longestOfHis.text.length} lines=${v.verseBand.shownLines} bandH=${v.verseBand.height / ctx.resources.displayMetrics.density} clip=${bad.size}")
        assertTrue("1558 clips nothing: " + bad.joinToString("\n"), bad.isEmpty())
        assertEquals("the band is still 46 units at the wider shape", 46f, v.verseBand.height / ctx.resources.displayMetrics.density, 0.5f)
    }
}
