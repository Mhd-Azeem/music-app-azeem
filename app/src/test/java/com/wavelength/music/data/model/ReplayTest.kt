package com.wavelength.music.data.model

import org.junit.Test
import org.junit.Assert.*
import java.util.Calendar

class ReplayTest {
    private fun row(id: String, name: String, artist: String, count: Int) =
        ReplayCount(id, name, artist, "", count, 1L)
    @Test fun artistsAreUniqueAndCollaborationsCountIndividually() {
        val stats = aggregateReplay(listOf(row("a","Song (From \"Movie\")","Anirudh Ravichander, Hiphop Tamizha",4),
            row("b","Song 2","anirudh ravichander, Anirudh Ravichander",2),
            row("a","Song (From \"Movie\")","Anirudh Ravichander, Hiphop Tamizha",1)))
        assertEquals(7,stats.plays)
        assertEquals(2,stats.songs.size)
        assertEquals("Song",stats.songs[0].name)
        assertEquals("Movie",stats.songs[0].secondary)
        assertEquals(5,stats.songs[0].plays)
        assertEquals(2,stats.artists.size)
        assertEquals(7,stats.artists[0].plays)
        assertEquals(5,stats.artists[1].plays)
    }
    @Test fun topArtistSoundtrackCanFallOutsideGlobalTopFive() {
        val rows = (1..5).map { row("other-$it", "Other $it", "Artist $it", 8) } +
            listOf(row("favorite", "Favorite", "Top Artist", 6), row("backup", "Backup", "Top Artist", 5))
        val replay = aggregateReplay(rows)
        assertFalse(replay.songs.any { it.trackId == "favorite" })
        assertEquals("favorite", replay.artists.first().trackId)
        assertEquals("Favorite", replay.artists.first().soundtrackName)
    }

    @Test fun emptyHistoryIsEmpty() { assertEquals(ReplayData(),aggregateReplay(emptyList())) }
    @Test fun localCalendarRangesHaveConsistentBoundaries() {
        val now=Calendar.getInstance().apply { clear(); set(2026,Calendar.DECEMBER,3,12,30) }.timeInMillis
        fun day(range: ReplayRange) = Calendar.getInstance().apply { timeInMillis=range.since(now) }
        assertEquals(3,day(ReplayRange.TODAY).get(Calendar.DAY_OF_MONTH))
        assertEquals(0,day(ReplayRange.TODAY).get(Calendar.HOUR_OF_DAY))
        assertEquals(27,day(ReplayRange.WEEK).get(Calendar.DAY_OF_MONTH))
        assertEquals(4,day(ReplayRange.MONTH).get(Calendar.DAY_OF_MONTH))
        assertEquals(1,day(ReplayRange.YEAR).get(Calendar.DAY_OF_YEAR))
        assertEquals(0L,ReplayRange.ALL.since(now))
    }
    @org.junit.Test fun verifiedEmptyCreditsDoNotCountLyricists() {
        val result = aggregateReplay(listOf(ReplayCount("track", "Song", "Vivek", "", 10, 1L, replayCredits = "v2\n")))
        org.junit.Assert.assertTrue(result.artists.isEmpty())
        org.junit.Assert.assertEquals(10, result.plays)
    }

    @org.junit.Test fun verifiedCreditsExcludeUnlistedContributors() {
        val result = aggregateReplay(listOf(ReplayCount("track", "Radhimaa", "Sai Abhyankkar, Vivek", "", 10, 1L, replayCredits = "v2\n123\tSai Abhyankkar")))
        org.junit.Assert.assertEquals(listOf("Sai Abhyankkar"), result.artists.map { it.name })
    }
}
