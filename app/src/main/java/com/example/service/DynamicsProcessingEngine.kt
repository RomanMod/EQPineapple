package com.example.service

import android.media.audiofx.DynamicsProcessing
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.example.model.EqBand
import kotlin.math.abs

/**
 * Modern Android 9+ (API 28–36) multi-band equalizer + preamp + master gain + limiter engine.
 * Works directly on global output mix (session 0) so apps that do NOT broadcast
 * ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION — such as TikTok, YouTube, Instagram, Chrome,
 * and games — are properly processed on modern devices where legacy Equalizer(0) is bypassed.
 */
@RequiresApi(Build.VERSION_CODES.P)
class DynamicsProcessingEngine private constructor(
    val sessionId: Int,
    private val effect: DynamicsProcessing,
    val cutoffs: FloatArray,
    val bandCount: Int,
    val channelCount: Int,
    private val onControlChanged: (Boolean) -> Unit,
    private val onEnableChanged: (Boolean) -> Unit
) {

    @Volatile
    private var controlGranted: Boolean = try {
        effect.hasControl()
    } catch (_: Throwable) {
        true
    }

    private var lastInputGainDb: Float? = null
    private var lastBandGains: FloatArray? = null
    private var lastLimiterEnabled: Boolean? = null
    private var lastEnabled: Boolean? = null

    init {
        try {
            effect.setControlStatusListener { _, hasControl ->
                controlGranted = hasControl
                if (!hasControl) invalidateCache()
                Log.d(TAG, "DynamicsProcessing (session=$sessionId) control=$hasControl")
                onControlChanged(hasControl)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "setControlStatusListener warning: ${e.message}")
        }

        try {
            effect.setEnableStatusListener { _, enabled ->
                if (!enabled) lastEnabled = false
                Log.d(TAG, "DynamicsProcessing (session=$sessionId) enabled=$enabled")
                onEnableChanged(enabled)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "setEnableStatusListener warning: ${e.message}")
        }
    }

    private fun invalidateCache() {
        lastInputGainDb = null
        lastBandGains = null
        lastLimiterEnabled = null
        lastEnabled = null
    }

    fun hasControl(): Boolean {
        return try {
            effect.hasControl()
        } catch (_: Throwable) {
            controlGranted
        }
    }

    fun isEffectEnabled(): Boolean {
        return try {
            effect.enabled
        } catch (_: Throwable) {
            false
        }
    }

    fun setEnabled(enabled: Boolean): Boolean {
        return try {
            effect.enabled = enabled
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to set DynamicsProcessing enabled=$enabled (session=$sessionId): ${e.message}")
            false
        }
    }

    /**
     * Applies full EQ curve, bass boost shelf, master gain, preamp, and safety limiter.
     */
    fun applyState(
        bands: List<EqBand>,
        masterGainDb: Float,
        preampDb: Float,
        bassBoostPercent: Int,
        enabled: Boolean,
        overrideInputGainDb: Float? = null,
        effectiveBoostDbForLimiter: Float? = null,
        force: Boolean = false
    ): Boolean {
        return try {
            val totalInputGainDb = (overrideInputGainDb ?: DspCurveCalculator.computeTotalInputGainDb(masterGainDb, preampDb))
                .coerceIn(-24f, 20f)
            val prevInput = lastInputGainDb
            if (force || prevInput == null || abs(prevInput - totalInputGainDb) > 0.001f) {
                effect.setInputGainAllChannelsTo(totalInputGainDb)
                lastInputGainDb = totalInputGainDb
            }

            val bandGains = DspCurveCalculator.computeDpBandGains(
                cutoffs = cutoffs,
                bands = bands,
                bassBoostPercent = bassBoostPercent
            )
            if (force || !gainsEqual(lastBandGains, bandGains)) {
                val preEq = DynamicsProcessing.Eq(true, true, bandCount)
                for (i in 0 until bandCount) {
                    preEq.setBand(
                        i,
                        DynamicsProcessing.EqBand(true, cutoffs[i], bandGains[i])
                    )
                }
                effect.setPreEqAllChannelsTo(preEq)
                lastBandGains = bandGains
            }

            // Activate gentle peak limiter when user boosts gain (even via LoudnessEnhancer) or bass
            val maxBandBoost = bandGains.maxOrNull() ?: 0f
            val boostCheckDb = effectiveBoostDbForLimiter ?: totalInputGainDb
            val shouldLimit = boostCheckDb > 0.5f || maxBandBoost > 3f
            if (force || lastLimiterEnabled != shouldLimit) {
                val limiter = DynamicsProcessing.Limiter(
                    true,       // inUse
                    shouldLimit,// enabled
                    0,          // linkGroup (stereo linked so image doesn't shift)
                    2f,         // attackTime ms
                    60f,        // releaseTime ms
                    10f,        // ratio
                    -0.5f,      // threshold dB
                    0f          // postGain dB
                )
                effect.setLimiterAllChannelsTo(limiter)
                lastLimiterEnabled = shouldLimit
            }

            if (force || lastEnabled != enabled) {
                effect.enabled = enabled
                lastEnabled = enabled
            }
            true
        } catch (e: Throwable) {
            invalidateCache()
            Log.e(TAG, "Failed to apply DynamicsProcessing state (session=$sessionId): ${e.message}")
            false
        }
    }

    private fun gainsEqual(a: FloatArray?, b: FloatArray): Boolean {
        if (a == null || a.size != b.size) return false
        for (i in a.indices) {
            if (abs(a[i] - b[i]) > 0.001f) return false
        }
        return true
    }

    fun release() {
        try {
            effect.release()
        } catch (_: Throwable) {}
    }

    companion object {
        private const val TAG = "DynamicsProcEngine"

        // Try highest priority first so OEM enhancers (Dolby/SoundAlive/Mi Sound) don't steal control.
        private val PRIORITY_CANDIDATES = intArrayOf(Int.MAX_VALUE, 100000, 10000, 0)
        private val CHANNEL_CANDIDATES = intArrayOf(2, 1)

        fun create(
            sessionId: Int,
            onControlChanged: (Boolean) -> Unit = {},
            onEnableChanged: (Boolean) -> Unit = {}
        ): DynamicsProcessingEngine? {
            val cutoffCandidates = listOf(
                DspCurveCalculator.CUTOFF_FREQS_16,
                DspCurveCalculator.CUTOFF_FREQS_10
            )

            for (cutoffs in cutoffCandidates) {
                for (channels in CHANNEL_CANDIDATES) {
                    for (priority in PRIORITY_CANDIDATES) {
                        try {
                            val config = DynamicsProcessing.Config.Builder(
                                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                                channels,
                                true,           // preEqInUse
                                cutoffs.size,   // preEqBandCount
                                false,          // mbcInUse
                                0,              // mbcBandCount
                                false,          // postEqInUse
                                0,              // postEqBandCount
                                true            // limiterInUse
                            ).build()

                            val dp = DynamicsProcessing(priority, sessionId, config)
                            Log.d(
                                TAG,
                                "Created DynamicsProcessing on session=$sessionId " +
                                    "(bands=${cutoffs.size}, ch=$channels, priority=$priority, hasControl=${dp.hasControl()})"
                            )
                            return DynamicsProcessingEngine(
                                sessionId = sessionId,
                                effect = dp,
                                cutoffs = cutoffs,
                                bandCount = cutoffs.size,
                                channelCount = channels,
                                onControlChanged = onControlChanged,
                                onEnableChanged = onEnableChanged
                            )
                        } catch (e: Throwable) {
                            Log.w(
                                TAG,
                                "DP attempt failed (session=$sessionId, bands=${cutoffs.size}, ch=$channels, p=$priority): ${e.message}"
                            )
                        }
                    }
                }
            }
            return null
        }
    }
}
