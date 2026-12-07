package com.wavelength.music.ui.statistics

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wavelength.music.data.local.AppDatabase
import com.wavelength.music.data.local.PlayEventEntity
import com.wavelength.music.data.local.PlaylistTrackEntity
import com.wavelength.music.data.local.ReplayRadioBucket
import com.wavelength.music.data.local.libraryMigrations
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReplayDeviceTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val stories = listOf(
        ReplayStory("First story", "Replay test", "A PNG and video encoder fixture."),
        ReplayStory("Second story", "Second frame", "A different slide for MP4 decoding.")
    )

    private suspend fun withDatabase(name: String, block: suspend (AppDatabase) -> Unit) {
        val database = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*libraryMigrations).build()
        try { block(database) } finally { database.close() }
    }

    @Test fun migrationPreservesPlayHistoryAndAddsUnknownLanguage() = runBlocking {
        val name = "replay-migration-test"
        context.deleteDatabase(name)
        try {
            withDatabase(name) { db ->
                db.playEventDao().insert(PlayEventEntity(
                    trackId = "retained", name = "Retained track", artist = "Artist",
                    albumArtUrl = "", audioUrl = "", playedAt = 123_456_789, replayCredits = "v2\n42\tArtist"
                ))
                db.openHelper.writableDatabase.apply {
                    execSQL("DROP INDEX index_play_events_playedAt")
                    execSQL("ALTER TABLE play_events RENAME TO v9_play_events")
                    execSQL("""CREATE TABLE play_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        trackId TEXT NOT NULL, name TEXT NOT NULL, artist TEXT NOT NULL, albumArtUrl TEXT NOT NULL,
                        audioUrl TEXT NOT NULL, source TEXT NOT NULL, playedAt INTEGER NOT NULL,
                        albumName TEXT NOT NULL DEFAULT '', replayCredits TEXT NOT NULL DEFAULT '')""")
                    execSQL("""INSERT INTO play_events SELECT id, trackId, name, artist, albumArtUrl, audioUrl,
                        source, playedAt, albumName, replayCredits FROM v9_play_events""")
                    execSQL("DROP TABLE v9_play_events")
                    execSQL("DROP TABLE replay_radio")
                    execSQL("DROP TABLE replay_playlist_links")
                    version = 8
                }
            }
            withDatabase(name) { db ->
                val retained = db.playEventDao().replayCounts(123_456_789, 123_456_790).single()
                assertEquals("retained", retained.trackId)
                assertEquals("", retained.language)
                assertEquals("v2\n42\tArtist", retained.replayCredits)
                assertTrue(db.playEventDao().replayCounts(0, 123_456_789).isEmpty())
                assertTrue(db.replayRadioDao().observeBuckets(0, Long.MAX_VALUE).first().isEmpty())
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun radioBucketsAccumulateAndReplayPlaylistSaveIsIdempotent() = runBlocking {
        val name = "replay-persistence-test"
        context.deleteDatabase(name)
        try {
            withDatabase(name) { db ->
                val songs = db.playlistDao()
                val saved = PlaylistTrackEntity(playlistId = 0, trackId = "track-a", name = "First",
                    artist = "Artist", albumArtUrl = "", audioUrl = "", source = "LOCAL")
                val first = songs.createReplayPlaylist("retained", "Replay", listOf(saved, saved))
                val second = songs.createReplayPlaylist("retained", "Replay", listOf(saved.copy(trackId = "track-b")))
                assertEquals(first, second)
                assertEquals(listOf("track-a"), songs.getOrderedTracks(first).map { it.trackId })
                val radio = db.replayRadioDao()
                radio.addBuckets(listOf(ReplayRadioBucket("station-a", "Station A", 100, 3_000)))
                radio.addBuckets(listOf(ReplayRadioBucket("station-a", "Station A", 100, 2_000),
                    ReplayRadioBucket("station-a", "Station A", 101, 500)))
                assertEquals(5_000L, radio.observeBuckets(100, 101).first().single().durationMs)
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun imageSharesAsFullSizePng() = runBlocking {
        val bitmap = renderStoryPoster(context, stories.first(), "Test period")
        val uri = try { sharePosterUri(context, bitmap) } finally { bitmap.recycle() }
        context.contentResolver.openInputStream(uri)!!.use { input ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(input, null, bounds)
            assertEquals(1080, bounds.outWidth)
            assertEquals(1920, bounds.outHeight)
            assertEquals("image/png", bounds.outMimeType)
        }
    }

    @Test fun silentMontagesEncodeAndDecodeInBothLengths() = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val montage = List(12) { index -> stories[index % stories.size].copy(title = "Story ${index + 1}") }
        for (duration in listOf(15_000L, 30_000L)) {
            val uri = saveReplayVideo(context, montage, "Test period", duration, null, 0, false, {}, {})
            val decoder = MediaMetadataRetriever()
            try {
                decoder.setDataSource(context, uri)
                val width = decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
                val height = decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
                val rotation = decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
                assertTrue("Expected a 1080×1920 portrait display, got ${width}x$height at $rotation°",
                    isReplayPortraitFullHd(width, height, rotation))
                val actual = decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                assertTrue(actual in (duration - 100)..(duration + 100))
                assertNotEquals("yes", decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
                val first = requireNotNull(decoder.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC))
                val last = requireNotNull(decoder.getFrameAtTime((duration - 1_000) * 1_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC))
                try { assertFalse("Montage must show different frames", first.sameAs(last)) }
                finally { first.recycle(); last.recycle() }
            } finally {
                decoder.release()
                context.contentResolver.delete(uri, null, null)
            }
        }
    }
}
