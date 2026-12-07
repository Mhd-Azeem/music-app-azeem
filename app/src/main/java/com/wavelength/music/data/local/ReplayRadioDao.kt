package com.wavelength.music.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "replay_radio", primaryKeys = ["stationId", "minute"], indices = [Index("minute")])
data class ReplayRadioBucket(val stationId: String, val stationName: String, val minute: Long, val durationMs: Long)

@Entity(tableName = "replay_playlist_links")
data class ReplayPlaylistLink(@androidx.room.PrimaryKey val periodKey: String, val playlistId: Long)

@Dao
interface ReplayRadioDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEmpty(row: ReplayRadioBucket): Long

    @Query("UPDATE replay_radio SET durationMs = durationMs + :duration, stationName = :name WHERE stationId = :id AND minute = :minute")
    suspend fun addDuration(id: String, name: String, minute: Long, duration: Long)

    @Transaction
    suspend fun addBuckets(buckets: List<ReplayRadioBucket>) {
        for (row in buckets) {
            if (insertEmpty(row) == -1L) addDuration(row.stationId, row.stationName, row.minute, row.durationMs)
        }
    }

    @Query("SELECT * FROM replay_radio WHERE minute >= :start AND minute < :end ORDER BY minute")
    fun observeBuckets(start: Long, end: Long): Flow<List<ReplayRadioBucket>>

    @Query("SELECT MIN(minute) FROM replay_radio")
    fun observeFirstMinute(): Flow<Long?>
}
