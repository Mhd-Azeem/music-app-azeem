package com.wavelength.music.ui.components

import com.wavelength.music.data.repository.VisualThemeMode

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.wavelength.music.playback.PlaybackUiState
import com.wavelength.music.ui.design.UiDesignConfig
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeChild

private data class MiniControls(val track: com.wavelength.music.data.model.Track?, val playing: Boolean, val buffering: Boolean)

@OptIn(ExperimentalHazeApi::class)
@Composable
fun MiniPlayerBar(
    state: androidx.compose.runtime.State<PlaybackUiState>,
    onClick: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    glassStyle: HazeStyle = HazeStyle.Unspecified,
    trackTransitionEnabled: Boolean = true,
    trackTransitionDurationMs: Int = 300,
    minimal: Boolean = false,
    visualThemeMode: VisualThemeMode = VisualThemeMode.SOLID
) {
    // Only progress needs position ticks. Keep artwork and transport controls stable during playback.
    val controls = androidx.compose.runtime.remember(state) {
        androidx.compose.runtime.derivedStateOf(androidx.compose.runtime.structuralEqualityPolicy<MiniControls>()) {
            val current = state.value
            MiniControls(current.currentTrack, current.isPlaying, current.isBuffering)
        }
    }
    val (track, playing, buffering) = controls.value
    if (track == null) return
    val trackTransitionSpec: FiniteAnimationSpec<Float> = if (trackTransitionEnabled) {
        tween(trackTransitionDurationMs)
    } else {
        snap()
    }
    val density = LocalDensity.current
    val expandThresholdPx = with(density) { 40.dp.toPx() }
    val skipThresholdPx = with(density) { 56.dp.toPx() }
    val isLiquid = hazeState != null
    val shape = RoundedCornerShape(
        when (visualThemeMode) {
            VisualThemeMode.SOLID -> 8.dp
            VisualThemeMode.LIQUID -> 24.dp
            VisualThemeMode.GLASSMORPHISM -> 30.dp
            VisualThemeMode.NEOMORPHISM -> 20.dp
            VisualThemeMode.AMOLED -> 2.dp
            VisualThemeMode.ALBUM_ADAPTIVE -> 18.dp
            VisualThemeMode.AURORA -> 28.dp
        }
    )

    var barModifier = modifier.fillMaxWidth()
    if (isLiquid) {
        barModifier = barModifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .height(UiDesignConfig.MINI_PLAYER_HEIGHT_DP.dp)
            .clip(shape)
            .hazeChild(state = hazeState!!, style = glassStyle) { inputScale = HazeInputScale.Auto }
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
    } else if (visualThemeMode == VisualThemeMode.SOLID) {
        barModifier = barModifier.height(UiDesignConfig.MINI_PLAYER_HEIGHT_DP.dp)
    } else {
        barModifier = barModifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .height(UiDesignConfig.MINI_PLAYER_HEIGHT_DP.dp)
            .clip(shape)
            .border(
                1.dp,
                when (visualThemeMode) {
                    VisualThemeMode.AMOLED -> Color.White.copy(alpha = 0.20f)
                    VisualThemeMode.NEOMORPHISM -> Color.White.copy(alpha = 0.08f)
                    VisualThemeMode.ALBUM_ADAPTIVE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                    VisualThemeMode.AURORA -> Color.White.copy(alpha = 0.32f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                shape
            )
    }
    barModifier = barModifier
        .clickable(onClick = onClick)
        .swipeVertical(thresholdPx = expandThresholdPx, onSwipeUp = onClick)
        .swipeHorizontal(thresholdPx = skipThresholdPx, onSwipeLeft = onSkipNext, onSwipeRight = onSkipPrevious)

    Surface(
        modifier = barModifier,
        color = when {
            isLiquid -> Color.Transparent
            visualThemeMode == VisualThemeMode.AMOLED -> Color.Black
            visualThemeMode == VisualThemeMode.NEOMORPHISM -> MaterialTheme.colorScheme.surfaceVariant
            visualThemeMode == VisualThemeMode.ALBUM_ADAPTIVE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
            visualThemeMode == VisualThemeMode.AURORA -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f)
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        tonalElevation = if (minimal) 0.dp else when (visualThemeMode) {
            VisualThemeMode.NEOMORPHISM -> 12.dp
            VisualThemeMode.AURORA -> 8.dp
            VisualThemeMode.AMOLED -> 0.dp
            else -> if (isLiquid) 0.dp else 4.dp
        },
        shape = shape
    ) {
        Box(contentAlignment = Alignment.Center) {
            LinearProgressIndicator(
                progress = {
                    val current = state.value
                    if (current.durationMs > 0) (current.positionMs.toFloat() / current.durationMs).coerceIn(0f, 1f) else 0f
                },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp),
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Crossfade(targetState = track, animationSpec = trackTransitionSpec, label = "miniPlayerArt") { t ->
                    AsyncImage(
                        model = t.albumArtUrl,
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier
                            .size(UiDesignConfig.MINI_PLAYER_ART_SIZE_DP.dp)
                            .clip(RoundedCornerShape(UiDesignConfig.MINI_PLAYER_ART_RADIUS_DP.dp))
                            .background(MaterialTheme.colorScheme.surface)
                    )
                }
                Crossfade(
                    targetState = track,
                    animationSpec = trackTransitionSpec,
                    label = "miniPlayerInfo",
                    modifier = Modifier.weight(1f)
                ) { t ->
                    Column {
                        Text(
                            text = t.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = t.artistName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSkipPrevious, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous song")
                    }
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        IconButton(
                            onClick = onPlayPause,
                            modifier = Modifier.size(40.dp).background(
                                MaterialTheme.colorScheme.primary,
                                androidx.compose.foundation.shape.CircleShape
                            )
                        ) {
                            Icon(
                                imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                contentDescription = if (playing) "Pause" else "Play"
                            )
                        }
                        if (buffering) {
                            CircularProgressIndicator(modifier = Modifier.size(46.dp), strokeWidth = 2.dp)
                        }
                    }
                    IconButton(onClick = onSkipNext, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "Next song")
                    }
                }
            }
        }
    }
}
