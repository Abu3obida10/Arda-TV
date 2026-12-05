package com.uobidah.madridtv.screensettings

import android.content.Context
import android.graphics.Typeface

/**
 * The bundled faces: five open-licensed Arabic families plus the kit's default Kufi. Every file is SIL Open Font
 * License 1.1 and its licence text ships beside it in assets/fonts. Each was subset to the Arabic block, Latin
 * letters and digits, and punctuation, with the Arabic shaping features kept.
 */
object FontFaces {
    data class Face(val id: String, val labelAr: String, val asset: String?, val licence: String, val family: String)

    val ALL: List<Face> = listOf(
        Face("kufi", "الكوفي", null, "OFL-NotoKufiArabic.txt in design-kit", "Noto Kufi Arabic"),
        Face("amiri", "أميري", "fonts/Amiri-Regular.ttf", "OFL-amiri.txt", "Amiri"),
        Face("cairo", "القاهرة", "fonts/Cairo-Regular.ttf", "OFL-cairo.txt", "Cairo"),
        Face("almarai", "المراعي", "fonts/Almarai-Regular.ttf", "OFL-almarai.txt", "Almarai"),
        Face("tajawal", "تجوال", "fonts/Tajawal-Regular.ttf", "OFL-tajawal.txt", "Tajawal"),
        Face("plex_arabic", "آي بي إم بلكس", "fonts/IBMPlexSansArabic-Regular.ttf", "OFL-ibmplexsansarabic.txt", "IBM Plex Sans Arabic")
    )

    fun of(id: String): Face = ALL.firstOrNull { it.id == id } ?: ALL[0]

    /** Null for the default face, which keeps the kit's own Kufi. */
    fun typeface(ctx: Context, id: String, bold: Boolean = false): Typeface? {
        val asset = of(id).asset ?: return null
        val base = runCatching { Typeface.createFromAsset(ctx.assets, asset) }.getOrNull() ?: return null
        return if (bold) Typeface.create(base, Typeface.BOLD) else base
    }
}
