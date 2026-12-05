package com.uobidah.madridtv.contracts

enum class FailureReason {
    /** No network. */
    OFFLINE,
    /** Server answered 404 or 410. The thing does not exist (crest policy keys its miss marker on this alone). */
    NOT_FOUND,
    /** Any other non-2xx answer. */
    HTTP_ERROR,
    /** 429 or a source asking to back off. */
    RATE_LIMITED,
    /** Body arrived but does not match the contract. */
    PARSE_ERROR,
    /** Refresh failed and only a cached copy older than the allowed age exists. It is attached as [DataResult.Failure.fallback]. */
    STALE_CACHE,
    /** Source answered fine and has nothing. Never guessed. */
    NO_DATA
}

/** Every repository call returns this. No exceptions cross the boundary. */
sealed interface DataResult<out T> {
    /**
     * @param servedFromCache true when the value came from the device cache, not from this call's network read.
     * @param sourceUpdatedMs the source file's own updated stamp when it has one, else null.
     * @param ageMs how old the cached copy is when served from cache, else 0.
     */
    data class Ok<out T>(
        val value: T,
        val servedFromCache: Boolean = false,
        val sourceUpdatedMs: Long? = null,
        val ageMs: Long = 0L
    ) : DataResult<T>

    data class Failure<out T>(
        val reason: FailureReason,
        val detail: String,
        val httpStatus: Int? = null,
        /** Last known good copy, when there is one. The caller decides whether to show it, and must label it as old. */
        val fallback: Ok<T>? = null
    ) : DataResult<T>
}

inline fun <T, R> DataResult<T>.map(f: (T) -> R): DataResult<R> = when (this) {
    is DataResult.Ok -> DataResult.Ok(f(value), servedFromCache, sourceUpdatedMs, ageMs)
    is DataResult.Failure -> DataResult.Failure(reason, detail, httpStatus, fallback?.let { DataResult.Ok(f(it.value), it.servedFromCache, it.sourceUpdatedMs, it.ageMs) })
}

fun <T> DataResult<T>.valueOrNull(): T? = (this as? DataResult.Ok)?.value
