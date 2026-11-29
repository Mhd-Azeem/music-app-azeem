package com.wavelength.music.data.repository

import com.wavelength.music.data.remote.lrclib.LrcLibApiService
import com.wavelength.music.data.remote.lrclib.LrcLibResponseDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsRepositoryTest {
    @Test
    fun rejectsDifferentArtistAndDifferentRecordingEvenWhenLyricsAreSynced() = runBlocking {
        val wrongArtist = song(artist = "Daaz", synced = "[00:02.00]Wrong artist")
        val wrongDuration = song(duration = 172.0, synced = "[00:02.00]Wrong recording")
        val wrongTitle = song(title = "Different song", synced = "[00:02.00]Wrong song")
        val repository = LyricsRepository(FakeApi(wrongArtist, wrongDuration, wrongTitle))

        assertTrue(repository.getLyrics("Example", "Tamil Artist", "Film", 210).isFailure)
    }

    @Test
    fun acceptsMatchingCollaboratorAndIgnoresFilmSuffix() = runBlocking {
        val translatedTitle = song(artist = "Daaz", synced = "[00:02.00]Wrong artist")
        val match = song(artist = "Tamil Singer", synced = "[00:02.00]தமிழ்")
        val repository = LyricsRepository(FakeApi(translatedTitle, match))

        val lines = repository.getLyrics("Example (From Film)", "Tamil Artist, Tamil Singer", "Film", 210)
            .getOrThrow()
        assertEquals("தமிழ்", lines.single().text)
    }

    private fun song(
        title: String = "Example",
        artist: String = "Tamil Artist",
        duration: Double = 210.0,
        synced: String
    ) = LrcLibResponseDto(trackName = title, artistName = artist, duration = duration, syncedLyrics = synced)

    private class FakeApi(private vararg val results: LrcLibResponseDto) : LrcLibApiService {
        override suspend fun getLyrics(
            trackName: String,
            artistName: String,
            albumName: String?,
            durationSeconds: Int?
        ) = results.first()

        override suspend fun searchLyrics(trackName: String, artistName: String?) = results.toList()

        override suspend fun searchLyricsByQuery(query: String) = emptyList<LrcLibResponseDto>()
    }
}
