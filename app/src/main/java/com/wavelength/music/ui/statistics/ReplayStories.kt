package com.wavelength.music.ui.statistics

import com.wavelength.music.data.local.ReplayRadioBucket
import com.wavelength.music.data.model.ReplayCard
import com.wavelength.music.data.model.ReplayPeriod
import com.wavelength.music.data.model.ReplaySnapshot
import java.util.Locale

internal data class StoryLine(val label: String, val value: String, val fraction: Float? = null, val art: String = "")
internal data class ReplayStory(
    val title: String,
    val headline: String,
    val detail: String,
    val lines: List<StoryLine> = emptyList(),
    val art: String = "",
    val countUpMs: Long? = null
)

internal fun replayDuration(ms: Long?): String = when {
    ms == null -> "Unavailable"
    ms < 60_000 -> "${ms / 1_000} sec"
    ms < 3_600_000 -> "${ms / 60_000} min"
    else -> "${ms / 3_600_000} h ${ms / 60_000 % 60} min"
}

private fun rankingLines(cards: List<ReplayCard>, credited: Boolean, portraits: Map<String, String>) =
    cards.mapIndexed { rank, card ->
        StoryLine("${rank + 1}. ${card.name}", "${card.plays} ${if (credited) "credited " else ""}plays",
            art = if (credited) portraits[card.artistId.ifBlank { card.name }].orEmpty() else card.art)
    }

internal fun replayStories(snapshot: ReplaySnapshot, portraits: Map<String, String> = emptyMap()): List<ReplayStory> {
    val period = snapshot.period
    val data = snapshot.rankings
    val song = data.songs.firstOrNull()
    val artist = data.artists.firstOrNull()
    val known = snapshot.languages.values.sum()
    val peak = snapshot.biggestDay
    val playPeak = snapshot.biggestPlayDay
    val clockBands = listOf("Morning" to (5..11), "Afternoon" to (12..16), "Evening" to (17..20),
        "Night" to ((21..23).toList() + (0..4).toList()))
    val bands = clockBands.map { (label, range) -> label to range.sumOf { snapshot.hourStarts[it] } }
    val maxHour = snapshot.hourStarts.max().coerceAtLeast(1)
    val timeline = snapshot.timeline.entries.toList()
    val maxPeriod = timeline.maxOfOrNull { it.value } ?: 1
    val durationCoverage = "Duration is available for ${snapshot.dayDuration.size} recorded dates. Older history can have gaps."
    return listOf(
        ReplayStory("Welcome to Replay", period.label, "Your recorded listening in AZ Music."),
        ReplayStory("Your Listening Time", replayDuration(snapshot.durationMs), durationCoverage, countUpMs = snapshot.durationMs),
        ReplayStory("Your Top 5 Songs", song?.name ?: "No recorded songs", "Ranked by recorded plays.",
            rankingLines(data.songs, false, portraits)),
        ReplayStory("Your Top 5 Artists", artist?.name ?: "No eligible artist credits", "One credit per eligible artist on a recorded play.",
            rankingLines(data.artists, true, portraits)),
        ReplayStory("Your Music Personality", snapshot.personality?.first ?: "No label for this period",
            snapshot.personality?.second ?: "A label requires at least 10 plays across three recorded days and a qualifying listening pattern."),
        ReplayStory("Your Favourite Languages", snapshot.languages.keys.firstOrNull() ?: "No known languages",
            "$known plays with language metadata · ${snapshot.unknownLanguage} unknown",
            snapshot.languages.map { (name, count) ->
                val share = count.toFloat() / known
                StoryLine(name, "$count · ${(share * 100).toInt()}%", share)
            }),
        ReplayStory("Your Listening Clock", bands.maxByOrNull { it.second }?.takeIf { it.second > 0 }?.first ?: "No recorded play starts",
            "Recorded play starts by local hour · ${period.zone.id}",
            snapshot.hourStarts.mapIndexed { hour, count ->
                StoryLine(String.format(Locale.ROOT, "%02d:00", hour), "$count", count.toFloat() / maxHour)
            }.takeIf { data.plays > 0 }.orEmpty()),
        ReplayStory("Your Most Repeated Song", song?.name ?: "No recorded songs",
            song?.let { "${it.plays} recorded plays" } ?: "Play a song to begin building your Replay.", art = song?.art.orEmpty()),
        ReplayStory("Your Music Journey", if (timeline.isEmpty()) "No recorded activity" else "${snapshot.dayStarts.size} active days",
            "Longest recorded streak · ${snapshot.streak} days. A recorded play qualifies a day. Dates with no records are omitted.",
            timeline.map { StoryLine(it.key, "${it.value} plays", it.value.toFloat() / maxPeriod) }),
        ReplayStory("Your Biggest Music Day", (peak?.first ?: playPeak?.first)?.toString() ?: "No recorded activity",
            when {
                peak != null -> "${replayDuration(peak.second)} · highest recorded listening duration"
                playPeak != null -> "${playPeak.second} plays · most recorded play starts"
                else -> "This period has no recorded duration or play starts."
            }),
        ReplayStory("Your Replay Playlist", if (song == null) "No tracks available" else "Your top tracks",
            "Save the available tracks to a playlist in AZ Music.", rankingLines(data.songs, false, portraits)),
        ReplayStory("Your Final Replay Card", period.label,
            "${replayDuration(snapshot.durationMs)} recorded · ${data.plays} recorded plays",
            data.songs.take(3).mapIndexed { rank, card -> StoryLine("Song ${rank + 1}", card.name, art = card.art) } +
                data.artists.take(3).mapIndexed { rank, card ->
                    StoryLine("Artist ${rank + 1}", card.name, art = portraits[card.artistId.ifBlank { card.name }].orEmpty())
                } + listOfNotNull(
                    snapshot.streak.takeIf { it >= 3 }?.let { StoryLine("Streak milestone", "$it consecutive recorded days") },
                    data.uniqueTracks.takeIf { it >= 5 }?.let { StoryLine("Discovery milestone", "$it distinct tracks") },
                    snapshot.durationMs?.takeIf { it >= 3_600_000 }?.let { StoryLine("Listening milestone", "At least one recorded hour") }
                ))
    )
}

internal fun radioStories(period: ReplayPeriod, history: List<ReplayRadioBucket>): List<ReplayStory> {
    val stationRows = history.groupBy { it.stationId }.entries
        .map { (id, rows) -> Triple(id, rows.last().stationName, rows.sumOf { it.durationMs }) }
        .sortedWith(compareByDescending<Triple<String, String, Long>> { it.third }.thenBy { it.first })
    val days = mutableSetOf<java.time.LocalDate>()
    val hours = LongArray(24)
    for (row in history) {
        val local = period.localTime(row.minute * 60_000L)
        days += local.toLocalDate()
        hours[local.hour] += row.durationMs
    }
    val peak = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 }
    return listOf(
        ReplayStory("AzRadioFM Replay", period.label,
            "Radio uses actual recorded station time. Tracking starts with this app upgrade."),
        ReplayStory("Top stations", stationRows.firstOrNull()?.second ?: "No recorded radio sessions",
            "${replayDuration(history.sumOf { it.durationMs }.takeIf { it > 0 })} recorded radio time",
            stationRows.take(5).map { StoryLine(it.second, replayDuration(it.third)) }),
        ReplayStory("Your Radio Routine", if (days.isEmpty()) "No recorded activity" else "${days.size} active ${if (days.size == 1) "day" else "days"}",
            if (peak == null) "No recorded peak hour." else "Peak recorded hour · %02d:00 · %s".format(Locale.ROOT, peak, period.zone.id),
            hours.indices.mapNotNull { hour ->
                val ms = hours[hour]
                if (ms <= 0L) null else StoryLine("%02d:00".format(Locale.ROOT, hour), replayDuration(ms), ms.toFloat() / hours.max())
            })
    )
}
