package com.wavelength.music.ui.search

import com.wavelength.music.data.model.Track
import com.wavelength.music.data.repository.MusicRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

internal val browseLanguages = listOf("All", "Tamil", "Hindi", "English", "Telugu", "Malayalam", "Kannada", "Punjabi", "Bengali")

internal fun String.languageKey(): String = when (val key = trim().lowercase()) {
    "ta", "tam", "தமிழ்" -> "tamil"
    "hi", "hin", "हिन्दी", "हिंदी" -> "hindi"
    "en", "eng" -> "english"
    "te", "tel", "తెలుగు" -> "telugu"
    "ml", "mal", "മലയാളം" -> "malayalam"
    "kn", "kan", "ಕನ್ನಡ" -> "kannada"
    "pa", "pan", "ਪੰਜਾਬੀ" -> "punjabi"
    "bn", "ben", "বাংলা" -> "bengali"
    else -> key
}

internal fun List<Track>.inLanguage(language: String): List<Track> {
    val key = language.languageKey()
    return if (key == "all") this else filter { it.language.languageKey() == key }
}

internal enum class BrowseCategory(
    val title: String, val shade: Long, val terms: List<String>, val limit: Int = 40
) {
    TEN("Top 10", 0xFF234EC6, listOf("top hits", "trending songs", "popular hits"), 10),
    TWENTY("Top 20", 0xFF8237A8, listOf("top songs", "popular hits", "trending songs"), 20),
    NEW("New releases", 0xFFAE3456, listOf("latest songs", "new releases", "new hits")),
    HITS("Essentials", 0xFF007454, listOf("hits", "evergreen hits", "best songs")),
    LOVE("Love songs", 0xFFAA2752, listOf("romantic songs", "love hits", "love melodies")),
    CHILL("Chill", 0xFF216598, listOf("chill melodies", "soft melodies", "relaxing songs")),
    ENERGY("Workout", 0xFFB14715, listOf("workout hits", "dance hits", "party songs")),
    FOCUS("Focus", 0xFF325578, listOf("instrumental lofi", "instrumental melodies", "study music")),
    DRIVE("Night drive", 0xFF484297, listOf("night drive songs", "road trip songs", "travel songs")),
    BLUE("Melancholy", 0xFF275570, listOf("sad songs", "heartbreak songs", "sad melodies")),
    OLD("Throwbacks", 0xFF824195, listOf("2000s hits", "90s hits", "retro hits")),
    PARTY("Party", 0xFFAB3C2A, listOf("party hits", "dance songs", "club hits"));

    fun queries(language: String): List<String> {
        val lang = language.languageKey()
        val prefix = if (lang == "all") "" else "$lang "
        val localized = when (this) {
            LOVE -> when (lang) {
                "tamil" -> "kadhal songs"
                "telugu" -> "prema songs"
                "hindi" -> "pyaar ke gaane"
                "malayalam" -> "pranaya gaanangal"
                "kannada" -> "preethi songs"
                "punjabi" -> "ishq songs"
                "bengali" -> "bhalobashar gaan"
                else -> null
            }
            ENERGY, PARTY -> if (lang == "tamil") "kuthu songs" else null
            else -> null
        }
        return listOf(terms[0], localized ?: terms[1], terms[2]).map { prefix + it }
    }
}

internal fun categoryFor(text: String) = BrowseCategory.entries.firstOrNull {
    it.title.equals(text.trim(), true) || it.terms.first().equals(text.trim(), true)
}

internal fun curate(pages: List<List<Track>>, language: String, limit: Int): List<Track> {
    val filtered = pages.map { it.inLanguage(language) }
    val artists = mutableMapOf<String, Int>()
    val albums = mutableMapOf<String, Int>()
    val ids = mutableSetOf<String>()
    val recordings = mutableSetOf<Triple<String, String, String>>()
    val output = mutableListOf<Track>()
    val pool = (0 until (filtered.maxOfOrNull { it.size } ?: 0)).flatMap { i -> filtered.mapNotNull { it.getOrNull(i) } }
    // First pass spreads the opening rows across different artists and albums.
    for (cap in 1..3) for (track in pool) {
        if (output.size >= limit) return output
        if (track.id in ids) continue
        val artist = track.artistName.substringBefore(',').trim().lowercase()
        val album = track.albumName.trim().lowercase()
        val title = track.name.substringBefore(" (From", track.name).trim().lowercase()
        val recording = Triple(title, artist, track.language.languageKey())
        if (recording in recordings || title.isBlank()) continue
        if (artist.isNotBlank() && artists.getOrDefault(artist, 0) >= cap) continue
        if (album.isNotBlank() && albums.getOrDefault(album, 0) >= minOf(2, cap)) continue
        recordings.add(recording)
        ids.add(track.id)
        artists[artist] = artists.getOrDefault(artist, 0) + 1
        albums[album] = albums.getOrDefault(album, 0) + 1
        output.add(track)
    }
    return output
}

internal suspend fun MusicRepository.browse(category: BrowseCategory, language: String): List<Track> = coroutineScope {
    val results = category.queries(language).map { query ->
        async { searchOnlineTracks(query, limit = 30) }
    }.awaitAll()
    coroutineContext.ensureActive()
    if (results.all { it.isFailure }) error("Couldn’t load this collection. Please retry.")
    curate(results.map { it.getOrDefault(emptyList()) }, language, category.limit)
}
