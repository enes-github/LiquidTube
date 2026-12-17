package com.enes.liquidtube.data

import kotlin.coroutines.cancellation.CancellationException

/**
 * [runCatching] for work that suspends. A coroutine that was cancelled (the screen closed, a newer search or station
 * replaced this one) has not failed: its CancellationException goes on up, so it is neither logged as an error nor
 * shown as "couldn't load", and the coroutine still ends.
 */
inline fun <T> runSuspendCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}
