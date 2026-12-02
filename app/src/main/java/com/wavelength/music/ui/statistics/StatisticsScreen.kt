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
    val topArtists = viewModel.topArtists.collectAsStateWithLifecycle().value
    val playsLast7Days by viewModel.playsLast7Days.collectAsStateWithLifecycle()
    val playsLast30Days by viewModel.playsLast30Days.collectAsStateWithLifecycle()
    val topTracks by viewModel.topTracks.collectAsStateWithLifecycle()
    val adminAuthenticated by adminViewModel.isAuthenticated.collectAsStateWithLifecycle()
    val userStats by adminViewModel.userStats.collectAsStateWithLifecycle()
    val adminLoading by adminViewModel.isLoading.collectAsStateWithLifecycle()
    var replayOpen by remember { androidx.compose.runtime.mutableStateOf(false) }
    if (replayOpen) {
        ReplayPanel(stats.totalPlays, formatDuration(listeningTime.allTimeMs), topArtists.map { it.artistName + " · " + it.playCount + " plays" }, topTracks.map { it.name }, topTracks.take(5).map { it.albumArtUrl }, topArtists.map { artist -> topTracks.firstOrNull { it.artistName == artist.artistName }?.albumArtUrl.orEmpty() }, { replayOpen = false })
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

                    if (!minimal && topArtists.isNotEmpty()) {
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
private fun ReplayPanel(plays: Int, duration: String, artists: List<String>, tracks: List<String>, songArt: List<String>, artistArt: List<String>, close: () -> Unit) {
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
                        runCatching { saveReplayPhoto(context, titles[page], rows, palettes[theme].toInt(), resolution, page < 2, if (page == 0) artistArt else songArt, duration, plays) }
                    }
                    busy = false
                    android.widget.Toast.makeText(context, if (result.isSuccess) "Photo saved to Pictures" else "Could not save photo", android.widget.Toast.LENGTH_LONG).show()
                }
            }) { Text(if (busy) "Saving…" else "Save photo") } }
        }
    }
}

private fun saveReplayPhoto(context: android.content.Context, title: String, rows: List<String>, color: Int, width: Int, ranked: Boolean, artwork: List<String>, duration: String, plays: Int) {
    val height = width * 16 / 9
    val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
    try {
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        canvas.save()
        canvas.scale(width / 1080f, height / 1920f)
        canvas.drawColor(0xff091b17.toInt())
        val lime = 0xffb7f34c.toInt()
        fun label(value: String, x: Float, y: Float, size: Float, max: Float, tint: Int = -1) {
            paint.shader = null
            paint.color = tint
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            paint.textSize = size
            val fitted = android.text.TextUtils.ellipsize(value, android.text.TextPaint(paint), max, android.text.TextUtils.TruncateAt.END).toString()
            canvas.drawText(fitted, x, y, paint)
        }
        label("AzMusic", 360f, 120f, 78f, 650f)
        label("Your Music Journey", 360f, 170f, 30f, 650f)
        label(if (ranked) "My Top 5 " + title.removePrefix("Top ").replaceFirstChar { it.uppercase() } else title, 100f, 275f, 65f, 880f)
        if (ranked) {
            rows.take(5).forEachIndexed { i, row ->
                val w = if (i < 2) 450f else 320f
                val h = if (i < 2) 555f else 480f
                val x = if (i < 2) 75f + i * 480f else 35f + (i - 2) * 345f
                val y = if (i < 2) 340f else 925f
                val rect = android.graphics.RectF(x, y, x+w, y+h)
                paint.shader = android.graphics.LinearGradient(x,y,x+w,y+h,intArrayOf(lime,0xff398b77.toInt(),lime),null,android.graphics.Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, 42f, 42f, paint)
                paint.shader = null
                val inner = android.graphics.RectF(x+5,y+5,x+w-45,y+h-5)
                paint.color = 0xff142b25.toInt()
                canvas.drawRoundRect(inner, 36f, 36f, paint)
                val art = artwork.getOrNull(i).orEmpty()
                val image = runCatching {
                    if (art.startsWith("https://")) {
                        val connection = java.net.URL(art).openConnection().apply { connectTimeout = 3000; readTimeout = 3000 }
                        connection.getInputStream().use { android.graphics.BitmapFactory.decodeStream(it) }
                    } else if (art.startsWith("content://")) context.contentResolver.openInputStream(android.net.Uri.parse(art))?.use { android.graphics.BitmapFactory.decodeStream(it) }
                    else null
                }.getOrNull()
                val picture = android.graphics.RectF(x+10,y+10,x+w-50,y+h*.67f)
                if (image != null) {
                    canvas.save()
                    val clip = android.graphics.Path().apply { addRoundRect(picture,30f,30f,android.graphics.Path.Direction.CW) }
                    canvas.clipPath(clip)
                    val scale = maxOf(picture.width()/image.width, picture.height()/image.height)
                    val dw = image.width*scale
                    val dh = image.height*scale
                    canvas.drawBitmap(image,null,android.graphics.RectF(picture.centerX()-dw/2,picture.centerY()-dh/2,picture.centerX()+dw/2,picture.centerY()+dh/2),paint)
                    canvas.restore()
                    image.recycle()
                } else label("♪", x+w*.3f, y+h*.45f, 110f,w*.5f,lime)
                paint.shader = android.graphics.LinearGradient(0f,y+h*.42f,0f,y+h*.78f,0x00142b25,0xff142b25.toInt(),android.graphics.Shader.TileMode.CLAMP)
                canvas.drawRect(x+10,y+h*.42f,x+w-50,y+h*.78f,paint)
                paint.shader = null
                paint.color = 0xff091b17.toInt()
                canvas.drawRoundRect(x+8,y+8,x+115,y+78,18f,18f,paint)
                label("#${i+1}",x+20,y+60,48f,100f,lime)
                canvas.save()
                canvas.rotate(90f,x+w-15,y+30)
                label("AzMusic",x+w-15,y+30,27f,h-50,0xff091b17.toInt())
                canvas.restore()
                val name = row.substringBefore(" · ")
                val words = name.split(" ")
                val split = if(words.size > 1) (words.size+1)/2 else 1
                label(words.take(split).joinToString(" "),x+22,y+h*.76f,36f,w-78)
                label(words.drop(split).joinToString(" "),x+22,y+h*.84f,36f,w-78)
                if(row.contains(" · ")) label(row.substringAfter(" · "),x+22,y+h*.94f,28f,w-78,lime)
            }
        } else rows.forEachIndexed { i, row -> label(row,100f,450f+i*125f,55f,880f) }
        label(duration,100f,1540f,64f,450f,lime)
        label("Listening time",100f,1590f,32f,450f)
        label(plays.toString(),650f,1540f,64f,330f,lime)
        label("Total plays",650f,1590f,32f,330f)
        label("♪ AzMusic",330f,1810f,72f,700f,lime)
        canvas.restore()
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
