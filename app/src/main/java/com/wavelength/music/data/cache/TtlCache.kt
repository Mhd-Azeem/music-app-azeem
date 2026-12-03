package com.wavelength.music.data.cache

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private class Entry<V>(val value: V, val cachedAtMs: Long, val lifetimeMs: Long)
private class KeyLock(val mutex: Mutex = Mutex(), var users: Int = 0)

/**
 * In-memory stale-while-revalidate cache for repository-level network calls, mirroring the
 * backend's Cache API/KV layer on the client: a fresh hit returns instantly with no network call;
 * a stale hit still returns instantly but kicks off a background refresh so the *next* call gets
 * newer data (falling back to the last good value if that refresh fails); a miss blocks on
 * [fetch] like a normal cold call, deduplicated so concurrent misses for the same key only hit the
 * network once. Process-lifetime only (not persisted) — the OkHttp disk cache is what survives
 * app restarts; this exists to avoid re-hitting the network and re-parsing JSON for repeat calls
 * within a single app session (e.g. Home's featured/suggested/daily-mix sections all searching
 * overlapping queries).
 */
class TtlCache<K : Any, V>(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val maxEntries: Int = 256,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    private val guard = Any()
    private val entries = LinkedHashMap<K, Entry<V>>(16, 0.75f, true)
    private val locks = mutableMapOf<K, KeyLock>()

    init { require(maxEntries > 0) }

    private fun lookup(key: K) = synchronized(guard) {
        entries[key]?.takeIf { clock() - it.cachedAtMs < it.lifetimeMs }
            ?: entries.remove(key).let { null }
    }

    private fun store(key: K, value: V, lifetimeMs: Long): V {
        synchronized(guard) {
            val now = clock()
            entries.values.removeAll { now - it.cachedAtMs >= it.lifetimeMs }
            entries[key] = Entry(value, now, lifetimeMs)
            while (entries.size > maxEntries) entries.remove(entries.keys.first())
        }
        return value
    }

    private fun acquire(key: K) = synchronized(guard) {
        locks.getOrPut(key) { KeyLock() }.also { it.users++ }
    }

    private fun release(key: K, lock: KeyLock) = synchronized(guard) {
        if (--lock.users == 0) locks.remove(key)
    }

    /** [forceRefresh] skips both the fresh and stale hits below and always blocks on [fetch] for a
     * genuine call, still deduplicated via the same per-key lock — for callers like pull-to-refresh
     * where returning an instantly-cached value would defeat the point of a visible loading state. */
    suspend fun getOrPut(
        key: K,
        freshForMs: Long,
        staleForMs: Long,
        forceRefresh: Boolean = false,
        fetch: suspend () -> V
    ): V {
        val initial = lookup(key)
        val lifetimeMs = freshForMs + staleForMs
        if (!forceRefresh && initial != null) {
            if (clock() - initial.cachedAtMs >= freshForMs) {
                refreshInBackground(key, initial, lifetimeMs, fetch)
            }
            return initial.value
        }

        val lock = acquire(key)
        return try {
            lock.mutex.withLock {
                val current = lookup(key)
                if (current != null && (!forceRefresh || current !== initial)) current.value
                else store(key, fetch(), lifetimeMs)
            }
        } finally {
            release(key, lock)
        }
    }

    private fun refreshInBackground(key: K, stale: Entry<V>, lifetimeMs: Long, fetch: suspend () -> V) {
        val lock = acquire(key)
        if (!lock.mutex.tryLock()) {
            release(key, lock)
            return
        }
        scope.launch {
            try {
                if (lookup(key) === stale) store(key, fetch(), lifetimeMs)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The cached value remains usable until its expiry.
            }
        }.invokeOnCompletion {
            lock.mutex.unlock()
            release(key, lock)
        }
    }
}
