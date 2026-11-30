package com.wavelength.music.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal fun logoFillFraction(distance: Float): Float = distance.coerceIn(0f, 1f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogoFillRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier
) {
    val fraction = if (isRefreshing) {
        val transition = rememberInfiniteTransition(label = "logo refresh")
        val fill by transition.animateFloat(
            initialValue = 0.15f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "logo fill"
        )
        fill
    } else logoFillFraction(state.distanceFraction)
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    Box(
        modifier = modifier
            .offset(y = (80.dp * (if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 2f))) - 40.dp)
            .size(40.dp)
            .background(MaterialTheme.colorScheme.surface, CircleShape)
            .semantics {
                progressBarRangeInfo = if (isRefreshing) ProgressBarRangeInfo.Indeterminate
                else ProgressBarRangeInfo(fraction, 0f..1f)
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(26.dp)) {
            val w = size.width
            val h = size.height
            val segments = listOf(
                Offset(.08f*w,.76f*h) to Offset(.26f*w,.24f*h),
                Offset(.26f*w,.24f*h) to Offset(.44f*w,.76f*h),
                Offset(.14f*w,.59f*h) to Offset(.38f*w,.59f*h),
                Offset(.56f*w,.28f*h) to Offset(.92f*w,.28f*h),
                Offset(.92f*w,.28f*h) to Offset(.56f*w,.76f*h),
                Offset(.56f*w,.76f*h) to Offset(.92f*w,.76f*h)
            )
            segments.forEach { (a,b) -> drawLine(inactive,a,b,w*.08f,StrokeCap.Round) }
            clipRect(top = h * (1f - fraction)) {
                segments.forEach { (a,b) -> drawLine(active,a,b,w*.08f,StrokeCap.Round) }
            }
        }
    }
}
