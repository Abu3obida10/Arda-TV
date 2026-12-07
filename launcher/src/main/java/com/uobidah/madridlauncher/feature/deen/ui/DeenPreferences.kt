package com.uobidah.madridlauncher.feature.deen.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily

/**
 * Where the reader's font, theme and page-number choice is kept.
 *
 * The app lane implements this over whatever settings store the launcher already has; the
 * in-memory implementation below keeps the screens working on their own.
 */
interface DeenReaderPreferences {
    fun fontId(): String
    fun setFontId(fontId: String)
    fun themeMode(): DeenThemeMode
    fun setThemeMode(mode: DeenThemeMode)
    fun showPageNumber(): Boolean
    fun setShowPageNumber(show: Boolean)
}

class InMemoryDeenReaderPreferences(
    private var fontId: String = DeenFonts.DEFAULT_ID,
    private var mode: DeenThemeMode = DeenThemeMode.PAPER,
    private var pageNumber: Boolean = false
) : DeenReaderPreferences {
    override fun fontId(): String = fontId
    override fun setFontId(fontId: String) { this.fontId = fontId }
    override fun themeMode(): DeenThemeMode = mode
    override fun setThemeMode(mode: DeenThemeMode) { this.mode = mode }
    override fun showPageNumber(): Boolean = pageNumber
    override fun setShowPageNumber(show: Boolean) { pageNumber = show }
}

/** Font, theme and page-number state shared by both sections. */
@Stable
class DeenReaderUiState(
    val catalog: List<DeenFont>,
    initialFontId: String,
    initialMode: DeenThemeMode,
    initialShowPageNumber: Boolean,
    private val preferences: DeenReaderPreferences?
) {
    var fontId by mutableStateOf(initialFontId)
        private set
    var mode by mutableStateOf(initialMode)
        private set
    var showPageNumber by mutableStateOf(initialShowPageNumber)
        private set

    val colors: DeenColors get() = colorsFor(mode)

    val fontFamily: FontFamily get() = DeenFonts.familyOf(catalog, fontId)

    fun selectFont(fontId: String) {
        if (fontId == this.fontId) return
        this.fontId = fontId
        preferences?.setFontId(fontId)
    }

    fun selectMode(mode: DeenThemeMode) {
        if (mode == this.mode) return
        this.mode = mode
        preferences?.setThemeMode(mode)
    }

    fun selectShowPageNumber(show: Boolean) {
        if (show == showPageNumber) return
        showPageNumber = show
        preferences?.setShowPageNumber(show)
    }
}

@Composable
fun rememberDeenReaderUiState(
    preferences: DeenReaderPreferences?,
    catalog: List<DeenFont>
): DeenReaderUiState = remember(preferences, catalog) {
    DeenReaderUiState(
        catalog = catalog,
        initialFontId = preferences?.fontId() ?: DeenFonts.DEFAULT_ID,
        initialMode = preferences?.themeMode() ?: DeenThemeMode.PAPER,
        initialShowPageNumber = preferences?.showPageNumber() ?: false,
        preferences = preferences
    )
}
