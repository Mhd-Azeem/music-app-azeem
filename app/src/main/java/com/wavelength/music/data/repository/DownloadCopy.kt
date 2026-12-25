package com.wavelength.music.data.repository

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Report completed percentages only once per value. Unknown length stays indeterminate. */
internal fun copyDownload(
    input: InputStream,
    output: OutputStream,
    totalBytes: Long,
    onPercent: (Int) -> Unit
): Long {
    val maxBytes = 200L * 1024 * 1024
    if (totalBytes > maxBytes) throw IOException("Download exceeds size limit")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var copied = 0L
    var lastPercent = 0
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        if (copied + read > maxBytes) throw IOException("Download exceeds size limit")
        output.write(buffer, 0, read)
        copied += read
        if (totalBytes > 0L) {
            // Keep room for finalizing the file and recording it in the library.
            val percent = (copied.toDouble() / totalBytes * 100).toInt().coerceIn(0, 99)
            if (percent > lastPercent) {
                lastPercent = percent
                onPercent(percent)
            }
        }
    }
    if (copied == 0L || (totalBytes > 0L && copied != totalBytes)) {
        throw IOException("Incomplete download")
    }
    return copied
}
