package com.wavelength.music.data.model

import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Calendar windows use the device zone at the time of selection. */
data class ReplayPeriod(
    val key: String,
    val label: String,
    val start: LocalDate?,
    val end: LocalDate?,
    val zone: ZoneId
) {
    val startMs: Long get() = start?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: Long.MIN_VALUE
    val endMs: Long get() = end?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE
    val dailyTimeline: Boolean get() = start != null && end != null && ChronoUnit.DAYS.between(start, end) <= 31
    fun localTime(epochMillis: Long) = Instant.ofEpochMilli(epochMillis).atZone(zone)
    fun includes(day: LocalDate) = (start == null || day >= start) && (end == null || day < end)

    companion object {
        fun year(year: Int, today: LocalDate, zone: ZoneId): ReplayPeriod {
            val start = LocalDate.of(year, 1, 1)
            val current = year == today.year
            return ReplayPeriod("year-$year", if (current) "$year year to date" else "$year",
                start, start.plusYears(1), zone)
        }

        fun month(month: YearMonth, zone: ZoneId) = ReplayPeriod(
            "month-$month", month.format(DateTimeFormatter.ofPattern("LLLL yyyy")), month.atDay(1),
            month.plusMonths(1).atDay(1), zone
        )

        fun rolling(days: Int, today: LocalDate, zone: ZoneId) = ReplayPeriod(
            "rolling-$days", if (days == 1) "Today" else "Last $days days",
            today.minusDays(days - 1L), today.plusDays(1), zone
        )

        fun lifetime(zone: ZoneId) = ReplayPeriod("retained", "All retained history", null, null, zone)

        fun birthday(birthday: MonthDay, today: LocalDate, zone: ZoneId): ReplayPeriod {
            // MonthDay adjusts February 29 to February 28 in common years.
            val anniversary = birthday.atYear(today.year)
            val end = if (anniversary > today) birthday.atYear(today.year - 1) else anniversary
            val start = birthday.atYear(end.year - 1)
            return ReplayPeriod("birthday-$end", "Birthday Replay · $start to ${end.minusDays(1)}", start, end, zone)
        }
    }
}

data class ReplayStarts(val minute: Long, val count: Int)

data class ReplaySnapshot(
    val period: ReplayPeriod,
    val rankings: ReplayData,
    val dayStarts: Map<LocalDate, Int>,
    val hourStarts: List<Int>,
    val dayDuration: Map<LocalDate, Long>,
    val durationMs: Long?,
    val languages: Map<String, Int>,
    val unknownLanguage: Int
) {
    val biggestDay: Pair<LocalDate, Long>?
        get() = dayDuration.entries.sortedWith(compareByDescending<Map.Entry<LocalDate, Long>> { it.value }
            .thenBy { it.key }).firstOrNull()?.toPair()

    val biggestPlayDay: Pair<LocalDate, Int>?
        get() = dayStarts.entries.sortedWith(compareByDescending<Map.Entry<LocalDate, Int>> { it.value }
            .thenBy { it.key }).firstOrNull()?.toPair()

    val streak: Int get() {
        var previous: LocalDate? = null
        var run = 0
        var longest = 0
        for (day in dayStarts.keys.sorted()) {
            run = if (previous?.plusDays(1) == day) run + 1 else 1
            longest = maxOf(longest, run)
            previous = day
        }
        return longest
    }

    val timeline: Map<String, Int> get() {
        val result = sortedMapOf<String, Int>()
        for ((day, count) in dayStarts) {
            val label = if (period.dailyTimeline) day.toString() else YearMonth.from(day).toString()
            result[label] = (result[label] ?: 0) + count
        }
        return result
    }

    val personality: Pair<String, String>? get() {
        val plays = rankings.plays
        if (plays < 10 || dayStarts.size < 3) return null
        val late = hourStarts.take(5).sum()
        val repeat = rankings.songs.firstOrNull()?.plays ?: 0
        return when {
            late * 2L >= plays -> "Midnight Listener" to "$late of $plays plays started from midnight to 4:59 AM."
            repeat * 3L >= plays -> "Repeat Enthusiast" to "Your top track accounted for $repeat of $plays plays."
            rankings.uniqueTracks * 2L >= plays -> "Explorer" to "$plays recorded plays covered ${rankings.uniqueTracks} different tracks."
            else -> null
        }
    }
}

fun buildReplaySnapshot(
    period: ReplayPeriod,
    rows: List<ReplayCount>,
    starts: List<ReplayStarts>,
    durations: Map<LocalDate, Long>,
    lifetimeMs: Long
): ReplaySnapshot {
    val days = mutableMapOf<LocalDate, Int>()
    val hours = MutableList(24) { 0 }
    for (entry in starts) {
        val local = period.localTime(entry.minute * 60_000L)
        val day = local.toLocalDate()
        days[day] = (days[day] ?: 0) + entry.count
        hours[local.hour] += entry.count
    }
    val languageCounts = mutableMapOf<String, Int>()
    var unknown = 0
    for (row in rows) {
        val language = normalizeReplayLanguage(row.language)
        if (language == null) unknown += row.playCount
        else languageCounts[language] = (languageCounts[language] ?: 0) + row.playCount
    }
    return ReplaySnapshot(period, aggregateReplay(rows), days, hours, emptyMap(), null,
        languageCounts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }
            .thenBy { it.key }).associate { it.toPair() }, unknown).withDurations(durations, lifetimeMs)
}

fun ReplaySnapshot.withDurations(durations: Map<LocalDate, Long>, lifetimeMs: Long): ReplaySnapshot {
    val inPeriod = durations.filter { (day, ms) -> ms > 0 && period.includes(day) }
    val duration = (if (period.start == null) maxOf(lifetimeMs, inPeriod.values.sum()) else inPeriod.values.sum())
        .takeIf { it > 0 }
    return copy(dayDuration = inPeriod, durationMs = duration)
}

private fun normalizeReplayLanguage(raw: String): String? {
    val key = raw.trim().lowercase(Locale.ROOT)
    if (key in setOf("", "und", "unknown", "other", "n/a", "none", "null")) return null
    val aliases = mapOf("ta" to "Tamil", "en" to "English", "si" to "Sinhala", "sinhalese" to "Sinhala",
        "hi" to "Hindi", "ml" to "Malayalam", "te" to "Telugu", "kn" to "Kannada", "pa" to "Punjabi",
        "bn" to "Bengali", "ur" to "Urdu")
    return aliases[key] ?: key.takeIf { it.length in 3..30 && it.all { c -> c.isLetter() || c == ' ' } }
        ?.replaceFirstChar { it.titlecase(Locale.ROOT) }
}
