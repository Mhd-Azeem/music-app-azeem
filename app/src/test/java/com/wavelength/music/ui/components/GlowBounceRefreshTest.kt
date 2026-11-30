package com.wavelength.music.ui.components

import org.junit.Assert.*
import org.junit.Test

class GlowBounceRefreshTest {
    @Test fun indicatorDisappearsAtRest() {
        assertFalse(showGlowRefresh(false, 0f))
        assertFalse(showGlowRefresh(false, 0.0001f))
        assertTrue(showGlowRefresh(false, 0.5f))
        assertTrue(showGlowRefresh(true, 0f))
    }
    @Test fun bounceIsBoundedAndStaggered() {
        for (i in 0..100) for (dot in 0..2) {
            assertTrue(glowBounceHeight(i / 100f, dot) in 0f..1f)
        }
        assertEquals(1f, glowBounceHeight(0.3f, 0), 0.001f)
        assertNotEquals(glowBounceHeight(0.3f, 0), glowBounceHeight(0.3f, 2))
    }
}
