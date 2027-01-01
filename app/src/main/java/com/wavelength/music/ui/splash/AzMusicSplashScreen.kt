package com.wavelength.music.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wavelength.music.R
import kotlinx.coroutines.withTimeoutOrNull

private fun ramp(time: Float, from: Float, to: Float): Float {
    val x = ((time - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

@Composable
fun AzMusicSplashScreen(onFinished: () -> Unit) {
    val time = remember { Animatable(0f) }
    val finish = rememberUpdatedState(onFinished)
    val accent = MaterialTheme.colorScheme.primary
    val halo = remember(accent) {
        Brush.radialGradient(listOf(accent.copy(alpha = .24f), accent.copy(alpha = .08f), Color.Transparent))
    }
    LaunchedEffect(Unit) {
        // A slow system animation scale must never keep Home covered for several seconds.
        withTimeoutOrNull(1250L) {
            time.animateTo(1f, tween(1050, easing = LinearEasing))
        }
        finish.value()
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - ramp(time.value, .72f, 1f) }
            .background(Color(0xFF060910))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null, onClickLabel = "Skip intro", onClick = onFinished
            ),
        contentAlignment = Alignment.Center
    ) {
        val compact = maxHeight < 340.dp
        // Match Android's centered 288 dp splash viewport on the first frame.
        Box(Modifier.size(288.dp).graphicsLayer {
            val t = time.value
            translationY = if (compact) 0f else -28.dp.toPx() * ramp(t, 0f, .53f)
            val scale = 1f + .035f * ramp(t, 0f, .35f) - .035f * ramp(t, .35f, .63f)
            scaleX = scale
            scaleY = scale
        }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val t = time.value
                val rise = ramp(t, 0f, .48f)
                drawCircle(halo, alpha = rise)
                val radius = size.minDimension * (.255f + .026f * rise)
                val diameter = androidx.compose.ui.geometry.Size(radius * 2, radius * 2)
                val origin = androidx.compose.ui.geometry.Offset(center.x - radius, center.y - radius)
                drawCircle(accent.copy(alpha = rise * .20f), radius, style = Stroke(1.dp.toPx()))
                val sweep = 149f * ramp(t, .03f, .61f)
                val angle = -100f + 64f * ramp(t, 0f, .91f)
                for (half in 0..1) {
                    drawArc(if (half == 0) accent else Color(0xFF91F8D6),
                        angle + half * 180f, sweep, false, origin, diameter,
                        alpha = rise * .85f, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            Image(painterResource(R.drawable.az_splash_mark), "AzMusic", Modifier.fillMaxSize())
        }
        if (!compact) {
            Text("AzMusic", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-.8).sp, maxLines = 1,
                modifier = Modifier.offset(y = 96.dp).graphicsLayer {
                    val reveal = ramp(time.value, .15f, .55f)
                    alpha = reveal
                    translationY = (1f - reveal) * 10.dp.toPx()
                })
        }
    }
}
