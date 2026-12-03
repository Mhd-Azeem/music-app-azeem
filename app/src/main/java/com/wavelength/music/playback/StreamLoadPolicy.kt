package com.wavelength.music.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import java.io.FileNotFoundException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.random.Random

@OptIn(UnstableApi::class)
internal class StreamLoadPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorInfo): Long {
        val error = loadErrorInfo.exception
        val causes = generateSequence<Throwable>(error) { it.cause }.take(8).toList()
        val http = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        if (http != null && (http.responseCode in 400..499 || http.headerFields.keys
                .any { it.equals("Retry-After", ignoreCase = true) })) return C.TIME_UNSET

        val temporary = http?.responseCode in setOf(502, 503, 504) ||
            causes.any { it is SocketTimeoutException || it is SocketException || it is UnknownHostException }
        if (temporary) {
            val retry = loadErrorInfo.errorCount
            return if (retry > 4) C.TIME_UNSET else (500L shl (retry.coerceAtLeast(1) - 1)) + Random.nextLong(250)
        }
        if (causes.any { it is FileNotFoundException }) return C.TIME_UNSET
        return super.getRetryDelayMsFor(loadErrorInfo)
    }
}
