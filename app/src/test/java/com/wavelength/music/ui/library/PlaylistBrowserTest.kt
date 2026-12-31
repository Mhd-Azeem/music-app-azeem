package com.wavelength.music.ui.library

import com.wavelength.music.data.model.PlaylistSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistBrowserTest {
    private val items = listOf(PlaylistSummary(1, "Rain", 2), PlaylistSummary(2, "Air", 5),
        PlaylistSummary(3, "Autumn", 0, isFolder = true))

    @Test fun filteringIsCaseInsensitiveAndKeepsSourceOrder() {
        assertEquals(listOf(1L, 2L), browsePlaylists(items, " AI ", 0).map { it.id })
        assertEquals(emptyList<PlaylistSummary>(), browsePlaylists(items, "missing", 2))
    }

    @Test fun sortingDoesNotChangeSavedOrderOrDropFolders() {
        assertEquals(listOf(2L, 3L, 1L), browsePlaylists(items, "", 1).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), browsePlaylists(items, "", 2).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), browsePlaylists(items, "", 0).map { it.id })
    }
}
