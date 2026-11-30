package com.wavelength.music.ui.navigation
import org.junit.Assert.assertEquals
import org.junit.Test
class LiquidNavigationTest {
 @Test fun nearestTabAndBounds() {
  assertEquals(0, liquidNavIndex(-1f, 3))
  assertEquals(1, liquidNavIndex(.6f, 3))
  assertEquals(2, liquidNavIndex(1.6f, 3))
  assertEquals(2, liquidNavIndex(9f, 3))
  assertEquals(0, liquidNavIndex(Float.NaN, 3))
 }
}
