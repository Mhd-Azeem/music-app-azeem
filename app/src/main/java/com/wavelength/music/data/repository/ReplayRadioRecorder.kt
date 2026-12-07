package com.wavelength.music.data.repository

import com.wavelength.music.data.local.AppDatabase
import com.wavelength.music.data.local.ReplayRadioBucket
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Singleton
class ReplayRadioRecorder @Inject constructor(database: AppDatabase) {
    private val pending = Channel<List<ReplayRadioBucket>>(Channel.BUFFERED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (buckets in pending) {
                for (attempt in 0..2) {
                    try {
                        database.replayRadioDao().addBuckets(buckets)
                        break
                    } catch (_: android.database.sqlite.SQLiteException) {
                        if (attempt < 2) delay(250L * (attempt + 1))
                    }
                }
            }
        }
    }

    fun add(stationId: String, stationName: String, endMs: Long, durationMs: Long) {
        if (durationMs <= 0) return
        val buckets = buildList {
            var cursor = endMs - durationMs
            while (cursor < endMs) {
                val minute = Math.floorDiv(cursor, 60_000)
                val next = minOf(endMs, (minute + 1) * 60_000)
                add(ReplayRadioBucket(stationId, stationName, minute, next - cursor))
                cursor = next
            }
        }
        pending.trySend(buckets)
    }
}
