package com.wavelength.music.ui.components

import kotlin.math.acos
import kotlin.math.roundToInt

internal fun controlFraction(value: Float, range: ClosedFloatingPointRange<Float>): Float {
    val span = range.endInclusive - range.start
    if (span <= 0f || !value.isFinite()) return 0f
    return ((value - range.start) / span).coerceIn(0f, 1f)
}

internal fun adjustControl(value: Float, delta: Float, range: ClosedFloatingPointRange<Float>, steps: Int): Float {
    val next = (value + delta).coerceIn(range)
    if (steps <= 0) return next
    val intervals = steps + 1
    val index = (controlFraction(next, range) * intervals).roundToInt()
    return range.start + (range.endInclusive - range.start) * index / intervals
}

// Invert the x-coordinate of the upper ellipse so the handle stays under the finger.
internal fun glassFraction(x: Float, width: Float): Float {
    if (width <= 0f || !x.isFinite()) return 0f
    val degrees = Math.toDegrees(acos((1.0 - 2.0 * x / width).coerceIn(-1.0, 1.0)))
    return ((degrees - 22.0) / 136.0).toFloat().coerceIn(0f, 1f)
}
