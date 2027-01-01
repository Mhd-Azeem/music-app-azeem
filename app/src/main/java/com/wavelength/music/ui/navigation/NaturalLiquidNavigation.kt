package com.wavelength.music.ui.navigation

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal fun liquidNavIndex(position: Float, count: Int): Int =
    if (count <= 1 || !position.isFinite()) 0 else position.roundToInt().coerceIn(0, count - 1)

@Composable
internal fun NaturalLiquidNavigation(
    selectedIndex: Int, icons: List<ImageVector>, labels: List<String>,
    onSelect: (Int, Boolean) -> Unit
) {
    if (icons.isEmpty()) return
    val currentSelect by rememberUpdatedState(onSelect)
    val latestSelected by rememberUpdatedState(selectedIndex)
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(50)
    val colors = MaterialTheme.colorScheme
    var dragging by remember { mutableStateOf(false) }
    var target by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) { if (!dragging) target = selectedIndex.toFloat() }
    val settledPosition by animateFloatAsState(target, if (dragging) snap() else tween(240, easing = FastOutSlowInEasing), label = "Liquid position")
    val position = if (dragging) target else settledPosition
    val latestPosition by rememberUpdatedState(position)
    val stretch by animateFloatAsState(if (dragging) 1.09f else 1f, spring(dampingRatio = .65f), label = "Liquid stretch")
    Box(Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.widthIn(max = 300.dp).fillMaxWidth().height(64.dp)
            .clip(shape).background(colors.surface.copy(alpha = .78f))
            .border(.7.dp, colors.onSurface.copy(alpha = .20f), shape)
            .padding(4.dp).selectableGroup()) {
            val itemWidth = maxWidth / icons.size
            val step = with(LocalDensity.current) { itemWidth.toPx() }.coerceAtLeast(1f)
            val visualIndex = liquidNavIndex(position, icons.size)
            val shader = remember { if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(LENS_SHADER) }.getOrNull() else null }
            Box(Modifier.width(itemWidth).fillMaxHeight().graphicsLayer { translationX = itemWidth.toPx() * (if (dragging) target else settledPosition).coerceIn(0f, (icons.size - 1).toFloat()); scaleX = stretch; scaleY = 1f - (stretch - 1f) * .45f }
                .clip(shape)) {
                Canvas(Modifier.fillMaxSize()) {
                    val corner = CornerRadius(size.height / 2)
                    drawRoundRect(Brush.linearGradient(listOf(colors.primary.copy(alpha = .20f), colors.surface.copy(alpha = .10f), colors.primary.copy(alpha = .12f))), cornerRadius = corner)
                    if (Build.VERSION.SDK_INT >= 33 && shader != null) {
                        shader.setFloatUniform("resolution", size.width, size.height)
                        drawRoundRect(ShaderBrush(shader), cornerRadius = corner)
                    } else {
                        drawRoundRect(Brush.radialGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .13f), Color.White.copy(alpha = .22f)), center = center, radius = size.width * .55f), cornerRadius = corner)
                    }
                    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .48f), Color.Transparent, Color.White.copy(alpha = .25f))), cornerRadius = corner, style = androidx.compose.ui.graphics.drawscope.Stroke(.7.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxSize().pointerInput(step, icons.size) {
                detectHorizontalDragGestures(
                    onDragStart = { target = latestPosition; dragging = true },
                    onDragCancel = { dragging = false; target = latestSelected.toFloat() },
                    onDragEnd = {
                        val next = liquidNavIndex(target, icons.size)
                        dragging = false; target = next.toFloat()
                        if (next != latestSelected) currentSelect(next, false)
                    }
                ) { change, delta ->
                    change.consume()
                    val previous = liquidNavIndex(target, icons.size)
                    target = (target + delta / step).coerceIn(0f, (icons.size - 1).toFloat())
                    if (previous != liquidNavIndex(target, icons.size)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }) {
                icons.forEachIndexed { index, icon ->
                    val scale by animateFloatAsState(if (visualIndex == index) 1.12f else 1f, tween(240), label = "Icon scale")
                    Box(Modifier.weight(1f).fillMaxHeight().selectable(selected = visualIndex == index, role = Role.Tab, onClick = {
                        if (index != selectedIndex) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        target = index.toFloat()
                        currentSelect(index, true)
                    }), contentAlignment = Alignment.Center) {
                        val tint = if (visualIndex == index) colors.primary else colors.onSurfaceVariant
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(icon, contentDescription = null, tint = tint,
                                modifier = Modifier.size(22.dp).graphicsLayer { scaleX = scale; scaleY = scale })
                            androidx.compose.material3.Text(labels[index], color = tint,
                                style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

// Procedural optical rim: no background texture is sampled by this shader.
private const val LENS_SHADER = """
uniform float2 resolution;
half4 main(float2 p) {
    float2 q = abs(p - resolution * 0.5);
    float radius = resolution.y * 0.5;
    float d = radius - length(float2(max(q.x - (resolution.x * 0.5 - radius), 0.0), q.y));
    float inner = exp(-pow((d - 5.0) / 3.8, 2.0));
    float rim = exp(-pow((d - 1.4) / 1.2, 2.0));
    float light = clamp(0.5 + (resolution.y * 0.5 - p.y) / resolution.y, 0.0, 1.0);
    float a = clamp(inner * 0.15 + rim * 0.22, 0.0, 1.0);
    half3 tint = mix(half3(0.08, 0.13, 0.19), half3(0.92, 0.98, 1.0), half(light));
    return half4(tint * half(a), half(a));
}
"""
