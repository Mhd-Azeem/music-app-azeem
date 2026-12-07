package com.wavelength.music.ui.statistics

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

@OptIn(UnstableApi::class)
internal class ReplayAudioFade(private val durationMs: Long) : BaseAudioProcessor() {
    private var frame = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioFormat.NOT_SET

    override fun onFlush() {
        frame = 0L
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val channels = inputAudioFormat.channelCount
        val sampleRate = inputAudioFormat.sampleRate
        val fadeFrames = sampleRate / 5.0
        val totalFrames = sampleRate * durationMs / 1000
        val output = replaceOutputBuffer(inputBuffer.remaining())
        while (inputBuffer.remaining() >= channels * Short.SIZE_BYTES) {
            val gain = (minOf(frame, totalFrames - frame - 1) / fadeFrames).coerceIn(0.0, 1.0)
            repeat(channels) {
                output.putShort((inputBuffer.short * gain).toInt().toShort())
            }
            frame++
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }
}
