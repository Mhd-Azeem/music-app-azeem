package com.wavelength.music.ui.statistics

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.wavelength.music.data.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import java.io.File

private data class PosterInput(val data: ReplayData, val type: ReplayType, val range: ReplayRange, val duration: Long)
private data class PosterPictures(val data: ReplayData, val type: ReplayType, val songs: List<PosterCard>, val artists: List<PosterCard>)
internal data class PosterCard(val card: ReplayCard, val bitmap: Bitmap?)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun ReplayPanel(viewModel: StatisticsViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var range by remember { mutableStateOf(ReplayRange.MONTH) }
    var type by remember { mutableStateOf(ReplayType.SONGS) }
    var rangeMenu by remember { mutableStateOf(false) }
    var day by remember { mutableLongStateOf(ReplayRange.TODAY.since()) }
    val time by viewModel.listeningTime.collectAsStateWithLifecycle()
    var data by remember(range, day) { mutableStateOf<ReplayData?>(null) }
    var busy by remember { mutableStateOf(false) }
    val portraitCache = remember { mutableMapOf<String, String>() }
    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refreshReplayTime()
            day = ReplayRange.TODAY.since()
            delay(30_000L)
        }
    }
    LaunchedEffect(range, day) { viewModel.replay(range).collectLatest { data = it } }
    val duration = when (range) {
        ReplayRange.TODAY -> time.todayMs
        ReplayRange.WEEK -> time.last7DaysMs
        ReplayRange.MONTH -> time.last30DaysMs
        ReplayRange.YEAR -> time.thisYearMs
        ReplayRange.ALL -> time.allTimeMs
    }
    val current = data
    var pictures by remember(current, type) { mutableStateOf<PosterPictures?>(null) }
    LaunchedEffect(current, type) {
        val snapshot = current ?: return@LaunchedEffect
        val result = withContext(Dispatchers.IO) {
            coroutineScope {
                val songs = if (type != ReplayType.ARTISTS) snapshot.songs.map { card ->
                    async {
                        val metadata = if (card.secondary.isBlank() || card.art.isBlank())
                            withTimeoutOrNull(4500) { viewModel.replayTrackMetadata(card.trackId) } else null
                        val enriched = card.copy(secondary = card.secondary.ifBlank { metadata?.albumName.orEmpty() },
                            art = card.art.ifBlank { metadata?.albumArtUrl.orEmpty() })
                        PosterCard(enriched, loadPosterImage(context, enriched.art))
                    }
                } else emptyList()
                val artists = if (type != ReplayType.SONGS) snapshot.artists.map { card ->
                    async {
                        val key = card.artistId.ifBlank { replayNameKey(card.name) }
                        val cached = synchronized(portraitCache) { portraitCache[key] }
                        val prefs = context.getSharedPreferences("replay_portraits", Context.MODE_PRIVATE)
                        val url = cached ?: prefs.getString(key, null) ?: withTimeoutOrNull(4500) {
                            viewModel.replayPortrait(card.name, card.artistId)
                        }.orEmpty()
                        val bitmap = loadPosterImage(context, url)
                        if (bitmap != null && url.startsWith("https://")) {
                            synchronized(portraitCache) { portraitCache[key] = url }
                            prefs.edit().putString(key, url).apply()
                        }
                        PosterCard(card, bitmap)
                    }
                } else emptyList()
                PosterPictures(snapshot, type, songs.awaitAll(), artists.awaitAll())
            }
        }
        pictures = result
    }
    val input = current?.let { PosterInput(it, type, range, duration) }
    val source = pictures?.takeIf { it.data == current && it.type == type }
    var preview by remember(input, source) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(input, source) {
        if (input != null && source != null) {
            preview = withContext(Dispatchers.Default) {
                renderReplayPoster(input.type, source.songs, source.artists, input.duration, input.data.plays)
            }
        }
    }

    fun save(bitmap: Bitmap) {
        scope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) { savePoster(context, bitmap) }
                Toast.makeText(context, "Photo saved to Pictures", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Toast.makeText(context, "Could not save photo", Toast.LENGTH_LONG).show()
            } finally { busy = false }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) preview?.let { save(it) }
        else Toast.makeText(context, "Storage permission is needed to save a photo", Toast.LENGTH_LONG).show()
    }

    val rankedTrack = when (type) {
        ReplayType.ARTISTS -> current?.artists?.firstOrNull()
        ReplayType.SONGS, ReplayType.BOTH -> current?.songs?.firstOrNull()
    }
    val trackId = rankedTrack?.trackId.orEmpty()
    val trackName = if (type == ReplayType.ARTISTS) rankedTrack?.soundtrackName else rankedTrack?.name
    var addMusic by remember { mutableStateOf(false) }
    var audioAttempt by remember(trackId) { mutableIntStateOf(0) }
    var audio by remember(trackId, addMusic, audioAttempt) { mutableStateOf<Uri?>(null) }
    var track by remember(trackId) { mutableStateOf<Track?>(null) }
    var audioDuration by remember(trackId, addMusic, audioAttempt) { mutableLongStateOf(0L) }
    var clipStart by remember(trackId, addMusic, audioAttempt) { mutableLongStateOf(0L) }
    var waveform by remember(trackId, addMusic, audioAttempt) { mutableStateOf<List<Float>?>(null) }
    var savedVideo by remember { mutableStateOf<Uri?>(null) }
    var videoJob by remember { mutableStateOf<Job?>(null) }
    var videoProgress by remember { mutableIntStateOf(0) }
    var savingVideo by remember { mutableStateOf(false) }
    var audioProblem by remember(trackId, addMusic, audioAttempt) { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(addMusic, trackId, audioAttempt) {
        if (!addMusic || trackId.isBlank()) return@LaunchedEffect
        val target = File(context.cacheDir, "replay-source-${java.util.UUID.randomUUID()}.audio")
        try {
            val downloaded = viewModel.replayDownloadedTrack(trackId)
            track = withTimeoutOrNull(4500) { viewModel.replayTrackMetadata(trackId) } ?: downloaded
            val file = ReplayAudioCatalog.prepare(context, trackId, downloaded?.audioUrl, target)
            val uri = Uri.fromFile(file)
            val durationMs = replayAudioDuration(context, uri)
            audio = uri
            audioDuration = durationMs
            clipStart = (durationMs - REPLAY_CLIP_MS) / 2
            waveform = try {
                readReplayWaveform(file, durationMs)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                null
            }
            awaitCancellation()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: ReplayAudioUnavailable) {
            audioProblem = failure.message
        } catch (_: Exception) {
            audioProblem = "Could not prepare the soundtrack. Check your connection and try again."
        } finally {
            // Do not remove the source until an export using it has been stopped.
            val export = videoJob
            withContext(NonCancellable + Dispatchers.IO) {
                export?.cancelAndJoin()
                target.delete()
            }
        }
    }

    fun exportVideo(bitmap: Bitmap, soundtrack: Uri?, start: Long) {
        if (busy) return
        busy = true
        error = null
        savingVideo = false
        savedVideo = null
        videoProgress = 0
        videoJob = scope.launch {
            try {
                savedVideo = saveReplayVideo(context, bitmap, soundtrack, start,
                    onProgress = { videoProgress = it }, onSaving = { savingVideo = true })
            } catch (_: TimeoutCancellationException) {
                error = "Video export timed out. Try again."
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: ReplayAudioUnavailable) {
                error = failure.message
            } catch (failure: Exception) {
                android.util.Log.e("ReplayExport", "Video export failed", failure)
                error = when (failure) {
                    is androidx.media3.transformer.ExportException -> "Video encoder failed (${failure.errorCode}): ${failure.cause?.javaClass?.simpleName ?: "media processing error"}."
                    is java.io.IOException -> "Video file could not be read or written. Check storage and retry."
                    is IllegalStateException -> failure.message?.takeIf { it.startsWith("Encoder returned") || it.startsWith("Unexpected encoded") || it.startsWith("MediaStore") || it.startsWith("Could not encode") || it.startsWith("Unable to") } ?: "Video processing failed (invalid encoder state)."
                    else -> "Video export failed (${failure.javaClass.simpleName}). Retry export."
                }
            } finally {
                videoJob = null
                busy = false
            }
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("AzMusic Replay") }, navigationIcon = {
        IconButton(onClick = close) { Icon(Icons.Filled.ArrowBack, "Back") }
    }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Listening period", style = MaterialTheme.typography.titleSmall)
                Box {
                    OutlinedButton(enabled = !busy, onClick = { rangeMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(range.label + "  ▾")
                    }
                    DropdownMenu(expanded = rangeMenu, onDismissRequest = { rangeMenu = false }) {
                        ReplayRange.entries.forEach { option ->
                            DropdownMenuItem(text = { Text(option.label) }, onClick = { range = option; rangeMenu = false })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReplayType.entries.forEach { option ->
                        FilterChip(enabled = !busy, selected = type == option, onClick = { type = option },
                            label = { Text(option.label) }, modifier = Modifier.weight(1f))
                    }
                }
                Text("Statistics reflect recorded history. Older versions kept only 5,000 plays and about 60 days of daily listening time; deleted records cannot be restored.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                val bitmap = preview
                if (bitmap == null) {
                    Box(Modifier.fillMaxWidth().aspectRatio(9f/16f), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    Image(bitmap.asImageBitmap(), contentDescription = "AzMusic export preview",
                        modifier = Modifier.fillMaxWidth().aspectRatio(9f/16f))
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = preview != null && !busy, modifier = Modifier.weight(1f), onClick = {
                        val bitmap = preview ?: return@Button
                        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
                            permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        else save(bitmap)
                    }) { Text("Save photo") }
                    OutlinedButton(enabled = preview != null && !busy, modifier = Modifier.weight(1f), onClick = {
                        val bitmap = preview ?: return@OutlinedButton
                        scope.launch {
                            busy = true
                            try {
                                val uri = withContext(Dispatchers.IO) { sharePosterUri(context, bitmap) }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    this.type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    clipData = ClipData.newUri(context.contentResolver, "AzMusic Replay", uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share AzMusic Replay"))
                            } catch (e: Exception) {
                                if (e is CancellationException) throw e
                                Toast.makeText(context, "Could not share photo", Toast.LENGTH_LONG).show()
                            } finally { busy = false }
                        }
                    }) { Text("Share") }
                }
                if (Build.VERSION.SDK_INT >= 29) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("Add Music", Modifier.weight(1f))
                        Switch(checked = addMusic, onCheckedChange = { addMusic = it }, enabled = !busy)
                    }
                    if (addMusic) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            val artwork = track?.albumArtUrl ?: rankedTrack?.art
                            if (!artwork.isNullOrBlank()) {
                                AsyncImage(artwork, contentDescription = null, modifier = Modifier.size(56.dp))
                            }
                            Column {
                                Text(track?.name ?: trackName.orEmpty(), style = MaterialTheme.typography.titleMedium)
                                track?.artistName?.let { Text(it) }
                            }
                        }
                        val selectedAudio = audio
                        when {
                            trackId.isBlank() -> Text("Play some songs to select a Replay soundtrack.")
                            audioProblem != null -> {
                                Text(audioProblem.orEmpty(), color = MaterialTheme.colorScheme.error)
                                TextButton(enabled = !busy, onClick = { audioAttempt++ }) { Text("Retry audio") }
                                TextButton(enabled = !busy, onClick = { addMusic = false; error = null }) { Text("Continue without music") }
                            }
                            selectedAudio == null || audioDuration < REPLAY_CLIP_MS -> Text("Preparing audio…")
                            else -> {
                                Text("Clip: ${clipStart / 1000.0}s–${(clipStart + REPLAY_CLIP_MS) / 1000.0}s")
                                waveform?.let { peaks ->
                                    ReplayWaveform(peaks, clipStart, audioDuration)
                                }
                                if (audioDuration > REPLAY_CLIP_MS) {
                                    Slider(value = clipStart.toFloat(), onValueChange = { clipStart = it.toLong() },
                                        valueRange = 0f..(audioDuration - REPLAY_CLIP_MS).toFloat(), enabled = !busy)
                                }
                                ReplayAudioPreview(selectedAudio, clipStart, enabled = !busy)
                            }
                        }
                    }
                    Button(enabled = !busy && preview != null &&
                        (!addMusic || (audio != null && audioDuration >= REPLAY_CLIP_MS)), onClick = {
                        val bitmap = preview ?: return@Button
                        exportVideo(bitmap, if (addMusic) audio ?: return@Button else null, clipStart)
                    }) { Text(if (addMusic) "Export Video" else "Export Video Without Music") }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (videoJob != null) {
                        LinearProgressIndicator(progress = { videoProgress / 100f }, modifier = Modifier.fillMaxWidth())
                        Text(if (savingVideo) "Saving video…" else "Rendering video… $videoProgress%")
                        TextButton(onClick = { videoJob?.cancel() }) { Text("Cancel export") }
                    }
                    savedVideo?.let { uri ->
                        Text("Export completed")
                        Row {
                            TextButton(onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    this.type = "video/mp4"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    clipData = ClipData.newUri(context.contentResolver, "AzMusic Replay", uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share AzMusic Replay"))
                            }) { Text("Share video") }
                            TextButton(onClick = {
                                val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                try {
                                    context.startActivity(intent)
                                } catch (_: android.content.ActivityNotFoundException) {
                                    Toast.makeText(context, "No video player is available.", Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("Open video") }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ReplayWaveform(peaks: List<Float>, start: Long, duration: Long) {
    val selected = MaterialTheme.colorScheme.primary
    val other = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.fillMaxWidth().height(44.dp)) {
        val step = size.width / peaks.size
        peaks.forEachIndexed { index, peak ->
            val position = (index + 0.5f) * duration / peaks.size
            val color = if (position >= start && position < start + REPLAY_CLIP_MS) selected else other
            val x = (index + 0.5f) * step
            val halfHeight = size.height * peak.coerceIn(0.04f, 1f) / 2f
            drawLine(color, Offset(x, center.y - halfHeight), Offset(x, center.y + halfHeight), step * 0.65f)
        }
    }
}

private suspend fun loadPosterImage(context: Context, url: String): Bitmap? {
    if (url.isBlank()) return null
    return withTimeoutOrNull(4500) {
        try {
            val result = context.imageLoader.execute(ImageRequest.Builder(context).data(url)
                .size(640).allowHardware(false).build())
            (result as? SuccessResult)?.drawable?.toBitmap()
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
    }
}

private fun savePoster(context: Context, bitmap: Bitmap): Uri {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "AzMusic-Replay-" + System.currentTimeMillis() + ".png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AzMusic")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Unable to create image")
    try {
        resolver.openOutputStream(uri)?.use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            ?: error("Unable to open image")
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    } catch (e: Exception) { resolver.delete(uri, null, null); throw e }
}

private fun sharePosterUri(context: Context, bitmap: Bitmap): Uri {
    val directory = File(context.cacheDir, "replay_share").apply { mkdirs() }
    directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() }
    val file = File(directory, "AzMusic-Replay-" + System.currentTimeMillis() + ".png")
    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    return FileProvider.getUriForFile(context, context.packageName + ".replayfiles", file)
}
