package com.wavelength.music.ui.statistics

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

internal class ReplayAudioUnavailable(message: String) : IllegalStateException(message)

/** This bundled catalog is curated from recordings licensed for clipping and sharing. */
internal object ReplayAudioCatalog {
    private const val MAX_AUDIO_BYTES = 64L * 1024 * 1024
    private val client = OkHttpClient.Builder()
        .callTimeout(45, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build()

    suspend fun prepare(context: Context, trackId: String, downloadedPath: String?, target: File, online: Boolean = true): File =
        withContext(Dispatchers.IO) {
            val catalog = try {
                context.assets.open("replay_audio_catalog.json").bufferedReader().use {
                    JSONObject(it.readText())
                }
            } catch (_: IOException) {
                throw ReplayAudioUnavailable("AzMusic could not read its Replay audio catalog.")
            } catch (_: org.json.JSONException) {
                throw ReplayAudioUnavailable("The Replay audio catalog is invalid.")
            }
            val entry = catalog.optJSONObject(trackId) ?: throw ReplayAudioUnavailable(
                "This song can play in AzMusic, but its source has no approved Replay export entry."
            )
            val digest = entry.optString("sha256").lowercase()
            if (!digest.matches(Regex("[0-9a-f]{64}"))) {
                throw ReplayAudioUnavailable("The approved recording is missing a valid checksum.")
            }
            val source = entry.optString("url")
            val url = source.toHttpUrlOrNull()?.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() }
            var ready = false
            try {
                val downloaded = downloadedPath?.let(Uri::parse)?.path?.let(::File)
                    ?.takeIf { it.isFile && it.length() in 1..MAX_AUDIO_BYTES }
                val downloadMatches = if (downloaded == null) false else {
                    try {
                        copyVerified(downloaded.inputStream(), target, digest)
                    } catch (_: IOException) {
                        false
                    }
                }
                coroutineContext.ensureActive()
                if (downloadMatches) {
                    ready = true
                    return@withContext target
                }
                if (url == null || !online) {
                    throw ReplayAudioUnavailable(when {
                        !online -> "The approved recording is not available offline."
                        source.isNotBlank() -> "The approved online source is not a valid HTTPS address."
                        downloaded != null -> "The in-app download could not be matched to the approved recording."
                        else -> "The approved copy is missing from your in-app downloads."
                    })
                }
                try {
                    client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw ReplayAudioUnavailable("The approved audio server returned HTTP ${response.code}.")
                        }
                        val body = response.body
                            ?: throw ReplayAudioUnavailable("The approved audio server returned an empty response.")
                        if (body.contentLength() > MAX_AUDIO_BYTES) {
                            throw ReplayAudioUnavailable("The approved audio file exceeds the 64 MB preparation limit.")
                        }
                        if (!copyVerified(body.byteStream(), target, digest)) {
                            throw ReplayAudioUnavailable("The downloaded audio differs from the approved recording.")
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    throw ReplayAudioUnavailable("The approved audio server timed out. Retry audio to try again.")
                } catch (_: IOException) {
                    throw ReplayAudioUnavailable("Could not read or save the approved audio. Check your connection and storage.")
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
                    if (written > MAX_AUDIO_BYTES) {
                        throw ReplayAudioUnavailable("The audio file exceeds the 64 MB preparation limit.")
                    }
                    digest.update(buffer, 0, size)
                    destination.write(buffer, 0, size)
                }
            }
        }
        return written > 0 && digest.digest().joinToString("") { "%02x".format(it) } == expected
    }
}

internal data class ReplayApprovedAudio(val file: File, val duration: Long, val title: String, val wave: List<Float>?)

internal suspend fun prepareReplayAudio(
    context: Context,
    viewModel: StatisticsViewModel,
    snapshot: com.wavelength.music.data.model.ReplaySnapshot,
    online: Boolean
): ReplayApprovedAudio {
    val ranked = listOfNotNull(snapshot.rankings.songs.firstOrNull()?.let { it.trackId to it.name },
        snapshot.rankings.artists.firstOrNull()?.let { it.trackId to it.soundtrackName })
        .filter { it.first.isNotBlank() }.distinctBy { it.first }
    for ((id, title) in ranked) {
        val file = withContext(Dispatchers.IO) { File.createTempFile("replay-approved-", ".audio", context.cacheDir) }
        var ready = false
        try {
            val download = viewModel.replayDownloadedTrack(id)
            ReplayAudioCatalog.prepare(context, id, download?.audioUrl, file, online)
            val duration = replayAudioDuration(context, Uri.fromFile(file))
            val wave = if (duration > 120_000) null else try {
                readReplayWaveform(file, duration)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ready = true
            return ReplayApprovedAudio(file, duration, title, wave)
        } catch (_: ReplayAudioUnavailable) {
            // Try the top artist's highest-ranked recording only if its own catalog entry passes.
        } finally {
            if (!ready) file.delete()
        }
    }
    throw ReplayAudioUnavailable("No ranked track has a usable approved soundtrack. Export a silent video instead.")
}
