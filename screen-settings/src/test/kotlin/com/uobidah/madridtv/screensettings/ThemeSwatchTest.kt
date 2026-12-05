package com.uobidah.madridtv.screensettings

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.designkit.Themes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The colour scheme is picked by eye: one thumbnail of the home each theme draws, and a press on a thumbnail selects
 * that theme. The row keeps its cycling press, so both routes must reach the same stored value and the same screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class ThemeSwatchTest {

    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private fun idle() = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)

    private fun build(settings: Settings): SettingsView {
        val act = activity()
        val v = SettingsView(act, settings, {}, {}, SectionId.LOOK)
        act.setContentView(v)
        idle()
        v.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1280, 720)
        return v
    }

    private fun swatches(v: View): List<ThemeSwatchView> = all(v).filterIsInstance<ThemeSwatchView>()

    @Test fun everyColourValueHasAThumbnailOfItsOwnTheme() {
        val settings = Settings(MemoryStore())
        val found = swatches(build(settings))
        assertEquals("one thumbnail per colour value", ChoiceKey.COLOR_SCHEME.values.size, found.size)
        assertEquals("two thumbnails draw the same theme", ChoiceKey.COLOR_SCHEME.values.size, found.map { it.theme.id }.toSet().size)
        ChoiceKey.COLOR_SCHEME.values.forEach { value ->
            assertEquals("no thumbnail draws ${value.id}", 1, found.count { it.theme.id == Schemes.themeOf(value.id).id })
        }
    }

    @Test fun exactlyOneThumbnailCarriesTheStoredChoice() {
        val settings = Settings(MemoryStore())
        assertEquals("the default choice is not marked", 1, swatches(build(settings)).count { it.selected })
        settings.setChoice(ChoiceKey.COLOR_SCHEME, ChoiceKey.COLOR_SCHEME.values.first { it.id == "teal_mint" })
        val chosen = swatches(build(settings)).single { it.selected }
        assertEquals(Themes.TEAL_MINT.id, chosen.theme.id)
    }

    @Test fun pressingAThumbnailSelectsThatThemeAndRepaintsTheScreen() {
        val settings = Settings(MemoryStore())
        val before = (all(build(settings)).first { it is Backdrop } as Backdrop).scheme.accent
        val teal = swatches(build(settings)).single { it.theme.id == Themes.TEAL_MINT.id }
        teal.performClick()
        idle()
        assertEquals("the press did not store the theme", "teal_mint", settings.choice(ChoiceKey.COLOR_SCHEME).id)
        val after = build(settings)
        assertEquals("the row does not show the chosen name", 1, all(after).filterIsInstance<TextView>().count { it.text.toString() == "فيروزي ونعناعي" })
        assertNotEquals("the screen did not repaint in the new theme", before, (all(after).first { it is Backdrop } as Backdrop).scheme.accent)
        assertEquals(Themes.TEAL_MINT.id, swatches(after).single { it.selected }.theme.id)
    }

    @Test fun theRowPressStillCyclesTheChoice() {
        val settings = Settings(MemoryStore())
        val v = build(settings)
        val before = settings.choice(ChoiceKey.COLOR_SCHEME)
        all(v).first { it.tag == ChoiceKey.COLOR_SCHEME }.performClick()
        idle()
        assertNotEquals("the row press stopped advancing the colour", before, settings.choice(ChoiceKey.COLOR_SCHEME))
    }
}
