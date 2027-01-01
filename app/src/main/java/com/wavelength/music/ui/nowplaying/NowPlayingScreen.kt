package com.wavelength.music.ui.nowplaying

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subject
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.wavelength.music.ui.components.MusicSlider
import com.wavelength.music.ui.components.ControlValue
import com.wavelength.music.ui.components.glassFraction
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.luminance
import kotlin.math.roundToInt
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import coil.Coil
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.wavelength.music.data.model.LyricLine
import com.wavelength.music.data.repository.AlbumArtStyle
import com.wavelength.music.playback.RepeatMode
import com.wavelength.music.ui.components.EmptyView
import com.wavelength.music.ui.components.LoadingView
import com.wavelength.music.ui.components.QuickAddToPlaylistDialog
import com.wavelength.music.ui.components.ScreenState
import com.wavelength.music.ui.components.TrackOptionsSheet
import com.wavelength.music.ui.components.TrackRow
import com.wavelength.music.ui.components.dragDropItemOffset
import com.wavelength.music.ui.components.dragHandle
import com.wavelength.music.ui.components.rememberDragDropListState
import com.wavelength.music.ui.components.swipeHorizontal
import com.wavelength.music.ui.design.UiDesignConfig
import com.wavelength.music.ui.design.normalizedSmoothClosedShape
import com.wavelength.music.ui.playlist.AddToPlaylistDialog
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalHazeApi::class)
@Composable
fun NowPlayingScreen(
    onCollapse: () -> Unit,
    onBrowseArtist: (String) -> Unit = {},
    onBrowseAlbum: (String) -> Unit = {},
    viewModel: PlayerViewModel = hiltViewModel(),
    isLiquid: Boolean = false,
    glassStyle: HazeStyle = HazeStyle.Unspecified,
    expandUpNextOnScroll: Boolean = false,
    dynamicThemeFromAlbumArt: Boolean = false,
    minimal: Boolean = false,
    albumArtStyle: AlbumArtStyle = AlbumArtStyle.OFF,
    audioVisualizerEnabled: Boolean = false,
    trackTransitionEnabled: Boolean = true,
    trackTransitionDurationMs: Int = 300,
    syncVolumeWithSystem: Boolean = true,
    glassmorphismNowPlaying: Boolean = false,
    glassTimelineArgb: Int = 0xFF14B8E6.toInt(),
    glassPlayedGlowArgb: Int = 0xFF54E8FF.toInt(),
    liquidAlbumArtBackground: Boolean = false
) {
    val trackTransitionSpec: FiniteAnimationSpec<Float> = if (trackTransitionEnabled) {
        tween(trackTransitionDurationMs)
    } else {
        snap()
    }
    val vinylStyleAlbumArt = albumArtStyle == AlbumArtStyle.VINYL
    val parallaxAlbumArt = albumArtStyle == AlbumArtStyle.PARALLAX
    val depthFloatAlbumArt = albumArtStyle == AlbumArtStyle.DEPTH_FLOAT
    val bassZoomAlbumArt = albumArtStyle == AlbumArtStyle.BASS_ZOOM
    val spatialFloatAlbumArt = albumArtStyle == AlbumArtStyle.SPATIAL_FLOAT
    val sensorMotionEnabled = parallaxAlbumArt || spatialFloatAlbumArt
    val hazeState = remember { HazeState() }
    val pillShape = RoundedCornerShape(28.dp)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val systemVolume by viewModel.systemVolume.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isCurrentFavorite.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val sleepTimerRemaining by viewModel.sleepTimerRemainingMs.collectAsStateWithLifecycle()
    val sleepTimerEndOfTrack by viewModel.sleepTimerIsEndOfTrack.collectAsStateWithLifecycle()
    val track = state.currentTrack
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var menuQueueId by remember { mutableStateOf<Long?>(null) }
    var showCurrentTrackMenu by remember { mutableStateOf(false) }
    var quickAddQueueId by remember { mutableStateOf<Long?>(null) }

    val context = LocalContext.current
    var dynamicAccent by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(track?.albumArtUrl, dynamicThemeFromAlbumArt) {
        dynamicAccent = if (dynamicThemeFromAlbumArt) {
            loadDominantColor(context, track?.albumArtUrl)
        } else {
            null
        }
    }
    val accentTarget = dynamicAccent?.takeIf { it.luminance() >= .32f } ?: MaterialTheme.colorScheme.primary
    val accentColor by androidx.compose.animation.animateColorAsState(
        targetValue = accentTarget,
        animationSpec = tween(if (minimal) 0 else 360),
        label = "albumAccent"
    )
    val playerView = androidx.compose.ui.platform.LocalView.current
    val glassTimelineColor = Color(glassTimelineArgb)
    val glassPlayedGlowColor = Color(glassPlayedGlowArgb)

    LaunchedEffect(glassmorphismNowPlaying, state.currentIndex, state.queue.size, state.currentTrack?.id) {
        if (glassmorphismNowPlaying) {
            viewModel.ensureSmartQueue()
        }
    }

    // Driven manually (not rememberInfiniteTransition) so pausing genuinely stops the clock rather
    // than just freezing what's displayed: cancelling this coroutine leaves the Animatable sitting
    // at its exact current value, so resuming continues smoothly from there with no jump. Gated
    // behind vinylStyleAlbumArt so it costs nothing for the (default) users who don't enable it,
    // and .value is only read inside the graphicsLayer block below rather than into a composition-
    // level val, so a spinning disc redraws its own layer each frame instead of recomposing the
    // whole screen.
    val vinylAngle = remember { Animatable(0f) }
    LaunchedEffect(vinylStyleAlbumArt, state.isPlaying) {
        if (vinylStyleAlbumArt && state.isPlaying) {
            while (true) {
                vinylAngle.animateTo(
                    targetValue = vinylAngle.value + 360f,
                    animationSpec = tween(durationMillis = 6000, easing = LinearEasing)
                )
            }
        }
    }

    // Spatial parallax: calibrated physical orientation plus gyroscope angular velocity.
    // The album art is deliberately rendered smaller while active so the extra movement has
    // breathing room, similar to the spatial/depth motion used by iPhone artwork effects.
    var sensorTiltX by remember { mutableFloatStateOf(0f) }
    var sensorTiltY by remember { mutableFloatStateOf(0f) }
    var sensorGyroX by remember { mutableFloatStateOf(0f) }
    var sensorGyroY by remember { mutableFloatStateOf(0f) }
    DisposableEffect(sensorMotionEnabled, spatialFloatAlbumArt, context) {
        val sensorManager = context.getSystemService(android.content.Context.SENSOR_SERVICE) as SensorManager
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val gravityFallback = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val motionSensor = rotationSensor ?: gravityFallback
        val gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        val listener = object : SensorEventListener {
            private var baselinePitch: Float? = null
            private var baselineRoll: Float? = null
            private var baselineGravityX: Float? = null
            private var baselineGravityY: Float? = null
            private var filteredX = 0f
            private var filteredY = 0f
            private var filteredGyroX = 0f
            private var filteredGyroY = 0f
            private val rotationMatrix = FloatArray(9)
            private val orientation = FloatArray(3)

            private fun angularDelta(value: Float, baseline: Float): Float {
                var delta = value - baseline
                val pi = Math.PI.toFloat()
                val twoPi = (Math.PI * 2.0).toFloat()
                while (delta > pi) delta -= twoPi
                while (delta < -pi) delta += twoPi
                return delta
            }

            override fun onSensorChanged(event: SensorEvent) {
                if (!sensorMotionEnabled) return

                if (event.sensor.type == Sensor.TYPE_GYROSCOPE && event.values.size >= 2) {
                    // Angular velocity gives the artwork a responsive inertial nudge while the
                    // phone is being moved. When motion stops the sensor itself reports ~0, so
                    // this is still entirely physical input rather than an artificial animation.
                    val gx = (event.values[1] / 2.2f).coerceIn(-1.35f, 1.35f)
                    val gy = (-event.values[0] / 2.2f).coerceIn(-1.35f, 1.35f)
                    filteredGyroX += (gx - filteredGyroX) * 0.46f
                    filteredGyroY += (gy - filteredGyroY) * 0.46f
                    sensorGyroX = filteredGyroX
                    sensorGyroY = filteredGyroY
                    return
                }

                val targetX: Float
                val targetY: Float
                if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR ||
                    event.sensor.type == Sensor.TYPE_ROTATION_VECTOR
                ) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    val pitch = orientation[1]
                    val roll = orientation[2]
                    if (baselinePitch == null || baselineRoll == null) {
                        baselinePitch = pitch
                        baselineRoll = roll
                        return
                    }
                    // Reach full depth movement with about 8 degrees of phone tilt. This is
                    // intentionally much more sensitive than the previous gentle 14-degree range.
                    val maxTiltRad = Math.toRadians(8.0).toFloat()
                    targetX = (angularDelta(roll, baselineRoll!!) / maxTiltRad).coerceIn(-1.2f, 1.2f)
                    targetY = (angularDelta(pitch, baselinePitch!!) / maxTiltRad).coerceIn(-1.2f, 1.2f)
                } else {
                    if (event.values.size < 2) return
                    val gx = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                    val gy = (event.values[1] / 9.81f).coerceIn(-1f, 1f)
                    if (baselineGravityX == null || baselineGravityY == null) {
                        baselineGravityX = gx
                        baselineGravityY = gy
                        return
                    }
                    targetX = ((gx - baselineGravityX!!) * 3.8f).coerceIn(-1.2f, 1.2f)
                    targetY = ((gy - baselineGravityY!!) * 3.8f).coerceIn(-1.2f, 1.2f)
                }

                filteredX += (targetX - filteredX) * 0.40f
                filteredY += (targetY - filteredY) * 0.40f
                sensorTiltX = filteredX
                sensorTiltY = filteredY
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (sensorMotionEnabled && motionSensor != null) {
            sensorManager.registerListener(listener, motionSensor, SensorManager.SENSOR_DELAY_GAME)
        }
        if (spatialFloatAlbumArt && gyroSensor != null) {
            sensorManager.registerListener(listener, gyroSensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose {
            sensorManager.unregisterListener(listener)
            sensorTiltX = 0f
            sensorTiltY = 0f
            sensorGyroX = 0f
            sensorGyroY = 0f
        }
    }

    // Depth Float is intentionally ambient rather than beat-driven: a slow forward/backward
    // movement gives the artwork a calm floating-card feel.
    val depthFloatPhase = remember { Animatable(0f) }
    LaunchedEffect(depthFloatAlbumArt, state.isPlaying) {
        if (depthFloatAlbumArt && state.isPlaying) {
            while (true) {
                depthFloatPhase.animateTo(1f, animationSpec = tween(2400, easing = LinearEasing))
                depthFloatPhase.animateTo(-1f, animationSpec = tween(2400, easing = LinearEasing))
            }
        } else {
            depthFloatPhase.animateTo(0f, animationSpec = tween(280))
        }
    }

    // Bass Zoom uses the continuous decoded-PCM bass level, not the old Beat Bounce onset event.
    // Quiet/low-bass sections therefore stay almost still while strong bass smoothly zooms in.
    val pcmBassLevel = if (bassZoomAlbumArt) {
        viewModel.pcmBassLevel.collectAsStateWithLifecycle().value
    } else {
        0f
    }
    // Shape the raw bass level so quiet bass produces only a tiny visual vibration,
    // while the strongest kick/bass hits use the full zoom range.
    val normalizedBass = pcmBassLevel.coerceIn(0f, 1f)
    val bassZoomAmount = when {
        normalizedBass < 0.12f -> normalizedBass / 0.12f * 0.004f
        normalizedBass < 0.55f -> {
            val t = (normalizedBass - 0.12f) / 0.43f
            0.004f + (t * t) * 0.036f
        }
        else -> {
            val t = (normalizedBass - 0.55f) / 0.45f
            0.040f + (t * t) * 0.120f
        }
    }
    val bassZoomScale by animateFloatAsState(
        targetValue = if (bassZoomAlbumArt && state.isPlaying) {
            1f + bassZoomAmount
        } else {
            1f
        },
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessHigh
        ),
        label = "bassZoomScale"
    )

    // RECORD_AUDIO is now needed only for the optional waveform visualizer UI. Beat Bounce no
    // longer depends on Android's Visualizer API or any runtime audio-recording permission.
    var hasRecordAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasRecordAudioPermission = granted }
    val needsAudioCapture = audioVisualizerEnabled
    LaunchedEffect(needsAudioCapture, hasRecordAudioPermission) {
        if (needsAudioCapture && !hasRecordAudioPermission) {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    DisposableEffect(needsAudioCapture, hasRecordAudioPermission) {
        viewModel.setVisualizerCaptureEnabled(needsAudioCapture && hasRecordAudioPermission)
        onDispose { viewModel.setVisualizerCaptureEnabled(false) }
    }

    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
    LaunchedEffect(track?.id, showLyrics) {
        if (showLyrics) viewModel.loadLyrics()
    }

    if (showAddToPlaylist) {
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { showAddToPlaylist = false },
            onSelect = viewModel::addCurrentTrackToPlaylist,
            onCreateNew = viewModel::createPlaylistWithCurrentTrack
        )
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            remainingMs = sleepTimerRemaining,
            isEndOfTrack = sleepTimerEndOfTrack,
            onDismiss = { showSleepTimerDialog = false },
            onSelectMinutes = { minutes ->
                viewModel.startSleepTimer(minutes)
                showSleepTimerDialog = false
            },
            onSelectEndOfTrack = {
                viewModel.startSleepTimerEndOfTrack()
                showSleepTimerDialog = false
            },
            onCancelTimer = {
                viewModel.cancelSleepTimer()
                showSleepTimerDialog = false
            }
        )
    }

    if (showCurrentTrackMenu && track != null) {
        TrackOptionsSheet(
            track = track,
            onDismiss = { showCurrentTrackMenu = false },
            onBrowseArtist = { onBrowseArtist(track.artistName) },
            onBrowseAlbum = { onBrowseAlbum(track.albumName) },
            onShowLyrics = if (glassmorphismNowPlaying) ({ showLyrics = true }) else null
        )
    }

    val queueMenuIndex = remember(state.queue, menuQueueId) {
        if (menuQueueId == null) -1 else state.queue.indexOfFirst { it.instanceId == menuQueueId }
    }
    val menuTrack = state.queue.getOrNull(queueMenuIndex)?.track
        ?.takeIf { queueMenuIndex > state.currentIndex }
    if (menuTrack != null) {
        val queueIndex = queueMenuIndex
        val entryId = state.queue[queueIndex].instanceId
        TrackOptionsSheet(
            track = menuTrack,
            onDismiss = { menuQueueId = null },
            onBrowseAlbum = { onBrowseAlbum(menuTrack.albumName) },
            onRemoveFromQueue = { viewModel.removeQueueItem(entryId) },
            onMoveUp = if (queueIndex > state.currentIndex + 1) {
                { viewModel.moveQueueItem(entryId, state.queue[queueIndex - 1].instanceId) }
            } else null,
            onMoveDown = if (queueIndex < state.queue.lastIndex) {
                { viewModel.moveQueueItem(entryId, state.queue[queueIndex + 1].instanceId) }
            } else null
        )
    }

    val quickAddTrack = remember(state.queue, quickAddQueueId) {
        quickAddQueueId?.let { id -> state.queue.firstOrNull { it.instanceId == id }?.track }
    }
    if (quickAddTrack != null) {
        QuickAddToPlaylistDialog(track = quickAddTrack, onDismiss = { quickAddQueueId = null })
    }

    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenHeightDp = configuration.screenHeightDp
    val screenWidthDp = configuration.screenWidthDp
    // Height alone misses narrow phones whose reported dp height is still fairly large.
    // Treat narrow portrait devices as compact too so artwork/controls cannot consume the
    // queue's remaining space and push Up Next completely below the viewport.
    val compactHeightLayout = screenHeightDp < 800 || screenWidthDp < 400
    val veryCompactHeightLayout = screenHeightDp < 680 || (screenWidthDp < 360 && screenHeightDp < 820)
    val collapseThresholdPx = with(density) { 80.dp.toPx() }
    val skipThresholdPx = with(density) { 56.dp.toPx() }

    var dragOffset by remember { mutableFloatStateOf(0f) }
    val settleAnim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val upNextListState = rememberLazyListState()
    var upNextExpandedLatch by remember { mutableStateOf(false) }
    val upNextScrollConnection = remember(expandUpNextOnScroll) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                // Queue changes can move the list anchor without the user scrolling it.
                if (expandUpNextOnScroll && source == NestedScrollSource.UserInput && consumed.y < 0f) {
                    upNextExpandedLatch = true
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(track?.id) {
        upNextExpandedLatch = false
    }
    // Album art hides to free up room for the queue to actually grow into — without this, "half
    // the screen" has nowhere to expand into since art + controls already fill most of the
    // screen, so the box would just get clipped off the bottom with no visible size change.
    val isUpNextExpanded = upNextExpandedLatch
    val upcoming = remember(state.queue, state.currentIndex) { state.queue.drop(state.currentIndex + 1) }
    val upcomingIds = remember(upcoming) { upcoming.map { it.instanceId } }
    BackHandler(enabled = isUpNextExpanded && upcoming.isNotEmpty()) {
        upNextExpandedLatch = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // In Glass mode the whole Now Playing surface is draggable downward, including
            // artwork, Up Next and the lower glass controls. This keeps the collapse gesture
            // available even when a child composable would otherwise consume the touch.
            .pointerInput(glassmorphismNowPlaying) {
                if (glassmorphismNowPlaying) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffset > collapseThresholdPx) {
                                onCollapse()
                            } else {
                                scope.launch {
                                    settleAnim.snapTo(dragOffset)
                                    settleAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    ) { dragOffset = value }
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                settleAnim.snapTo(dragOffset)
                                settleAnim.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ) { dragOffset = value }
                            }
                        }
                    ) { change, dragAmount ->
                        if (dragAmount > 0f || dragOffset > 0f) {
                            change.consume()
                            dragOffset = (dragOffset + dragAmount).coerceAtLeast(0f)
                        }
                    }
                }
            }
            .graphicsLayer {
                // translationY only — no alpha fade here. This Box (and its opaque background
                // Column below) sits directly above the shared AppBackground that's rendered
                // underneath the whole NavHost (see NavGraph.kt), which can be the user's own
                // custom wallpaper. Fading this screen's alpha during the drag let that image
                // bleed through as an ugly, disconnected flash instead of a clean slide-away.
                translationY = dragOffset
            }
    ) {
        if (glassmorphismNowPlaying && !track?.albumArtUrl.isNullOrBlank()) {
            AsyncImage(
                model = track?.albumArtUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.00f
                        scaleY = 1.00f
                    }
                    .blur(5.dp)
                    .alpha(1.00f)
                    .haze(state = hazeState),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.035f))
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.055f))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .blur(if (isUpNextExpanded && !minimal) 12.dp else 0.dp)
                .clip(
                    if (glassmorphismNowPlaying) RoundedCornerShape(34.dp)
                    else RoundedCornerShape(0.dp)
                )
                .background(
                    when {
                        glassmorphismNowPlaying -> Color.White.copy(alpha = 0.075f)
                        isLiquid -> Color.Transparent
                        else -> MaterialTheme.colorScheme.background
                    }
                )
                .then(
                    if (minimal || glassmorphismNowPlaying || isLiquid) Modifier
                    else Modifier.background(
                        Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.19f), Color.Transparent))
                    )
                )
                .border(
                    width = if (glassmorphismNowPlaying) 1.dp else 0.dp,
                    color = if (glassmorphismNowPlaying) Color.White.copy(alpha = 0.28f) else Color.Transparent,
                    shape = if (glassmorphismNowPlaying) RoundedCornerShape(34.dp) else RoundedCornerShape(0.dp)
                )
                // Glass mode must remain edge-to-edge. The previous 20.dp parent padding
                // constrained every child, so fillMaxWidth() could never reach screen edges.
                .padding(if (glassmorphismNowPlaying) 0.dp else 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(glassmorphismNowPlaying) {
                        // Glass mode handles collapse on the full-screen parent so every visible
                        // glass surface can start the gesture. Keep this local handler only for
                        // the standard Now Playing layout.
                        if (!glassmorphismNowPlaying) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffset > collapseThresholdPx) {
                                        onCollapse()
                                    } else {
                                        scope.launch {
                                            settleAnim.snapTo(dragOffset)
                                            settleAnim.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            ) { dragOffset = value }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        settleAnim.snapTo(dragOffset)
                                        settleAnim.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        ) { dragOffset = value }
                                    }
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                dragOffset = (dragOffset + dragAmount).coerceAtLeast(0f)
                            }
                        }
                    }
                    .swipeHorizontal(
                        thresholdPx = skipThresholdPx,
                        onSwipeLeft = { viewModel.skipNext() },
                        onSwipeRight = { viewModel.skipPrevious() }
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (glassmorphismNowPlaying) 20.dp else 0.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCollapse) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Collapse")
                    }
                    Text(
                        text = "Music",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                    IconButton(
                        onClick = { showCurrentTrackMenu = true },
                        enabled = track != null
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Song options")
                    }
                }

                AnimatedVisibility(visible = !isUpNextExpanded && !glassmorphismNowPlaying) {
                    Box(modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
                        if (vinylStyleAlbumArt) {
                            Box(
                                modifier = if (compactHeightLayout) {
                                    Modifier.fillMaxWidth().height(if (veryCompactHeightLayout) 180.dp else 220.dp).padding(12.dp)
                                } else {
                                    Modifier.fillMaxWidth().aspectRatio(1f).padding(20.dp)
                                }
                            ) {
                                Crossfade(targetState = track, animationSpec = trackTransitionSpec, label = "vinylArt") { t ->
                                    AsyncImage(
                                        model = t?.albumArtUrl,
                                        contentDescription = t?.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                rotationZ = if (vinylStyleAlbumArt) vinylAngle.value else 0f
                                                val spatialX = (sensorTiltX + sensorGyroX * 0.58f).coerceIn(-1.4f, 1.4f)
                                                val spatialY = (sensorTiltY + sensorGyroY * 0.58f).coerceIn(-1.4f, 1.4f)
                                                when {
                                                    spatialFloatAlbumArt -> {
                                                        rotationX = spatialY * 12f
                                                        rotationY = -spatialX * 15f
                                                        translationX = spatialX * 30f
                                                        translationY = spatialY * 24f
                                                    }
                                                    parallaxAlbumArt -> {
                                                        rotationX = sensorTiltY * 7.5f
                                                        rotationY = -sensorTiltX * 9.5f
                                                        translationX = sensorTiltX * 18f
                                                        translationY = sensorTiltY * 14f
                                                    }
                                                    depthFloatAlbumArt -> {
                                                        rotationX = depthFloatPhase.value * 1.4f
                                                        translationY = -depthFloatPhase.value * 9f
                                                        shadowElevation = 14f + depthFloatPhase.value * 4f
                                                    }
                                                }
                                                val motionScale = when {
                                                    bassZoomAlbumArt -> bassZoomScale
                                                    depthFloatAlbumArt -> 1f + depthFloatPhase.value * 0.018f
                                                    spatialFloatAlbumArt -> 0.88f
                                                    parallaxAlbumArt -> 0.93f
                                                    else -> 1f
                                                }
                                                scaleX = motionScale
                                                scaleY = motionScale
                                                cameraDistance = if (spatialFloatAlbumArt) 18f else 24f
                                            }
                                            .clip(if (vinylStyleAlbumArt) CircleShape else RoundedCornerShape(28.dp))
                                            .border(2.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.background)
                                )
                            }
                        } else {
                            Crossfade(targetState = track, animationSpec = trackTransitionSpec, label = "albumArt") { t ->
                                AsyncImage(
                                    model = t?.albumArtUrl,
                                    contentDescription = t?.name,
                                    modifier = (if (compactHeightLayout) {
                                        Modifier.fillMaxWidth().height(if (veryCompactHeightLayout) 180.dp else 220.dp)
                                    } else {
                                        Modifier.fillMaxWidth().aspectRatio(1f)
                                    })
                                        .graphicsLayer {
                                            val spatialX = (sensorTiltX + sensorGyroX * 0.58f).coerceIn(-1.4f, 1.4f)
                                            val spatialY = (sensorTiltY + sensorGyroY * 0.58f).coerceIn(-1.4f, 1.4f)
                                            when {
                                                spatialFloatAlbumArt -> {
                                                    rotationX = spatialY * 12f
                                                    rotationY = -spatialX * 15f
                                                    translationX = spatialX * 30f
                                                    translationY = spatialY * 24f
                                                }
                                                parallaxAlbumArt -> {
                                                    rotationX = sensorTiltY * 7.5f
                                                    rotationY = -sensorTiltX * 9.5f
                                                    translationX = sensorTiltX * 18f
                                                    translationY = sensorTiltY * 14f
                                                }
                                                depthFloatAlbumArt -> {
                                                    rotationX = depthFloatPhase.value * 1.4f
                                                    translationY = -depthFloatPhase.value * 9f
                                                    shadowElevation = 14f + depthFloatPhase.value * 4f
                                                }
                                            }
                                            val motionScale = when {
                                                bassZoomAlbumArt -> bassZoomScale
                                                depthFloatAlbumArt -> 1f + depthFloatPhase.value * 0.018f
                                                spatialFloatAlbumArt -> 0.88f
                                                parallaxAlbumArt -> 0.93f
                                                else -> 1f
                                            }
                                            scaleX = motionScale
                                            scaleY = motionScale
                                            cameraDistance = if (spatialFloatAlbumArt) 18f else 24f
                                        }
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                            }
                        }
                    }
                }
            }

            if (!glassmorphismNowPlaying) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (compactHeightLayout) 12.dp else 32.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                    Crossfade(
                        targetState = track,
                        animationSpec = trackTransitionSpec,
                        label = "trackInfo",
                        modifier = Modifier.weight(1f)
                    ) { t ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (glassmorphismNowPlaying) {
                                Alignment.CenterHorizontally
                            } else {
                                Alignment.Start
                            }
                        ) {
                            Text(
                                text = t?.name.orEmpty(),
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = t?.artistName.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!glassmorphismNowPlaying) {
                        var topIconRowModifier: Modifier = Modifier
                        if (isLiquid) {
                            topIconRowModifier = topIconRowModifier
                                .clip(pillShape)
                                .hazeChild(state = hazeState, style = glassStyle) { inputScale = HazeInputScale.Auto }
                                .border(1.dp, Color.White.copy(alpha = 0.25f), pillShape)
                        }
                        Row(modifier = topIconRowModifier, verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                Text(
                                    text = speedLabel(state.playbackSpeed),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (state.playbackSpeed != 1f) accentColor else Color.White,
                                    modifier = Modifier
                                        .clickable { showSpeedMenu = true }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                                DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                                    PLAYBACK_SPEEDS.forEach { speed ->
                                        DropdownMenuItem(
                                            text = { Text(speedLabel(speed)) },
                                            onClick = {
                                                viewModel.setPlaybackSpeed(speed)
                                                showSpeedMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { showSleepTimerDialog = true }) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = "Sleep timer",
                                    tint = if (sleepTimerRemaining != null || sleepTimerEndOfTrack) {
                                        accentColor
                                    } else {
                                        Color.White
                                    }
                                )
                            }
                            IconButton(onClick = { showLyrics = true }) {
                                Icon(
                                    imageVector = Icons.Filled.Subject,
                                    contentDescription = "Lyrics",
                                    tint = Color.White
                                )
                            }
                            IconButton(onClick = { showAddToPlaylist = true }) {
                                Icon(
                                    imageVector = Icons.Filled.PlaylistAdd,
                                    contentDescription = "Add to playlist",
                                    tint = Color.White
                                )
                            }
                            IconButton(onClick = viewModel::toggleFavorite) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFavorite) accentColor else Color.White
                                )
                            }
                        }
                    }
                }
            }
            }

            if (glassmorphismNowPlaying) {
                val glassUpcoming = upcoming
                val fanState = rememberLazyListState()

                // Up Next: real queue cards arranged as a horizontally scrollable circular fan.
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (glassUpcoming.isNotEmpty()) {
                        TextButton(onClick = { upNextExpandedLatch = true }, modifier = Modifier.align(Alignment.TopCenter)) { Text("Up next") }
                        Box(Modifier.align(Alignment.TopStart)) {
                            ClearUpNextButton(viewModel::clearUpcoming)
                        }
                    }
                    if (glassUpcoming.size > 1) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 14.dp, top = 4.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(
                                    1.dp,
                                    Color.White.copy(alpha = 0.26f),
                                    RoundedCornerShape(28.dp)
                                )
                                .clickable { viewModel.smartShuffle() }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shuffle,
                                contentDescription = "Shuffle Up Next",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Shuffle",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    if (glassUpcoming.isNotEmpty()) {
                        LazyRow(
                            state = fanState,
                            modifier = Modifier.fillMaxWidth().height(
                                when {
                                    veryCompactHeightLayout -> 126.dp
                                    compactHeightLayout -> 158.dp
                                    else -> UiDesignConfig.GLASS_QUEUE_AREA_HEIGHT_DP.dp
                                }
                            ),
                            contentPadding = PaddingValues(horizontal = 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(UiDesignConfig.GLASS_QUEUE_GAP_DP.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            itemsIndexed(glassUpcoming, key = { _, entry -> entry.instanceId }) { index, entry ->
                                // Derive the card transform from its live pixel position in the viewport.
                                // This keeps the cards on one continuous circular arc while dragging,
                                // instead of jumping only when firstVisibleItemIndex changes.
                                val layoutInfo = fanState.layoutInfo
                                val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                                val itemCenter = visibleItem?.let { it.offset + it.size / 2f } ?: viewportCenter
                                val halfViewport = ((layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset) / 2f).coerceAtLeast(1f)
                                val x = ((itemCenter - viewportCenter) / halfViewport).coerceIn(-1f, 1f)
                                // Same shallow crown geometry as the lower timeline/player curve:
                                // center is highest; cards descend smoothly toward both screen edges.
                                val circleY = 1f - kotlin.math.sqrt((1f - x * x).coerceAtLeast(0f))
                                val queueArcDepth = if (compactHeightLayout) 34f else UiDesignConfig.GLASS_QUEUE_ARC_DEPTH_DP
                                val lift = with(LocalDensity.current) { (circleY * queueArcDepth).dp }
                                val tangentAngle = Math.toDegrees(kotlin.math.asin(x.toDouble())).toFloat() * 0.42f
                                Box(
                                    modifier = Modifier
                                        .width(if (compactHeightLayout) 72.dp else UiDesignConfig.GLASS_QUEUE_CARD_WIDTH_DP.dp)
                                        .height(
                                            when {
                                                veryCompactHeightLayout -> 104.dp
                                                compactHeightLayout -> 132.dp
                                                else -> UiDesignConfig.GLASS_QUEUE_CARD_HEIGHT_DP.dp
                                            }
                                        )
                                        .offset(y = lift)
                                        .graphicsLayer { rotationZ = tangentAngle }
                                        .clip(RoundedCornerShape(UiDesignConfig.GLASS_QUEUE_CARD_RADIUS_DP.dp))
                                        .background(Color(0xFFD7ECFF).copy(alpha = 0.52f))
                                        .combinedClickable(
                                            onClick = { viewModel.playQueueItem(glassUpcoming[index].instanceId) },
                                            onLongClick = { menuQueueId = glassUpcoming[index].instanceId }
                                        )
                                        .padding(5.dp),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        AsyncImage(
                                            model = entry.track.albumArtUrl,
                                            contentDescription = entry.track.name,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(if (compactHeightLayout) 48.dp else 60.dp)
                                                .clip(RoundedCornerShape(7.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Box(
                                            modifier = Modifier.fillMaxWidth().height(if (compactHeightLayout) 66.dp else 94.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = entry.track.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF08283A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.width(72.dp).graphicsLayer { rotationZ = 90f },
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                var glassPreview by remember(track?.id, state.currentIndex, state.durationMs) { mutableStateOf<Long?>(null) }
                val shownTime = glassPreview ?: state.positionMs
                val progressFraction = if (state.durationMs > 0L) {
                    (shownTime.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val lowerGlassShape = remember {
                    normalizedSmoothClosedShape(UiDesignConfig.GLASS_LOWER_PANEL_SHAPE_POINTS)
                }

                // One large frosted lower player panel with the same circular-cap silhouette.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(
                            when {
                                veryCompactHeightLayout -> 278.dp
                                compactHeightLayout -> 310.dp
                                else -> UiDesignConfig.GLASS_LOWER_PANEL_HEIGHT_DP.dp
                            }
                        )
                        .offset(y = (-2).dp)
                        .clip(lowerGlassShape)
                        .hazeChild(state = hazeState, style = glassStyle) { inputScale = HazeInputScale.Auto }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(
                            top = if (compactHeightLayout) 24.dp else UiDesignConfig.GLASS_LOWER_PANEL_TOP_PADDING_DP.dp,
                            start = 0.dp,
                            end = 0.dp,
                            bottom = 0.dp
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Single curved seek line inside the panel.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = UiDesignConfig.GLASS_SEEK_HORIZONTAL_PADDING_DP.dp)
                                .height(if (compactHeightLayout) 74.dp else 92.dp)
                                .semantics {
                                    contentDescription = "Playback position"
                                    stateDescription = formatMillis(shownTime)
                                    progressBarRangeInfo = ProgressBarRangeInfo(progressFraction, 0f..1f)
                                    if (state.durationMs > 0L) {
                                        setProgress { fraction ->
                                            viewModel.seekTo((state.durationMs * fraction.coerceIn(0f, 1f)).toLong())
                                            true
                                        }
                                    } else disabled()
                                }
                                .pointerInput(track?.id, state.currentIndex, state.durationMs) {
                                    if (state.durationMs <= 0L) return@pointerInput
                                    detectTapGestures { point ->
                                        viewModel.seekTo((state.durationMs * glassFraction(point.x, size.width.toFloat())).toLong())
                                    }
                                }
                                .pointerInput(track?.id, state.currentIndex, state.durationMs) {
                                    val duration = state.durationMs
                                    if (duration <= 0L) return@pointerInput
                                    fun preview(x: Float) {
                                        glassPreview = (duration * glassFraction(x, size.width.toFloat())).toLong()
                                    }
                                    detectHorizontalDragGestures(
                                        onDragStart = { preview(it.x) },
                                        onDragCancel = { glassPreview = null },
                                        onDragEnd = {
                                            glassPreview?.let { viewModel.seekTo(it.coerceIn(0L, duration)) }
                                            glassPreview = null
                                        }
                                    ) { change, _ ->
                                        change.consume()
                                        preview(change.position.x)
                                    }
                                }
                        ) {
                            Canvas(Modifier.fillMaxSize()) {
                                val startAngle = 202f
                                val sweepAngle = 136f
                                val arcSize = Size(size.width, (size.height - 24.dp.toPx()) * 2.6f)
                                val top = 12.dp.toPx()
                                val baseStroke = UiDesignConfig.GLASS_SEEK_STROKE_DP.dp.toPx()
                                // Slightly thicker base timeline.
                                drawArc(
                                    color = glassTimelineColor.copy(alpha = 0.88f),
                                    startAngle = startAngle,
                                    sweepAngle = sweepAngle,
                                    useCenter = false,
                                    topLeft = Offset(0f, top),
                                    size = arcSize,
                                    style = Stroke(width = baseStroke)
                                )
                                // Spotify-style played portion: soft outer bloom plus a crisp,
                                // brighter border sitting on top of the base timeline.
                                val playedSweep = sweepAngle * progressFraction
                                if (playedSweep > 0.15f) {
                                    drawArc(
                                        color = glassPlayedGlowColor.copy(alpha = 0.12f),
                                        startAngle = startAngle,
                                        sweepAngle = playedSweep,
                                        useCenter = false,
                                        topLeft = Offset(0f, top),
                                        size = arcSize,
                                        style = Stroke(width = baseStroke + 11.dp.toPx())
                                    )
                                    drawArc(
                                        color = glassPlayedGlowColor.copy(alpha = 0.24f),
                                        startAngle = startAngle,
                                        sweepAngle = playedSweep,
                                        useCenter = false,
                                        topLeft = Offset(0f, top),
                                        size = arcSize,
                                        style = Stroke(width = baseStroke + 6.dp.toPx())
                                    )
                                    drawArc(
                                        color = glassPlayedGlowColor.copy(alpha = 0.98f),
                                        startAngle = startAngle,
                                        sweepAngle = playedSweep,
                                        useCenter = false,
                                        topLeft = Offset(0f, top),
                                        size = arcSize,
                                        style = Stroke(width = baseStroke + 1.2.dp.toPx())
                                    )
                                }
                                val angle = Math.toRadians((startAngle + sweepAngle * progressFraction).toDouble())
                                val cx = size.width / 2f
                                val cy = top + arcSize.height / 2f
                                val thumb = Offset(
                                    cx + (arcSize.width / 2f * kotlin.math.cos(angle)).toFloat(),
                                    cy + (arcSize.height / 2f * kotlin.math.sin(angle)).toFloat()
                                )
                                val thumbRadius = (UiDesignConfig.GLASS_SEEK_THUMB_RADIUS_DP + if (glassPreview == null) 0f else 2f).dp.toPx()
                                drawCircle(glassPlayedGlowColor.copy(alpha = 0.14f), thumbRadius + 9.dp.toPx(), thumb)
                                drawCircle(glassPlayedGlowColor.copy(alpha = 0.28f), thumbRadius + 5.dp.toPx(), thumb)
                                drawCircle(glassPlayedGlowColor, thumbRadius, thumb)
                            }
                            Text(
                                text = formatMillis(shownTime),
                                color = Color(0xFF08283A),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.align(Alignment.BottomStart)
                            )
                            Text(
                                text = formatMillis(state.durationMs),
                                color = Color(0xFF08283A),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }

                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            // Reference-matched liquid-glass transport: one organic four-lobed body,
                            // separate upper Shuffle/Repeat glass orbs, and a luminous center disc.
                            val transportShape = remember {
                                normalizedSmoothClosedShape(UiDesignConfig.GLASS_TRANSPORT_SHAPE_POINTS)
                            }

                            Box(
                                modifier = Modifier
                                    .width(UiDesignConfig.GLASS_TRANSPORT_FRAME_WIDTH_DP.dp)
                                    .height(UiDesignConfig.GLASS_TRANSPORT_FRAME_HEIGHT_DP.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .width(UiDesignConfig.GLASS_TRANSPORT_BODY_WIDTH_DP.dp)
                                        .height(UiDesignConfig.GLASS_TRANSPORT_BODY_HEIGHT_DP.dp)
                                        .clip(transportShape)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color(0xFFF3FAFF).copy(alpha = 0.42f),
                                                    Color(0xFFBBD9F3).copy(alpha = 0.38f),
                                                    Color(0xFF7FAEDB).copy(alpha = 0.30f)
                                                )
                                            )
                                        )
                                        .border(1.5.dp, Color.White.copy(alpha = 0.46f), transportShape)
                                )

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 29.dp, top = 4.dp)
                                        .size(UiDesignConfig.GLASS_ORB_SIZE_DP.dp)
                                        .shadow(
                                            elevation = if (state.shuffleEnabled) 14.dp else 3.dp,
                                            shape = CircleShape,
                                            ambientColor = if (state.shuffleEnabled) glassPlayedGlowColor.copy(alpha = 0.70f) else Color.Transparent,
                                            spotColor = if (state.shuffleEnabled) glassPlayedGlowColor.copy(alpha = 0.85f) else Color.Transparent
                                        )
                                        .clip(CircleShape)
                                        .background(
                                            if (state.shuffleEnabled) {
                                                Brush.radialGradient(
                                                    listOf(
                                                        glassPlayedGlowColor.copy(alpha = 0.95f),
                                                        accentColor.copy(alpha = 0.82f),
                                                        Color(0xFF6D5BFF).copy(alpha = 0.78f)
                                                    )
                                                )
                                            } else {
                                                Brush.radialGradient(
                                                    listOf(
                                                        Color.White.copy(alpha = 0.14f),
                                                        Color(0xFFA7C9EA).copy(alpha = 0.16f)
                                                    )
                                                )
                                            }
                                        )
                                        .border(
                                            if (state.shuffleEnabled) 2.dp else 1.1.dp,
                                            if (state.shuffleEnabled) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.24f),
                                            CircleShape
                                        )
                                        .clickable(onClick = viewModel::toggleShuffle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Shuffle,
                                        contentDescription = if (state.shuffleEnabled) "Shuffle on" else "Shuffle off",
                                        tint = if (state.shuffleEnabled) Color.White else Color.White.copy(alpha = 0.48f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 5.dp)
                                            .size(if (state.shuffleEnabled) 6.dp else 4.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (state.shuffleEnabled) Color.White
                                                else Color.White.copy(alpha = 0.26f)
                                            )
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(end = 29.dp, top = 4.dp)
                                        .size(UiDesignConfig.GLASS_ORB_SIZE_DP.dp)
                                        .shadow(
                                            elevation = if (state.repeatMode != RepeatMode.OFF) 14.dp else 3.dp,
                                            shape = CircleShape,
                                            ambientColor = if (state.repeatMode != RepeatMode.OFF) glassPlayedGlowColor.copy(alpha = 0.70f) else Color.Transparent,
                                            spotColor = if (state.repeatMode != RepeatMode.OFF) glassPlayedGlowColor.copy(alpha = 0.85f) else Color.Transparent
                                        )
                                        .clip(CircleShape)
                                        .background(
                                            if (state.repeatMode != RepeatMode.OFF) {
                                                Brush.radialGradient(
                                                    listOf(
                                                        glassPlayedGlowColor.copy(alpha = 0.95f),
                                                        accentColor.copy(alpha = 0.82f),
                                                        Color(0xFF6D5BFF).copy(alpha = 0.78f)
                                                    )
                                                )
                                            } else {
                                                Brush.radialGradient(
                                                    listOf(
                                                        Color.White.copy(alpha = 0.14f),
                                                        Color(0xFFA7C9EA).copy(alpha = 0.16f)
                                                    )
                                                )
                                            }
                                        )
                                        .border(
                                            if (state.repeatMode != RepeatMode.OFF) 2.dp else 1.1.dp,
                                            if (state.repeatMode != RepeatMode.OFF) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.24f),
                                            CircleShape
                                        )
                                        .clickable(onClick = viewModel::cycleRepeatMode),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                        contentDescription = when (state.repeatMode) {
                                            RepeatMode.ONE -> "Repeat one"
                                            RepeatMode.ALL -> "Repeat all"
                                            else -> "Repeat off"
                                        },
                                        tint = if (state.repeatMode != RepeatMode.OFF) Color.White else Color.White.copy(alpha = 0.48f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 5.dp)
                                            .size(if (state.repeatMode != RepeatMode.OFF) 6.dp else 4.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (state.repeatMode != RepeatMode.OFF) Color.White
                                                else Color.White.copy(alpha = 0.26f)
                                            )
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 31.dp)
                                        .offset(y = 18.dp)
                                        .size(UiDesignConfig.GLASS_SIDE_CONTROL_SIZE_DP.dp)
                                        .clickable(onClick = viewModel::skipPrevious),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.SkipPrevious,
                                        contentDescription = "Previous",
                                        tint = Color.White.copy(alpha = 0.94f),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 31.dp)
                                        .offset(y = 18.dp)
                                        .size(UiDesignConfig.GLASS_SIDE_CONTROL_SIZE_DP.dp)
                                        .clickable(onClick = viewModel::skipNext),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.SkipNext,
                                        contentDescription = "Next",
                                        tint = Color.White.copy(alpha = 0.94f),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 11.dp)
                                        .size(UiDesignConfig.GLASS_PLAY_OUTER_SIZE_DP.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.sweepGradient(
                                                colors = listOf(
                                                    Color(0xFF69D8FF).copy(alpha = 0.78f),
                                                    Color(0xFFB695FF).copy(alpha = 0.72f),
                                                    Color(0xFFFFA9D5).copy(alpha = 0.56f),
                                                    Color(0xFF66E7E0).copy(alpha = 0.68f),
                                                    Color(0xFF69D8FF).copy(alpha = 0.78f)
                                                )
                                            )
                                        )
                                        .border(1.5.dp, Color.White.copy(alpha = 0.62f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(UiDesignConfig.GLASS_PLAY_INNER_SIZE_DP.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.96f))
                                            .clickable(onClick = viewModel::playPause),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (state.isBuffering) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(34.dp),
                                                color = Color.Black.copy(alpha = 0.84f),
                                                strokeWidth = 3.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                                tint = Color.Black.copy(alpha = 0.90f),
                                                modifier = Modifier.size(48.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!glassmorphismNowPlaying) {
                // Restore the standard seek/timeline controls when Glass mode is disabled.
                Column(modifier = Modifier.fillMaxWidth().padding(top = if (compactHeightLayout) 8.dp else 16.dp)) {
                    var scrubPosition by remember(track?.id, state.currentIndex) { mutableStateOf<Long?>(null) }
                    val displayedPosition = scrubPosition ?: state.positionMs
                    MusicSlider(
                        label = "Playback position", readout = formatMillis(displayedPosition),
                        value = displayedPosition.toFloat().coerceIn(0f, state.durationMs.toFloat().coerceAtLeast(1f)),
                        enabled = state.durationMs > 0,
                        onValueChange = { scrubPosition = it.toLong() },
                        onValueChangeFinished = {
                            scrubPosition?.let { viewModel.seekTo(it.coerceIn(0L, state.durationMs.coerceAtLeast(0L))) }
                            scrubPosition = null
                        },
                        valueRange = 0f..state.durationMs.toFloat().coerceAtLeast(1f),
                        accent = accentColor
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatMillis(displayedPosition), style = MaterialTheme.typography.labelSmall,
                            color = if (scrubPosition != null) accentColor else MaterialTheme.colorScheme.onSurface)
                        Text(formatMillis(state.durationMs), style = MaterialTheme.typography.labelSmall)
                    }
                }

                var transportRowModifier = Modifier.fillMaxWidth().padding(top = if (compactHeightLayout) 8.dp else 16.dp)
                if (isLiquid) {
                    transportRowModifier = transportRowModifier
                        .clip(pillShape)
                        .hazeChild(state = hazeState, style = glassStyle) { inputScale = HazeInputScale.Auto }
                        .border(1.dp, Color.White.copy(alpha = 0.25f), pillShape)
                }
                Row(
                    modifier = transportRowModifier,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = viewModel::toggleShuffle,
                        modifier = Modifier.background(if (state.shuffleEnabled) accentColor.copy(alpha = .18f) else Color.Transparent, CircleShape)) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = if (state.shuffleEnabled) "Shuffle on" else "Shuffle off",
                            tint = if (state.shuffleEnabled) accentColor else Color.White
                        )
                    }
                    IconButton(onClick = viewModel::skipPrevious) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", modifier = Modifier.padding(4.dp))
                    }
                    if (state.isBuffering) {
                        Box(modifier = Modifier.padding(8.dp).padding(4.dp).size(24.dp)) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.fillMaxSize())
                        }
                    } else {
                        IconButton(onClick = viewModel::playPause, modifier = Modifier.padding(8.dp)) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Play/Pause",
                                modifier = Modifier.padding(4.dp)
                            )
                        }
                    }
                    IconButton(onClick = viewModel::skipNext) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "Next")
                    }
                    IconButton(onClick = viewModel::cycleRepeatMode,
                        modifier = Modifier.background(if (state.repeatMode != RepeatMode.OFF) accentColor.copy(alpha = .18f) else Color.Transparent, CircleShape)) {
                        Icon(
                            imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                            contentDescription = when (state.repeatMode) { RepeatMode.ONE -> "Repeat one"; RepeatMode.ALL -> "Repeat all"; else -> "Repeat off" },
                            tint = if (state.repeatMode != RepeatMode.OFF) accentColor else Color.White
                        )
                    }
                }
            }

            if (!glassmorphismNowPlaying) {
                var volumeRowModifier = Modifier.fillMaxWidth().padding(top = if (compactHeightLayout) 6.dp else 16.dp)
                if (isLiquid) {
                    volumeRowModifier = volumeRowModifier
                        .clip(pillShape)
                        .hazeChild(state = hazeState, style = glassStyle) { inputScale = HazeInputScale.Auto }
                        .border(1.dp, Color.White.copy(alpha = 0.25f), pillShape)
                        .padding(horizontal = 8.dp)
                }
                Row(
                    modifier = volumeRowModifier,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val displayedVolume = if (syncVolumeWithSystem) systemVolume else state.volume
                    Icon(
                        imageVector = when {
                            displayedVolume <= 0f -> Icons.Filled.VolumeOff
                            displayedVolume < 0.5f -> Icons.Filled.VolumeDown
                            else -> Icons.Filled.VolumeUp
                        },
                        contentDescription = "Volume",
                        tint = Color.White
                    )
                    val volumeText = "${(displayedVolume.coerceIn(0f, 1f) * 100).roundToInt()}%"
                    MusicSlider(
                        label = if (syncVolumeWithSystem) "System volume" else "Player volume",
                        readout = volumeText, value = displayedVolume,
                        onValueChange = {
                            if (syncVolumeWithSystem) viewModel.setSystemVolume(it) else viewModel.setVolume(it)
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        accent = accentColor
                    )
                    ControlValue(volumeText)
                }

            }

            if (!glassmorphismNowPlaying && audioVisualizerEnabled && hasRecordAudioPermission) {
                AudioVisualizer(
                    waveform = viewModel.visualizerWaveform.collectAsStateWithLifecycle().value,
                    color = accentColor,
                    modifier = Modifier.fillMaxWidth().height(56.dp).padding(top = 12.dp)
                )
            }

            if (track == null) {
                Text(
                    text = "Nothing playing",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp)
                )
            }

            if (upcoming.isNotEmpty() && !glassmorphismNowPlaying) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = if (compactHeightLayout) 8.dp else 24.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (minimal) Text("Up next · ${upcoming.size}", style = MaterialTheme.typography.titleSmall)
                    else TextButton(onClick = { upNextExpandedLatch = true }) { Text("Up next") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ClearUpNextButton(viewModel::clearUpcoming)
                        if (upcoming.size > 1) {
                            IconButton(onClick = viewModel::smartShuffle, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = "Smart shuffle (favors your most-played tracks)",
                                    tint = accentColor
                                )
                            }
                        }
                    }
                }
                val collapsedUpNextHeight = when {
                    veryCompactHeightLayout -> 112.dp
                    compactHeightLayout -> 150.dp
                    else -> 220.dp
                }
                val upNextHeight by animateDpAsState(
                    targetValue = collapsedUpNextHeight,
                    label = "upNextHeight"
                )
                val upNextModifier = if (expandUpNextOnScroll) {
                    Modifier.height(upNextHeight)
                } else {
                    Modifier.weight(1f)
                }
                var previewUpcoming by remember(upcoming) { mutableStateOf(upcoming) }
                val dragDropState = rememberDragDropListState(
                    listState = upNextListState,
                    itemKeys = upcomingIds,
                    onPreviewMove = { from, to ->
                        if (from in previewUpcoming.indices && to in previewUpcoming.indices && from != to) {
                            previewUpcoming = previewUpcoming.toMutableList().apply {
                                add(to, removeAt(from))
                            }
                        }
                    },
                    onDrop = { from, to ->
                        if (from != to) playerView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.moveQueueItem(upcoming[from].instanceId, upcoming[to].instanceId)
                    },
                    onCancel = { previewUpcoming = upcoming }
                )
                LazyColumn(
                    modifier = upNextModifier.nestedScroll(upNextScrollConnection),
                    state = upNextListState
                ) {
                    itemsIndexed(previewUpcoming, key = { _, entry -> entry.instanceId }) { offset, entry ->
                        val isDragging = dragDropState.draggingItemIndex == offset
                        Column(modifier = Modifier.fillMaxWidth()
                            .dragDropItemOffset(dragDropState, entry.instanceId)
                            .zIndex(if (isDragging) 1f else 0f)) {
                            if (!minimal && previewUpcoming.getOrNull(offset - 1)?.recommended != entry.recommended) {
                                Text(
                                    if (entry.recommended) "Recommended" else "Manual queue",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(start = 16.dp, top = 8.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TrackRow(
                                    track = entry.track,
                                    lightweight = minimal,
                                    onClick = { if (dragDropState.draggingItemIndex == null) viewModel.playQueueItem(entry.instanceId) },
                                    onAddToPlaylistClick = { if (dragDropState.draggingItemIndex == null) quickAddQueueId = entry.instanceId },
                                    onMoreClick = { if (dragDropState.draggingItemIndex == null) menuQueueId = entry.instanceId },
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .dragHandle(dragDropState, offset),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DragHandle,
                                        contentDescription = "Hold and drag to reorder",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isUpNextExpanded && upcoming.isNotEmpty()) {
            val overlayListState = rememberLazyListState()
            var overlayPreview by remember(upcoming) { mutableStateOf(upcoming) }
            var overlayPullDown by remember { mutableFloatStateOf(0f) }
            val overlayCloseThresholdPx = with(density) { 72.dp.toPx() }

            val overlayDragState = rememberDragDropListState(
                listState = overlayListState,
                itemKeys = upcomingIds,
                onPreviewMove = { from, to ->
                    if (from in overlayPreview.indices && to in overlayPreview.indices && from != to) {
                        overlayPreview = overlayPreview.toMutableList().apply {
                            add(to, removeAt(from))
                        }
                    }
                },
                onDrop = { from, to ->
                    if (from != to) playerView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    viewModel.moveQueueItem(upcoming[from].instanceId, upcoming[to].instanceId)
                },
                onCancel = { overlayPreview = upcoming }
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.46f))
                    .clickable { upNextExpandedLatch = false }
                    .zIndex(20f)
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.72f)
                        .graphicsLayer { translationY = overlayPullDown }
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                        )
                        .clickable(enabled = false) {}
                        .padding(top = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 4.dp, bottom = 6.dp)
                            .size(width = 72.dp, height = 24.dp)
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        overlayPullDown = (overlayPullDown + dragAmount).coerceAtLeast(0f)
                                    },
                                    onDragEnd = {
                                        if (overlayPullDown >= overlayCloseThresholdPx) {
                                            upNextExpandedLatch = false
                                        }
                                        overlayPullDown = 0f
                                    },
                                    onDragCancel = { overlayPullDown = 0f }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 42.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f))
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Up next",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ClearUpNextButton(viewModel::clearUpcoming)
                            if (overlayPreview.size > 1) {
                                IconButton(onClick = viewModel::smartShuffle) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = "Smart shuffle",
                                        tint = accentColor
                                    )
                                }
                            }
                            IconButton(onClick = { upNextExpandedLatch = false }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close Up Next"
                                )
                            }
                        }
                    }

                    LazyColumn(
                        state = overlayListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        itemsIndexed(
                            overlayPreview,
                            key = { _, entry -> entry.instanceId }
                        ) { offset, entry ->
                            val isDragging = overlayDragState.draggingItemIndex == offset
                            Column(modifier = Modifier.fillMaxWidth()
                                .dragDropItemOffset(overlayDragState, entry.instanceId)
                                .zIndex(if (isDragging) 1f else 0f)) {
                                if (!minimal && overlayPreview.getOrNull(offset - 1)?.recommended != entry.recommended) {
                                    Text(
                                        if (entry.recommended) "Recommended" else "Manual queue",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(start = 16.dp, top = 8.dp)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TrackRow(
                                        track = entry.track,
                                        lightweight = minimal,
                                        onClick = { if (overlayDragState.draggingItemIndex == null) viewModel.playQueueItem(entry.instanceId) },
                                        onAddToPlaylistClick = { if (overlayDragState.draggingItemIndex == null) quickAddQueueId = entry.instanceId },
                                        onMoreClick = { if (overlayDragState.draggingItemIndex == null) menuQueueId = entry.instanceId },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .dragHandle(overlayDragState, offset),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DragHandle,
                                            contentDescription = "Hold and drag to reorder",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showLyrics) {
            LyricsOverlay(
                lyricsState = lyricsState,
                positionMs = state.positionMs,
                albumArtUrl = if (minimal) null else track?.albumArtUrl,
                onSeek = if (minimal) null else { time -> viewModel.seekToLyric(track?.id, time) },
                onClose = { showLyrics = false }
            )
        }
    }
}

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

private fun speedLabel(speed: Float): String {
    val trimmed = if (speed == speed.toLong().toFloat()) speed.toLong().toString() else speed.toString()
    return "${trimmed}x"
}

/** Downloads the album art and picks a vibrant swatch via the Palette API, falling back to the
 * theme's primary color when disabled or the art can't be analyzed (missing art, network
 * failure, decode error). `allowHardware(false)` is required so Palette can read the bitmap's
 * pixels directly. */
private suspend fun loadDominantColor(context: android.content.Context, url: String?): Color? {
    if (url.isNullOrBlank()) return null
    return withContext(Dispatchers.IO) {
        runCatching {
            val loader = Coil.imageLoader(context)
            val request = ImageRequest.Builder(context).data(url).size(160, 160).allowHardware(false).build()
            val bitmap = ((loader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                ?: return@runCatching null
            val palette = Palette.from(bitmap).generate()
            val swatch = palette.vibrantSwatch ?: palette.dominantSwatch ?: palette.mutedSwatch
            swatch?.rgb?.let { Color(it) }
        }.getOrNull()
    }
}

/** Full-screen overlay showing synced lyrics (from lrclib.net, best-effort — many tracks won't
 * have a match), auto-scrolling to and highlighting whichever line's timestamp has most recently
 * passed. The backdrop is the current album art, heavily blurred and darkened, so the overlay
 * reads as a continuation of the player rather than a flat, disconnected screen. */
@Composable
private fun LyricsOverlay(
    lyricsState: ScreenState<List<LyricLine>>,
    positionMs: Long,
    albumArtUrl: String?,
    onSeek: ((Long) -> Unit)?,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (!albumArtUrl.isNullOrBlank()) AsyncImage(
            model = albumArtUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(40.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
        )
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lyrics", style = MaterialTheme.typography.titleMedium, color = Color.White)
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close lyrics", tint = Color.White)
                }
            }
            when (lyricsState) {
                is ScreenState.Loading -> LoadingView(modifier = Modifier.fillMaxSize())
                is ScreenState.Error -> EmptyView(modifier = Modifier.fillMaxSize(), message = lyricsState.message)
                is ScreenState.Empty -> EmptyView(
                    modifier = Modifier.fillMaxSize(),
                    message = "No lyrics found for this track"
                )
                is ScreenState.Success -> {
                    val lines = lyricsState.data
                    val listState = rememberLazyListState()
                    val activeIndex = lines.indexOfLast { it.timestampMs <= positionMs }
                    LaunchedEffect(activeIndex) {
                        if (activeIndex >= 0 && !listState.isScrollInProgress) listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                    }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(lines) { index, line ->
                            val seek = if (onSeek != null && line.timestampMs != Long.MAX_VALUE) {
                                Modifier.clickable(onClickLabel = "Seek to ${formatMillis(line.timestampMs)}") { onSeek(line.timestampMs) }
                            } else Modifier
                            Text(
                                text = line.text,
                                style = if (index == activeIndex) {
                                    MaterialTheme.typography.titleMedium
                                } else {
                                    MaterialTheme.typography.bodyLarge
                                },
                                color = if (index == activeIndex) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.White.copy(alpha = 0.75f)
                                },
                                modifier = Modifier.fillMaxWidth().then(seek).padding(horizontal = 24.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Draws a simple bar visualizer from raw 8-bit PCM waveform samples (unsigned, centered at 128)
 * — samples a fixed number of evenly-spaced bars rather than plotting every byte, since the
 * capture buffer is much denser than needed for a readable bar chart. */
@Composable
private fun AudioVisualizer(waveform: ByteArray?, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val data = waveform
        if (data == null || data.isEmpty()) return@Canvas
        val barCount = 32
        val barWidth = size.width / barCount
        for (i in 0 until barCount) {
            val sampleIndex = (i * data.size / barCount).coerceIn(0, data.size - 1)
            // Visualizer's waveform bytes are unsigned (0-255); Byte.toInt() sign-extends, so the
            // upper half of the range (128-255) must be masked back to unsigned first or samples
            // above center come out as huge negative numbers instead of small positive ones.
            val unsigned = data[sampleIndex].toInt() and 0xFF
            val amplitude = kotlin.math.abs(unsigned - 128) / 128f
            val barHeight = (amplitude * size.height).coerceIn(2f, size.height)
            drawRect(
                color = color,
                topLeft = Offset(i * barWidth, size.height - barHeight),
                size = Size(barWidth * 0.6f, barHeight)
            )
        }
    }
}

private fun formatMillis(millis: Long): String {
    val totalSeconds = TimeUnit.MILLISECONDS.toSeconds(millis.coerceAtLeast(0))
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%d:%02d", minutes, seconds)
}

@Composable
private fun ClearUpNextButton(onClear: () -> Unit) {
    IconButton(onClick = onClear, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Filled.ClearAll, contentDescription = "Clear Up Next")
    }
}
