package com.wavelength.music.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ListeningTimeSummary(
    val todayMs: Long = 0L,
    val last7DaysMs: Long = 0L,
    val last30DaysMs: Long = 0L,
    val allTimeMs: Long = 0L,
    val thisYearMs: Long = 0L
)

@Singleton
class ListeningTimeRepository @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences("listening_time_stats", Context.MODE_PRIVATE)
    private val _summary = MutableStateFlow(calculateSummary())
    val summary: StateFlow<ListeningTimeSummary> = _summary.asStateFlow()

    @Synchronized
    fun recordListening(deltaMs: Long, endMs: Long = System.currentTimeMillis()) {
        if (deltaMs <= 0L) return
        val zone = ZoneId.systemDefault()
        val editor = prefs.edit()
        var start = endMs - deltaMs
        while (start < endMs) {
            val day = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            val boundary = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val end = minOf(endMs, boundary)
            val key = "day:${day.format(DateTimeFormatter.BASIC_ISO_DATE)}"
            editor.putLong(key, prefs.getLong(key, 0L) + end - start)
            start = end
        }
        editor.putLong("all_time_ms", prefs.getLong("all_time_ms", 0L) + deltaMs).apply()
        _summary.value = calculateSummary()
    }

    fun replayDays(): Map<LocalDate, Long> = prefs.all.entries.mapNotNull { (key, value) ->
        if (!key.startsWith("day:") || value !is Long) return@mapNotNull null
        val day = runCatching { LocalDate.parse(key.removePrefix("day:"), DateTimeFormatter.BASIC_ISO_DATE) }
            .getOrNull() ?: return@mapNotNull null
        day to value
    }.toMap()

    fun earliestReplayDayMs(): Long? = replayDays().keys.minOrNull()?.atStartOfDay(ZoneId.systemDefault())
        ?.toInstant()?.toEpochMilli()

    private fun calculateSummary(): ListeningTimeSummary {
        val now = System.currentTimeMillis()
        val today = dayKey(now)
        var last7 = 0L
        var last30 = 0L
        for (offset in 0..29) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val value = prefs.getLong("day:${dayKey(cal.timeInMillis)}", 0L)
            if (offset < 7) last7 += value
            last30 += value
        }
        return ListeningTimeSummary(
            todayMs = prefs.getLong("day:$today", 0L),
            last7DaysMs = last7,
            last30DaysMs = last30,
            allTimeMs = prefs.getLong("all_time_ms", 0L),
            thisYearMs = prefs.all.entries.filter { it.key.startsWith("day:" + today.take(4)) && it.key.removePrefix("day:") <= today }.sumOf { it.value as? Long ?: 0L }
        )
    }

    @Synchronized
    fun refresh() { _summary.value = calculateSummary() }

    private fun dayKey(timeMs: Long): String = Instant.ofEpochMilli(timeMs).atZone(ZoneId.systemDefault())
        .toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)
}
