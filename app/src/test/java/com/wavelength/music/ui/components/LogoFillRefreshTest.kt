package com.wavelength.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class LogoFillRefreshTest {
    @Test fun fillIsClampedToGestureRange() {
        assertEquals(0f, logoFillFraction(-1f), 0f)
        assertEquals(0.5f, logoFillFraction(0.5f), 0f)
        assertEquals(1f, logoFillFraction(2f), 0f)
    }
}
