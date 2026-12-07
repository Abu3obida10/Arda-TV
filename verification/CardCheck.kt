import com.uobidah.madridlauncher.feature.prayer.*
import com.uobidah.madridlauncher.feature.prayer.ui.AdhkarArt
import com.uobidah.madridlauncher.feature.prayer.ui.PrayerArt
import com.uobidah.madridlauncher.feature.prayer.ui.PrayerCardText
import com.uobidah.madridlauncher.feature.prayer.ui.Sky
import java.time.LocalDate
import java.time.LocalTime

private var failures = 0
private fun check(name: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println((if (ok) "PASS " else "FAIL ") + name + " = " + actual + (if (ok) "" else " (expected $expected)"))
}

fun main() {
    val today = PrayerDay(LocalDate.parse("2026-12-07"), LocalTime.parse("05:06"), LocalTime.parse("06:37"),
        LocalTime.parse("11:49"), LocalTime.parse("14:42"), LocalTime.parse("17:00"), LocalTime.parse("18:22"))
    val tomorrow = PrayerDay(LocalDate.parse("2026-12-08"), LocalTime.parse("05:07"), LocalTime.parse("06:37"),
        LocalTime.parse("11:50"), LocalTime.parse("14:41"), LocalTime.parse("17:01"), LocalTime.parse("18:23"))

    val maghrib = AdhanSchedule.next(today.date.atTime(16, 53), today, tomorrow)!!
    val card = PrayerCardText.adhan(maghrib, today.date.atTime(16, 53))
    check("adhan sentence at seven minutes", card.sentence, "اقتراب وقت صلاة المغرب بعد 7 دقائق")
    val tenOut = AdhanSchedule.next(today.date.atTime(16, 50), today, tomorrow)!!
    check("the owner's exact sentence", PrayerCardText.adhan(tenOut, today.date.atTime(16, 50)).sentence,
        "اقتراب وقت صلاة المغرب بعد 10 دقائق")
    check("progress starts at zero", PrayerCardText.adhan(tenOut, today.date.atTime(16, 50)).progress, 0f)
    check("adhan clock", card.clock, "17:00")
    check("adhan progress", card.progress, 0.3f)
    check("adhan art", card.art, PrayerArt.MOSQUE)
    val inTime = AdhanSchedule.next(today.date.atTime(16, 59), today, tomorrow)!!
    check("one minute left", PrayerCardText.adhan(inTime, today.date.atTime(16, 59)).sentence,
        "اقتراب وقت صلاة المغرب بعد دقيقة واحدة")
    val entered = PrayerCardText.adhan(maghrib, today.date.atTime(17, 0))
    check("entered", entered.sentence, "دخل وقت صلاة المغرب")
    check("phrase 1", PrayerCardText.minutesPhrase(1), "دقيقة واحدة")
    check("phrase 2", PrayerCardText.minutesPhrase(2), "دقيقتين")
    check("phrase 3", PrayerCardText.minutesPhrase(3), "3 دقائق")
    check("phrase 7", PrayerCardText.minutesPhrase(7), "7 دقائق")
    check("phrase 10", PrayerCardText.minutesPhrase(10), "10 دقائق")
    check("phrase 11", PrayerCardText.minutesPhrase(11), "11 دقيقة")
    check("phrase 15", PrayerCardText.minutesPhrase(15), "15 دقيقة")
    check("phrase 42", PrayerCardText.minutesPhrase(42), "42 دقيقة")
    check("phrase 60", PrayerCardText.minutesPhrase(60), "ساعة")
    check("the number is a digit", card.sentence.contains("7"), true)

    val evening = AdhkarWindows.next(today.date.atTime(12, 0), today, tomorrow)!!
    check("adhkar title", PrayerCardText.adhkar(evening).title, "وقت أذكار المساء")

    check("both numbers missing: no card", PrayerCardText.weather(null, null, 0, true), null)
    val both = PrayerCardText.weather(18.4, 8.9, 0, true)!!
    check("weather sentence", both.sentence, "طقس اليوم، الكبرى 18°، الصغرى 9°")
    check("weather has no current temperature", both.sentence.contains("15"), false)
    check("weather sky", both.sky, Sky.CLEAR_DAY)
    check("only the maximum", PrayerCardText.weather(18.4, null, 0, true)!!.sentence, "طقس اليوم، الكبرى 18°")
    check("only the minimum", PrayerCardText.weather(null, 8.9, 0, true)!!.sentence, "طقس اليوم، الصغرى 9°")
    check("clear day", PrayerCardText.skyFor(0, true), Sky.CLEAR_DAY)
    check("clear night", PrayerCardText.skyFor(0, false), Sky.CLEAR_NIGHT)
    check("partly day", PrayerCardText.skyFor(2, true), Sky.PARTLY_DAY)
    check("partly night", PrayerCardText.skyFor(1, false), Sky.PARTLY_NIGHT)
    check("overcast", PrayerCardText.skyFor(3, true), Sky.CLOUDY)
    check("fog", PrayerCardText.skyFor(45, true), Sky.FOG)
    check("rain", PrayerCardText.skyFor(63, true), Sky.RAIN)
    check("showers are rain", PrayerCardText.skyFor(81, true), Sky.RAIN)
    check("snow", PrayerCardText.skyFor(73, true), Sky.SNOW)
    check("thunder", PrayerCardText.skyFor(95, true), Sky.THUNDER)
    check("unknown code draws nothing", PrayerCardText.skyFor(1200, true), Sky.UNKNOWN)
    check("no code draws nothing", PrayerCardText.skyFor(null, true), Sky.UNKNOWN)

    val long = "أَعُوذُ بِاللَّهِ مِنَ الشَّيْطَانِ الرَّجِيمِ ".repeat(6)
    val short = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ"
    val eveningCard = PrayerCardText.adhkar(evening)
    check("evening art", eveningCard.art, AdhkarArt.LANTERN)
    val morning = AdhkarWindows.next(today.date.atTime(4, 0), today, tomorrow)!!
    check("morning art", PrayerCardText.adhkar(morning).art, AdhkarArt.SUN)
    check("morning title", PrayerCardText.adhkar(morning).title, "وقت أذكار الصباح")
    println(if (failures == 0) "ALL CHECKS PASSED" else "$failures CHECK(S) FAILED")
    if (failures != 0) throw IllegalStateException("$failures checks failed")
}
