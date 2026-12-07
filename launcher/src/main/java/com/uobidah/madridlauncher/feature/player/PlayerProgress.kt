package com.uobidah.madridlauncher.feature.player

import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.max
import kotlin.math.min

/**
 * كل أرقام المشغّل بتتولد من هنا.
 *
 * القاعدة اللي بُنيت عليها (docs/measure/CORRECTIONS.md #2): `position/duration`
 * مصدر واحد، والمقبض والتعبئة والتوقيتين كلهم مشتقين منه. الرندر الأصلي كان
 * فيه تلات قيم متضاربة (58% للتعبئة، 77.1% للأوقات، ووقت تالت مش متسق مع أي
 * منهم)، والقاعدة دي هي اللي بتمنع التكرار: مفيش رقم مكتوب في الكود.
 */
object PlayerProgress {

    /** نسبة التقدّم 0f..1f. مدة صفر أو سالبة = 0f، ومفيش قسمة على صفر. */
    fun fraction(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (positionMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    /** الوقت المنقضي بصيغة `h:mm:ss` أو `m:ss`. */
    fun elapsed(positionMs: Long, numerals: Numerals = Numerals.Latin): String = timecode(positionMs, numerals)

    /** الوقت المتبقي. */
    fun remaining(positionMs: Long, durationMs: Long, numerals: Numerals = Numerals.Latin): String =
        timecode(max(0L, durationMs - positionMs.coerceAtLeast(0L)), numerals)

    /**
     * `m:ss` تحت الساعة، و`h:mm:ss` فوقها. مش `0:05` لخمس ثواني في فيلم طويل،
     * ومش `00:00:05` لخمس ثواني في مقطع قصير.
     */
    fun timecode(ms: Long, numerals: Numerals = Numerals.Latin): String {
        val total = max(0L, ms) / 1000L
        val h = total / 3600L
        val m = (total % 3600L) / 60L
        val s = total % 60L
        return if (h > 0L) {
            "${Digits.of(h, numerals)}:${pad2(m, numerals)}:${pad2(s, numerals)}"
        } else {
            "${Digits.of(m, numerals)}:${pad2(s, numerals)}"
        }
    }

    /**
     * مركز المقبض بالبكسل على مسار عربي (RTL).
     *
     * المسار بيمتلئ من اليمين للشمال: عند 0f المقبض على الحافة اليمين، وعند 1f
     * على الشمال. الحساب ده هو نفسه اللي بيرسم عرض الجزء المشغّل، فالاثنين
     * مستحيل يختلفوا.
     */
    fun knobCenterX(trackLeftPx: Float, trackWidthPx: Float, fraction: Float): Float {
        val f = fraction.coerceIn(0f, 1f)
        return trackLeftPx + trackWidthPx - (trackWidthPx * f)
    }

    /** عرض الجزء المشغّل — نفس النسبة، مقاسة من الحافة اليمين. */
    fun playedWidthPx(trackWidthPx: Float, fraction: Float): Float =
        trackWidthPx * fraction.coerceIn(0f, 1f)

    private fun pad2(v: Long, numerals: Numerals): String =
        if (v < 10L) "0${Digits.of(v, numerals)}" else Digits.of(v, numerals)

    /** حدود التقريب: مش بنقرب للنسبة، بنقرب للبكسل عشان المقبض ميطلعش بره المسار. */
    fun clampKnob(centerX: Float, trackLeftPx: Float, trackWidthPx: Float, knobPx: Float): Float {
        val half = knobPx / 2f
        val lo = trackLeftPx + min(half, trackWidthPx / 2f)
        val hi = trackLeftPx + trackWidthPx - min(half, trackWidthPx / 2f)
        return centerX.coerceIn(lo, hi)
    }
}

/**
 * الأرقام في الواجهة — **لكل شاشة، مش لكل التطبيق** (قرار المستخدم):
 *
 * - `Eastern` (٠١٢٣): أي شاشة نصها قرآن أو أرقام صفحات/آيات/سور — المصحف،
 *   الفاتحة، صفحة القراءة، مشغّل القراءة، فهرس السور، مقارنة الخطوط.
 * - `Latin` (0123): كل الباقي — المشغل، التوقيتات، الإعدادات، المكتبة،
 *   الرئيسية، الأذكار، الابتهالات، العدّادات، التواريخ، السن، صفحة القراء.
 *
 * الشاشة بتحدد النمط مرة واحدة عبر [LocalNumerals]، ومحدش بيكتب أرقام بنفسه.
 */
enum class Numerals { Latin, Eastern }

val LocalNumerals = staticCompositionLocalOf { Numerals.Latin }

object Digits {

    private val eastern = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    fun of(value: Long, numerals: Numerals = Numerals.Latin): String = of(value.toString(), numerals)

    fun of(value: Int, numerals: Numerals = Numerals.Latin): String = of(value.toLong(), numerals)

    fun of(raw: String, numerals: Numerals = Numerals.Latin): String {
        if (numerals == Numerals.Latin) return raw
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            sb.append(if (ch in '0'..'9') eastern[ch - '0'] else ch)
        }
        return sb.toString()
    }
}
