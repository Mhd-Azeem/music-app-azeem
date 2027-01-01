package com.wavelength.music.ui.home

import com.wavelength.music.data.model.Track

internal enum class Mood(val label: String, val term: String) {
    CHILL("Chill", "chill melodies"),
    LOVE("Romance", "romantic songs"),
    ENERGY("Energy", "dance hits"),
    FOCUS("Focus", "instrumental lo fi"),
    BLUE("Melancholy", "sad songs"),
    DRIVE("Night drive", "night drive songs")
}

internal data class MoodShelf(
    val mood: Mood? = null,
    val tracks: List<Track> = emptyList(),
    val loading: Boolean = false
)

private fun Track.artists() = artistName.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
private fun Track.identity() = name.trim().lowercase() to artists().firstOrNull()
private fun Track.lang() = language.trim().lowercase()

internal fun preferredLanguage(history: List<Track>) = history.map { it.lang() }
    .filter { it.matches(Regex("[a-z]{2,18}")) && it != "unknown" }
    .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()

// Keep the whole profile on the device. Only the selected catalog query leaves the app.
internal fun rankDiscovery(
    pool: List<Track>, recent: List<Track>, favorites: List<Track>, frequent: List<Track>,
    day: Int, freshOnly: Boolean = true
): List<Track> {
    val artists = mutableMapOf<String, Int>()
    val languages = mutableMapOf<String, Int>()
    val known = recent + favorites + frequent
    fun learn(tracks: List<Track>, weight: Int) {
        tracks.forEachIndexed { index, track ->
            track.artists().distinct().forEach {
                artists[it] = (artists[it] ?: 0) + weight + if (index < 3) 2 else 0
            }
            val lang = track.lang()
            if (lang.isNotEmpty()) languages[lang] = (languages[lang] ?: 0) + weight
        }
    }
    learn(recent, 6)
    learn(favorites, 5)
    learn(frequent, 4)
    val ids = known.map { it.id }.toSet()
    val names = known.map { it.identity() }.toSet()
    val ranked = pool.distinctBy { it.id }.distinctBy { it.identity() }
        .filterNot { freshOnly && (it.id in ids || it.identity() in names) }
        .mapIndexed { index, song ->
            val match = song.artists().maxOfOrNull { artists[it] ?: 0 } ?: 0
            val language = (languages[song.lang()] ?: 0).coerceAtMost(12)
            val rotation = kotlin.random.Random(song.id.hashCode() xor day).nextInt(7)
            song to (match.coerceAtMost(28) + language + rotation + (8 - index / 4).coerceAtLeast(0))
        }.sortedByDescending { it.second }.map { it.first }.toMutableList()
    val result = mutableListOf<Track>()
    while (ranked.isNotEmpty() && result.size < 30) {
        val last = result.lastOrNull()?.artists()?.firstOrNull()
        val next = ranked.indexOfFirst { it.artists().firstOrNull() != last }
        result.add(ranked.removeAt(next.coerceAtLeast(0)))
    }
    return result
}
