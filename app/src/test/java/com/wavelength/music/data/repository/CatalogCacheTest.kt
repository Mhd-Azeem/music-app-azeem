package com.wavelength.music.data.repository

import com.wavelength.music.data.cache.TtlCache
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogCacheTest {
    @Test
    fun coalescesConcurrentLookupsWithoutCallingProviders() = runBlocking {
        for (users in listOf(4, 10, 25, 50, 100, 500, 1000)) {
            val cache = TtlCache<String, String>()
            val upstream = AtomicInteger()
            val start = CompletableDeferred<Unit>()
            val jobs = List(users) {
                async(Dispatchers.Default) {
                    start.await()
                    cache.getOrPut("same-query", 60_000, 0) {
                        upstream.incrementAndGet()
                        delay(25)
                        "result"
                    }
                }
            }
            start.complete(Unit)
            assertEquals(List(users) { "result" }, jobs.awaitAll())
            assertEquals(1, upstream.get())
        }
    }

    @Test
    fun evictsOldEntriesAndExpiresCachedValues() = runBlocking {
        var now = 0L
        val cache = TtlCache<String, Int>(maxEntries = 2, clock = { now })
        suspend fun read(key: String, value: Int) = cache.getOrPut(key, 10, 0) { value }

        assertEquals(1, read("a", 1))
        assertEquals(2, read("b", 2))
        assertEquals(1, read("a", 3))
        assertEquals(4, read("c", 4))
        assertEquals(5, read("b", 5))
        now = 10
        assertEquals(6, read("c", 6))
    }
}
