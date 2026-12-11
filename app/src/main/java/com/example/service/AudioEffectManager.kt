package com.example.service

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.util.Log
import com.example.model.EqBand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.sin

/**
 * Holder for complete audio effect rack assigned to an external app's audio session.
 * Essential for apps like Spotify and AIMP that run dedicated AudioTracks.
 */
data class SessionAudioEffects(
    val sessionId: Int,
    val packageName: String?,
    val equalizer: Equalizer?,
    val bassBoost: BassBoost?,
    val virtualizer: Virtualizer?,
    val loudnessEnhancer: LoudnessEnhancer?
) {
    fun release() {
        try { equalizer?.release() } catch (_: Throwable) {}
        try { bassBoost?.release() } catch (_: Throwable) {}
        try { virtualizer?.release() } catch (_: Throwable) {}
        try { loudnessEnhancer?.release() } catch (_: Throwable) {}
    }
}

data class EqualizerShadeStatus(
    val presetName: String = "Flat (Нейтральный)",
    val masterGainDb: Float = 0f,
    val preampDb: Float = 0f,
    val modeTitle: String = "16 полос",
    val bassBoostPercent: Int = 0,
    val virtualizerPercent: Int = 0
)

class AudioEffectManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "AudioEffectManager"

        @Volatile
        private var instance: AudioEffectManager? = null

        fun getInstance(context: Context): AudioEffectManager {
            return instance ?: synchronized(this) {
                instance ?: AudioEffectManager(context.applicationContext).also { instance = it }
            }
        }
    }

    // Global session (session 0 - handles mixed audio output across Android)
    private var globalEqualizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    // Track active third-party audio sessions (e.g. Spotify, AIMP, YouTube Music, Poweramp)
    private val activeSessions = mutableMapOf<Int, SessionAudioEffects>()

    private val _attachedApps = MutableStateFlow<List<String>>(listOf("Система (Global)"))
    val attachedApps: StateFlow<List<String>> = _attachedApps.asStateFlow()

    private var isEnabled = true
    private val _enabledFlow = MutableStateFlow(true)
    val enabledFlow: StateFlow<Boolean> = _enabledFlow.asStateFlow()

    private val _statusInfo = MutableStateFlow(EqualizerShadeStatus())
    val statusInfo: StateFlow<EqualizerShadeStatus> = _statusInfo.asStateFlow()

    private var currentBands: List<EqBand> = emptyList()
    private var masterGainDb: Float = 0f
    private var preampDb: Float = 0f
    private var bassBoostPercent: Int = 0
    private var virtualizerPercent: Int = 0

    // Speaker 2 Phase Shift & Polarity
    var phaseShiftDeg: Int = 0
        private set
    var isPhaseInverted: Boolean = false
        private set

    // Built-in Sound Generator / Audio Tester
    private var testAudioTrack: AudioTrack? = null
    private var testSoundJob: Job? = null
    private val audioScope = CoroutineScope(Dispatchers.Default)

    var isTestPlaying: Boolean = false
        private set

    var currentTestMode: TestAudioMode = TestAudioMode.OFF
        private set

    enum class TestAudioMode(val titleRu: String) {
        OFF("Выкл"),
        SWEEP_20_20K("Свип 20Гц - 20кГц"),
        SUB_60HZ("Тест Саб 60 Гц"),
        MID_1KHZ("Тест СЧ 1 кГц"),
        TREBLE_10KHZ("Тест ВЧ 10 кГц"),
        PINK_NOISE("Розовый шум")
    }

    init {
        initEffects()
    }

    @Synchronized
    fun initEffects() {
        try {
            // Global Audio Session ID = 0 applies to the system-wide mixed audio output
            if (globalEqualizer == null) {
                globalEqualizer = Equalizer(10000, 0).apply {
                    enabled = isEnabled
                }
                Log.d(TAG, "Global Equalizer initialized. Bands: ${globalEqualizer?.numberOfBands}")
            }

            if (bassBoost == null) {
                bassBoost = BassBoost(10000, 0).apply {
                    enabled = isEnabled
                }
            }

            if (virtualizer == null) {
                virtualizer = Virtualizer(10000, 0).apply {
                    enabled = isEnabled
                }
            }

            if (loudnessEnhancer == null) {
                try {
                    loudnessEnhancer = LoudnessEnhancer(0).apply {
                        enabled = isEnabled
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "LoudnessEnhancer not supported on this device/session", e)
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error initializing system audio effects: ${e.message}")
        }
    }

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        _enabledFlow.value = enabled
        try {
            globalEqualizer?.enabled = enabled
            bassBoost?.enabled = enabled
            virtualizer?.enabled = enabled
            loudnessEnhancer?.enabled = enabled

            activeSessions.values.forEach { s ->
                try { s.equalizer?.enabled = enabled } catch (_: Throwable) {}
                try { s.bassBoost?.enabled = enabled } catch (_: Throwable) {}
                try { s.virtualizer?.enabled = enabled } catch (_: Throwable) {}
                try { s.loudnessEnhancer?.enabled = enabled } catch (_: Throwable) {}
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error toggling equalizer enabled state: ${e.message}")
        }
    }

    fun isEnabled(): Boolean = isEnabled

    fun updateShadeStatus(
        presetName: String,
        masterGainDb: Float,
        preampDb: Float,
        modeTitle: String,
        bassBoostPercent: Int,
        virtualizerPercent: Int
    ) {
        _statusInfo.value = EqualizerShadeStatus(
            presetName = presetName,
            masterGainDb = masterGainDb,
            preampDb = preampDb,
            modeTitle = modeTitle,
            bassBoostPercent = bassBoostPercent,
            virtualizerPercent = virtualizerPercent
        )
    }

    /**
     * Map the professional frequency points (1 Hz to 32 kHz) to the hardware bands.
     */
    @Synchronized
    fun applyBands(bands: List<EqBand>) {
        currentBands = bands
        applyBandsToEqualizer(globalEqualizer, bands)
        activeSessions.values.forEach { s ->
            applyBandsToEqualizer(s.equalizer, bands)
        }
    }

    private fun applyBandsToEqualizer(eq: Equalizer?, bands: List<EqBand>) {
        if (eq == null || bands.isEmpty()) return
        try {
            val numHwBands = eq.numberOfBands.toInt()
            val minRange = eq.bandLevelRange?.get(0)?.toInt() ?: -1500
            val maxRange = eq.bandLevelRange?.get(1)?.toInt() ?: 1500

            for (i in 0 until numHwBands) {
                val hwCenterFreqMilliHz = eq.getCenterFreq(i.toShort())
                val hwCenterFreqHz = hwCenterFreqMilliHz / 1000f

                // Interpolate gain in dB from user curve at this center frequency
                // If masterGainDb is negative, it cuts overall system volume
                val baseDb = interpolateGainAtFreq(hwCenterFreqHz, bands)
                val targetDb = baseDb + (if (masterGainDb < 0f) masterGainDb else 0f)

                // 1 dB = 100 mB
                val targetMb = (targetDb * 100f).toInt().coerceIn(minRange, maxRange)
                eq.setBandLevel(i.toShort(), targetMb.toShort())
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error setting band levels on hardware equalizer: ${e.message}")
        }
    }

    /**
     * Logarithmic interpolation of gain for any frequency f between 1 Hz and 32 kHz.
     */
    fun interpolateGainAtFreq(targetFreqHz: Float, bands: List<EqBand>): Float {
        if (bands.isEmpty()) return 0f
        if (targetFreqHz <= bands.first().freqHz) return bands.first().gainDb
        if (targetFreqHz >= bands.last().freqHz) return bands.last().gainDb

        // Find surrounding bands
        for (i in 0 until bands.size - 1) {
            val b1 = bands[i]
            val b2 = bands[i + 1]
            if (targetFreqHz in b1.freqHz..b2.freqHz) {
                val logF1 = ln(b1.freqHz.toDouble())
                val logF2 = ln(b2.freqHz.toDouble())
                val logTarget = ln(targetFreqHz.toDouble())
                val t = ((logTarget - logF1) / (logF2 - logF1)).toFloat().coerceIn(0f, 1f)
                return b1.gainDb + t * (b2.gainDb - b1.gainDb)
            }
        }
        return bands.last().gainDb
    }

    @Synchronized
    fun setBassBoost(percent: Int) {
        bassBoostPercent = percent.coerceIn(0, 100)
        val strength = (bassBoostPercent * 10).toShort()
        try {
            bassBoost?.let {
                if (it.strengthSupported) {
                    it.setStrength(strength)
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error setting global bass boost: ${e.message}")
        }

        activeSessions.values.forEach { s ->
            try {
                s.bassBoost?.let {
                    if (it.strengthSupported) {
                        it.setStrength(strength)
                    }
                }
            } catch (_: Throwable) {}
        }
    }

    @Synchronized
    fun setVirtualizer(percent: Int) {
        virtualizerPercent = percent.coerceIn(0, 100)
        val strength = (virtualizerPercent * 10).toShort()
        try {
            virtualizer?.let {
                if (it.strengthSupported) {
                    it.setStrength(strength)
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error setting global virtualizer: ${e.message}")
        }

        activeSessions.values.forEach { s ->
            try {
                s.virtualizer?.let {
                    if (it.strengthSupported) {
                        it.setStrength(strength)
                    }
                }
            } catch (_: Throwable) {}
        }
    }

    @Synchronized
    fun setMasterGain(gainDb: Float) {
        masterGainDb = gainDb.coerceIn(-24f, 20f)
        applyBands(currentBands)
        updateLoudnessBoost()
    }

    @Synchronized
    fun setPreamp(preampDb: Float) {
        this.preampDb = preampDb.coerceIn(-12f, 12f)
        updateLoudnessBoost()
    }

    @Synchronized
    fun setPhaseShift(degrees: Int) {
        phaseShiftDeg = degrees.coerceIn(0, 180)
    }

    @Synchronized
    fun setPhaseInvert(inverted: Boolean) {
        isPhaseInverted = inverted
    }

    private fun applyLoudnessToEnhancer(enhancer: LoudnessEnhancer?) {
        if (enhancer == null) return
        try {
            val totalPositiveDb = (if (masterGainDb > 0f) masterGainDb else 0f) + (if (preampDb > 0f) preampDb else 0f)
            val targetMb = (totalPositiveDb * 100f).toInt().coerceIn(0, 3000)
            enhancer.setTargetGain(targetMb)
        } catch (e: Throwable) {
            Log.e(TAG, "Error setting target gain on LoudnessEnhancer: ${e.message}")
        }
    }

    private fun updateLoudnessBoost() {
        applyLoudnessToEnhancer(loudnessEnhancer)
        activeSessions.values.forEach { s ->
            applyLoudnessToEnhancer(s.loudnessEnhancer)
        }
    }

    /**
     * Attach full audio effect rack to a specific audio session broadcasted or requested
     * by music players like Spotify, AIMP, Poweramp, YouTube Music.
     */
    @Synchronized
    fun attachAudioSession(sessionId: Int, packageName: String? = null) {
        if (sessionId < 0) return
        if (sessionId == 0) {
            initEffects()
            return
        }

        if (activeSessions.containsKey(sessionId)) {
            // Already attached: sync current params
            activeSessions[sessionId]?.let { s ->
                s.equalizer?.let { applyBandsToEqualizer(it, currentBands) }
                s.bassBoost?.let { if (it.strengthSupported) it.setStrength((bassBoostPercent * 10).toShort()) }
                s.virtualizer?.let { if (it.strengthSupported) it.setStrength((virtualizerPercent * 10).toShort()) }
                applyLoudnessToEnhancer(s.loudnessEnhancer)
            }
            return
        }

        try {
            var eq: Equalizer? = null
            try {
                eq = Equalizer(10000, sessionId).apply {
                    enabled = isEnabled
                }
                if (currentBands.isNotEmpty()) {
                    applyBandsToEqualizer(eq, currentBands)
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Equalizer init warning for session $sessionId: ${e.message}")
            }

            var bb: BassBoost? = null
            try {
                bb = BassBoost(10000, sessionId).apply {
                    enabled = isEnabled
                    if (strengthSupported) {
                        setStrength((bassBoostPercent * 10).toShort())
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "BassBoost init warning for session $sessionId: ${e.message}")
            }

            var virt: Virtualizer? = null
            try {
                virt = Virtualizer(10000, sessionId).apply {
                    enabled = isEnabled
                    if (strengthSupported) {
                        setStrength((virtualizerPercent * 10).toShort())
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Virtualizer init warning for session $sessionId: ${e.message}")
            }

            var le: LoudnessEnhancer? = null
            try {
                le = LoudnessEnhancer(sessionId).apply {
                    enabled = isEnabled
                    applyLoudnessToEnhancer(this)
                }
            } catch (e: Throwable) {
                Log.w(TAG, "LoudnessEnhancer init warning for session $sessionId: ${e.message}")
            }

            activeSessions[sessionId] = SessionAudioEffects(sessionId, packageName, eq, bb, virt, le)
            updateAttachedAppsList()
            Log.d(TAG, "Successfully attached full effect rack to session $sessionId ($packageName)")
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to attach session $sessionId: ${e.message}")
        }
    }

    @Synchronized
    fun detachAudioSession(sessionId: Int) {
        activeSessions.remove(sessionId)?.release()
        updateAttachedAppsList()
        Log.d(TAG, "Detached from session: $sessionId")
    }

    private fun updateAttachedAppsList() {
        val list = mutableListOf("Система (Global)")
        activeSessions.values.forEach { s ->
            val cleanName = when {
                s.packageName?.contains("spotify", ignoreCase = true) == true -> "Spotify"
                s.packageName?.contains("aimp", ignoreCase = true) == true -> "AIMP"
                s.packageName?.contains("youtube", ignoreCase = true) == true -> "YouTube Music"
                s.packageName?.contains("poweramp", ignoreCase = true) == true -> "Poweramp"
                !s.packageName.isNullOrBlank() -> s.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                else -> "Аудиопоток #${s.sessionId}"
            }
            if (!list.contains(cleanName)) {
                list.add(cleanName)
            }
        }
        _attachedApps.value = list
    }

    /**
     * Broadcast to system and all music players to link with our equalizer
     */
    @Synchronized
    fun rebindAllSessions() {
        try {
            initEffects()
            val intent = Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            }
            context.sendBroadcast(intent)
            applyBands(currentBands)
            setBassBoost(bassBoostPercent)
            setVirtualizer(virtualizerPercent)
            updateLoudnessBoost()
        } catch (e: Throwable) {
            Log.e(TAG, "Error rebinding sessions: ${e.message}")
        }
    }

    /**
     * Built-in Real-Time Audio Tone / Sweep Generator for instant in-app listening.
     */
    @Synchronized
    fun startTestTone(mode: TestAudioMode, onStopCallback: () -> Unit = {}) {
        stopTestTone()
        if (mode == TestAudioMode.OFF) return

        currentTestMode = mode
        isTestPlaying = true

        testSoundJob = audioScope.launch {
            try {
                val sampleRate = 44100
                val minBufferSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                // Frame = 2 Short samples (Left + Right)
                val bufferFrames = (minBufferSize / 4).coerceAtLeast(sampleRate / 4)
                val totalShorts = bufferFrames * 2

                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(totalShorts * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                testAudioTrack = audioTrack
                audioTrack.play()

                // Also attach to this test audio track's session!
                attachAudioSession(audioTrack.audioSessionId, context.packageName)

                val buffer = ShortArray(totalShorts)
                var phase = 0.0

                // Pink noise circular delay buffer for 2nd speaker phase shift
                val delayRing = ShortArray(512)
                var delayIndex = 0

                while (isActive && isTestPlaying) {
                    val phaseOffsetRad = phaseShiftDeg * PI / 180.0
                    val polarityMult = if (isPhaseInverted) -1.0 else 1.0

                    when (mode) {
                        TestAudioMode.SWEEP_20_20K -> {
                            val durationSec = 10.0
                            val startTime = System.currentTimeMillis()
                            while (isActive && isTestPlaying) {
                                val currentPhaseOffset = phaseShiftDeg * PI / 180.0
                                val currentPolarity = if (isPhaseInverted) -1.0 else 1.0
                                val elapsedSec = ((System.currentTimeMillis() - startTime) % (durationSec * 1000)) / 1000.0
                                val progress = (elapsedSec / durationSec).coerceIn(0.0, 1.0)
                                // Log sweep from 20 Hz to 20,000 Hz
                                val freq = 20.0 * Math.pow(1000.0, progress)
                                val phaseIncrement = 2.0 * PI * freq / sampleRate

                                for (f in 0 until bufferFrames) {
                                    val sampleL = (sin(phase) * 16000.0).toInt().coerceIn(-32767, 32767)
                                    val rAngle = phase + currentPhaseOffset
                                    val sampleR = (sin(rAngle) * 16000.0 * currentPolarity).toInt().coerceIn(-32767, 32767)
                                    buffer[f * 2] = sampleL.toShort()
                                    buffer[f * 2 + 1] = sampleR.toShort()
                                    phase += phaseIncrement
                                    if (phase > 2.0 * PI) phase -= 2.0 * PI
                                }
                                audioTrack.write(buffer, 0, buffer.size)
                            }
                        }
                        TestAudioMode.SUB_60HZ -> {
                            val freq = 60.0
                            val phaseInc = 2.0 * PI * freq / sampleRate
                            for (f in 0 until bufferFrames) {
                                val sampleL = (sin(phase) * 20000.0).toInt().coerceIn(-32767, 32767)
                                val rAngle = phase + phaseOffsetRad
                                val sampleR = (sin(rAngle) * 20000.0 * polarityMult).toInt().coerceIn(-32767, 32767)
                                buffer[f * 2] = sampleL.toShort()
                                buffer[f * 2 + 1] = sampleR.toShort()
                                phase += phaseInc
                                if (phase > 2.0 * PI) phase -= 2.0 * PI
                            }
                            audioTrack.write(buffer, 0, buffer.size)
                        }
                        TestAudioMode.MID_1KHZ -> {
                            val freq = 1000.0
                            val phaseInc = 2.0 * PI * freq / sampleRate
                            for (f in 0 until bufferFrames) {
                                val sampleL = (sin(phase) * 15000.0).toInt().coerceIn(-32767, 32767)
                                val rAngle = phase + phaseOffsetRad
                                val sampleR = (sin(rAngle) * 15000.0 * polarityMult).toInt().coerceIn(-32767, 32767)
                                buffer[f * 2] = sampleL.toShort()
                                buffer[f * 2 + 1] = sampleR.toShort()
                                phase += phaseInc
                                if (phase > 2.0 * PI) phase -= 2.0 * PI
                            }
                            audioTrack.write(buffer, 0, buffer.size)
                        }
                        TestAudioMode.TREBLE_10KHZ -> {
                            val freq = 10000.0
                            val phaseInc = 2.0 * PI * freq / sampleRate
                            for (f in 0 until bufferFrames) {
                                val sampleL = (sin(phase) * 12000.0).toInt().coerceIn(-32767, 32767)
                                val rAngle = phase + phaseOffsetRad
                                val sampleR = (sin(rAngle) * 12000.0 * polarityMult).toInt().coerceIn(-32767, 32767)
                                buffer[f * 2] = sampleL.toShort()
                                buffer[f * 2 + 1] = sampleR.toShort()
                                phase += phaseInc
                                if (phase > 2.0 * PI) phase -= 2.0 * PI
                            }
                            audioTrack.write(buffer, 0, buffer.size)
                        }
                        TestAudioMode.PINK_NOISE -> {
                            var b0 = 0.0
                            var b1 = 0.0
                            var b2 = 0.0
                            var b3 = 0.0
                            var b4 = 0.0
                            var b5 = 0.0
                            var b6 = 0.0
                            val delayFrames = (phaseShiftDeg * 256 / 180).coerceIn(0, 255)

                            for (f in 0 until bufferFrames) {
                                val white = (Math.random() * 2.0 - 1.0)
                                b0 = 0.99886 * b0 + white * 0.0555179
                                b1 = 0.99332 * b1 + white * 0.0750759
                                b2 = 0.96900 * b2 + white * 0.1538520
                                b3 = 0.86650 * b3 + white * 0.3104856
                                b4 = 0.55000 * b4 + white * 0.5329522
                                b5 = -0.7616 * b5 - white * 0.0168980
                                val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362
                                b6 = white * 0.115926
                                val sampleL = (pink * 3500.0).toInt().coerceIn(-32767, 32767).toShort()

                                delayRing[delayIndex] = sampleL
                                val readIdx = (delayIndex - delayFrames + delayRing.size) % delayRing.size
                                val delayedSampleR = (delayRing[readIdx] * polarityMult).toInt().coerceIn(-32767, 32767).toShort()
                                delayIndex = (delayIndex + 1) % delayRing.size

                                buffer[f * 2] = sampleL
                                buffer[f * 2 + 1] = delayedSampleR
                            }
                            audioTrack.write(buffer, 0, buffer.size)
                        }
                        else -> {
                            delay(100)
                        }
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Test tone playback error: ${e.message}")
            } finally {
                stopTestTone()
                onStopCallback()
            }
        }
    }

    @Synchronized
    fun stopTestTone() {
        isTestPlaying = false
        currentTestMode = TestAudioMode.OFF
        testSoundJob?.cancel()
        testSoundJob = null
        try {
            testAudioTrack?.let { track ->
                detachAudioSession(track.audioSessionId)
                track.stop()
                track.release()
            }
        } catch (_: Throwable) {}
        testAudioTrack = null
    }

    fun release() {
        stopTestTone()
        try {
            globalEqualizer?.release()
            bassBoost?.release()
            virtualizer?.release()
            loudnessEnhancer?.release()
            activeSessions.values.forEach { it.release() }
            activeSessions.clear()
        } catch (_: Throwable) {}
    }
}
