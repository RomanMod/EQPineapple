package com.example

import com.example.model.BandCategory
import com.example.model.create40Bands
import com.example.model.createDefaultBands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fast JVM unit tests for Pro EQ business logic, model structures, and algorithms.
 */
class ExampleUnitTest {

  @Test
  fun `verify 16 frequency bands from 1 Hz to 32 kHz`() {
    val bands = createDefaultBands()
    assertEquals(16, bands.size)
    assertEquals(1f, bands.first().freqHz)
    assertEquals(32000f, bands.last().freqHz)
  }

  @Test
  fun `verify 40 ultra-precision frequency bands from 1 Hz to 32 kHz`() {
    val bands = create40Bands()
    assertEquals(40, bands.size)
    assertEquals(1f, bands.first().freqHz)
    assertEquals(32000f, bands.last().freqHz)
  }

  @Test
  fun `verify band categories coverage`() {
    val bands16 = createDefaultBands()
    val categories = bands16.map { it.category }.toSet()
    assertTrue(categories.contains(BandCategory.SUB_INFRA))
    assertTrue(categories.contains(BandCategory.BASS))
    assertTrue(categories.contains(BandCategory.MID))
    assertTrue(categories.contains(BandCategory.TREBLE))
    assertTrue(categories.contains(BandCategory.ULTRA))
  }
}
