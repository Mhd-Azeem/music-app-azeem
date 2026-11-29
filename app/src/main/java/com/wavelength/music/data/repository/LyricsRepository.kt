package com.wavelength.music.data.repository

import com.wavelength.music.data.cache.TtlCache
import com.wavelength.music.data.model.LyricLine
import com.wavelength.music.data.model.parseLrc
import com.wavelength.music.data.remote.lrclib.LrcLibApiService
import com.wavelength.music.data.remote.lrclib.LrcLibResponseDto
import javax.inject.Inject
import javax.inject.Singleton
import java.text.Normalizer
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@Singleton
data class LyricsSongCandidate(
    val trackName: String,
    val artistName: String,
    val albumName: String
)

class LyricsRepository @Inject constructor(
    private val api: LrcLibApiService
) {
    private val lyricsCache = TtlCache<String, List<LyricLine>>()

    suspend fun getLyrics(
        trackName: String,
        artistName: String,
        albumName: String,
        durationSeconds: Int
    ): Result<List<LyricLine>> = runCatching {
        val cleanTitle = cleanTitle(trackName)
        val artists = splitArtists(artistName)
        val cacheKey = listOf(
            normalize(cleanTitle), artists.map(::normalize).sorted().joinToString(","),
            normalize(albumName), durationSeconds.toString()
        ).joinToString("|")

        lyricsCache.getOrPut(
            key = cacheKey,
            freshForMs = TimeUnit.HOURS.toMillis(24),
            staleForMs = TimeUnit.DAYS.toMillis(7)
        ) {
            fetchLyrics(cleanTitle, artists, albumName, durationSeconds)
        }
    }

    suspend fun searchSongCandidatesByLyrics(query: String, limit: Int = 5): List<LyricsSongCandidate> {
        val rawQuery = query.trim()
        if (rawQuery.length < 6) return emptyList()
        val normalizedQuery = normalizeLyricsText(rawQuery)
        if (normalizedQuery.isBlank()) return emptyList()

        val matches = runCatching { api.searchLyricsByQuery(rawQuery) }.getOrDefault(emptyList())

        return matches
            .mapNotNull { item ->
                val title = item.trackName?.trim().orEmpty()
                val artist = item.artistName?.trim().orEmpty()
                if (title.isBlank() || artist.isBlank()) return@mapNotNull null

                val searchableLyrics = normalizeLyricsText(
                    listOfNotNull(item.plainLyrics, item.syncedLyrics).joinToString(" ")
                )
                if (!searchableLyrics.contains(normalizedQuery)) return@mapNotNull null

                LyricsSongCandidate(
                    trackName = title,
                    artistName = artist,
                    albumName = item.albumName?.trim().orEmpty()
                )
            }
            .distinctBy { normalize(it.trackName) + "|" + normalize(it.artistName) }
            .take(limit)
    }

    private suspend fun fetchLyrics(
        cleanTitle: String,
        artists: List<String>,
        albumName: String,
        durationSeconds: Int
    ): List<LyricLine> {
        val primaryArtist = artists.firstOrNull()
            ?: throw NoSuchElementException("No lyrics found for this track")
        val artistKeys = artists.map(::normalize).filter { it.isNotEmpty() }.toSet()
        val titleKey = normalize(cleanTitle)
        val albumKey = normalize(albumName)
        val candidates = mutableListOf<LrcLibResponseDto>()

        // 1) Best exact match: include duration only when it is actually useful.
        if (durationSeconds >= 30) {
            runCatching {
                api.getLyrics(
                    trackName = cleanTitle,
                    artistName = primaryArtist,
                    albumName = albumName.takeIf { it.isNotBlank() },
                    durationSeconds = durationSeconds
                )
            }.getOrNull()?.let(candidates::add)
        }

        // 2) Retry exact matching without duration. Unknown/incorrect JioSaavn duration should
        // never turn into a fake 1-second signature, which makes LRCLIB reject a valid song.
        runCatching {
            api.getLyrics(
                trackName = cleanTitle,
                artistName = primaryArtist,
                albumName = albumName.takeIf { it.isNotBlank() },
                durationSeconds = null
            )
        }.getOrNull()?.let(candidates::add)

        // 3) Broader search fallback. This helps movie/album metadata and artist formatting that
        // differs between JioSaavn and LRCLIB.
        val searchMatches = runCatching {
            api.searchLyrics(cleanTitle, primaryArtist.takeIf { it.isNotBlank() })
        }.getOrDefault(emptyList())

        // LRCLIB's structured search can miss JioSaavn metadata (movie suffixes, multiple
        // artists, transliterated names). Retry its free-text endpoint with progressively
        // looser queries before giving up.
        val freeTextMatches = buildList {
            addAll(runCatching {
                api.searchLyricsByQuery(listOf(cleanTitle, primaryArtist).filter { it.isNotBlank() }.joinToString(" "))
            }.getOrDefault(emptyList()))
            if (isEmpty()) {
                addAll(runCatching { api.searchLyricsByQuery(cleanTitle) }.getOrDefault(emptyList()))
            }
        }

        candidates += searchMatches + freeTextMatches

        return candidates.asSequence()
            .filter { item ->
                titleKey.isNotEmpty() && normalize(cleanTitle(item.trackName.orEmpty())) == titleKey &&
                    splitArtists(item.artistName.orEmpty()).any { normalize(it) in artistKeys } &&
                    (durationSeconds < 30 || item.duration == null || abs(item.duration - durationSeconds) <= 5)
            }
            .sortedWith(
                compareByDescending<LrcLibResponseDto> { albumKey.isNotEmpty() && normalize(it.albumName.orEmpty()) == albumKey }
                    .thenByDescending { !it.syncedLyrics.isNullOrBlank() }
                    .thenBy { if (durationSeconds >= 30 && it.duration != null) abs(it.duration - durationSeconds) else Double.MAX_VALUE }
            )
            .distinct()
            .mapNotNull { item ->
                val synced = item.syncedLyrics?.let(::parseLrc).orEmpty()
                synced.takeIf { it.isNotEmpty() } ?: item.plainLyrics?.lineSequence()
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.map { LyricLine(Long.MAX_VALUE, it) }
                    ?.toList()
                    ?.takeIf { it.isNotEmpty() }
            }
            .firstOrNull() ?: throw NoSuchElementException("No lyrics found for this track")
    }

    private fun splitArtists(value: String): List<String> = value
        .split(Regex("""[,;&]|\b(?:feat|ft)\.?\s+""", RegexOption.IGNORE_CASE))
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    private fun cleanTitle(raw: String): String = raw
        .replace(Regex("\\(\\s*(from|soundtrack|single|ost)\\b[^)]*\\)", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("\\[\\s*(from|soundtrack|single|ost)\\b[^]]*]", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("\\s*[-–—:]\\s*(from|soundtrack|ost|single)\\b.*", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun normalizeLyricsText(value: String): String = value
        .lowercase()
        .replace(Regex("\\[[^]]*]"), " ")
        .replace("&", " and ")
        .replace(Regex("[^\\p{N}\\p{L}\\p{M}]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFC)
        .lowercase()
        .replace("&", "and")
        .replace(Regex("[^\\p{N}\\p{L}\\p{M}]+"), "")
}
