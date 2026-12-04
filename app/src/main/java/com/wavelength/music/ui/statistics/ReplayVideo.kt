package com.wavelength.music.ui.statistics

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.media.MediaExtractor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.effect.MatrixTransformation
import androidx.media3.transformer.Effects
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal const val REPLAY_CLIP_MS = 15_000L

internal suspend fun replayAudioDuration(context: Context, uri: Uri): Long =
    withContext(Dispatchers.IO) {
        require(uri.scheme == "file" || uri.scheme == "content")
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            if (extractor.drmInitData != null) {
                throw ReplayAudioUnavailable("The approved audio is protected and cannot be exported.")
            }
            val audioIndex = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw ReplayAudioUnavailable("The approved file has no supported audio track.")
            extractor.selectTrack(audioIndex)
            if (extractor.sampleTime < 0) throw ReplayAudioUnavailable("The approved audio track is empty.")
            if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0) {
                throw ReplayAudioUnavailable("The approved audio contains an encrypted track.")
            }
        } catch (_: java.io.IOException) {
            throw ReplayAudioUnavailable("Android could not read the approved audio file.")
        } finally {
            extractor.release()
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            if (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") {
                throw ReplayAudioUnavailable("The approved source must be an audio-only file.")
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?.takeIf { it >= REPLAY_CLIP_MS } ?: throw ReplayAudioUnavailable("The approved audio is shorter than 15 seconds or has no readable duration.")
        } finally {
            retriever.release()
        }
    }

@OptIn(UnstableApi::class)
internal suspend fun saveReplayVideo(
    context: Context, poster: Bitmap, audio: Uri?, startMs: Long,
    onProgress: (Int) -> Unit, onSaving: () -> Unit
): Uri =
    withContext(Dispatchers.IO) {
        check(Build.VERSION.SDK_INT >= 29) { "Video saving requires Android 10 or newer" }
        if (audio != null) require(startMs in 0..(replayAudioDuration(context, audio) - REPLAY_CLIP_MS))
        val work = File.createTempFile("replay-", ".png", context.cacheDir)
        val output = File(context.cacheDir, work.nameWithoutExtension + ".mp4")
        try {
            work.outputStream().use { check(poster.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Could not encode Replay poster" } }
            val motion = MatrixTransformation { timeUs ->
                val phase = (timeUs / 15_000_000.0).coerceIn(0.0, 1.0)
                val scale = (0.989 + 0.011 * kotlin.math.sin(Math.PI * phase)).toFloat()
                Matrix().apply { setScale(scale, scale) }
            }
            val image = EditedMediaItem.Builder(MediaItem.Builder()
                .setUri(Uri.fromFile(work)).setImageDurationMs(REPLAY_CLIP_MS).build())
                .setFrameRate(30).setEffects(Effects(emptyList(), listOf(motion))).build()
            val pictureSequence = EditedMediaItemSequence(listOf(image))
            val sequences = if (audio == null) listOf(pictureSequence) else {
                val music = EditedMediaItem.Builder(replayAudioClip(audio, startMs)).setRemoveVideo(true)
                    .setEffects(Effects(listOf(ReplayAudioFade()), emptyList())).build()
                listOf(pictureSequence, EditedMediaItemSequence(listOf(music)))
            }
            val composition = Composition.Builder(sequences).build()
            val result = withTimeout(180_000) {
                withContext(Dispatchers.Main.immediate) {
                    var transformer: Transformer? = null
                    val progressJob = launch {
                        val progress = ProgressHolder()
                        while (isActive) {
                            if (transformer?.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress(progress.progress.coerceAtMost(99))
                            }
                            delay(250)
                        }
                    }
                    try {
                        suspendCancellableCoroutine<ExportResult> { continuation ->
                            val encoder = Transformer.Builder(context)
                                .setVideoMimeType(MimeTypes.VIDEO_H264)
                                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                                .addListener(object : Transformer.Listener {
                                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                        if (continuation.isActive) continuation.resume(exportResult)
                                    }

                                    override fun onError(
                                        composition: Composition, exportResult: ExportResult, exportException: ExportException
                                    ) {
                                        if (continuation.isActive) continuation.resumeWithException(exportException)
                                    }
                                }).build()
                            transformer = encoder
                            encoder.start(composition, output.absolutePath)
                        }
                    } finally {
                        progressJob.cancel()
                        transformer?.cancel()
                    }
                }
            }
            check(result.videoFrameCount > 0 && result.width > 0 && result.height > 0 && kotlin.math.abs(result.width.toDouble() / result.height - 9.0 / 16.0) < 0.02) { "Encoder returned invalid portrait video: ${result.width}x${result.height}, ${result.videoFrameCount} frames" }
            check(result.durationMs in 14_950L..15_050L && (audio == null || result.audioMimeType == MimeTypes.AUDIO_AAC) &&
                result.videoMimeType == MimeTypes.VIDEO_H264) { "Unexpected encoded duration or format: ${result.durationMs} ms, ${result.videoMimeType}, ${result.audioMimeType}" }
            withContext(Dispatchers.Main.immediate) { onSaving() }
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "AzMusic-Replay-${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/AzMusic")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val target = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create video")
            try {
                resolver.openOutputStream(target)?.use { destination ->
                    output.inputStream().use { it.copyTo(destination) }
                } ?: error("Unable to save video")
                coroutineContext.ensureActive()
                val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                check(resolver.update(target, ready, null, null) == 1) { "MediaStore could not finalize the video" }
                target
            } catch (error: Exception) {
                resolver.delete(target, null, null)
                throw error
            }
        } finally {
            work.delete()
            output.delete()
        }
    }


private fun replayAudioClip(audio: Uri, startMs: Long): MediaItem =
    MediaItem.Builder().setUri(audio).setClippingConfiguration(
        MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs)
            .setEndPositionMs(startMs + REPLAY_CLIP_MS).build()
    ).build()

@OptIn(UnstableApi::class)
@Composable
internal fun ReplayAudioPreview(audio: Uri, startMs: Long, enabled: Boolean) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var playing by remember(audio, startMs, enabled) { mutableStateOf(false) }
    if (playing) {
        DisposableEffect(audio, startMs, lifecycle) {
            val player = ExoPlayer.Builder(context).build()
            player.setAudioAttributes(AudioAttributes.DEFAULT, true)
            player.setHandleAudioBecomingNoisy(true)
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) playing = false
                }

                override fun onPlayerError(error: PlaybackException) {
                    playing = false
                }
            })
            player.setMediaItem(replayAudioClip(audio, startMs))
            player.prepare()
            player.play()
            val stopOnBackground = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) playing = false
            }
            lifecycle.addObserver(stopOnBackground)
            onDispose {
                lifecycle.removeObserver(stopOnBackground)
                player.release()
            }
        }
    }
    OutlinedButton(onClick = { playing = !playing }, enabled = enabled) {
        Text(if (playing) "Stop preview" else "Preview clip")
    }
}
