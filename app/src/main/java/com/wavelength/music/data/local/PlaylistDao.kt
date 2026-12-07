package com.wavelength.music.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Query("SELECT playlists.id FROM replay_playlist_links JOIN playlists ON playlists.id = replay_playlist_links.playlistId WHERE periodKey = :key")
    suspend fun replayPlaylistId(key: String): Long?

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun linkReplayPlaylist(link: ReplayPlaylistLink)

    @Transaction
    suspend fun createReplayPlaylist(key: String, name: String, tracks: List<PlaylistTrackEntity>): Long {
        replayPlaylistId(key)?.let { return it }
        val id = insertPlaylist(PlaylistEntity(name = name))
        tracks.distinctBy { it.trackId }.forEachIndexed { index, track ->
            addTrack(track.copy(playlistId = id, position = index))
        }
        linkReplayPlaylist(ReplayPlaylistLink(key, id))
        return id
    }

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :playlistId AND name NOT LIKE '★ Favorite Album · %'")
    suspend fun renamePlaylist(playlistId: Long, name: String): Int

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    // No-op if playlistId isn't a folder (nothing has that parentFolderId), so this is always
    // safe to call before deleting any playlist, not just folders.
    @Query("UPDATE playlists SET parentFolderId = NULL WHERE parentFolderId = :playlistId")
    suspend fun clearFolderReferences(playlistId: Long)

    @Query(
        "SELECT playlists.id AS id, playlists.name AS name, playlists.createdAt AS createdAt, " +
            "playlists.isFolder AS isFolder, playlists.parentFolderId AS parentFolderId, " +
            "COUNT(playlist_tracks.entryId) AS trackCount " +
            "FROM playlists LEFT JOIN playlist_tracks ON playlists.id = playlist_tracks.playlistId " +
            "GROUP BY playlists.id ORDER BY playlists.createdAt DESC"
    )
    fun observePlaylistsWithCount(): Flow<List<PlaylistWithCount>>

    @Query("UPDATE playlists SET parentFolderId = :folderId WHERE id = :playlistId")
    suspend fun movePlaylistToFolder(playlistId: Long, folderId: Long?)

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylist(playlistId: Long): PlaylistEntity?

    @Insert
    suspend fun addTrack(track: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrack(playlistId: Long, trackId: String)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC, addedAt ASC, entryId ASC")
    fun observePlaylistTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun maxPosition(playlistId: Long): Int

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position, addedAt, entryId")
    suspend fun getOrderedTracks(playlistId: Long): List<PlaylistTrackEntity>

    @Query("UPDATE playlist_tracks SET position = :position WHERE entryId = :entryId")
    suspend fun updatePosition(entryId: Long, position: Int)

    @Transaction
    suspend fun appendTrack(track: PlaylistTrackEntity) {
        addTrack(track.copy(position = maxPosition(track.playlistId) + 1))
    }

    @Transaction
    suspend fun moveTrack(playlistId: Long, expectedTrackIds: List<String>, from: Int, to: Int): Boolean {
        val current = getOrderedTracks(playlistId)
        if (from == to || from !in current.indices || to !in current.indices ||
            current.map { it.trackId } != expectedTrackIds
        ) return false
        val reordered = current.toMutableList().apply { add(to, removeAt(from)) }
        reordered.forEachIndexed { index, row ->
            if (row.position != index) updatePosition(row.entryId, index)
        }
        return true
    }
}
