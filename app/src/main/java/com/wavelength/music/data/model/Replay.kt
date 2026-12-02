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
data class ReplayCount(val trackId: String, val name: String, val artist: String, val albumArtUrl: String, val playCount: Int, val lastPlayed: Long, val albumName: String = "", val replayCredits: String = "")
data class ReplayCard(val name: String, val secondary: String = "", val art: String = "", val plays: Int, val trackId: String = "", val artistId: String = "")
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
        ReplayCard(cleanReplayTitle(row.name), group.firstOrNull { it.albumName.isNotBlank() }?.albumName ?: fromPattern.find(row.name)?.groupValues?.getOrNull(1)?.trim().orEmpty(),
            group.firstOrNull { it.albumArtUrl.isNotBlank() }?.albumArtUrl.orEmpty(), group.sumOf { it.playCount }, row.trackId)
    }.sortedWith(compareByDescending<ReplayCard> { it.plays }.thenBy { it.name }).take(5)
    val known = sorted.flatMap(::replayCredits).filter { it.id.isNotBlank() }
    val idsByName = known.groupBy { replayNameKey(it.name) }.mapValues { (_, v) -> v.map { it.id }.distinct() }
    val namesById = known.groupBy { it.id }.mapValues { (_, v) -> v.first().name }
    val byTrack = sorted.groupBy { it.trackId }
    val totals = linkedMapOf<String, ReplayCard>()
    for (row in sorted) {
        val richer = if (row.replayCredits.isBlank()) byTrack[row.trackId]?.firstOrNull {
            it.replayCredits.isNotBlank() && replayNameKey(it.artist) == replayNameKey(row.artist)
        } else null
        val names = replayCredits(richer ?: row).map { c ->
            val id = c.id.ifBlank { idsByName[replayNameKey(c.name)]?.singleOrNull().orEmpty() }
            val key = if (id.isBlank()) "name:" + replayNameKey(c.name) else "id:" + id
            key to Credit(namesById[id] ?: c.name, id)
        }.distinctBy { it.first }
        for ((key, c) in names) {
            val prev = totals[key]
            totals[key] = ReplayCard(prev?.name ?: c.name, plays = (prev?.plays ?: 0) + row.playCount, artistId = c.id)
        }
    }
    return ReplayData(songs, totals.values.sortedWith(compareByDescending<ReplayCard> { it.plays }.thenBy { it.name }).take(5), rows.sumOf { it.playCount })
}

private data class Credit(val name: String, val id: String)
private fun replayCredits(row: ReplayCount): List<Credit> {
    val structured = row.replayCredits.lineSequence().mapNotNull {
        val parts = it.split('\t', limit = 2)
        if (parts.size == 2 && parts[1].isNotBlank()) Credit(parts[1].trim(), parts[0].trim()) else null
    }.toList()
    return structured.ifEmpty { row.artist.split(',', ';').map { Credit(it.trim(), "") } }
        .filter { it.name.isNotBlank() && replayNameKey(it.name) !in setOf("unknown artist", "unknown", "<unknown>", "various artists") }
}
