package com.uobidah.madridtv

import com.uobidah.madridtv.designkit.Themes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The six looks are only real outside the settings screen if the stored one is installed at startup. These pin the three
 * cases that matter: the stored id is the one that gets installed, a fresh install lands on royal, and an id nobody
 * offers lands on royal rather than on some palette he never approved.
 */
class ThemeInstallTest {

    @After fun putRoyalBack() {
        Themes.current = Themes.ROYAL
    }

    @Test fun theStoredLookIsTheOneInstalled() {
        ThemeInstall.install("day")
        assertEquals("the stored daylight look was not installed", "DAY", Themes.current.id)
        ThemeInstall.install("silver_grey")
        assertEquals("the stored silver look was not installed", "SILVER_GREY", Themes.current.id)
        ThemeInstall.install("teal_mint")
        assertEquals("the stored turquoise look was not installed", "TEAL_MINT", Themes.current.id)
    }

    @Test fun aFreshInstallLandsOnRoyal() {
        ThemeInstall.install(null)
        assertEquals("a missing id did not install royal", "ROYAL", Themes.current.id)
        ThemeInstall.install("")
        assertEquals("an empty id did not install royal", "ROYAL", Themes.current.id)
    }

    @Test fun anIdNobodyOffersLandsOnRoyal() {
        ThemeInstall.install("purple")
        assertEquals("an unknown id installed something unseen", "ROYAL", Themes.current.id)
    }

    @Test fun everyStoredIdReachesItsOwnTheme() {
        val seen = HashSet<String>()
        for (id in listOf("royal", "emerald_gold", "teal_mint", "navy_gold", "day", "silver_grey")) {
            ThemeInstall.install(id)
            seen += Themes.current.id
        }
        assertEquals("two stored ids install the same theme", 6, seen.size)
        assertEquals("a look is missing from the installed set", Themes.ALL.map { it.id }.toSet(), seen)
    }
}
