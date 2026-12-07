package com.uobidah.madridlauncher.feature.deen.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The two drawer entries and the Quran, each opening this section at a different place. */
enum class DeenDestination(val arabicTitle: String) {
    ADHKAR_BOOK("حصن المسلم"),
    ADHKAR_MORNING_EVENING("الأذكار"),
    QURAN("المصحف")
}

/**
 * Entry point for the app lane. One call per drawer entry or home shortcut:
 *
 *   DeenSection(destination = DeenDestination.QURAN, onExit = { navController.popBackStack() })
 *
 * Back inside the section moves one level and calls [onExit] from the top of each section.
 */
@Composable
fun DeenSection(
    destination: DeenDestination,
    onExit: () -> Unit = {},
    preferences: DeenReaderPreferences? = null,
    showReaderControls: Boolean = true,
    modifier: Modifier = Modifier
) {
    when (destination) {
        DeenDestination.ADHKAR_BOOK -> AdhkarSection(
            initialOccasionId = null,
            onExit = onExit,
            preferences = preferences,
            showReaderControls = showReaderControls,
            modifier = modifier
        )
        DeenDestination.ADHKAR_MORNING_EVENING -> AdhkarSection(
            initialOccasionId = OCCASION_MORNING_EVENING,
            onExit = onExit,
            preferences = preferences,
            showReaderControls = showReaderControls,
            modifier = modifier
        )
        DeenDestination.QURAN -> QuranSection(
            onExit = onExit,
            preferences = preferences,
            showReaderControls = showReaderControls,
            modifier = modifier
        )
    }
}

/** The occasion id the asset uses for «أذكار الصباح والمساء». */
const val OCCASION_MORNING_EVENING: String = "morning_evening"
