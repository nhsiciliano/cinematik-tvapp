package com.cinematik.app

import com.cinematik.app.data.StreamingIdLookup
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class StreamingIdLookupTest {

    private val ids = mapOf("P1874" to "915927")

    @Test
    fun aPressBeforeTheLookupReturnsStillGetsTheIds() = runTest {
        val lookup = StreamingIdLookup(backgroundScope) {
            delay(1_000)
            ids
        }
        assertEquals(ids, lookup.awaitIds(timeoutMs = 2_500))
    }

    @Test
    fun aSlowLookupGivesUpButServesTheNextPress() = runTest {
        val lookup = StreamingIdLookup(backgroundScope) {
            delay(10_000)
            ids
        }
        assertEquals(emptyMap<String, String>(), lookup.awaitIds(timeoutMs = 2_500))
        delay(8_000)
        assertEquals(ids, lookup.awaitIds(timeoutMs = 2_500))
    }

    @Test
    fun aFailedLookupMeansNoIdsInsteadOfACrash() = runTest {
        val lookup = StreamingIdLookup(backgroundScope) { throw IOException("offline") }
        assertEquals(emptyMap<String, String>(), lookup.awaitIds())
    }
}
