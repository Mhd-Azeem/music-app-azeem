package com.wavelength.music.data.repository

import androidx.room.withTransaction
import com.wavelength.music.data.local.AppDatabase
import com.wavelength.music.data.model.ReplayPeriod
import com.wavelength.music.data.model.buildReplaySnapshot
import com.wavelength.music.data.model.withDurations
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class CinematicReplayRepository @Inject constructor(
    private val database: AppDatabase,
    private val listening: ListeningTimeRepository
) {
    private val plays get() = database.playEventDao()
    private val radio get() = database.replayRadioDao()

    val earliest = combine(plays.observeFirstPlay(), radio.observeFirstMinute(), listening.summary) { play, minute, _ ->
        listOfNotNull(play, minute?.times(60_000), listening.earliestReplayDayMs()).minOrNull()
    }

    fun observeMusic(period: ReplayPeriod) = combine(
        plays.observeReplayChanges().map {
            val (rows, starts) = database.withTransaction {
                plays.replayCounts(period.startMs, period.endMs) to plays.replayStarts(period.startMs, period.endMs)
            }
            buildReplaySnapshot(period, rows, starts, emptyMap(), 0)
        },
        listening.summary
    ) { snapshot, summary ->
        snapshot.withDurations(listening.replayDays(), summary.allTimeMs)
    }.flowOn(Dispatchers.Default)

    fun observeRadio(period: ReplayPeriod) = radio.observeBuckets(
        if (period.start == null) Long.MIN_VALUE else period.startMs / 60_000,
        if (period.end == null) Long.MAX_VALUE else period.endMs / 60_000
    ).flowOn(Dispatchers.Default)
}
