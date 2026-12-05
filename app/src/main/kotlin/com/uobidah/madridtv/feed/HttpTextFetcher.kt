package com.uobidah.madridtv.feed

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.datafeed.Fetched
import com.uobidah.madridtv.dataprayerweather.TextFetcher

/**
 * The prayer and weather sources take a text fetch that already speaks [DataResult], so a 404 stays "does not exist",
 * a 429 stays "back off" and a dead network stays offline. Nothing here throws.
 */
class HttpTextFetcher(private val http: HttpFetcher = HttpFetcher()) : TextFetcher {

    override fun get(url: String): DataResult<String> = when (val f = http.get(url)) {
        is Fetched.Body -> DataResult.Ok(f.text)
        is Fetched.HttpStatus -> DataResult.Failure(
            if (f.code == 404 || f.code == 410) FailureReason.NOT_FOUND else FailureReason.HTTP_ERROR,
            "http ${f.code}",
            f.code
        )
        Fetched.Offline -> DataResult.Failure(FailureReason.OFFLINE, "offline")
    }
}
