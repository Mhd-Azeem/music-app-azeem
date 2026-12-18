package com.wavelength.music.data.repository

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadCopyTest {
    @Test fun knownSizeReportsIncreasingPercentAndCopiesExactly() {
        val audio = ByteArray(40_000) { (it % 251).toByte() }
        val output = ByteArrayOutputStream()
        val reported = mutableListOf<Int>()

        val copied = copyDownload(ByteArrayInputStream(audio), output, audio.size.toLong(), reported::add)

        assertEquals(audio.size.toLong(), copied)
        assertArrayEquals(audio, output.toByteArray())
        assertTrue(reported.size > 1)
        assertTrue(reported.zipWithNext().all { (left, right) -> left < right })
        assertEquals(99, reported.last())
    }

    @Test fun unknownSizeDoesNotInventAPercentage() {
        val audio = byteArrayOf(1, 2, 3)
        val output = ByteArrayOutputStream()
        val reported = mutableListOf<Int>()

        assertEquals(3L, copyDownload(ByteArrayInputStream(audio), output, -1, reported::add))
        assertArrayEquals(audio, output.toByteArray())
        assertTrue(reported.isEmpty())
    }

    @Test(expected = IOException::class)
    fun truncatedResponseFails() {
        copyDownload(ByteArrayInputStream(byteArrayOf(1, 2)), ByteArrayOutputStream(), 3) {}
    }

    @Test(expected = IOException::class)
    fun emptyResponseFailsEvenWithoutLength() {
        copyDownload(ByteArrayInputStream(byteArrayOf()), ByteArrayOutputStream(), -1) {}
    }

    @Test(expected = IOException::class)
    fun writeFailurePropagatesForRetry() {
        val brokenDisk = object : OutputStream() {
            override fun write(b: Int) { throw IOException("No space left") }
        }
        copyDownload(ByteArrayInputStream(byteArrayOf(1)), brokenDisk, 1) {}
    }
}
