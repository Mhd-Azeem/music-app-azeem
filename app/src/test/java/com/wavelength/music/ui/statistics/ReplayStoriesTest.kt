package com.wavelength.music.ui.statistics

import com.wavelength.music.data.local.ReplayRadioBucket
import com.wavelength.music.data.model.ReplayPeriod
import com.wavelength.music.data.model.buildReplaySnapshot
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class ReplayStoriesTest {
    private val period = ReplayPeriod.lifetime(ZoneId.of("Asia/Colombo"))

    @Test fun missingDataKeepsAllMusicStoriesAndIdentifiesUnavailableMetrics() {
        val stories = replayStories(buildReplaySnapshot(period, emptyList(), emptyList(), emptyMap(), 0))
        assertEquals(12, stories.size)
        assertEquals("Unavailable", stories[1].headline)
        assertEquals("No label for this period", stories[4].headline)
        assertEquals("No recorded play starts", stories[6].headline)
        assertEquals("Your Replay Playlist", stories[10].title)
    }

    @Test fun portraitValidationUsesDisplayOrientation() {
        assertTrue(isReplayPortraitFullHd(1080, 1920, 0))
        assertTrue(isReplayPortraitFullHd(1920, 1080, 90))
        assertFalse(isReplayPortraitFullHd(1920, 1080, 0))
        assertFalse(isReplayPortraitFullHd(1280, 720, 90))
    }

    @Test fun radioMetricsUseStationDurationAndLocalHour() {
        val first = Instant.parse("2026-09-01T00:00:00Z").toEpochMilli() / 60_000
        val stories = radioStories(period, listOf(
            ReplayRadioBucket("a", "Station A", first, 1_000),
            ReplayRadioBucket("b", "Station B", first + 1, 53_000),
            ReplayRadioBucket("b", "Station B", first + 2, 52_000)
        ))
        assertEquals("Station B", stories[1].headline)
        assertTrue(stories[2].detail.contains("05:00"))
        assertEquals("1 active day", stories[2].headline)
        assertFalse(stories.any { it.title.contains("Songs") })
    }
}
