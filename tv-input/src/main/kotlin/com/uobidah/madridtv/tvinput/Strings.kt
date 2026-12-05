package com.uobidah.madridtv.tvinput

/** Every user-facing line of this module, in Egyptian Arabic. Only the outcome that the TV confirmed claims success. */
object Strings {
    const val NO_SERVICE = "التلفزيون ده مفيهوش خدمة مدخلات، فمفيش تبديل HDMI"
    fun switched(n: Int) = "اتحوّل على HDMI $n"
    fun launchedLong(n: Int) = "بعتّ الأمر لـ HDMI $n، ومقدرش أتأكد إن الشاشة اتغيّرت. لو ماتغيّرتش اضغط تاني أو قولّي"
    fun launchedShort(n: Int) = "اتبعت الأمر لـ HDMI $n، من غير تأكيد"
    fun picker(n: Int) = "فتحت قائمة المدخلات، اختار HDMI $n منها بنفسك"
    fun failed(n: Int) = "مقدرتش أحوّل على HDMI $n. جرّب من قائمة المدخلات في التلفزيون"
    /** No inputs app is saved, so the app cannot open the TV's list for him: point at the remote's own source button. */
    fun failedNoApp(n: Int) = "مقدرتش أحوّل على HDMI $n. اضغط زرار المصدر في الريموت"

    /** The line for a finished press. [roomy] picks the long LAUNCHED form; the short one still says there is no confirmation. */
    fun forReport(r: SwitchReport, roomy: Boolean, hasInputsApp: Boolean = true): String = when (r.last?.outcome) {
        Outcome.SWITCHED -> switched(r.port)
        Outcome.LAUNCHED -> if (roomy) launchedLong(r.port) else launchedShort(r.port)
        Outcome.OPENED_PICKER -> picker(r.port)
        else -> if (hasInputsApp) failed(r.port) else failedNoApp(r.port)
    }
}
