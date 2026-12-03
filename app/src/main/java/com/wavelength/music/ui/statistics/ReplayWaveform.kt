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

private const val WAVEFORM_BINS = 96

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
                val peaks = FloatArray(WAVEFORM_BINS)
                val info = MediaCodec.BufferInfo()
                var inputEnded = false
                var encoding = AudioFormat.ENCODING_PCM_16BIT
                val durationUs = durationMs * 1000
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
                        if (pcm.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            encoding = pcm.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    if (output < 0) continue
                    try {
                        val audio = codec.getOutputBuffer(output)
                        if (audio != null && info.size > 0 && encoding == AudioFormat.ENCODING_PCM_16BIT) {
                            audio.order(ByteOrder.nativeOrder())
                            val bin = (info.presentationTimeUs * WAVEFORM_BINS / durationUs)
                                .coerceIn(0, (WAVEFORM_BINS - 1).toLong()).toInt()
                            for (offset in info.offset until info.offset + info.size - 1 step 16) {
                                peaks[bin] = maxOf(peaks[bin], abs(audio.getShort(offset).toInt()) / 32768f)
                            }
                        }
                    } finally {
                        codec.releaseOutputBuffer(output, false)
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
                peaks.toList().takeIf { values -> values.any { it > 0f } }
            } finally {
                try {
                    decoder?.release()
                } finally {
                    extractor.release()
                }
            }
        }
    }
