package com.wavelength.music.data.repository

import com.wavelength.music.data.local.DownloadedTrackEntity
import com.wavelength.music.data.local.FavoriteDao
import com.wavelength.music.data.local.FavoriteTrackEntity
import com.wavelength.music.data.local.PlayEventDao
import com.wavelength.music.data.local.PlayEventEntity
import com.wavelength.music.data.local.PlaylistDao
import com.wavelength.music.data.local.PlaylistEntity
import com.wavelength.music.data.local.PlaylistTrackEntity
import com.wavelength.music.data.local.RecentlyPlayedDao
import com.wavelength.music.data.local.RecentlyPlayedEntity
import com.wavelength.music.data.local.SearchHistoryDao
import com.wavelength.music.data.local.SearchHistoryEntity
import com.wavelength.music.data.local.TrackPlayCount
import com.wavelength.music.data.model.ArtistStat
import com.wavelength.music.data.model.ListeningStats
import com.wavelength.music.data.model.PlaylistSummary
import com.wavelength.music.data.model.Track
import com.wavelength.music.data.model.TrackSource
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.wavelength.music.data.model.DownloadsSummary
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single facade the UI layer talks to. JioSaavn (see [JioSaavnRepository]) is the only online
 * source; [LocalSongRepository] covers files already on the device. It also owns the
 * source-agnostic Room-backed favorites/recently-played tables (a favorite or recently-played
 * entry can point at a JioSaavn or local track alike).
 */
@Singleton
class MusicRepository @Inject constructor(
    private val jioSaavnRepository: JioSaavnRepository,
    private val lyricsRepository: LyricsRepository,
    private val localSongRepository: LocalSongRepository,
    private val favoriteDao: FavoriteDao,
    private val recentlyPlayedDao: RecentlyPlayedDao,
    private val playlistDao: PlaylistDao,
    private val downloadRepository: DownloadRepository,
    private val searchHistoryDao: SearchHistoryDao,
    private val playEventDao: PlayEventDao
) {

    // --- JioSaavn (the only online source) ------------------------------------------------------

    /** Query includes the current year since JioSaavn search has no explicit "sort by newest" —
     * asking for the year by name is what actually surfaces this year's releases first. */
    suspend fun getFeaturedTracks(limit: Int = 20, forceRefresh: Boolean = false): Result<List<Track>> =
        jioSaavnRepository.searchSongs("latest tamil songs $currentYear", limit = limit, forceRefresh = forceRefresh)

    /** [tag] here is a language/mood term (e.g. "tamil", "hindi") rather than a fixed taxonomy —
     * JioSaavn search already returns language-relevant results for those terms. */
    suspend fun getTracksByTag(tag: String, page: Int = 0, limit: Int = 30, forceRefresh: Boolean = false): Result<List<Track>> =
        jioSaavnRepository.searchSongs(tag, page = page, limit = limit, forceRefresh = forceRefresh)

    /** JioSaavn-only search. Use this for generated/recommended queues where local files and
     * downloaded copies must never be mixed into online recommendations. */
    suspend fun searchOnlineTracks(
        query: String,
        page: Int = 0,
        limit: Int = 30,
        forceRefresh: Boolean = false
    ): Result<List<Track>> =
        jioSaavnRepository.searchSongs(
            query = query,
            page = page,
            limit = limit,
            forceRefresh = forceRefresh
        )

    suspend fun searchTracks(
        query: String,
        page: Int = 0,
        limit: Int = 30,
        forceRefresh: Boolean = false
    ): Result<List<Track>> {
        val normalized = query.trim().lowercase()
        val offlineMatches = if (page == 0 && normalized.isNotBlank()) {
            val local = runCatching { observeLocalSongs().first() }.getOrDefault(emptyList())
            val downloads = runCatching { observeDownloadedTracks().first() }.getOrDefault(emptyList())
            withContext(Dispatchers.Default) {
                (downloads.asSequence() + local.asSequence())
                    .filter { track ->
                        track.name.contains(normalized, ignoreCase = true) ||
                            track.artistName.contains(normalized, ignoreCase = true) ||
                            track.albumName.contains(normalized, ignoreCase = true)
                    }
                    .distinctBy { it.id }
                    .take(limit)
                    .toList()
            }
        } else {
            emptyList()
        }

        val online = jioSaavnRepository.searchSongs(
            query,
            page = page,
            limit = limit,
            forceRefresh = forceRefresh
        )
        return online.fold(
            onSuccess = { remote ->
                Result.success((offlineMatches + remote).distinctBy { it.id }.take(limit))
            },
            onFailure = { error ->
                if (offlineMatches.isNotEmpty()) Result.success(offlineMatches) else Result.failure(error)
            }
        )
    }

    suspend fun searchTracksByLyrics(
        lyricsQuery: String,
        language: String? = null,
        limit: Int = 12
    ): List<Track> {
        val candidates = lyricsRepository.searchSongCandidatesByLyrics(lyricsQuery, limit = 4)
        if (candidates.isEmpty()) return emptyList()

        val results = mutableListOf<Track>()
        for (candidate in candidates) {
            val catalogQuery = buildString {
                append(candidate.trackName)
                append(' ')
                append(candidate.artistName)
                if (!language.isNullOrBlank()) {
                    append(' ')
                    append(language)
                }
            }
            val found = jioSaavnRepository.searchSongs(catalogQuery, limit = 5)
                .getOrDefault(emptyList())
            results += found
            if (results.size >= limit) break
        }
        return results.distinctBy { it.id }.take(limit)
    }

    suspend fun searchSoundtrackTracks(query: String): List<Track> =
        jioSaavnRepository.searchAlbumTracks(query)

    suspend fun getApiUsage() = jioSaavnRepository.getUsage()

    // --- Local device songs --------------------------------------------------------------------

    fun observeLocalSongs(): Flow<List<Track>> = localSongRepository.observeLocalSongs()

    suspend fun rescanLocalLibrary(): Result<Int> = localSongRepository.rescanLibrary()

    // --- Favorites / recently played (source-agnostic, works for any Track) --------------------

    fun observeFavorites(): Flow<List<Track>> = favoriteDao.observeFavorites().map { list ->
        list.map { it.toTrack() }
    }

    fun isFavorite(trackId: String): Flow<Boolean> = favoriteDao.isFavorite(trackId)

    suspend fun toggleFavorite(track: Track, isCurrentlyFavorite: Boolean) {
        if (isCurrentlyFavorite) {
            favoriteDao.deleteById(track.id)
        } else {
            addFavorite(track)
        }
    }

    /** Unconditionally marks [track] as a favorite (insert-or-replace), unlike [toggleFavorite]
     * which flips the current state — used by backup restore, where "add if missing" is what's
     * wanted regardless of whatever's already favorited. */
    suspend fun addFavorite(track: Track) = favoriteDao.insert(track.toFavoriteEntity())

    /** For quick actions and the player, toggle against the database's current value. */
    suspend fun toggleFavoriteAuto(track: Track) = favoriteDao.toggle(track.toFavoriteEntity())

    private fun Track.toFavoriteEntity() = FavoriteTrackEntity(
        id = id,
        name = name,
        artist = artistName,
        albumArtUrl = albumArtUrl,
        audioUrl = audioUrl,
        source = source.name
    )

    fun observeRecentlyPlayed(limit: Int = 50): Flow<List<Track>> =
        recentlyPlayedDao.observeRecent(limit).map { list ->
            list.map { it.toTrack() }
        }

    suspend fun removeFromRecentlyPlayed(trackId: String) = recentlyPlayedDao.deleteById(trackId)

    suspend fun recordPlayed(track: Track) {
        recentlyPlayedDao.recordPlay(
            RecentlyPlayedEntity(
                trackId = track.id,
                name = track.name,
                artist = track.artistName,
                albumArtUrl = track.albumArtUrl,
                audioUrl = track.audioUrl,
                source = track.source.name
            )
        )
        playEventDao.recordEvent(
            PlayEventEntity(
                trackId = track.id,
                name = track.name,
                artist = track.artistName,
                albumArtUrl = track.albumArtUrl,
                audioUrl = track.audioUrl,
                source = track.source.name,
                albumName = track.albumName,
                replayCredits = track.replayCredits,
                language = track.language
            )
        )
    }

    // --- Listening statistics / smart playlists (derived from the play_events log) --------------

    fun observeListeningStats(): Flow<ListeningStats> = combine(
        playEventDao.observeTotalPlays(),
        playEventDao.observeUniqueTrackCount(),
        playEventDao.observeUniqueArtistCount()
    ) { total, tracks, artists -> ListeningStats(total, tracks, artists) }

    fun observeReplayCounts(since: Long) = playEventDao.observeReplayCounts(since)

    suspend fun findReplayPlaylist(key: String) = playlistDao.replayPlaylistId(key)

    suspend fun saveReplayPlaylist(key: String, label: String, tracks: List<Track>) =
        playlistDao.createReplayPlaylist(key, "AzMusic Replay · $label", tracks.map { track ->
            PlaylistTrackEntity(
                playlistId = 0,
                trackId = track.id,
                name = track.name,
                artist = track.artistName,
                albumArtUrl = track.albumArtUrl,
                audioUrl = track.audioUrl,
                source = track.source.name
            )
        })

    suspend fun replayTrackMetadata(id: String): Track? =
        if (id.startsWith("jiosaavn_")) jioSaavnRepository.getSong(id.removePrefix("jiosaavn_")).getOrNull() else null

    suspend fun replayPortrait(name: String, id: String): String = jioSaavnRepository.replayPortrait(name, id)

    fun observePlaysSince(since: Long): Flow<Int> = playEventDao.observePlaysSince(since)

    fun observeTopTracks(limit: Int = 20): Flow<List<Track>> =
        playEventDao.observeTopTracks(limit).map { list -> list.map { it.toTrack() } }

    fun observeTopArtists(limit: Int = 10): Flow<List<ArtistStat>> =
        playEventDao.observeTopArtists(limit).map { list ->
            list.map { ArtistStat(it.artist, it.playCount) }
        }

    /** Used by smart shuffle to weight a queue reorder by actual listening history. */
    suspend fun getPlayCounts(trackIds: List<String>): Map<String, Int> =
        trackIds.distinct().chunked(900).flatMap { playEventDao.getPlayCounts(it) }
            .associate { it.trackId to it.playCount }

    // --- User-created playlists -----------------------------------------------------------------

    fun observePlaylists(): Flow<List<PlaylistSummary>> = playlistDao.observePlaylistsWithCount()
        .map { list ->
            list.map { PlaylistSummary(it.id, it.name, it.trackCount, it.isFolder, it.parentFolderId) }
        }

    suspend fun createPlaylist(name: String, parentFolderId: Long? = null): Long =
        playlistDao.insertPlaylist(PlaylistEntity(name = name, parentFolderId = parentFolderId))

    suspend fun createFolder(name: String): Long =
        playlistDao.insertPlaylist(PlaylistEntity(name = name, isFolder = true))

    suspend fun movePlaylistToFolder(playlistId: Long, folderId: Long?) =
        playlistDao.movePlaylistToFolder(playlistId, folderId)

    // Deleting a folder moves any playlists inside it back to the top level rather than leaving
    // them pointing at a now-nonexistent parentFolderId (which would make them permanently
    // unreachable in the UI). A no-op for a non-folder playlist, so it's always safe to call.
    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.clearFolderReferences(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun renamePlaylist(playlistId: Long, name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isBlank() || trimmed.startsWith("★ Favorite Album · ")) return false
        return playlistDao.renamePlaylist(playlistId, trimmed) > 0
    }

    suspend fun getPlaylistName(playlistId: Long): String? = playlistDao.getPlaylist(playlistId)?.name

    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> =
        playlistDao.observePlaylistTracks(playlistId).map { list -> list.map { it.toTrack() } }

    suspend fun addTrackToPlaylist(playlistId: Long, track: Track) {
        playlistDao.appendTrack(
            PlaylistTrackEntity(
                playlistId = playlistId,
                trackId = track.id,
                name = track.name,
                artist = track.artistName,
                albumArtUrl = track.albumArtUrl,
                audioUrl = track.audioUrl,
                source = track.source.name
            )
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) =
        playlistDao.removeTrack(playlistId, trackId)

    suspend fun movePlaylistTrack(playlistId: Long, expectedTrackIds: List<String>, from: Int, to: Int): Boolean =
        playlistDao.moveTrack(playlistId, expectedTrackIds, from, to)

    // --- Offline downloads -----------------------------------------------------------------------

    fun observeDownloadedTracks(): Flow<List<Track>> = downloadRepository.observeDownloads()
        .map { list -> list.map { it.toTrack() } }

    fun observeDownloadsSummary(): Flow<DownloadsSummary> = downloadRepository.observeDownloads()
        .map { list -> DownloadsSummary(count = list.size, totalSizeBytes = list.sumOf { it.sizeBytes }) }

    fun isDownloaded(trackId: String): Flow<Boolean> = downloadRepository.isDownloaded(trackId)

    internal val downloadTransfers = downloadRepository.transfers

    internal fun dismissFailedDownload(trackId: String) = downloadRepository.dismissFailedDownload(trackId)

    suspend fun downloadTrack(track: Track): Result<Unit> = downloadRepository.download(track)

    suspend fun removeDownload(trackId: String) = downloadRepository.removeDownload(trackId)

    suspend fun clearAllDownloads() = downloadRepository.clearAll()

    // --- Search history ----------------------------------------------------------------------------

    fun observeSearchHistory(limit: Int = 15): Flow<List<String>> =
        searchHistoryDao.observeRecent(limit).map { list -> list.map { it.query } }

    suspend fun recordSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        searchHistoryDao.insert(SearchHistoryEntity(query = trimmed))
    }

    suspend fun removeSearchHistoryEntry(query: String) = searchHistoryDao.delete(query)

    suspend fun clearSearchHistory() = searchHistoryDao.clearAll()

    private val currentYear: Int
        get() = Calendar.getInstance().get(Calendar.YEAR)
}

private fun FavoriteTrackEntity.toTrack(): Track = Track(
    id = id,
    name = name,
    artistId = "",
    artistName = artist,
    albumId = "",
    albumName = "",
    albumArtUrl = albumArtUrl,
    audioUrl = audioUrl,
    durationSeconds = 0,
    source = source.toTrackSource()
)

private fun RecentlyPlayedEntity.toTrack(): Track = Track(
    id = trackId,
    name = name,
    artistId = "",
    artistName = artist,
    albumId = "",
    albumName = "",
    albumArtUrl = albumArtUrl,
    audioUrl = audioUrl,
    durationSeconds = 0,
    source = source.toTrackSource()
)

private fun PlaylistTrackEntity.toTrack(): Track = Track(
    id = trackId,
    name = name,
    artistId = "",
    artistName = artist,
    albumId = "",
    albumName = "",
    albumArtUrl = albumArtUrl,
    audioUrl = audioUrl,
    durationSeconds = 0,
    source = source.toTrackSource()
)

private fun TrackPlayCount.toTrack(): Track = Track(
    id = trackId,
    name = name,
    artistId = "",
    artistName = artist,
    albumId = "",
    albumName = "",
    albumArtUrl = albumArtUrl,
    audioUrl = audioUrl,
    durationSeconds = 0,
    source = source.toTrackSource()
)

private fun DownloadedTrackEntity.toTrack(): Track = Track(
    id = id,
    name = name,
    artistId = "",
    artistName = artist,
    albumId = "",
    albumName = "",
    albumArtUrl = albumArtUrl,
    audioUrl = Uri.fromFile(File(filePath)).toString(),
    durationSeconds = 0,
    source = TrackSource.DOWNLOADED
)

private fun String.toTrackSource(): TrackSource = runCatching { TrackSource.valueOf(this) }
    .getOrDefault(TrackSource.JIOSAAVN)
