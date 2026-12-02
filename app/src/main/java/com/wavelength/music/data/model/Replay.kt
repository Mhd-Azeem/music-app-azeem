package com.wavelength.music.data.model

import java.util.Calendar
import java.util.Locale
import java.text.Normalizer

enum class ReplayRange(val label: String) {
    TODAY("Today"), WEEK("Last 7 Days"), MONTH("Last 30 Days"), YEAR("This Year"), ALL("All Time");
    fun since(now: Long = System.currentTimeMillis()): Long {
        if (this == ALL) return 0L
        return Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            when (this@ReplayRange) {
                WEEK -> add(Calendar.DAY_OF_YEAR, -6)
                MONTH -> add(Calendar.DAY_OF_YEAR, -29)
                YEAR -> set(Calendar.DAY_OF_YEAR, 1)
                else -> Unit
            }
        }.timeInMillis
    }
}
data class ReplayCount(val trackId: String, val name: String, val artist: String, val albumArtUrl: String, val playCount: Int, val lastPlayed: Long)
data class ReplayCard(val name: String, val secondary: String = "", val art: String = "", val plays: Int, val trackId: String = "")
data class ReplayData(val songs: List<ReplayCard> = emptyList(), val artists: List<ReplayCard> = emptyList(), val plays: Int = 0)
enum class ReplayType(val label: String) { SONGS("Songs"), ARTISTS("Artists"), BOTH("Both") }

internal fun replayNameKey(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
private val fromPattern = Regex("\\s*\\(\\s*From\\s+[\"“]?([^\"”)]*)[\"”]?\\s*\\)", RegexOption.IGNORE_CASE)
internal fun cleanReplayTitle(name: String): String = name.replace(fromPattern, "").trim().ifBlank { name }
fun aggregateReplay(rows: List<ReplayCount>): ReplayData {
    val sorted = rows.sortedByDescending { it.lastPlayed }
    val songs = sorted.groupBy { it.trackId }.values.map { group ->
        val row = group.first()
        ReplayCard(cleanReplayTitle(row.name), fromPattern.find(row.name)?.groupValues?.getOrNull(1)?.trim().orEmpty(),
            group.firstOrNull { it.albumArtUrl.isNotBlank() }?.albumArtUrl.orEmpty(), group.sumOf { it.playCount }, row.trackId)
    }.sortedWith(compareByDescending<ReplayCard> { it.plays }.thenBy { it.name }).take(5)
    val totals = linkedMapOf<String, ReplayCard>()
    for (row in sorted) {
        val names = row.artist.split(',', ';').map { it.trim() }.filter { it.isNotBlank() }
            .distinctBy(::replayNameKey)
        for (name in names) {
            val key = replayNameKey(name)
            if (key in setOf("unknown artist", "unknown", "<unknown>", "various artists")) continue
            val prev = totals[key]
            totals[key] = ReplayCard(prev?.name ?: name, plays = (prev?.plays ?: 0) + row.playCount)
        }
    }
    return ReplayData(songs, totals.values.sortedWith(compareByDescending<ReplayCard> { it.plays }.thenBy { it.name }).take(5), rows.sumOf { it.playCount })
}
