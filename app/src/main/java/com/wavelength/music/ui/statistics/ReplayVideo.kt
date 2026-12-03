package com.wavelength.music.ui.statistics

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal const val REPLAY_CLIP_MS = 15_000L

internal suspend fun replayAudioDuration(context: Context, uri: Uri): Long =
    withContext(Dispatchers.IO) {
        require(uri.scheme == "content")
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
            require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != "yes")
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?.takeIf { it >= REPLAY_CLIP_MS } ?: error("Choose audio that is at least 15 seconds long")
        } finally {
            retriever.release()
        }
    }

@OptIn(UnstableApi::class)
internal suspend fun saveReplayVideo(context: Context, poster: Bitmap, audio: Uri, startMs: Long): Uri =
    withContext(Dispatchers.IO) {
        check(Build.VERSION.SDK_INT >= 29)
        require(startMs in 0..(replayAudioDuration(context, audio) - REPLAY_CLIP_MS))
        val work = File.createTempFile("replay-", ".png", context.cacheDir)
        val output = File(context.cacheDir, work.nameWithoutExtension + ".mp4")
        try {
            work.outputStream().use { check(poster.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            val image = EditedMediaItem.Builder(MediaItem.Builder()
                .setUri(Uri.fromFile(work)).setImageDurationMs(REPLAY_CLIP_MS).build())
                .setFrameRate(30).build()
            val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs)
                .setEndPositionMs(startMs + REPLAY_CLIP_MS).build()
            val music = EditedMediaItem.Builder(MediaItem.Builder().setUri(audio)
                .setClippingConfiguration(clip).build()).setRemoveVideo(true).build()
            val composition = Composition.Builder(
                EditedMediaItemSequence(listOf(image)), EditedMediaItemSequence(listOf(music))
            ).build()
            val result = withTimeout(180_000) {
                withContext(Dispatchers.Main.immediate) {
                    var transformer: Transformer? = null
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
                        transformer?.cancel()
                    }
                }
            }
            check(result.videoFrameCount == 450 && result.width == 1080 && result.height == 1920)
            check(result.durationMs in 14_950L..15_050L && result.audioMimeType == MimeTypes.AUDIO_AAC &&
                result.videoMimeType == MimeTypes.VIDEO_H264)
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
                check(resolver.update(target, ready, null, null) == 1)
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
