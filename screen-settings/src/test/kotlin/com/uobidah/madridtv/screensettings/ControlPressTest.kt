package com.uobidah.madridtv.screensettings

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every control on the screen is pressed here, and every press has to change something that can be observed:
 * the stored value, and the word or value the row shows. A control that draws but does nothing fails this class.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class ControlPressTest {

    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private fun idle() = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)

    private fun build(settings: Settings, section: SectionId): SettingsView {
        val act = activity()
        val v = SettingsView(act, settings, {}, {}, section)
        act.setContentView(v)
        idle()
        v.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1280, 720)
        return v
    }

    private fun rowOf(v: View, tag: Any): View = all(v).first { it.tag == tag }

    @Test fun everySwitchRowPressedFlipsTheStoredValueAndTheShownWord() {
        val settings = Settings(MemoryStore())
        var pressed = 0
        SectionId.values().forEach { sec ->
            val board = Board.section(sec)
            board.parts.forEach { part ->
                part.entries.filterIsInstance<Entry.Switch>().forEach { entry ->
                    val v = build(settings, sec)
                    val row = rowOf(v, entry.key)
                    val before = settings[entry.key]
                    val wordBefore = row.findViewWithTag<TextView>("state")?.text?.toString()
                    assertTrue("no state word on ${entry.key.id}", wordBefore == "مفعّل" || wordBefore == "متوقف")
                    row.performClick()
                    assertEquals("pressing ${entry.key.id} did not flip it", !before, settings[entry.key])
                    val wordAfter = row.findViewWithTag<TextView>("state")?.text?.toString()
                    assertEquals(if (!before) "مفعّل" else "متوقف", wordAfter)
                    assertNotEquals("the word on ${entry.key.id} did not move", wordBefore, wordAfter)
                    pressed++
                }
            }
        }
        // Count the board instead of remembering how big it was: a hardcoded number goes red whenever a switch is
        // added or removed, and it looks exactly like a real failure when it does. The rule is that every switch the
        // board declares is pressed exactly once and flips its stored value and its word.
        val expected = SectionId.values().sumOf { sec ->
            Board.section(sec).parts.sumOf { part -> part.entries.filterIsInstance<Entry.Switch>().size }
        }
        assertTrue("the board declares no switches at all", expected > 0)
        assertEquals("not every switch in the board was pressed", expected, pressed)
    }

    @Test fun everyValueRowPressedAdvancesTheStoredValueAndTheShownLabel() {
        val settings = Settings(MemoryStore())
        var pressed = 0
        SectionId.values().forEach { sec ->
            Board.section(sec).parts.forEach { part ->
                part.entries.filterIsInstance<Entry.Choose>().forEach { entry ->
                    val v = build(settings, sec)
                    val row = rowOf(v, entry.key)
                    val before = settings.choice(entry.key)
                    assertTrue("the row does not show its value ${before.labelAr}", all(row).filterIsInstance<TextView>().any { it.text.toString() == before.labelAr })
                    row.performClick()
                    idle()
                    val expected = entry.key.values[(entry.key.values.indexOf(before) + 1) % entry.key.values.size]
                    assertEquals("pressing ${entry.key.id} did not advance it", expected, settings.choice(entry.key))
                    val after = build(settings, sec)
                    val rowAfter = rowOf(after, entry.key)
                    assertTrue("the row still shows the old value on ${entry.key.id}", all(rowAfter).filterIsInstance<TextView>().any { it.text.toString() == expected.labelAr })
                    pressed++
                }
            }
        }
        // Same rule as the switches above: count what the board declares, never a remembered number.
        val expectedRows = SectionId.values().sumOf { sec ->
            Board.section(sec).parts.sumOf { part -> part.entries.filterIsInstance<Entry.Choose>().size }
        }
        assertTrue("the board declares no value rows at all", expectedRows > 0)
        assertEquals("not every value row in the board was pressed", expectedRows, pressed)
    }

    @Test fun fontSizeAndColourPressedOnTheScreenChangeTheScreenItself() {
        val settings = Settings(MemoryStore())
        val v = build(settings, SectionId.LOOK)
        val label = all(v).first { it.tag == ChoiceKey.FONT_SIZE } as ViewGroup
        val sizeBefore = all(label).filterIsInstance<TextView>().first { it.textSize > 0 }.textSize
        label.performClick(); idle()
        val v2 = build(settings, SectionId.LOOK)
        val sizeAfter = all(all(v2).first { it.tag == ChoiceKey.FONT_SIZE } as ViewGroup).filterIsInstance<TextView>().first { it.textSize > 0 }.textSize
        assertNotEquals("the font size row did not change the screen", sizeBefore, sizeAfter)

        val scheme = all(v2).first { it.tag == ChoiceKey.COLOR_SCHEME }
        val backdropBefore = (all(v2).first { it is Backdrop } as Backdrop).scheme.accent
        scheme.performClick(); idle()
        val v3 = build(settings, SectionId.LOOK)
        val backdropAfter = (all(v3).first { it is Backdrop } as Backdrop).scheme.accent
        assertNotEquals("the colour row did not repaint the screen", backdropBefore, backdropAfter)
    }

    @Test fun aFontChangeRedrawsTheTextAndKeepsTheSizeHeSet() {
        val settings = Settings(MemoryStore())
        settings.setChoice(ChoiceKey.FONT_SIZE, ChoiceKey.FONT_SIZE.values.first { it.id == "large" })
        fun title(view: View) = all(view).filterIsInstance<TextView>().first { it.text.toString() == "التخطيط" }
        val before = build(settings, SectionId.LOOK)
        val widthBefore = title(before).paint.measureText("التخطيط")
        val sizeBefore = title(before).textSize
        all(before).first { it.tag == ChoiceKey.FONT_FAMILY }.performClick()
        idle()
        val after = build(settings, SectionId.LOOK)
        val widthAfter = title(after).paint.measureText("التخطيط")
        assertEquals("the font row did not move to the next face", "amiri", settings.choice(ChoiceKey.FONT_FAMILY).id)
        assertNotEquals("the font change did not redraw the text", widthBefore, widthAfter)
        assertEquals("the font change moved the size he set", sizeBefore, title(after).textSize, 0.01f)
        assertEquals("large", settings.choice(ChoiceKey.FONT_SIZE).id)
    }
}
