package com.uobidah.madridtv.dataprayerweather

import java.time.LocalDate

/** Request URLs. Aladhan method 5 (Egyptian General Authority of Survey) and Open-Meteo, called directly. */
object Sources {
    fun aladhanUrl(date: LocalDate, p: PinnedPoint): String =
        "https://api.aladhan.com/v1/timings/${dmy(date)}?latitude=${p.latitude}&longitude=${p.longitude}&method=5"

    /**
     * dd-MM-yyyy written by hand, ASCII digits only. This string goes into the request path, and a DateTimeFormatter
     * under an Arabic locale writes Arabic-Indic digits on Android: the request then fails and the prayer row comes back
     * empty with nothing in the log to say why. A date in a URL is never a place for a locale.
     */
    private fun dmy(date: LocalDate): String =
        two(date.dayOfMonth) + "-" + two(date.monthValue) + "-" + date.year

    private fun two(v: Int): String = if (v < 10) "0" + v else v.toString()

    fun openMeteoUrl(p: PinnedPoint): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${p.latitude}&longitude=${p.longitude}" +
            "&current=temperature_2m,weather_code,wind_speed_10m,relative_humidity_2m" +
            "&hourly=temperature_2m,weather_code,precipitation_probability" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&timezone=${p.zone.id.replace("/", "%2F")}&forecast_days=7"
}
