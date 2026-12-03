package com.cinematik.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Starts fetching a title's per-service ids as soon as its page opens and lets a button
 * press wait briefly for them. Without the wait, pressing OK before the lookup returns
 * would silently open the app's home screen instead of the title.
 */
class StreamingIdLookup(scope: CoroutineScope, fetch: suspend () -> Map<String, String>) {

    private val pending: Deferred<Map<String, String>> = scope.async {
        try {
            fetch()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Optional enrichment: without ids the buttons still open the app.
            emptyMap()
        }
    }

    /** The ids, or an empty map when the lookup failed or is still running after [timeoutMs]. */
    suspend fun awaitIds(timeoutMs: Long = DEFAULT_TIMEOUT_MS): Map<String, String> =
        withTimeoutOrNull(timeoutMs) { pending.await() } ?: emptyMap()

    companion object {
        // Wikidata's query service answered in 0.9 to 9 s from a real TV (2026-12-03),
        // so a short wait would miss most first visits. The UI shows "Abriendo…" meanwhile.
        const val DEFAULT_TIMEOUT_MS = 6_000L
    }
}
