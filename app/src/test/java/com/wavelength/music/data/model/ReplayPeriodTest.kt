package com.wavelength.music.data.model

import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class ReplayPeriodTest {
    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2026, 12, 8)

    @Test fun calendarWindowsUseLocalMidnightAtBothEnds() {
        val year = ReplayPeriod.year(2024, today, zone)
        assertEquals(Instant.parse("2024-01-01T05:00:00Z").toEpochMilli(), year.startMs)
        assertEquals(Instant.parse("2025-01-01T05:00:00Z").toEpochMilli(), year.endMs)
        assertTrue(ReplayPeriod.year(2026, today, zone).label.endsWith("year to date"))
        val month = ReplayPeriod.month(YearMonth.of(2024, 3), zone)
        assertEquals(Instant.parse("2024-03-01T05:00:00Z").toEpochMilli(), month.startMs)
        assertEquals(Instant.parse("2024-04-01T04:00:00Z").toEpochMilli(), month.endMs)
        assertTrue(month.includes(LocalDate.of(2024, 3, 31)))
        assertFalse(month.includes(LocalDate.of(2024, 4, 1)))
        assertNotEquals(month.startMs, ReplayPeriod.rolling(30, LocalDate.of(2024, 3, 15), zone).startMs)
    }

    @Test fun birthdayAnniversaryAdjustsLeapDayWithoutChangingStoredMonthDay() {
        val birthday = MonthDay.of(2, 29)
        val special = ReplayPeriod.birthday(birthday, LocalDate.of(2025, 2, 28), zone)
        assertEquals(LocalDate.of(2024, 2, 29), special.start)
        assertEquals(LocalDate.of(2025, 2, 28), special.end)
        val before = ReplayPeriod.birthday(birthday, LocalDate.of(2025, 2, 27), zone)
        assertEquals(LocalDate.of(2024, 2, 29), before.end)
    }

    @Test fun snapshotUsesRecordedStartsKnownLanguagesAndSeparateDurationCoverage() {
        val replay = buildReplaySnapshot(
            ReplayPeriod.month(YearMonth.of(2024, 3), zone),
            listOf(row("z", "Tamil", 4), row("a", "ta", 3), row("a", "", 1), row("q", "si", 2)),
            listOf(starts("2024-03-09T06:00:00Z", 2), starts("2024-03-10T06:00:00Z", 5),
                starts("2024-03-12T18:00:00Z", 3)),
            mapOf(LocalDate.of(2024, 3, 10) to 25_000, LocalDate.of(2023, 11, 20) to 60_000),
            90_000L
        )
        assertEquals(10, replay.rankings.plays)
        assertEquals(listOf("a", "z", "q"), replay.rankings.songs.map { it.trackId })
        assertEquals(mapOf("Tamil" to 7, "Sinhala" to 2), replay.languages)
        assertEquals(1, replay.unknownLanguage)
        assertEquals(7, replay.hourStarts[1])
        assertEquals(3, replay.hourStarts[14])
        assertEquals(2, replay.streak)
        assertEquals(3, replay.timeline.size)
        assertEquals("Midnight Listener", replay.personality?.first)
        assertEquals(25_000L, replay.durationMs)
        assertEquals(LocalDate.of(2024, 3, 10) to 25_000L, replay.biggestDay)
    }

    @Test fun emptyHistoryAndLifetimeDurationRetainUnknownCoverage() {
        val period = ReplayPeriod.lifetime(zone)
        val empty = buildReplaySnapshot(period, emptyList(), emptyList(), emptyMap(), 0)
        assertNull(empty.durationMs)
        assertNull(empty.personality)
        assertNull(empty.biggestPlayDay)
        assertEquals(0, empty.streak)
        val lifetimeDurationOnly = empty.withDurations(emptyMap(), 300_000)
        assertEquals(300_000L, lifetimeDurationOnly.durationMs)
        assertNull(lifetimeDurationOnly.biggestDay)
    }

    private fun row(id: String, language: String, count: Int) =
        ReplayCount(id, "Shared title", "", "", count, 1L, language = language)

    private fun starts(instant: String, count: Int) = ReplayStarts(Instant.parse(instant).toEpochMilli() / 60_000, count)
}
