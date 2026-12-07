package com.uobidah.madridlauncher.ui.sections

import java.time.format.DateTimeFormatter
import java.util.Locale

// Arabic letters, Latin digits (owner decision, 2026-12-06).
val ArabicLocale: Locale = Locale.forLanguageTag("ar-EG-u-nu-latn")
// Seconds on screen: the tick is one second and he asked to see it move.
val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", ArabicLocale)
val GregorianFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", ArabicLocale)
val HijriFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", ArabicLocale)
