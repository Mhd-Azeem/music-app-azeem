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

    @Test fun migrationPreservesPlayHistoryAndAddsUnknownLanguage() = runBlocking {
        val name = "replay-migration-test"
        context.deleteDatabase(name)
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*libraryMigrations).build()
        try {
            open().use { db ->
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
            open().use { db ->
                val retained = db.playEventDao().replayCounts(123_456_789, 123_456_790).single()
                assertEquals("retained", retained.trackId)
                assertEquals("", retained.language)
                assertEquals("v2\n42\tArtist", retained.replayCredits)
                assertTrue(db.playEventDao().replayCounts(0, 123_456_789).isEmpty())
                assertTrue(db.replayRadioDao().observeBuckets(0, Long.MAX_VALUE).first().isEmpty())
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
        for (duration in listOf(15_000L, 30_000L)) {
            val uri = saveReplayVideo(context, stories, "Test period", duration, null, 0, false, {}, {})
            val decoder = MediaMetadataRetriever()
            try {
                decoder.setDataSource(context, uri)
                assertEquals("1080", decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
                assertEquals("1920", decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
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
