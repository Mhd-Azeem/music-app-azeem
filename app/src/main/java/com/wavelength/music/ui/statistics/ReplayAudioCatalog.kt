package com.wavelength.music.ui.statistics

import android.content.Context
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

internal class ReplayAudioUnavailable : IllegalStateException()

/** This bundled catalog is curated from recordings licensed for clipping and sharing. */
internal object ReplayAudioCatalog {
    private const val MAX_AUDIO_BYTES = 64L * 1024 * 1024
    private val client = OkHttpClient.Builder()
        .callTimeout(45, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build()

    suspend fun prepare(context: Context, trackId: String, downloadedPath: String?, target: File): File =
        withContext(Dispatchers.IO) {
            val catalog = context.assets.open("replay_audio_catalog.json").bufferedReader().use {
                JSONObject(it.readText())
            }
            val entry = catalog.optJSONObject(trackId) ?: throw ReplayAudioUnavailable()
            val url = entry.optString("url").toHttpUrlOrNull()?.takeIf { it.isHttps }
                ?: throw ReplayAudioUnavailable()
            val digest = entry.optString("sha256").lowercase()
            if (!digest.matches(Regex("[0-9a-f]{64}"))) throw ReplayAudioUnavailable()
            var ready = false
            try {
                val downloaded = downloadedPath?.let(Uri::parse)?.path?.let(::File)
                    ?.takeIf { it.isFile && it.length() in 1..MAX_AUDIO_BYTES }
                if (downloaded != null && copyVerified(downloaded.inputStream(), target, digest)) {
                    ready = true
                    return@withContext target
                }
                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    check(response.isSuccessful)
                    val body = checkNotNull(response.body)
                    check(body.contentLength() <= MAX_AUDIO_BYTES)
                    check(copyVerified(body.byteStream(), target, digest))
                }
                coroutineContext.ensureActive()
                ready = true
                target
            } finally {
                if (!ready) target.delete()
            }
        }

    private suspend fun copyVerified(input: java.io.InputStream, output: File, expected: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        var written = 0L
        val context = kotlin.coroutines.coroutineContext
        input.use { source ->
            output.outputStream().use { destination ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    context.ensureActive()
                    val size = source.read(buffer)
                    if (size < 0) break
                    written += size
                    check(written <= MAX_AUDIO_BYTES)
                    digest.update(buffer, 0, size)
                    destination.write(buffer, 0, size)
                }
            }
        }
        return written > 0 && digest.digest().joinToString("") { "%02x".format(it) } == expected
    }
}
