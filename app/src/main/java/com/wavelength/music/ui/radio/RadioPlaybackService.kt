package com.wavelength.music.ui.radio

import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.Player
import com.wavelength.music.data.repository.ReplayRadioRecorder
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.wavelength.music.playback.StreamLoadPolicy
import androidx.media3.common.PlaybackException
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.wavelength.music.MainActivity
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Owns the live stream independently of the station list and activity lifecycle. */
@AndroidEntryPoint
@OptIn(UnstableApi::class)
class RadioPlaybackService : MediaSessionService() {
    @Inject lateinit var replayRecorder: ReplayRadioRecorder

    private val handler = Handler(Looper.getMainLooper())
    private var recordedStation: String? = null
    private var segmentStart = 0L
    private var candidates = emptyList<String>()
    private var sourceIndex = 0
    private var connectionStartedAt = 0L
    private var session: MediaSession? = null

    private val checkpoint = object : Runnable {
        override fun run() {
            flushReplayTime()
            if (recordedStation != null) handler.postDelayed(this, 5_000)
        }
    }

    private fun flushReplayTime() {
        val id = recordedStation ?: return
        val now = SystemClock.elapsedRealtime()
        val delta = (now - segmentStart).coerceIn(0L, 7_000L)
        segmentStart = now
        val station = stations.firstOrNull { it.id == id } ?: return
        replayRecorder.add(station.id, station.name, System.currentTimeMillis(), delta)
    }

    private fun updateReplayStation(player: Player) {
        val next = player.currentMediaItem?.mediaId?.takeIf { player.isPlaying }
        if (next == recordedStation) return
        flushReplayTime()
        handler.removeCallbacks(checkpoint)
        recordedStation = next
        segmentStart = SystemClock.elapsedRealtime()
        if (next != null) handler.postDelayed(checkpoint, 5_000)
    }

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory().setConnectTimeoutMs(6000).setReadTimeoutMs(8000)
        val mediaSources = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http))
            .setLoadErrorHandlingPolicy(StreamLoadPolicy())
        val player = ExoPlayer.Builder(this).setMediaSourceFactory(mediaSources).build().apply {
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_LOCAL)
        }
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updateReplayStation(player)
                if (isPlaying && connectionStartedAt > 0L) {
                    android.util.Log.i("AzMusicPerformance", "Radio start: " +
                        (SystemClock.elapsedRealtime() - connectionStartedAt) + " ms")
                    connectionStartedAt = 0L
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val item = player.currentMediaItem ?: return
                // Advance once per configured source. Ignore failures from an older item.
                if (!player.playWhenReady || item.localConfiguration?.uri.toString() != candidates.getOrNull(sourceIndex)) return
                val next = candidates.getOrNull(sourceIndex + 1) ?: return
                sourceIndex++
                player.setMediaItem(item.buildUpon().setUri(next).build())
                player.prepare()
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = updateReplayStation(player)
        })
        val openRadio = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, player)
            .setId("AzRadioFM")
            .setSessionActivity(openRadio)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: List<MediaItem>
                ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(
                    mediaItems.mapNotNull { requested ->
                        stations.firstOrNull { it.id == requested.mediaId }?.let { station ->
                            val artwork = resources.openRawResource(station.cover).use { it.readBytes() }
                            val metadata = MediaMetadata.Builder()
                                .setTitle(station.name)
                                .setArtist("AzRadioFM")
                                .setArtworkData(artwork, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                                .build()
                            candidates = RadioStreamDirectory.sources(this@RadioPlaybackService, station)
                            sourceIndex = 0
                            connectionStartedAt = SystemClock.elapsedRealtime()
                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                .setMaxAudioBitrate(if (RadioStreamDirectory.dataSaver(this@RadioPlaybackService)) 96000 else Int.MAX_VALUE)
                                .build()
                            MediaItem.Builder().setMediaId(station.id).setUri(candidates.first())
                                .setMediaMetadata(metadata).build()
                        }
                    }
                )
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        flushReplayTime()
        recordedStation = null
        handler.removeCallbacks(checkpoint)
        session?.let {
            it.player.release()
            it.release()
        }
        session = null
        super.onDestroy()
    }
}
