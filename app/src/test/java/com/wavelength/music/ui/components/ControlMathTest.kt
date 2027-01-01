package com.wavelength.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos

class ControlMathTest {
    @Test fun normalizeSignedAndEmptyRanges() {
        assertEquals(.5f, controlFraction(0f, -1500f..1500f), .0001f)
        assertEquals(0f, controlFraction(1f, 0f..0f), 0f)
        assertEquals(1f, controlFraction(201f, 100f..200f), 0f)
    }

    @Test fun nudgeClampsAndSnapsToAvailableStops() {
        assertEquals(100f, adjustControl(101f, -25f, 100f..1000f, 0), 0f)
        assertEquals(200f, adjustControl(200f, 1f, 100f..200f, 0), 0f)
        assertEquals(192f, adjustControl(128f, 64f, 0f..1024f, 15), 0f)
        assertEquals(7000f, adjustControl(8000f, -1000f, 0f..8000f, 7), 0f)
    }

    @Test fun glassSeekFollowsArcAndClampsBeyondEndpoints() {
        for (i in 0..100) {
            val fraction = i / 100f
            val x = (180 * (1 + cos(Math.toRadians(202.0 + 136 * fraction)))).toFloat()
            assertEquals(fraction, glassFraction(x, 360f), .0001f)
        }
        assertEquals(0f, glassFraction(-25f, 360f), 0f)
        assertEquals(1f, glassFraction(400f, 360f), 0f)
        assertEquals(0f, glassFraction(0f, 0f), 0f)
    }
}
