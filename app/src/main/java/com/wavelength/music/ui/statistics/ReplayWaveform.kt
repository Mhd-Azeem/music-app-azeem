package com.wavelength.music.ui.statistics

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal const val REPLAY_ONSET_BUCKET_MS = 40L

internal suspend fun readReplayWaveform(file: File, durationMs: Long): List<Float>? =
    withTimeoutOrNull(12_000) {
        withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            var decoder: MediaCodec? = null
            try {
                extractor.setDataSource(file.absolutePath)
                require(extractor.drmInitData == null)
                val index = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return@withContext null
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext null
                extractor.selectTrack(index)
                val codec = MediaCodec.createDecoderByType(mime)
                decoder = codec
                codec.configure(format, null, null, 0)
                codec.start()
                val peaks = FloatArray(((durationMs + REPLAY_ONSET_BUCKET_MS - 1) / REPLAY_ONSET_BUCKET_MS).toInt())
                val info = MediaCodec.BufferInfo()
                var inputEnded = false
                var encoding = AudioFormat.ENCODING_PCM_16BIT
                var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                while (true) {
                    coroutineContext.ensureActive()
                    if (!inputEnded) {
                        val input = codec.dequeueInputBuffer(5_000)
                        if (input >= 0) {
                            val buffer = checkNotNull(codec.getInputBuffer(input))
                            val size = extractor.readSampleData(buffer, 0)
                            inputEnded = size < 0
                            if (inputEnded) {
                                codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            } else {
                                require(extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED == 0)
                                codec.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val output = codec.dequeueOutputBuffer(info, 5_000)
                    if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val pcm = codec.outputFormat
                        sampleRate = pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (pcm.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            encoding = pcm.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    if (output < 0) continue
                    try {
                        val audio = codec.getOutputBuffer(output)
                        if (audio != null && info.size > 0 && encoding == AudioFormat.ENCODING_PCM_16BIT) {
                            audio.order(ByteOrder.nativeOrder())
                            if (sampleRate > 0 && channels > 0) {
                                val frameSize = channels * Short.SIZE_BYTES
                                for (offset in info.offset until info.offset + info.size - frameSize + 1 step frameSize * 4) {
                                    val micros = info.presentationTimeUs + (offset - info.offset) / frameSize * 1_000_000L / sampleRate
                                    val bin = (micros / (REPLAY_ONSET_BUCKET_MS * 1000)).toInt()
                                    if (bin !in peaks.indices) continue
                                    for (channel in 0 until channels) {
                                        val level = abs(audio.getShort(offset + channel * Short.SIZE_BYTES).toInt()) / 32768f
                                        peaks[bin] = maxOf(peaks[bin], level)
                                    }
                                }
                            }
                        }
                    } finally {
                        codec.releaseOutputBuffer(output, false)
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
                peaks.mapIndexed { index, peak ->
                    val preceding = peaks.getOrElse(index - 1) { 0f }
                    ((peak - preceding - 0.06f) * 2.5f).coerceIn(0f, 1f)
                }.takeIf { values -> values.any { it > 0f } }
            } finally {
                try {
                    decoder?.release()
                } finally {
                    extractor.release()
                }
            }
        }
    }

internal fun replayOnsetAt(onsets: List<Float>?, positionMs: Long): Float {
    val index = (positionMs / REPLAY_ONSET_BUCKET_MS).toInt()
    return maxOf(onsets?.getOrNull(index) ?: 0f, (onsets?.getOrNull(index - 1) ?: 0f) * 0.65f)
}
