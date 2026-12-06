package com.uobidah.madridlauncher.ui.sections

import java.time.format.DateTimeFormatter
import java.util.Locale

// Arabic letters, Latin digits (owner decision, 2026-12-06).
val ArabicLocale: Locale = Locale.forLanguageTag("ar-EG-u-nu-latn")
val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", ArabicLocale)
val GregorianFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", ArabicLocale)
val HijriFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", ArabicLocale)
