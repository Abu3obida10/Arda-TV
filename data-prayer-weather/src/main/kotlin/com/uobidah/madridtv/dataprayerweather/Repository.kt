package com.uobidah.madridtv.dataprayerweather

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.contracts.WeatherForecast
import java.time.LocalDate

/** The network seam. The host binds it to core-net (cache, age limits). Never throws. */
fun interface TextFetcher {
    fun get(url: String): DataResult<String>
}

class PrayerWeatherRepository(
    private val fetcher: TextFetcher,
    private val point: PinnedPoint = PinnedPoint.SAQULA,
) {
    fun prayerTimes(date: LocalDate): DataResult<PrayerTimes> =
        parseWith(fetcher.get(Sources.aladhanUrl(date, point)), AladhanParser::parse)

    fun weather(): DataResult<WeatherForecast> =
        parseWith(fetcher.get(Sources.openMeteoUrl(point)), OpenMeteoParser::parse)

    /** Days that could not be read are absent from the map. */
    fun prayerDays(from: LocalDate, days: Int): Map<LocalDate, PrayerTimes> {
        val out = LinkedHashMap<LocalDate, PrayerTimes>()
        for (i in 0 until days) {
            val d = from.plusDays(i.toLong())
            val r = prayerTimes(d)
            val v = when (r) {
                is DataResult.Ok -> r.value
                is DataResult.Failure -> r.fallback?.value
            }
            if (v != null) out[d] = v
        }
        return out
    }

    private fun <T> parseWith(r: DataResult<String>, parse: (String) -> DataResult<T>): DataResult<T> = when (r) {
        is DataResult.Ok -> when (val p = parse(r.value)) {
            is DataResult.Ok -> DataResult.Ok(p.value, r.servedFromCache, r.sourceUpdatedMs, r.ageMs)
            is DataResult.Failure -> p
        }
        is DataResult.Failure -> DataResult.Failure(
            r.reason, r.detail, r.httpStatus,
            r.fallback?.let { fb -> (parse(fb.value) as? DataResult.Ok)?.let { DataResult.Ok(it.value, fb.servedFromCache, fb.sourceUpdatedMs, fb.ageMs) } },
        )
    }
}
