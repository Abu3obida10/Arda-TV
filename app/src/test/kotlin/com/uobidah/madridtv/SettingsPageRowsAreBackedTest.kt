package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.screensettings.Destination
import com.uobidah.madridtv.screensettings.Settings
import com.uobidah.madridtv.screensettings.SettingsView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The settings list offers the prayer alerts row, and pressing it asks the host for that destination. The set is the one
 * MainActivity passes, so a row drawn here is a row the app draws; the press asserts the destination, not a string.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1575dp-h728dp-260dpi")
class SettingsPageRowsAreBackedTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private fun findText(v: View, s: String): View? {
        if (v is TextView && v.text.toString() == s) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), s)?.let { return it }
        return null
    }

    private fun controlAround(v: View): View? {
        var p: View? = v
        while (p != null && !p.isClickable) p = p.parent as? View
        return p
    }

    @Test fun thePrayerAlertsRowIsOfferedAndAsksForItsOwnDestination() {
        assertTrue(
            "the app does not offer the prayer alerts page at all",
            SETTINGS_PAGES_THE_APP_BACKS.contains(Destination.PRAYER_SOUNDS),
        )
        var asked: Destination? = null
        val view = SettingsView(
            ctx,
            Settings(com.uobidah.madridtv.screensettings.PrefsStore(ctx)),
            { d -> asked = d },
            { },
            start = com.uobidah.madridtv.screensettings.SectionId.PRAYER,
            openable = SETTINGS_PAGES_THE_APP_BACKS,
        )
        val label = findText(view, Destination.PRAYER_SOUNDS.labelAr)
        assertNotNull("the settings list drew no prayer alerts row", label)
        val control = controlAround(label!!)
        assertNotNull("the prayer alerts row is not pressable", control)
        control!!.performClick()
        assertEquals("the row asked for a different page", Destination.PRAYER_SOUNDS, asked)
    }
}
