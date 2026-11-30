package com.wavelength.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

internal fun showGlowRefresh(refreshing: Boolean, distance: Float): Boolean =
    refreshing || distance > 0.001f

internal fun glowBounceHeight(phase: Float, index: Int): Float {
    val cycle = ((phase - index * 0.16f) % 1f + 1f) % 1f
    return if (cycle < 0.6f) sin(PI * cycle / 0.6f).toFloat().coerceIn(0f, 1f) else 0f
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlowBounceRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier
) {
    val distance = state.distanceFraction
    // Remove the entire indicator from composition at rest, including its semantics.
    if (!showGlowRefresh(isRefreshing, distance)) return
    val progress = distance.coerceIn(0f, 1f)
    val phase = if (isRefreshing) {
        val transition = rememberInfiniteTransition(label = "glow bounce")
        val animated by transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
            label = "dot phase"
        )
        animated
    } else 0f
    val color = MaterialTheme.colorScheme.primary
    val visibility = if (isRefreshing) 1f else progress
    Canvas(
        modifier
            .offset(y = 12.dp * visibility)
            .size(width = 76.dp, height = 44.dp)
            .semantics {
                progressBarRangeInfo = if (isRefreshing) ProgressBarRangeInfo.Indeterminate
                else ProgressBarRangeInfo(progress, 0f..1f)
            }
    ) {
        val radius = 4.dp.toPx()
        repeat(3) { index ->
            val lift = if (isRefreshing) glowBounceHeight(phase, index) else 0f
            val center = Offset(size.width / 2 + (index - 1) * 17.dp.toPx(),
                size.height * 0.65f - lift * 14.dp.toPx())
            val glowRadius = radius * (2.1f + lift * 0.7f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = (0.30f + lift * 0.35f) * visibility),
                        color.copy(alpha = 0f)),
                    center = center, radius = glowRadius
                ),
                radius = glowRadius, center = center
            )
            drawCircle(color.copy(alpha = visibility), radius, center)
        }
    }
}
