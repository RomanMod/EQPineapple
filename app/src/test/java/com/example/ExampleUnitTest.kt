package com.example

import com.example.model.BandCategory
import com.example.model.create40Bands
import com.example.model.createDefaultBands
import com.example.service.DspCurveCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fast JVM unit tests for EQPineapple business logic, model structures, and DSP algorithms.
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

  @Test
  fun `verify DynamicsProcessing cutoff frequencies are safe and strictly ascending`() {
    listOf(DspCurveCalculator.CUTOFF_FREQS_16, DspCurveCalculator.CUTOFF_FREQS_10).forEach { cutoffs ->
      assertTrue(cutoffs.isNotEmpty())
      assertTrue(cutoffs.first() >= DspCurveCalculator.MIN_SAFE_HZ)
      assertTrue(cutoffs.last() <= DspCurveCalculator.MAX_SAFE_HZ)
      for (i in 1 until cutoffs.size) {
        assertTrue(
          "Cutoff at index $i (${cutoffs[i]}) must exceed previous (${cutoffs[i - 1]})",
          cutoffs[i] > cutoffs[i - 1]
        )
      }
    }
  }

  @Test
  fun `verify logarithmic interpolation endpoints and midpoint`() {
    val bands = createDefaultBands().map { band ->
      when {
        band.freqHz <= 100f -> band.copy(gainDb = -6f)
        band.freqHz >= 1000f -> band.copy(gainDb = 6f)
        else -> band.copy(gainDb = 0f)
      }
    }
    assertEquals(-6f, DspCurveCalculator.interpolateGainAtFreq(0.5f, bands), 0.001f)
    assertEquals(6f, DspCurveCalculator.interpolateGainAtFreq(48000f, bands), 0.001f)

    // Simple 2-band check: geometric midpoint of 100 Hz (0 dB) and 10000 Hz (10 dB) is 1000 Hz (5 dB)
    val twoBands = listOf(
      bands.first().copy(id = 0, freqHz = 100f, gainDb = 0f),
      bands.last().copy(id = 1, freqHz = 10000f, gainDb = 10f)
    )
    assertEquals(5f, DspCurveCalculator.interpolateGainAtFreq(1000f, twoBands), 0.01f)
  }

  @Test
  fun `verify bass boost low-shelf curve`() {
    assertEquals(0f, DspCurveCalculator.calculateBassBoostShelfDb(40f, 0), 0.001f)
    assertEquals(10f, DspCurveCalculator.calculateBassBoostShelfDb(40f, 100), 0.001f)
    assertEquals(6.5f, DspCurveCalculator.calculateBassBoostShelfDb(125f, 100), 0.01f)
    assertEquals(0f, DspCurveCalculator.calculateBassBoostShelfDb(300f, 100), 0.001f)
    assertEquals(0f, DspCurveCalculator.calculateBassBoostShelfDb(2000f, 100), 0.001f)
  }

  @Test
  fun `verify computeDpBandGains and computeTotalInputGainDb clamping`() {
    val boosted = createDefaultBands().map { it.copy(gainDb = 15f) }
    val gains = DspCurveCalculator.computeDpBandGains(DspCurveCalculator.CUTOFF_FREQS_16, boosted, 100)
    assertEquals(16, gains.size)
    gains.forEach { g ->
      assertTrue("Gain $g should be clamped to [-20, 20]", g in -20f..20f)
    }
    assertEquals(20f, DspCurveCalculator.computeTotalInputGainDb(20f, 12f), 0.001f)
    assertEquals(-24f, DspCurveCalculator.computeTotalInputGainDb(-24f, -12f), 0.001f)
    assertEquals(3f, DspCurveCalculator.computeTotalInputGainDb(5f, -2f), 0.001f)
  }

  @Test
  fun `verify global split gain prevents double boosting and double attenuation`() {
    // DSP mode: positive boost goes exclusively to LoudnessEnhancer(0), DP stays at 0 dB
    val boostSplit = DspCurveCalculator.computeGlobalSplitGain(8f, 2f, useSystemVolumeMode = false)
    assertEquals(0f, boostSplit.dpInputGainDb, 0.001f)
    assertEquals(1000, boostSplit.loudnessBoostMb)
    assertEquals(10f, boostSplit.effectiveBoostDb, 0.001f)

    // DSP mode: negative attenuation goes exclusively to DP, LoudnessEnhancer stays at 0 mB
    val cutSplit = DspCurveCalculator.computeGlobalSplitGain(-10f, 0f, useSystemVolumeMode = false)
    assertEquals(-10f, cutSplit.dpInputGainDb, 0.001f)
    assertEquals(0, cutSplit.loudnessBoostMb)
    assertEquals(0f, cutSplit.effectiveBoostDb, 0.001f)

    // System volume mode: masterGain <= 0 dB is handled by STREAM_MUSIC, so DP stays at 0 dB
    val sysCutSplit = DspCurveCalculator.computeGlobalSplitGain(-12f, 0f, useSystemVolumeMode = true)
    assertEquals(0f, sysCutSplit.dpInputGainDb, 0.001f)
    assertEquals(0, sysCutSplit.loudnessBoostMb)

    // System volume mode: positive masterGain boosts via LoudnessEnhancer(0)
    val sysBoostSplit = DspCurveCalculator.computeGlobalSplitGain(6f, 0f, useSystemVolumeMode = true)
    assertEquals(0f, sysBoostSplit.dpInputGainDb, 0.001f)
    assertEquals(600, sysBoostSplit.loudnessBoostMb)
  }

  @Test
  fun `verify STREAM_MUSIC volume mapping round trip`() {
    assertEquals(0, DspCurveCalculator.gainDbToStreamVolumeIndex(-24f, 15))
    assertEquals(15, DspCurveCalculator.gainDbToStreamVolumeIndex(0f, 15))
    assertEquals(8, DspCurveCalculator.gainDbToStreamVolumeIndex(-12f, 15))
    assertEquals(-24f, DspCurveCalculator.streamVolumeIndexToGainDb(0, 15), 0.001f)
    assertEquals(0f, DspCurveCalculator.streamVolumeIndexToGainDb(15, 15), 0.001f)
    assertEquals(-12f, DspCurveCalculator.streamVolumeIndexToGainDb(8, 16), 0.001f)
  }
}
