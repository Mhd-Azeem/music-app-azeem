package com.wavelength.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Composable
internal fun MusicSwitch(
    checked: Boolean, onCheckedChange: (Boolean) -> Unit, label: String, enabled: Boolean = true
) {
    val palette = MaterialTheme.colorScheme
    val accent = palette.primary
    val ink = if (accent.luminance() > .38f) Color(0xFF102027) else Color.White
    Switch(
        checked = checked, onCheckedChange = onCheckedChange, enabled = enabled,
        modifier = Modifier.semantics { contentDescription = label },
        thumbContent = {
            Icon(if (checked) Icons.Filled.Check else Icons.Filled.Remove, null, Modifier.size(15.dp))
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = ink, checkedIconColor = accent, checkedTrackColor = accent,
            checkedBorderColor = Color.Transparent, uncheckedThumbColor = palette.onSurfaceVariant,
            uncheckedIconColor = palette.surface, uncheckedTrackColor = palette.surfaceVariant,
            uncheckedBorderColor = palette.onSurface.copy(alpha = .34f)
        )
    )
}

@Composable
internal fun ControlValue(text: String, enabled: Boolean = true) {
    val tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(text, style = MaterialTheme.typography.labelLarge, color = tint,
        modifier = Modifier.background(tint.copy(alpha = .13f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicSlider(
    value: Float, onValueChange: (Float) -> Unit,
    label: String, readout: String,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0, enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    val source = remember { MutableInteractionSource() }
    val drag by source.collectIsDraggedAsState()
    val press by source.collectIsPressedAsState()
    val emphasis = animateFloatAsState(if (drag || press) 1f else 0f, tween(125), label = "Slider touch")
    val fraction = controlFraction(value, valueRange)
    val interactive = enabled && valueRange.endInclusive > valueRange.start
    val foreground = if (interactive) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = if (interactive) .22f else .11f)
    val ink = if (accent.luminance() > .38f) Color(0xFF12202A) else Color.White
    Slider(
        value = value.coerceIn(valueRange), onValueChange = onValueChange,
        modifier = modifier.heightIn(min = 48.dp).semantics {
            contentDescription = label
            stateDescription = readout
        },
        enabled = interactive, interactionSource = source, steps = steps,
        valueRange = valueRange, onValueChangeFinished = onValueChangeFinished,
        thumb = {
            Canvas(Modifier.size(24.dp)) {
                val radius = (8f + 2f * emphasis.value).dp.toPx()
                drawCircle(foreground.copy(alpha = .16f * emphasis.value), radius + 5.dp.toPx())
                drawCircle(foreground, radius)
                if (interactive) drawCircle(ink, 2.5.dp.toPx())
            }
        },
        track = {
            Canvas(Modifier.fillMaxWidth().height(10.dp).graphicsLayer {
                scaleX = if (rtl) -1f else 1f
            }) {
                val stroke = (5f + emphasis.value * 2f).dp.toPx()
                val y = center.y
                drawLine(rail, Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Round)
                drawLine(foreground, Offset(0f, y), Offset(size.width * fraction, y), stroke, StrokeCap.Round)
                if (steps > 0) for (i in 0..(steps + 1)) {
                    val point = i.toFloat() / (steps + 1)
                    drawCircle(if (point <= fraction) ink.copy(alpha = .65f) else Color.White.copy(alpha = .68f),
                        1.25.dp.toPx(), Offset(point * size.width, y))
                }
            }
        }
    )
}

@Composable
internal fun SettingSlider(
    label: String, readout: String, increment: Float,
    value: Float, onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>, steps: Int = 0, enabled: Boolean = true
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
        ControlValue(readout, enabled)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(enabled = enabled && value > valueRange.start, onClick = {
            onValueChange(adjustControl(value, -increment, valueRange, steps))
        }) { Icon(Icons.Filled.Remove, "Decrease $label", Modifier.size(20.dp)) }
        MusicSlider(value, onValueChange, label, readout, Modifier.weight(1f), valueRange, steps, enabled)
        IconButton(enabled = enabled && value < valueRange.endInclusive, onClick = {
            onValueChange(adjustControl(value, increment, valueRange, steps))
        }) { Icon(Icons.Filled.Add, "Increase $label", Modifier.size(20.dp)) }
    }
}
