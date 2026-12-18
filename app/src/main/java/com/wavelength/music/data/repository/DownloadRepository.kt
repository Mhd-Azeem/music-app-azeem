package com.wavelength.music.data.repository

import android.content.Context
import com.wavelength.music.data.local.DownloadDao
import com.wavelength.music.data.local.DownloadedTrackEntity
import com.wavelength.music.data.model.DownloadTransfer
import com.wavelength.music.data.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** Downloads a track's audio to app-internal storage so it can play back without a network
 * connection; tracked in Room so Library's Downloads tab survives process death. */
@Singleton
class DownloadRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadDao: DownloadDao
) {
    private val downloadsDir: File = File(context.filesDir, "downloads").apply { mkdirs() }

    fun observeDownloads(): Flow<List<DownloadedTrackEntity>> = downloadDao.observeAll()

    fun isDownloaded(trackId: String): Flow<Boolean> = downloadDao.isDownloaded(trackId)

    private val workScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _transfers = MutableStateFlow<Map<String, DownloadTransfer>>(emptyMap())
    internal val transfers = _transfers.asStateFlow()

    // The operation outlives the screen/menu that requested it, but doesn't restart on process death.
    suspend fun download(track: Track): Result<Unit> {
        while (true) {
            val previous = _transfers.value
            if (previous[track.id]?.failed == false) return Result.success(Unit)
            if (_transfers.compareAndSet(previous, previous + (track.id to DownloadTransfer(track)))) break
        }
        return workScope.async { downloadOnce(track) }.await()
    }

    internal fun dismissFailedDownload(trackId: String) {
        _transfers.update { if (it[trackId]?.failed == true) it - trackId else it }
    }

    private suspend fun downloadOnce(track: Track): Result<Unit> {
        var staged: File? = null
        var installed: File? = null
        var saved = false
        try {
            if (downloadDao.get(track.id)?.let { File(it.filePath).isFile } != true) {
                if (!downloadsDir.isDirectory && !downloadsDir.mkdirs() && !downloadsDir.isDirectory) {
                    throw IOException("Could not create downloads folder")
                }
                val temp = File.createTempFile("track-", ".part", downloadsDir)
                staged = temp
                val connection = URL(track.audioUrl).openConnection().apply {
                    connectTimeout = 15_000
                    readTimeout = 25_000
                    setRequestProperty("Accept-Encoding", "identity")
                }
                val size = try {
                    connection.getInputStream().use { input ->
                        val total = connection.contentLengthLong
                        if (total > 0) publish(track, percent = 0)
                        temp.outputStream().buffered().use { output ->
                            copyDownload(input, output, total) { publish(track, percent = it) }
                        }
                    }
                } finally {
                    (connection as? HttpURLConnection)?.disconnect()
                }
                val destination = File(downloadsDir, temp.nameWithoutExtension + ".audio")
                if (!temp.renameTo(destination)) throw IOException("Could not save download")
                installed = destination
                downloadDao.insert(
                    DownloadedTrackEntity(
                        id = track.id,
                        name = track.name,
                        artist = track.artistName,
                        albumArtUrl = track.albumArtUrl,
                        filePath = destination.absolutePath,
                        sizeBytes = size,
                        source = track.source.name
                    )
                )
                saved = true
            }
            _transfers.update { it - track.id }
            return Result.success(Unit)
        } catch (cancelled: CancellationException) {
            _transfers.update { it - track.id }
            throw cancelled
        } catch (error: Exception) {
            publish(track, failed = true)
            return Result.failure(error)
        } finally {
            staged?.delete()
            if (!saved) installed?.delete()
        }
    }

    private fun publish(track: Track, percent: Int? = null, failed: Boolean = false) {
        _transfers.update { it + (track.id to DownloadTransfer(track, percent, failed)) }
    }

    suspend fun removeDownload(trackId: String) {
        withContext(Dispatchers.IO) {
            downloadDao.get(trackId)?.let { File(it.filePath).delete() }
            downloadDao.deleteById(trackId)
        }
    }

    suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            downloadsDir.listFiles()?.forEach { it.delete() }
            downloadDao.clearAll()
        }
    }
}
