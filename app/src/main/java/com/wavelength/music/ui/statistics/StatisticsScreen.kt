package com.wavelength.music.ui.statistics

import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wavelength.music.ui.components.EmptyView
import com.wavelength.music.ui.components.SectionHeader
import com.wavelength.music.ui.components.TrackRow
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.wavelength.music.activation.AdminActivationViewModel

@Composable
fun StatisticsScreen(
    onBack: () -> Unit,
    onOpenAdmin: () -> Unit = {},
    minimal: Boolean = false,
    viewModel: StatisticsViewModel = hiltViewModel(),
    adminViewModel: AdminActivationViewModel = hiltViewModel()
) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val listeningTime by viewModel.listeningTime.collectAsStateWithLifecycle()
    val topArtists = if (minimal) emptyList() else viewModel.topArtists.collectAsStateWithLifecycle().value
    val playsLast7Days by viewModel.playsLast7Days.collectAsStateWithLifecycle()
    val playsLast30Days by viewModel.playsLast30Days.collectAsStateWithLifecycle()
    val topTracks by viewModel.topTracks.collectAsStateWithLifecycle()
    val adminAuthenticated by adminViewModel.isAuthenticated.collectAsStateWithLifecycle()
    val userStats by adminViewModel.userStats.collectAsStateWithLifecycle()
    val adminLoading by adminViewModel.isLoading.collectAsStateWithLifecycle()
    var replayOpen by remember { androidx.compose.runtime.mutableStateOf(false) }
    if (replayOpen) {
        ReplayPanel(stats.totalPlays, formatDuration(listeningTime.allTimeMs), topArtists.map { it.artistName + " · " + it.playCount + " plays" }, topTracks.map { it.title }, { replayOpen = false })
        return
    }
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedTab, adminAuthenticated) {
        if (selectedTab == 1 && adminAuthenticated) adminViewModel.loadUserStats()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Listening Statistics") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = { selectedTab = 0 }, modifier = Modifier.weight(1f)) {
                    Text(if (selectedTab == 0) "✓ My Stats" else "My Stats")
                }
                TextButton(onClick = { selectedTab = 1 }, modifier = Modifier.weight(1f)) {
                    Text(if (selectedTab == 1) "✓ User Stats" else "User Stats")
                }
            }

            if (selectedTab == 1) {
                if (!adminAuthenticated) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text("User Stats requires the Activation Admin session.")
                        Button(onClick = onOpenAdmin) { Text("Open Activation Admin") }
                    }
                } else if (adminLoading && userStats.isEmpty()) {
                    EmptyView(modifier = Modifier.fillMaxSize(), message = "Loading user statistics…")
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item { SectionHeader("Per-user listening") }
                        if (userStats.isEmpty()) {
                            item { Text("No user listening data yet.", modifier = Modifier.padding(16.dp)) }
                        }
                        items(userStats, key = { it.email }) { user ->
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(user.email, style = MaterialTheme.typography.titleMedium)
                                    Text("${user.totalPlays} songs played")
                                    Text("Listening time: ${formatDuration(user.totalListenedMs)}")
                                }
                            }
                        }
                    }
                }
                return@Column
            }

            Button(onClick = { replayOpen = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("AzMusic Replay") }
            if (stats.totalPlays == 0 && listeningTime.allTimeMs == 0L) {
                EmptyView(
                    modifier = Modifier.fillMaxSize(),
                    message = "Play some songs and your stats will show up here"
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard(label = "Plays", value = stats.totalPlays.toString(), modifier = Modifier.weight(1f))
                            StatCard(label = "Tracks", value = stats.uniqueTracks.toString(), modifier = Modifier.weight(1f))
                            if (!minimal) StatCard(label = "Artists", value = stats.uniqueArtists.toString(), modifier = Modifier.weight(1f))
                        }
                    }

                    item {
                        val average = if (stats.uniqueTracks > 0) stats.totalPlays.toDouble() / stats.uniqueTracks else 0.0
                        val topArtist = topArtists.firstOrNull()
                        val topArtistShare = if (topArtist != null && stats.totalPlays > 0) {
                            (topArtist.playCount * 100 / stats.totalPlays)
                        } else 0
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard("Avg plays / track", String.format("%.1f", average), Modifier.weight(1f))
                            if (!minimal) StatCard("Top artist share", "$topArtistShare%", Modifier.weight(1f))
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard("Last 7 days", playsLast7Days.toString(), Modifier.weight(1f))
                            StatCard("Last 30 days", playsLast30Days.toString(), Modifier.weight(1f))
                        }
                    }

                    item { SectionHeader("Listening time") }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard("This week", formatDuration(listeningTime.last7DaysMs), Modifier.weight(1f))
                            StatCard("Last 30 days", formatDuration(listeningTime.last30DaysMs), Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard("Today", formatDuration(listeningTime.todayMs), Modifier.weight(1f))
                            StatCard("All time", formatDuration(listeningTime.allTimeMs), Modifier.weight(1f))
                        }
                    }

                    if (topArtists.isNotEmpty()) {
                        item { SectionHeader("Top artists") }
                        items(topArtists, key = { it.artistName }) { artist ->
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text(artist.artistName, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${artist.playCount} plays", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    if (topTracks.isNotEmpty()) {
                        item { SectionHeader("Most played") }
                        itemsIndexed(topTracks, key = { _, track -> track.id }) { index, track ->
                            TrackRow(track = track, onClick = { viewModel.playTrack(topTracks, index) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


private fun formatDuration(ms: Long): String {
    val totalMinutes = (ms / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
}

@Composable
private fun ReplayPanel(plays: Int, duration: String, artists: List<String>, tracks: List<String>, close: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    var theme by remember { mutableIntStateOf(0) }
    var resolution by remember { mutableIntStateOf(1080) }
    var busy by remember { androidx.compose.runtime.mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val titles = listOf("Top artists", "Top songs", "Listening time", "Your summary")
    val rows = when (page) {
        0 -> artists.take(5)
        1 -> tracks.take(5)
        2 -> listOf(duration, "$plays plays")
        else -> listOf("$plays plays", duration) + tracks.take(1) + artists.take(1)
    }.ifEmpty { listOf("Not enough listening history yet") }
    val palettes = listOf(0xff48277d, 0xff25451a, 0xff25466b, 0xff592b35, 0xff12645d, 0xff343434)
    val names = listOf("Holographic", "Neon", "Glass", "Cinema", "Aurora", "Minimal")
    Scaffold(topBar = { TopAppBar(title = { Text("AzMusic Replay") }, navigationIcon = { IconButton(onClick = close) { Icon(Icons.Filled.ArrowBack, "Back") } }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(palettes[theme]))) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Text("AZMUSIC / REPLAY", color = androidx.compose.ui.graphics.Color.White)
                        Text(titles[page], style = MaterialTheme.typography.headlineLarge, color = androidx.compose.ui.graphics.Color.White)
                        rows.forEachIndexed { i, line -> Text(if (page < 2) "${i + 1}. $line" else line, color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleLarge) }
                        Text("All time • Your listening history", color = androidx.compose.ui.graphics.Color.White)
                    }
                }
            }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { page = (page + 3) % 4 }) { Text("Previous") }
                Button(onClick = { page = (page + 1) % 4 }) { Text("Next") }
            } }
            item { TextButton(onClick = { theme = (theme + 1) % names.size }) { Text("Design: ${names[theme]}") } }
            item { TextButton(onClick = { resolution = when(resolution) { 720 -> 1080; 1080 -> 1440; 1440 -> 2160; else -> 720 } }) { Text("Photo: ${resolution} × ${resolution * 16 / 9}") } }
            item { Button(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { saveReplayPhoto(context, titles[page], rows, palettes[theme].toInt(), resolution, page < 2) }
                    }
                    busy = false
                    android.widget.Toast.makeText(context, if (result.isSuccess) "Photo saved to Pictures" else "Could not save photo", android.widget.Toast.LENGTH_LONG).show()
                }
            }) { Text(if (busy) "Saving…" else "Save photo") } }
        }
    }
}

private fun saveReplayPhoto(context: android.content.Context, title: String, rows: List<String>, color: Int, width: Int, ranked: Boolean) {
    val height = width * 16 / 9
    val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
    try {
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), color, 0xff101018.toInt(), android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        paint.color = android.graphics.Color.WHITE
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        paint.textSize = width * .045f
        canvas.drawText("AZMUSIC / REPLAY", width * .08f, height * .12f, paint)
        paint.textSize = width * .085f
        canvas.drawText(title, width * .08f, height * .24f, paint)
        rows.forEachIndexed { index, row ->
            paint.textSize = width * .055f
            val line = if (ranked) "${index + 1}. $row" else row
            val fitted = android.text.TextUtils.ellipsize(line, android.text.TextPaint(paint), width * .84f, android.text.TextUtils.TruncateAt.END).toString()
            canvas.drawText(fitted, width * .08f, height * (.37f + index * .09f), paint)
        }
        paint.textSize = width * .035f
        canvas.drawText("All time • Your listening history", width * .08f, height * .92f, paint)
        val resolver = context.contentResolver
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "AzMusic-Replay-${System.currentTimeMillis()}.png")
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AzMusic")
                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Unable to create image")
        try {
            resolver.openOutputStream(uri)?.use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) } ?: error("Unable to open image")
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                values.clear()
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
        } catch (e: Exception) { resolver.delete(uri, null, null); throw e }
    } finally { bitmap.recycle() }
}
