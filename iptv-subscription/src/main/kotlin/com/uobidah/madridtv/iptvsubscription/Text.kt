package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.FailureReason

/**
 * Every line the screen says, in one place and in the user's language. A failure is never a code on screen: each
 * reason below is a sentence that says what happened, and the ones that can suggest a next step do.
 */
object Text {

    const val TITLE = "إضافة اشتراك IPTV"
    const val SUBTITLE = "الصق رابط قائمة M3U، أو بيانات Xtream Codes"
    const val FIELD_LINK = "الرابط"
    const val FIELD_PASTE = "الصق الرابط هنا"
    const val FIELD_HOST = "عنوان السيرفر"
    const val FIELD_USER = "اسم المستخدم"
    const val FIELD_PASS = "كلمة المرور"
    const val BTN_CHECK = "تحقق"
    const val BTN_SAVE = "حفظ المصدر"
    const val BTN_EDIT = "تعديل"
    const val BTN_REMOVE = "حذف"
    const val BTN_OPEN = "عرض القنوات"
    const val BTN_RETRY = "حاول مرة أخرى"
    const val CHECKING = "جارٍ التحقق من المصدر…"
    const val SAVED = "تم الحفظ"
    const val EMPTY = "لا توجد مصادر محفوظة بعد"
    const val EMPTY_BODY = "أضف قائمة M3U أو حساب Xtream ليظهر هنا"
    const val UNKNOWN = "غير معروف"
    const val QR_HINT = "أو امسح رمز QR من الهاتف للصق البيانات"
    const val HINT = "OK اختيار · رجوع للخروج"

    // ---- the channel browser ------------------------------------------------------------------------------------
    const val CHANNELS_TITLE = "قنوات الاشتراك"
    const val SEARCH_FIELD = "ابحث باسم القناة"
    const val CHANNELS_LOADING = "جارٍ قراءة قنوات الاشتراك…"
    const val NO_CHANNELS = "المصدر لا يحمل أي قناة"
    const val NO_MATCH = "لا توجد قناة بهذا الاسم"
    const val PREV = "السابق"
    const val NEXT = "التالي"

    /** How many of how many, said as numbers: the page he is on, never a bar with no labels. */
    fun pageRange(first: Int, last: Int, of: Int): String = "$first–$last من $of"

    fun channelsReady(channels: Int, groups: Int): String = "القنوات: $channels · المجموعات: $groups"

    /** The match names a channel his subscription does not carry: said in words, with the search left on that name. */
    const val CHANNEL_NOT_IN_SUBSCRIPTION = "القناة دي مش في اشتراكك"
    /** A match whose row carries no channel at all: the feed says nothing, and the screen must not pretend it does. */
    const val NO_CHANNEL_FOR_MATCH = "البيانات مفيش فيها قناة للماتش ده"

    /** A playlist that checked out: the numbers are the list's own, and the sample is its first names. */
    fun playlistReady(summary: PlaylistSummary): String =
        "القنوات: ${summary.channels} · المجموعات: ${summary.groups}" +
            if (summary.truncated) " · القائمة أطول من أن تُقرأ كاملة" else ""

    fun sampleLine(summary: PlaylistSummary): String =
        if (summary.sample.isEmpty()) "" else summary.sample.joinToString(" · ")

    /** A panel login that checked out. Absent facts are said to be unknown, never filled with a zero. */
    /** A panel status is a machine word. It is said in Arabic, and a word we do not know is "غير معروف", never raw. */
    internal fun statusLabel(raw: String?): String? = when (raw?.trim()?.lowercase()) {
        null, "" -> null
        "active", "enabled", "1", "true" -> "الحساب يعمل"
        "expired", "disabled", "0", "false" -> "انتهى الاشتراك"
        "banned", "suspended", "blocked" -> "الحساب موقوف"
        "trial" -> "حساب تجريبي"
        else -> null
    }

    fun accountReady(account: XtreamAccount, nowMs: Long): String {
        val state = when {
            account.expiredAt(nowMs) -> "انتهى الاشتراك"
            account.active -> "الحساب يعمل"
            else -> statusLabel(account.status) ?: "الحالة: $UNKNOWN"
        }
        val expiry = account.expDateMs?.let { "ينتهي: " + dateOf(it) } ?: "تاريخ الانتهاء: $UNKNOWN"
        val conns = account.maxConnections?.let { "الاتصالات: $it" } ?: "الاتصالات: $UNKNOWN"
        return "$state · $expiry · $conns"
    }

    fun sourceRow(record: SourceRecord): String {
        val count = record.channels?.let {
            when {
                it == 1 -> "قناة واحدة"
                it == 2 -> "قناتان"
                it in 3..10 -> "$it قنوات"
                else -> "$it قناة"
            }
        } ?: "العدد: $UNKNOWN"
        val kind = if (record.kind == SourceKind.XTREAM) "Xtream" else "M3U"
        return "$kind · $count"
    }

    fun reason(r: FailureReason): String = when (r) {
        FailureReason.OFFLINE -> "لا يوجد اتصال بالإنترنت"
        FailureReason.NOT_FOUND -> "العنوان غير موجود على السيرفر"
        FailureReason.HTTP_ERROR -> "السيرفر رفض الطلب"
        FailureReason.RATE_LIMITED -> "السيرفر يطلب التمهّل، حاول بعد قليل"
        FailureReason.PARSE_ERROR -> "الرد ليس قائمة قنوات ولا رد Xtream صحيح"
        FailureReason.STALE_CACHE -> "لا يوجد رد جديد، وهذه نسخة قديمة"
        FailureReason.NO_DATA -> "المصدر لا يحمل أي قناة"
    }

    /** Plain words for the one case the app's own network policy decides, so the screen never pretends. */
    const val CLEARTEXT_BLOCKED = "السيرفر يستخدم http غير المشفّر، والنظام يمنعه"

    /** yyyy-MM-dd from a millisecond stamp, in the device's own zone. */
    fun dateOf(ms: Long): String {
        val zone = java.util.TimeZone.getDefault()
        val cal = java.util.Calendar.getInstance(zone).apply { timeInMillis = ms }
        return "%04d-%02d-%02d".format(
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }
}
