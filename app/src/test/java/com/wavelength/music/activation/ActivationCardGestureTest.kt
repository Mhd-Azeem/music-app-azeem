package com.wavelength.music.activation
import org.junit.Assert.*
import org.junit.Test
class ActivationCardGestureTest {
    @Test fun swipeBothDirections() {
        assertTrue(shouldSwitchActivationCard(60f, 48f, false))
        assertTrue(shouldSwitchActivationCard(-60f, 48f, false))
    }
    @Test fun shortOrBusySwipeDoesNotSwitch() {
        assertFalse(shouldSwitchActivationCard(20f, 48f, false))
        assertFalse(shouldSwitchActivationCard(80f, 48f, true))
        assertFalse(shouldSwitchActivationCard(80f, 0f, false))
    }
}
