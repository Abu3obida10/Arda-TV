package com.uobidah.madridtv.designkit

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.os.Build

/**
 * Two bundled faces, both SIL Open Font License 1.1, both free to ship in a paid or free app:
 *
 * - fonts/kufi_v.ttf is Noto Kufi Arabic (variable, wght 100-900), Copyright Google LLC,
 *   SIL OFL 1.1, source https://github.com/notofonts/arabic. It is the text face: it covers every
 *   Arabic letter, every harakah and the Quranic marks, so no string can fall back to a system face.
 * - fonts/reemkufi_v.ttf is Reem Kufi (variable, wght 400-700), Copyright the Reem Kufi Project
 *   Authors, SIL OFL 1.1, source https://github.com/aliftype/reem-kufi. It is the display face:
 *   sharper, more geometric Kufi for screen titles, scores and the clock.
 *
 * The licence text of both ships beside them in assets/fonts (OFL-NotoKufiArabic.txt,
 * OFL-ReemKufi.txt). Neither file is modified, so the Reserved Font Name rules are satisfied as-is:
 * do not rename the families inside the fonts.
 */
object Kufi {
    /** Typeface.create(Typeface, int, boolean) is API 28. minSdk is 26, so older devices take the Builder path. */
    internal fun usesWeightApi(sdk: Int): Boolean = sdk >= 28

    /** The wght axis setting for a weight, used on API 26 and 27. */
    internal fun variation(weight: Int): String = "'wght' ${weight.coerceIn(100, 900)}"

    /** One place that makes a weighted face, safe on every API level from 26. */
    // Typeface.create(Typeface, int, Boolean) is API 28. The call is guarded at runtime by usesWeightApi(sdk); lint cannot follow it because sdk is injectable for tests.
    @SuppressLint("NewApi")
    internal fun weighted(c: Context, face: String, parent: Typeface, weight: Int, sdk: Int = Build.VERSION.SDK_INT): Typeface {
        if (usesWeightApi(sdk)) return Typeface.create(parent, weight, false)
        val built = try {
            Typeface.Builder(c.applicationContext.assets, face).setFontVariationSettings(variation(weight)).build()
        } catch (e: Exception) {
            null
        }
        return built ?: Typeface.create(parent, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
    }

    private var base: Typeface? = null
    private var bold: Typeface? = null
    private var medium: Typeface? = null
    private var display: Typeface? = null
    private var displayBold: Typeface? = null

    private fun base(c: Context): Typeface =
        base ?: Typeface.createFromAsset(c.applicationContext.assets, Fonts.TEXT_FACE).also { base = it }

    private fun displayBase(c: Context): Typeface =
        display ?: Typeface.createFromAsset(c.applicationContext.assets, Fonts.DISPLAY_FACE).also { display = it }

    fun bold(c: Context): Typeface = bold ?: weighted(c, Fonts.TEXT_FACE, base(c), 700).also { bold = it }
    fun medium(c: Context): Typeface = medium ?: weighted(c, Fonts.TEXT_FACE, base(c), 500).also { medium = it }

    /** Reem Kufi at 600, for Type.HEADLINE and up. */
    fun display(c: Context): Typeface = displayBold ?: weighted(c, Fonts.DISPLAY_FACE, displayBase(c), 600).also { displayBold = it }

    /** Reem Kufi at 700, for Type.DISPLAY and Type.SCORE. */
    fun displayHeavy(c: Context): Typeface = weighted(c, Fonts.DISPLAY_FACE, displayBase(c), 700)

}
