package com.uobidah.madridlauncher.ui.sections

import java.time.format.DateTimeFormatter
import java.util.Locale

val ArabicLocale: Locale = Locale.forLanguageTag("ar")
val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", ArabicLocale)
val GregorianFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", ArabicLocale)
val HijriFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", ArabicLocale)
