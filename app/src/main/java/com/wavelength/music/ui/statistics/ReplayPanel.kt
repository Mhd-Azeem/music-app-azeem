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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.Crossfade
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    var storyOpen by remember { mutableStateOf(false) }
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

    if (storyOpen && current != null) {
        ReplayCinematic(current, duration, range.label) { storyOpen = false }
    }
    Scaffold(topBar = { TopAppBar(title = { Text("AzMusic Replay") }, navigationIcon = {
        IconButton(onClick = close) { Icon(Icons.Filled.ArrowBack, "Back") }
    }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Button(enabled = current != null && !busy, onClick = { storyOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Play cinematic Replay") }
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
                Spacer(Modifier.height(16.dp))
            }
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

private data class CinematicSlide(val heading: String, val hero: String, val detail: String, val art: String = "")

@Composable
private fun ReplayCinematic(data: ReplayData, duration: Long, period: String, close: () -> Unit) {
    val slides = remember(data, duration, period) {
        buildList {
            add(CinematicSlide("AZ MUSIC REPLAY", period, "Your recorded music journey"))
            add(CinematicSlide("LISTENING TIME", (duration / 60000).toString(), "Recorded minutes"))
            add(CinematicSlide("YOUR MUSIC", data.plays.toString(), "Recorded plays"))
            data.songs.firstOrNull()?.let { add(CinematicSlide("ON REPEAT", it.name, "${it.plays} plays", it.art)) }
            data.artists.firstOrNull()?.let { add(CinematicSlide("TOP ARTIST", it.name, "${it.plays} credited plays")) }
            if (data.songs.isNotEmpty()) add(CinematicSlide("TOP SONGS", "Your favourites", data.songs.mapIndexed { i, s -> "${i+1}. ${s.name}" }.joinToString("\n")))
            if (data.artists.isNotEmpty()) add(CinematicSlide("TOP ARTISTS", "Your sound", data.artists.mapIndexed { i, s -> "${i+1}. ${s.name}" }.joinToString("\n")))
            add(CinematicSlide("THAT'S YOUR REPLAY", "Every beat counts", "Based on available listening history"))
        }
    }
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(index, paused) {
        while (!paused && progress < 1f) { delay(50); progress = (progress + 0.00625f).coerceAtMost(1f) }
        if (!paused && progress >= 1f && index < slides.lastIndex) { progress = 0f; index++ }
    }
    val lime = Color(0xFFB7F34C)
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF101511)).pointerInput(index) {
            detectTapGestures(onPress = { paused = true; try { tryAwaitRelease() } finally { paused = false } },
                onTap = { point ->
                    val next = if (point.x < size.width / 2f) index - 1 else index + 1
                    if (next in slides.indices) { progress = 0f; index = next } else if (next > slides.lastIndex) close()
                })
        }) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        slides.indices.forEach { i ->
                            Box(Modifier.weight(1f).height(4.dp).background(Color.DarkGray)) {
                                Box(Modifier.fillMaxWidth(if (i < index) 1f else if (i == index) progress else 0f).fillMaxHeight().background(lime))
                            }
                        }
                    }
                    TextButton(onClick = close, modifier = Modifier.align(Alignment.End)) { Text("Close", color = lime) }
                }
                Crossfade(targetState = index, label = "Replay story") { i ->
                    val slide = slides[i]
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(slide.heading, color = lime, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        if (slide.art.isNotBlank()) AsyncImage(model = slide.art, contentDescription = null, modifier = Modifier.fillMaxWidth().height(180.dp))
                        Text(slide.hero, color = lime, fontWeight = FontWeight.Black, fontSize = 42.sp, lineHeight = 46.sp)
                        Text(slide.detail, color = Color.White, fontSize = 20.sp, lineHeight = 28.sp)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(enabled = index > 0, onClick = { progress = 0f; index-- }) { Text("Previous", color = lime) }
                    TextButton(onClick = { if (index == slides.lastIndex) close() else { progress = 0f; index++ } }) { Text(if (index == slides.lastIndex) "Finish" else "Next", color = lime) }
                }
            }
        }
    }
}
