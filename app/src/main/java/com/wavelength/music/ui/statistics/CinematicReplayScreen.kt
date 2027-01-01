package com.wavelength.music.ui.statistics

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.wavelength.music.R
import com.wavelength.music.data.model.ReplayPeriod
import com.wavelength.music.data.model.ReplaySnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val ReplayLime = Color(0xFFB7F34C)
private val ReplayInk = Color(0xFF101511)
private const val StoryMs = 8_000

internal data class ReplayExperience(
    val period: ReplayPeriod,
    val music: ReplaySnapshot?,
    val stories: List<ReplayStory>
)

@Composable
internal fun CinematicReplayScreen(viewModel: StatisticsViewModel, openPlaylist: (Long) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("cinematic_replay", Context.MODE_PRIVATE) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    var todayText by remember { mutableStateOf(LocalDate.now().toString()) }
    var zoneId by remember { mutableStateOf(ZoneId.systemDefault().id) }
    LaunchedEffect(lifecycleState) {
        if (lifecycleState.isAtLeast(Lifecycle.State.STARTED)) while (true) {
            zoneId = ZoneId.systemDefault().id
            todayText = LocalDate.now(ZoneId.of(zoneId)).toString()
            delay(30_000)
        }
    }
    val zone = remember(zoneId) { ZoneId.of(zoneId) }
    val today = remember(todayText) { LocalDate.parse(todayText) }
    var mode by rememberSaveable { mutableStateOf("Year") }
    var selection by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var radio by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var birthdayText by rememberSaveable { mutableStateOf(prefs.getString("birthday", "").orEmpty()) }
    val birthday = remember(birthdayText) { runCatching { MonthDay.parse(birthdayText) }.getOrNull() }
    var auto by rememberSaveable { mutableStateOf(prefs.getBoolean("auto", true)) }
    var reduced by rememberSaveable { mutableStateOf(prefs.getBoolean("reduced", false)) }
    var sound by rememberSaveable { mutableStateOf(prefs.getBoolean("sound", false)) }
    var enrich by rememberSaveable { mutableStateOf(prefs.getBoolean("enrich", false)) }
    val systemAnimationsEnabled = if (Build.VERSION.SDK_INT >= 26) {
        android.animation.ValueAnimator.areAnimatorsEnabled()
    } else {
        android.provider.Settings.Global.getFloat(context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
    val reducedMotion = reduced || !systemAnimationsEnabled
    val selected = remember(selection) { YearMonth.parse(selection) }
    val period = remember(mode, selected, today, zone, birthday) {
        when (mode) {
            "Month" -> ReplayPeriod.month(selected, zone)
            "Rolling" -> ReplayPeriod.rolling(30, today, zone)
            "All" -> ReplayPeriod.lifetime(zone)
            "Birthday" -> birthday?.let { ReplayPeriod.birthday(it, today, zone) }
                ?: ReplayPeriod.year(today.year, today, zone)
            else -> ReplayPeriod.year(selected.year, today, zone)
        }
    }
    val earliest by viewModel.earliestReplay.collectAsStateWithLifecycle(initialValue = null)
    val historyStart = earliest?.let { YearMonth.from(Instant.ofEpochMilli(it).atZone(zone)) } ?: YearMonth.from(today)
    val currentMonth = YearMonth.from(today)
    var retry by remember { mutableIntStateOf(0) }
    var error by remember(period, radio, retry) { mutableStateOf(false) }
    val musicFlow = remember(period, retry) { viewModel.cinematicMusic(period).catch { error = true } }
    val radioFlow = remember(period, retry) { viewModel.cinematicRadio(period).catch { error = true } }
    val snapshot = if (!radio) key(period, retry) {
        val music by musicFlow.collectAsStateWithLifecycle(initialValue = null)
        music
    } else null
    val radioRows = if (radio) key(period, retry) {
        val stations by radioFlow.collectAsStateWithLifecycle(initialValue = null)
        stations
    } else null
    val active = viewModel.replayExperience

    BackHandler {
        when {
            active != null -> viewModel.replayExperience = null
            settings -> settings = false
            else -> close()
        }
    }
    if (active != null) {
        Dialog(onDismissRequest = { viewModel.replayExperience = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            ReplayStoryScreen(active, viewModel, auto, reducedMotion, sound, openPlaylist) {
                viewModel.replayExperience = null
            }
        }
        return
    }

    if (settings) {
        var entry by rememberSaveable { mutableStateOf(birthdayText.removePrefix("--")) }
        val parsed = remember(entry) { runCatching { MonthDay.parse("--" + entry.trim()) }.getOrNull() }
        AlertDialog(
            onDismissRequest = { settings = false },
            title = { Text("Replay settings") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ReplayToggle("Advance stories automatically", auto) { auto = it; prefs.edit().putBoolean("auto", it).apply() }
                    ReplayToggle("Reduce motion", reduced) { reduced = it; prefs.edit().putBoolean("reduced", it).apply() }
                    ReplayToggle("Play approved background music", sound) { sound = it; prefs.edit().putBoolean("sound", it).apply() }
                    ReplayToggle("Fetch verified artist portraits", enrich) { enrich = it; prefs.edit().putBoolean("enrich", it).apply() }
                    Spacer(Modifier.height(12.dp))
                    Text("Birthday Replay is optional and saved on this device. The recap covers the 12 months before your latest birthday. February 29 uses February 28 in other years.")
                    OutlinedTextField(entry, { entry = it.take(5) }, label = { Text("Birthday month and day (MM-DD)") }, singleLine = true)
                    TextButton(enabled = parsed != null, onClick = {
                        birthdayText = parsed.toString()
                        prefs.edit().putString("birthday", birthdayText).apply()
                    }) { Text("Enable Birthday Replay") }
                    TextButton(enabled = birthday != null, onClick = {
                        birthdayText = ""; entry = ""
                        if (mode == "Birthday") mode = "Year"
                        prefs.edit().remove("birthday").apply()
                    }) { Text("Disable and delete birthday") }
                }
            },
            confirmButton = { TextButton(onClick = { settings = false }) { Text("Done") } }
        )
    }

    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    Scaffold(topBar = {
        TopAppBar(title = { Text("AZ Music Replay 3.0") },
            navigationIcon = { TextButton(onClick = close) { Text("Back") } },
            actions = { TextButton(onClick = { settings = true }) { Text("Settings") } })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Cinematic Experience", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(!radio, { radio = false }, { Text("Music") })
                FilterChip(radio, { radio = true }, { Text("AzRadioFM") })
            }
            var menu by remember { mutableStateOf(false) }
            val periods = linkedMapOf("Year" to "Calendar year", "Month" to "Calendar month", "Rolling" to "Last 30 days",
                "All" to "All retained history")
            if (birthday != null) periods["Birthday"] = "Birthday Replay"
            Box {
                OutlinedButton(onClick = { menu = true }) { Text(periods[mode].orEmpty()) }
                DropdownMenu(menu, { menu = false }) {
                    periods.forEach { (option, label) ->
                        DropdownMenuItem({ Text(label) }, onClick = { mode = option; menu = false })
                    }
                }
            }
            if (mode == "Year" || mode == "Month") {
                val monthMode = mode == "Month"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(enabled = if (monthMode) selected > historyStart else selected.year > historyStart.year, onClick = {
                        selection = (if (monthMode) selected.minusMonths(1) else selected.minusYears(1)).toString()
                    }) { Text("Previous") }
                    TextButton(enabled = if (monthMode) selected < currentMonth else selected.year < currentMonth.year, onClick = {
                        selection = (if (monthMode) selected.plusMonths(1) else selected.plusYears(1)).coerceAtMost(currentMonth).toString()
                    }) { Text("Next") }
                }
            }
            Text(period.label, style = MaterialTheme.typography.headlineSmall)
            val loaded = if (radio) radioRows != null else snapshot != null
            val hasHistory = if (radio) !radioRows.isNullOrEmpty() else
                snapshot?.let { it.rankings.plays > 0 || it.durationMs != null } == true
            when {
                error -> {
                    Text("Replay could not read the recorded history.")
                    OutlinedButton(onClick = { retry++ }) { Text("Retry") }
                }
                !loaded -> CircularProgressIndicator()
                !hasHistory -> Text("This period has no available listening records.")
                radio -> Text("${replayDuration(radioRows?.sumOf { it.durationMs })} recorded radio time")
                else -> Text("${snapshot?.rankings?.plays} recorded plays · ${replayDuration(snapshot?.durationMs)} recorded duration")
            }
            if (hasHistory && !error) Button(enabled = !opening, onClick = {
                val selectedMusic = snapshot
                val selectedRadio = radio
                val selectedRows = radioRows.orEmpty()
                scope.launch {
                    opening = true
                    try {
                        val stories = if (selectedRadio) radioStories(period, selectedRows) else {
                            val frozen = selectedMusic ?: return@launch
                            replayStories(frozen, viewModel.replayPortraits(frozen, enrich && context.hasNetwork()))
                        }
                        viewModel.replayExperience = ReplayExperience(period, selectedMusic.takeUnless { selectedRadio }, stories)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error = true
                    } finally { opening = false }
                }
            }) { Text(if (opening) "Preparing Replay…" else "Start Replay") }
            Text(if (radio) "Radio coverage begins with this upgrade. Radio and music totals are shown separately."
                else "Replay uses retained records. Earlier versions capped play history at 5,000 records and kept about 60 days of per-day listening time. Missing records may affect older periods.")
        }
    }
}

@Composable
private fun ReplayToggle(label: String, checked: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 8.dp))
        com.wavelength.music.ui.components.MusicSwitch(checked, set, label)
    }
}

private fun Context.hasNetwork(): Boolean =
    getSystemService(ConnectivityManager::class.java)?.activeNetwork != null

private fun Context.shareReplay(uri: Uri, mime: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(contentResolver, "AZ Music Replay", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(intent, "Share AZ Music Replay"))
}

@Composable
private fun ReplayStoryScreen(
    experience: ReplayExperience, viewModel: StatisticsViewModel, auto: Boolean, reduced: Boolean,
    sound: Boolean, openPlaylist: (Long) -> Unit, close: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val stories = experience.stories
    var position by rememberSaveable { mutableIntStateOf(0) }
    var elapsed by rememberSaveable { mutableIntStateOf(0) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var menu by rememberSaveable { mutableStateOf(false) }
    var task by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var status by rememberSaveable { mutableStateOf("") }
    var video by remember { mutableStateOf<Uri?>(null) }
    var audio by remember { mutableStateOf<ReplayApprovedAudio?>(null) }
    var trimMs by rememberSaveable { mutableFloatStateOf(0f) }
    var volumePulse by remember { mutableFloatStateOf(0f) }
    var audioChecked by remember { mutableStateOf(false) }
    var autoPreview by remember { mutableStateOf(false) }
    val story = stories[position.coerceIn(stories.indices)]
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val running = auto && resumed && !paused && !held && !menu && task == null && position < stories.lastIndex
    fun navigate(next: Int) {
        if (next !in stories.indices || next == position) return
        position = next
        elapsed = 0
    }

    LaunchedEffect(position, running) {
        if (running) {
            while (elapsed < StoryMs) {
                delay(50)
                elapsed += 50
            }
            navigate(position + 1)
        }
    }

    fun runTask(label: String, block: suspend () -> Unit) {
        if (task?.isActive == true) return
        status = label
        progress = 0
        task = scope.launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } catch (cancelled: CancellationException) {
                status = "Cancelled"
                throw cancelled
            } catch (problem: ReplayAudioUnavailable) {
                status = problem.message ?: "Approved audio unavailable. Silent video is available."
            } catch (_: Exception) {
                status = "Replay could not finish this action. Try again."
            } finally {
                task = null
            }
        }
        task?.start()
    }

    val createPhoto = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) runTask("Saving story image…") {
            val bitmap = renderStoryPoster(context, story, experience.period.label)
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                    } ?: error("Photo path could not be opened")
                }
                status = "Story photo saved"
            } finally { bitmap.recycle() }
        }
    }

    val createVideo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { destination ->
        val source = video
        if (destination != null && source != null) runTask("Saving video…") {
            withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                requireNotNull(resolver.openInputStream(source)).use { input ->
                    requireNotNull(resolver.openOutputStream(destination)).use { output -> input.copyTo(output) }
                }
            }
            status = "Video saved"
        }
    }

    fun export(duration: Long, withAudio: Boolean) {
        val approved = audio.takeIf { withAudio }
        val startMs = if (approved == null) 0L else trimMs.toLong()
        if (withAudio && (approved == null || approved.duration < duration + startMs)) {
            status = "This soundtrack is too short for that clip. Choose a shorter clip or export silently."
            return
        }
        video = null
        runTask("Rendering ${duration / 1_000}-second ${if (approved == null) "silent " else ""}video…") {
            video = saveReplayVideo(context, stories, experience.period.label, duration,
                approved?.file?.let(Uri::fromFile), startMs, reduced, { progress = it }, { status = "Saving video…" },
                approved?.wave)
            status = if (Build.VERSION.SDK_INT >= 29) "Video saved" else "Video ready to share or save"
        }
    }

    LaunchedEffect(sound, resumed, menu) {
        val music = experience.music ?: return@LaunchedEffect
        if (!sound || !resumed || menu || audioChecked || audio != null) return@LaunchedEffect
        try {
            audio = prepareReplayAudio(context, viewModel, music, context.hasNetwork())
            autoPreview = context.getSystemService(android.media.AudioManager::class.java)?.isMusicActive == false
        } catch (_: ReplayAudioUnavailable) {
            autoPreview = false
        }
        audioChecked = true
    }

    val audioFile by rememberUpdatedState(audio?.file)
    DisposableEffect(Unit) {
        onDispose { audioFile?.delete() }
    }
    LaunchedEffect(resumed, menu) {
        if (!resumed || menu) autoPreview = false
    }
    audio?.takeIf { autoPreview && resumed && !menu }?.let { approved ->
        ReplayAudioPreview(Uri.fromFile(approved.file), 0L, true, approved.wave,
            autoplay = true, control = false, pausePlayback = paused || held) { volumePulse = it }
    }

    if (menu) {
        AlertDialog(onDismissRequest = { if (task == null) menu = false },
            title = { Text("Share Replay") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(enabled = task == null, onClick = {
                        runTask("Rendering story photo…") {
                            val bitmap = renderStoryPoster(context, story, experience.period.label)
                            try {
                                val uri = withContext(Dispatchers.IO) { sharePosterUri(context, bitmap) }
                                context.shareReplay(uri, "image/png")
                                status = ""
                            } finally { bitmap.recycle() }
                        }
                    }) { Text("Share this story · 1080p PNG") }
                    TextButton(enabled = task == null, onClick = { createPhoto.launch("AZ-Music-Replay.png") }) { Text("Save this story · 1080p PNG") }
                    TextButton(enabled = task == null, onClick = { export(15_000, false) }) { Text("Export 15-second silent video") }
                    TextButton(enabled = task == null, onClick = { export(30_000, false) }) { Text("Export 30-second silent video") }
                    if (sound && experience.music != null) {
                        if (audio == null) TextButton(enabled = task == null, onClick = {
                            runTask("Checking approval and audio integrity…") {
                                audio = prepareReplayAudio(context, viewModel, experience.music, context.hasNetwork())
                                trimMs = 0f
                                status = "Approved audio ready"
                            }
                        }) { Text("Find approved soundtrack") }
                        else audio?.let { approved ->
                            Text(approved.title)
                            Text(if (approved.wave == null) "Generic rhythmic motion" else "Motion follows recorded audio onsets")
                            if (approved.duration > 15_000) {
                                com.wavelength.music.ui.components.SettingSlider(
                                    label = "Clip start", readout = "%.1f s".format(trimMs / 1000f),
                                    increment = 100f, value = trimMs, onValueChange = { trimMs = it },
                                    valueRange = 0f..(approved.duration - 15_000).toFloat()
                                )
                            }
                            ReplayAudioPreview(Uri.fromFile(approved.file), trimMs.toLong(), task == null, approved.wave) { volumePulse = it }
                            TextButton(enabled = task == null, onClick = { export(15_000, true) }) { Text("Export 15 seconds with soundtrack") }
                            if (approved.duration >= 30_000) TextButton(enabled = task == null, onClick = { export(30_000, true) }) { Text("Export 30 seconds with soundtrack") }
                        }
                    }
                    if (video != null) {
                        Button(enabled = task == null, onClick = { video?.let { context.shareReplay(it, "video/mp4") } }) { Text("Share video") }
                        if (Build.VERSION.SDK_INT < 29) {
                            TextButton(enabled = task == null, onClick = { createVideo.launch("AZ-Music-Replay.mp4") }) { Text("Save video") }
                        }
                    }
                    if (status.isNotBlank()) Text(status)
                    if (task != null) {
                        if (progress > 0) LinearProgressIndicator(progress = { progress / 100f })
                        else LinearProgressIndicator()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { if (task != null) task?.cancel() else menu = false }) { Text(if (task != null) "Cancel export" else "Done") }
            }
        )
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = ReplayLime, surface = ReplayInk, background = ReplayInk)) {
        Column(Modifier.fillMaxSize().background(ReplayInk).safeDrawingPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                stories.indices.forEach { index ->
                    LinearProgressIndicator(progress = { when {
                        index < position -> 1f
                        index > position -> 0f
                        position == stories.lastIndex -> 1f
                        else -> elapsed / StoryMs.toFloat()
                    } }, modifier = Modifier.weight(1f).height(4.dp))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = close) { Text("Close") }
                Text("${position + 1} / ${stories.size}", color = Color.White)
                TextButton(onClick = { paused = !paused }, enabled = auto) { Text(if (paused) "Resume" else "Pause") }
            }
            val gesture = Modifier.pointerInput(position) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    held = true
                    var horizontal = false
                    var moved = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val point = event.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = point.position.x - down.position.x
                            val dy = point.position.y - down.position.y
                            if (point.isConsumed && !horizontal) break
                            if (abs(dx) > viewConfiguration.touchSlop || abs(dy) > viewConfiguration.touchSlop) moved = true
                            if (abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy)) horizontal = true
                            if (horizontal) point.consume()
                            if (!point.pressed) {
                                if (horizontal && abs(dx) > 40.dp.toPx()) navigate(position + if (dx < 0) 1 else -1)
                                else if (!moved && point.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis) {
                                    navigate(position + if (down.position.x < size.width / 2f) -1 else 1)
                                }
                                break
                            }
                        }
                    } finally { held = false }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().then(gesture)) {
                key(position) {
                    ReplayStoryBody(story, position, reduced, { elapsed / StoryMs.toFloat() }, { volumePulse },
                        experience.music?.takeIf { position == stories.lastIndex })
                }
            }
            if (experience.music != null && position == 10 && experience.music.rankings.songs.isNotEmpty()) {
                TextButton(enabled = task == null, onClick = {
                    paused = true
                    runTask("Checking available tracks…") {
                        val result = viewModel.saveReplayPlaylist(experience.music, context.hasNetwork())
                        val id = result.id
                        if (id == null) status = "No playlist tracks available. Try again online or download the tracks in AZ Music."
                        else {
                            status = if (result.unavailable > 0) "${result.unavailable} unavailable tracks were skipped." else "Playlist ready"
                            openPlaylist(id)
                        }
                    }
                }) { Text("Save or open Replay playlist") }
            }
            if (!menu && status.isNotBlank()) Text(status, color = Color.White, style = MaterialTheme.typography.bodySmall)
            else if (sound && audioChecked && audio == null) Text("No approved soundtrack available", color = Color.White,
                style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = position > 0, onClick = { navigate(position - 1) }) { Text("Previous") }
                TextButton(onClick = { menu = true }) { Text("Share / Export") }
                TextButton(onClick = {
                    if (position == stories.lastIndex) {
                        navigate(0)
                        paused = false
                    } else navigate(position + 1)
                }) { Text(if (position == stories.lastIndex) "Replay" else "Next") }
            }
        }
    }
}

@Composable
private fun ReplayStoryBody(story: ReplayStory, index: Int, reduced: Boolean, progress: () -> Float, audioPulse: () -> Float, finale: ReplaySnapshot?) {
    var arrived by remember(reduced) { mutableStateOf(reduced) }
    val reveal by animateFloatAsState(if (arrived) 1f else 0f, tween(if (reduced) 0 else 420), label = "Story entrance")
    LaunchedEffect(Unit) { arrived = true }
    val background = when (index % 3) {
        0 -> listOf(Color(0xFF2C3C25), ReplayInk)
        1 -> listOf(Color(0xFF21312D), ReplayInk)
        else -> listOf(Color(0xFF302F22), ReplayInk)
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(background))) {
        Canvas(Modifier.fillMaxSize()) {
            val drift = if (reduced) 0f else progress() * 48f
            val pulse = if (reduced) 0f else audioPulse().let { level ->
                if (level > 0f) level * 28f else kotlin.math.sin(progress() * kotlin.math.PI * 8).toFloat() * 6f
            }
            val origin = Offset(size.width - drift, size.height * (0.16f + (index % 4) * 0.14f))
            when (index) {
                2, 3, 7 -> repeat(6) { layer ->
                    val step = layer * 34f + pulse
                    drawRect(ReplayLime.copy(alpha = 0.08f), Offset(origin.x - 280f - step, origin.y + step),
                        androidx.compose.ui.geometry.Size(260f, 260f), style = Stroke(2f))
                }
                5, 8, 9 -> repeat(20) { bar ->
                    val x = (bar + 1) * size.width / 21
                    val height = (bar % 6 + 1) * 35f + pulse
                    drawLine(ReplayLime.copy(alpha = 0.1f), Offset(x, size.height), Offset(x, size.height - height), 5f)
                }
                else -> repeat(8) { ring ->
                    drawCircle(ReplayLime.copy(alpha = 0.09f), size.width * (0.18f + ring * 0.09f) + pulse, origin, style = Stroke(2f))
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize().graphicsLayer {
            if (!reduced) {
                alpha = (0.45f + 0.55f * reveal)
                scaleX = 0.97f + 0.03f * reveal
                scaleY = scaleX
                rotationY = (1f - reveal) * if (index % 2 == 0) 9f else -9f
                translationY = (1f - reveal) * 32f
                transformOrigin = TransformOrigin(0.5f, 0.65f)
                cameraDistance = 16 * density
            }
        }, contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    Image(painterResource(R.drawable.ic_launcher_monogram_az), null, Modifier.size(44.dp))
                    Text("AZ Music", color = ReplayLime, style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black)
                }
            }
            item {
                ReplayPosterTile {
                    Text(story.title, color = ReplayLime, style = MaterialTheme.typography.titleMedium)
                    val headline = if (index == 1 && story.countUpMs != null) {
                        val duration = if (reduced) story.countUpMs else (story.countUpMs * reveal).toLong()
                        "${java.text.NumberFormat.getIntegerInstance().format(duration / 60_000)} min"
                    } else story.headline
                    Text(headline, color = Color.White, style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black)
                    if (finale == null) {
                        Text(story.detail, color = Color(0xFFCCD9D0), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (finale != null) item {
                val duration = finale.durationMs
                val minutes = duration?.let { java.text.NumberFormat.getIntegerInstance().format(it / 60_000) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReplayPosterMetric("Minutes listened", minutes ?: "Unavailable", Modifier.weight(1f))
                    ReplayPosterMetric("Recorded plays", finale.rankings.plays.toString(), Modifier.weight(1f))
                }
            }
            if (index == 6 && story.lines.size == 24) item {
                Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                    val radius = minOf(size.width, size.height) * 0.4f
                    drawCircle(ReplayLime.copy(alpha = 0.16f), radius, center, style = Stroke(1.dp.toPx()))
                    for ((hour, line) in story.lines.withIndex()) {
                        val angle = hour * kotlin.math.PI / 12 - kotlin.math.PI / 2
                        val direction = Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
                        val reach = 0.09f + (line.fraction ?: 0f) * 0.55f
                        drawLine(ReplayLime, center + direction * (radius * (1f - reach)), center + direction * radius,
                            if (hour % 6 == 0) 3.dp.toPx() else 1.5.dp.toPx())
                    }
                }
            }
            if (story.art.isNotBlank()) item {
                ReplayPosterTile {
                    ReplayPosterArtwork(story.art, story.headline, false, Modifier.fillMaxWidth().height(220.dp))
                }
            }
            if (index == 2 || index == 3 || index == 10 || finale != null) {
                items(story.lines.chunked(2)) { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { line ->
                            val isArtist = index == 3 || (finale != null && line.label.startsWith("Artist "))
                            ReplayPosterTile(Modifier.weight(1f)) {
                                val isRanking = finale == null || line.label.startsWith("Song ") || isArtist
                                if (isRanking) {
                                    val name = if (finale != null) line.value else line.label.substringAfter(". ")
                                    ReplayPosterArtwork(line.art, name, isArtist,
                                        if (isArtist) Modifier.size(80.dp) else Modifier.fillMaxWidth().aspectRatio(1f))
                                }
                                Text(line.label, color = Color.White, style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold)
                                Text(line.value, color = ReplayLime, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(story.lines) { line ->
                    ReplayPosterTile {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(line.label, Modifier.weight(1f), color = Color.White)
                            Text(line.value, Modifier.weight(0.65f, fill = false), color = ReplayLime)
                        }
                        line.fraction?.let { fraction ->
                            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplayPosterTile(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF20392B), Color(0xFF111F18))))
            .border(1.dp, ReplayLime.copy(alpha = 0.38f), shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        content = content
    )
}

@Composable
private fun ReplayPosterMetric(label: String, value: String, modifier: Modifier) {
    ReplayPosterTile(modifier) {
        Text(label, color = ReplayLime, style = MaterialTheme.typography.labelLarge)
        Text(value, color = Color.White, style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black)
    }
}

@Composable
private fun ReplayPosterArtwork(url: String, name: String, circular: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val shape = if (circular) CircleShape else RoundedCornerShape(13.dp)
    val fallback = name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
    Box(modifier.clip(shape).background(Color(0xFF304B38)), contentAlignment = Alignment.Center) {
        Text(fallback, color = ReplayLime, style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black)
        if (url.isNotBlank()) {
            val request = remember(context, url) {
                ImageRequest.Builder(context).data(url).networkCachePolicy(CachePolicy.DISABLED).build()
            }
            AsyncImage(request, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
    }
}
