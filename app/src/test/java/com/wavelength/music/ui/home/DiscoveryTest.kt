package com.wavelength.music.ui.home

import com.wavelength.music.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryTest {
    private fun song(id: String, artist: String = "A", lang: String = "Tamil") =
        Track(id, id, "", artist, "", "", "", "", 180, language = lang)

    @Test fun familiarSongsAndDuplicatesStayOutOfFreshFinds() {
        val recent = song("one")
        val pool = listOf(recent.copy(id = "copy"), recent, song("two"), song("two"), song("three"), song("four"))
        assertEquals(listOf(song("two")), rankDiscovery(pool, listOf(recent), listOf(song("three")), listOf(song("four")), 1))
    }

    @Test fun matchesPreferredArtistsAndLanguagesWithVariety() {
        val pool = listOf(song("other", "B", "Hindi"), song("new"), song("next"))
        val ranked = rankDiscovery(pool, listOf(song("old")), listOf(song("liked")), emptyList(), 5)
        assertEquals(listOf("A", "B", "A"), ranked.map { it.artistName })
        assertEquals("tamil", preferredLanguage(pool))
    }

    @Test fun moodCanIncludeFavoritesAndDoesNotInventSongs() {
        val track = song("liked")
        assertEquals(listOf(track), rankDiscovery(listOf(track), emptyList(), listOf(track), emptyList(), 4, false))
        assertTrue(rankDiscovery(emptyList(), listOf(track), emptyList(), emptyList(), 1).isEmpty())
    }

    @Test fun coldStartIsStableAndBounded() {
        val pool = (1..80).map { song(it.toString()) }
        fun picks() = rankDiscovery(pool, emptyList(), emptyList(), emptyList(), 8)
        assertEquals(30, picks().size)
        assertEquals(picks(), picks())
        assertEquals("", preferredLanguage(emptyList()))
    }
}
