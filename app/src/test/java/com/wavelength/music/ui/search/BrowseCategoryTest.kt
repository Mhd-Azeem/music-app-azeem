package com.wavelength.music.ui.search

import com.wavelength.music.data.model.Track
import org.junit.Assert.*
import org.junit.Test

class BrowseCategoryTest {
    private fun song(id: String, language: String = "Tamil", artist: String = id, album: String = id) =
        Track(id, "Song $id", "", artist, "", album, "", "", 190, language = language)

    @Test fun languageIsCheckedAgainstMetadata() {
        val songs = listOf(song("1", " ta "), song("2", ""), song("3", "Hindi"),
            song("4", "TAMIL"), song("5", "தமிழ்"), song("6", "Tamil remix"))
        assertEquals(listOf("1", "4", "5"), songs.inLanguage("Tamil").map { it.id })
        assertEquals(songs, songs.inLanguage("All"))
        assertTrue(songs.inLanguage("English").isEmpty())
    }

    @Test fun everyLanguageScopesEveryCategory() {
        for (lang in browseLanguages.drop(1)) for (category in BrowseCategory.entries) {
            assertTrue(category.queries(lang).all { it.startsWith(lang.lowercase() + " ") })
            val songs = listOf(song("yes", lang), song("no", "unknown"))
            assertEquals(listOf("yes"), curate(listOf(songs), lang, category.limit).map { it.id })
        }
        assertTrue("tamil kadhal songs" in BrowseCategory.LOVE.queries("Tamil"))
        assertEquals(BrowseCategory.LOVE, categoryFor("romantic songs"))
        assertNull(categoryFor("specific artist"))
    }

    @Test fun compilationCannotFillRomanceShelf() {
        val compilation = (1..18).map { song(it.toString(), artist = "Singer A, Singer B", album = "Duets") }
        val pages = listOf(compilation, listOf(song("19"), song("20"), song("21", "Hindi")),
            listOf(song("19"), song("22"), song("23").copy(name = "Song 19", artistName = "19")))
        val result = curate(pages, "Tamil", 40)
        assertEquals(2, result.count { it.albumName == "Duets" })
        assertEquals(5, result.size)
        assertEquals(3, result.take(3).map { it.artistName }.distinct().size)
        assertEquals(result.size, result.map { it.id }.distinct().size)
    }

    @Test fun chartSizesAreUpperBoundsAndNeverPadded() {
        val songs = (1..35).map { song(it.toString()) }
        assertEquals(10, curate(listOf(songs), "All", BrowseCategory.TEN.limit).size)
        assertEquals(20, curate(listOf(songs), "Tamil", BrowseCategory.TWENTY.limit).size)
        assertEquals(3, curate(listOf(songs.take(3)), "Tamil", 20).size)
    }
}
