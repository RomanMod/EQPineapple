package com.example.service

import com.example.model.EqBand
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Pure-Kotlin DSP math helper shared by DynamicsProcessingEngine and legacy Equalizer.
 * Keeps all cutoff frequencies strictly ascending and safely below Nyquist (20 kHz),
 * so Android's DynamicsProcessing never rejects our 1 Hz – 32 kHz user curves.
 */
object DspCurveCalculator {

    const val MIN_SAFE_HZ = 20f
    const val MAX_SAFE_HZ = 20000f
    const val MAX_BASS_BOOST_DB = 10f

    /**
     * 16 upper-edge cutoff frequencies (Hz) for Android DynamicsProcessing PreEq.
     * Strictly ascending and safely below 22.05 kHz Nyquist for 44.1 / 48 kHz output mixes.
     */
    val CUTOFF_FREQS_16 = floatArrayOf(
        32f, 64f, 100f, 160f, 250f, 400f, 630f, 1000f,
        1600f, 2500f, 4000f, 6300f, 8000f, 12000f, 16000f, 20000f
    )

    /**
     * 10-band fallback cutoff frequencies if an OEM HAL rejects 16 bands.
     */
    val CUTOFF_FREQS_10 = floatArrayOf(
        45f, 90f, 180f, 360f, 720f, 1400f, 2800f, 5600f, 11200f, 20000f
    )

    /**
     * Geometric center frequency for band [index] given upper-edge [cutoffs].
     */
    fun bandCenterFreqHz(index: Int, cutoffs: FloatArray): Float {
        val low = if (index == 0) MIN_SAFE_HZ else cutoffs[index - 1]
        val high = cutoffs[index]
        return sqrt(low * high)
    }

    /**
     * Logarithmic interpolation of gain (dB) for any frequency between 1 Hz and 32 kHz.
     */
    fun interpolateGainAtFreq(targetFreqHz: Float, bands: List<EqBand>): Float {
        if (bands.isEmpty()) return 0f
        if (targetFreqHz <= bands.first().freqHz) return bands.first().gainDb
        if (targetFreqHz >= bands.last().freqHz) return bands.last().gainDb

        for (i in 0 until bands.size - 1) {
            val b1 = bands[i]
            val b2 = bands[i + 1]
            if (targetFreqHz in b1.freqHz..b2.freqHz) {
                val logF1 = ln(b1.freqHz.coerceAtLeast(0.5f).toDouble())
                val logF2 = ln(b2.freqHz.coerceAtLeast(0.5f).toDouble())
                val denom = logF2 - logF1
                if (denom <= 0.0) return b1.gainDb
                val logTarget = ln(targetFreqHz.coerceAtLeast(0.5f).toDouble())
                val t = ((logTarget - logF1) / denom).toFloat().coerceIn(0f, 1f)
                return b1.gainDb + t * (b2.gainDb - b1.gainDb)
            }
        }
        return bands.last().gainDb
    }

    /**
     * Smooth low-shelf bass boost curve (in dB) applied in DynamicsProcessing PreEq
     * so Bass Boost is clearly audible on TikTok & YouTube even when legacy HAL BassBoost is ignored.
     */
    fun calculateBassBoostShelfDb(freqHz: Float, bassBoostPercent: Int): Float {
        val amount = bassBoostPercent.coerceIn(0, 100) / 100f
        if (amount <= 0f) return 0f
        val maxBoost = amount * MAX_BASS_BOOST_DB
        return when {
            freqHz <= 64f -> maxBoost
            freqHz <= 125f -> {
                val t = (freqHz - 64f) / (125f - 64f)
                maxBoost * (1f - 0.35f * t)
            }
            freqHz <= 250f -> {
                val t = (freqHz - 125f) / (250f - 125f)
                maxBoost * 0.65f * (1f - t)
            }
            else -> 0f
        }
    }

    /**
     * Computes per-band gain (dB) for DynamicsProcessing PreEq, combining the user EQ curve
     * and optional bass boost shelf.
     */
    fun computeDpBandGains(
        cutoffs: FloatArray,
        bands: List<EqBand>,
        bassBoostPercent: Int
    ): FloatArray {
        return FloatArray(cutoffs.size) { i ->
            val center = bandCenterFreqHz(i, cutoffs)
            val eqGain = interpolateGainAtFreq(center, bands)
            val bassShelf = calculateBassBoostShelfDb(center, bassBoostPercent)
            (eqGain + bassShelf).coerceIn(-20f, 20f)
        }
    }

    /**
     * Combines Master Gain and Preamp into a single input gain (dB) for DynamicsProcessing.
     */
    fun computeTotalInputGainDb(masterGainDb: Float, preampDb: Float): Float {
        return (masterGainDb + preampDb).coerceIn(-24f, 20f)
    }

    /**
     * Splits requested gain across DynamicsProcessing (attenuation <= 0 dB) and
     * global LoudnessEnhancer(0) (positive boost >= 0 dB) to prevent double-boosting
     * while ensuring boost works even when players like AIMP bypass DP on session 0.
     */
    data class SplitGain(
        val dpInputGainDb: Float,
        val loudnessBoostMb: Int,
        val effectiveBoostDb: Float
    )

    fun computeGlobalSplitGain(
        masterGainDb: Float,
        preampDb: Float,
        useSystemVolumeMode: Boolean
    ): SplitGain {
        val remainingGainDb = if (useSystemVolumeMode) {
            // In system volume mode, masterGainDb <= 0 dB is handled by STREAM_MUSIC directly.
            (masterGainDb.coerceAtLeast(0f) + preampDb).coerceIn(-24f, 20f)
        } else {
            computeTotalInputGainDb(masterGainDb, preampDb)
        }

        return if (remainingGainDb >= 0f) {
            SplitGain(
                dpInputGainDb = 0f,
                loudnessBoostMb = (remainingGainDb * 100f).toInt().coerceIn(0, 2000),
                effectiveBoostDb = remainingGainDb
            )
        } else {
            SplitGain(
                dpInputGainDb = remainingGainDb,
                loudnessBoostMb = 0,
                effectiveBoostDb = 0f
            )
        }
    }

    /**
     * Maps master gain in [-24..0] dB to Android STREAM_MUSIC index [0..maxVolume].
     */
    fun gainDbToStreamVolumeIndex(gainDb: Float, maxVolume: Int): Int {
        if (maxVolume <= 0) return 0
        val ratio = ((gainDb.coerceIn(-24f, 0f) + 24f) / 24f).coerceIn(0f, 1f)
        return Math.round(ratio * maxVolume).coerceIn(0, maxVolume)
    }

    /**
     * Maps Android STREAM_MUSIC index [0..maxVolume] to [-24..0] dB (0.5 dB step)
     * so turning on system volume mode never causes a sudden volume jump.
     */
    fun streamVolumeIndexToGainDb(volume: Int, maxVolume: Int): Float {
        if (maxVolume <= 0) return 0f
        val ratio = (volume.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
        val rawDb = -24f * (1f - ratio)
        return (Math.round(rawDb * 2f) / 2f).coerceIn(-24f, 0f)
    }
}
