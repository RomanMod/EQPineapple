package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.AudioTrack
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import kotlin.math.sin

/**
 * Holder for complete audio effect rack assigned to an external app's audio session.
 * Uses DynamicsProcessing (API 28+) when available, with legacy Equalizer fallback.
 */
data class SessionAudioEffects(
    val sessionId: Int,
    val packageName: String?,
    val dpEngine: DynamicsProcessingEngine?,
    val equalizer: Equalizer?,
    val bassBoost: BassBoost?,
    val virtualizer: Virtualizer?,
    val loudnessEnhancer: LoudnessEnhancer?
) {
    fun release() {
        try { dpEngine?.release() } catch (_: Throwable) {}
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
        private const val REACQUIRE_COOLDOWN_MS = 2000L
        private val PRIORITY_CANDIDATES = intArrayOf(Int.MAX_VALUE, 10000, 0)

        @Volatile
        private var instance: AudioEffectManager? = null

        fun getInstance(context: Context): AudioEffectManager {
            return instance ?: synchronized(this) {
                instance ?: AudioEffectManager(context.applicationContext).also { instance = it }
            }
        }
    }

    // Modern Global Engine (session 0, Android 9+): processes YouTube, TikTok, Instagram, Chrome, games
    private var globalDpEngine: DynamicsProcessingEngine? = null

    // Legacy Global Effects (session 0): fallback when DP is unavailable or on Android 7–8
    private var globalEqualizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    // Dedicated third-party player sessions (Spotify, AIMP, Poweramp, test tone, etc.)
    private val activeSessions = mutableMapOf<Int, SessionAudioEffects>()

    private val _attachedApps = MutableStateFlow<List<String>>(listOf("Система (Global)"))
    val attachedApps: StateFlow<List<String>> = _attachedApps.asStateFlow()

    private val _activeEngineLabel = MutableStateFlow("Инициализация…")
    val activeEngineLabel: StateFlow<String> = _activeEngineLabel.asStateFlow()

    private val _hasGlobalControl = MutableStateFlow(true)
    val hasGlobalControl: StateFlow<Boolean> = _hasGlobalControl.asStateFlow()

    private val _isMediaPlaying = MutableStateFlow(false)
    val isMediaPlaying: StateFlow<Boolean> = _isMediaPlaying.asStateFlow()

    private var isEnabled = true
    private val _enabledFlow = MutableStateFlow(true)
    val enabledFlow: StateFlow<Boolean> = _enabledFlow.asStateFlow()

    private val _statusInfo = MutableStateFlow(EqualizerShadeStatus())
    val statusInfo: StateFlow<EqualizerShadeStatus> = _statusInfo.asStateFlow()

    private var currentBands: List<EqBand> = emptyList()
    private var masterGainDb: Float = 0f
    private val _masterGainFlow = MutableStateFlow(0f)
    val masterGainFlow: StateFlow<Float> = _masterGainFlow.asStateFlow()
    private val _overlayVisibleFlow = MutableStateFlow(false)
    val overlayVisibleFlow: StateFlow<Boolean> = _overlayVisibleFlow.asStateFlow()
    @Volatile
    private var useSystemVolumeMode: Boolean = false
    private val _systemVolumeModeFlow = MutableStateFlow(false)
    val systemVolumeModeFlow: StateFlow<Boolean> = _systemVolumeModeFlow.asStateFlow()
    private var preampDb: Float = 0f
    private var bassBoostPercent: Int = 0
    private var virtualizerPercent: Int = 0
    private var lastGlobalLoudnessMb: Int? = null
    private var lastGlobalLoudnessEnabled: Boolean? = null

    @Volatile
    private var lastReacquireMs: Long = 0L

    @Volatile
    private var playbackCallbackRegistered = false

    private var audioPlaybackCallback: AudioManager.AudioPlaybackCallback? = null

    // Speaker 2 Phase Shift & Polarity (used by stereo test generator)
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
        registerPlaybackMonitor()
    }

    private inline fun <T> tryPriorities(create: (Int) -> T): T? {
        for (priority in PRIORITY_CANDIDATES) {
            try {
                return create(priority)
            } catch (_: Throwable) {}
        }
        return null
    }

    private fun isUsingGlobalDp(): Boolean {
        val dp = globalDpEngine ?: return false
        return dp.hasControl()
    }

    private fun currentSplitGain(): DspCurveCalculator.SplitGain {
        return DspCurveCalculator.computeGlobalSplitGain(
            masterGainDb = masterGainDb,
            preampDb = preampDb,
            useSystemVolumeMode = useSystemVolumeMode
        )
    }

    private fun applyGlobalDpState(enabled: Boolean = isEnabled, force: Boolean = false) {
        val split = currentSplitGain()
        val hasGlobalLoudness = loudnessEnhancer != null
        globalDpEngine?.applyState(
            bands = currentBands,
            masterGainDb = masterGainDb,
            preampDb = preampDb,
            bassBoostPercent = bassBoostPercent,
            enabled = enabled,
            overrideInputGainDb = if (hasGlobalLoudness || useSystemVolumeMode) split.dpInputGainDb else null,
            effectiveBoostDbForLimiter = if (hasGlobalLoudness || useSystemVolumeMode) split.effectiveBoostDb else null,
            force = force
        )
    }

    private fun updateEngineLabel(dpActive: Boolean, legacyEq: Equalizer? = globalEqualizer, legacyControl: Boolean = true) {
        val hasLoudness = loudnessEnhancer != null
        _activeEngineLabel.value = when {
            useSystemVolumeMode && hasLoudness ->
                "Поток системы + Loudness(0)"
            useSystemVolumeMode ->
                "Поток системы (STREAM_MUSIC)"
            dpActive && hasLoudness ->
                "DP ${globalDpEngine?.bandCount ?: 16}-пол. + Loudness(0)"
            dpActive ->
                "DynamicsProcessing ${globalDpEngine?.bandCount ?: 16}-пол."
            legacyEq != null && legacyControl && hasLoudness ->
                "EQ (${legacyEq.numberOfBands} пол.) + Loudness(0)"
            legacyEq != null && legacyControl ->
                "Системный EQ (${legacyEq.numberOfBands} пол.)"
            legacyEq != null && !legacyControl ->
                "Конфликт контроля (откл. Dolby/EQ)"
            hasLoudness ->
                "LoudnessEnhancer(0)"
            else -> "Ограничено системой"
        }
    }

    private fun ensureGlobalLoudnessEnhancer(force: Boolean = false) {
        if (loudnessEnhancer == null) {
            try {
                loudnessEnhancer = LoudnessEnhancer(0).apply {
                    enabled = isEnabled
                }
                lastGlobalLoudnessMb = null
                lastGlobalLoudnessEnabled = isEnabled
                Log.d(TAG, "Global LoudnessEnhancer(0) initialized")
            } catch (e: Throwable) {
                Log.w(TAG, "LoudnessEnhancer not supported on session 0: ${e.message}")
            }
        }
        applyLoudnessToEnhancer(loudnessEnhancer, isGlobal = true, force = force)
        loudnessEnhancer?.let {
            if (force || lastGlobalLoudnessEnabled != isEnabled) {
                try {
                    it.enabled = isEnabled
                    lastGlobalLoudnessEnabled = isEnabled
                } catch (_: Throwable) {}
            }
        }
    }

    @Synchronized
    fun initEffects(forceRecreate: Boolean = false) {
        if (forceRecreate) {
            releaseGlobalEffects()
        }

        // 1. Primary Global Engine: DynamicsProcessing (API 28+)
        // Works directly on Android's global output mix (Session 0) for TikTok, YouTube, etc.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (globalDpEngine == null) {
                globalDpEngine = DynamicsProcessingEngine.create(
                    sessionId = 0,
                    onControlChanged = { granted ->
                        audioScope.launch {
                            handleGlobalControlChange(granted)
                        }
                    },
                    onEnableChanged = { effectEnabled ->
                        if (isEnabled && !effectEnabled) {
                            audioScope.launch {
                                ensureGlobalEffectsHealthy()
                            }
                        }
                    }
                )
            }
        }

        // Always keep LoudnessEnhancer(0) active on the global mix so players like AIMP
        // (which may bypass DP on session 0) still respond to volume boost just like bass boosters.
        ensureGlobalLoudnessEnhancer()

        val dpActive = isUsingGlobalDp()

        if (dpActive) {
            // Release legacy EQ & BassBoost on session 0 to avoid double-EQ distortion (keep LoudnessEnhancer(0)!)
            releaseLegacyEqAndBassOnly()
            applyGlobalDpState(enabled = isEnabled)
            _hasGlobalControl.value = true
            updateEngineLabel(dpActive = true)
        } else {
            // 2. Fallback: Initialize each legacy effect independently so one failure never blocks others
            if (globalEqualizer == null) {
                globalEqualizer = tryPriorities { p ->
                    Equalizer(p, 0).apply {
                        enabled = isEnabled
                    }
                }
                if (globalEqualizer != null) {
                    Log.d(TAG, "Legacy Global Equalizer initialized. Bands: ${globalEqualizer?.numberOfBands}")
                }
            }

            if (bassBoost == null) {
                bassBoost = tryPriorities { p ->
                    BassBoost(p, 0).apply {
                        enabled = isEnabled
                    }
                }
            }

            val legacyEq = globalEqualizer
            val legacyControl = legacyEq?.let {
                try { it.hasControl() } catch (_: Throwable) { true }
            } ?: (globalDpEngine != null || loudnessEnhancer != null)

            if (legacyEq != null) {
                applyBandsToEqualizer(legacyEq, currentBands)
                legacyEq.enabled = isEnabled
            }
            bassBoost?.let {
                try {
                    if (it.strengthSupported) it.setStrength((bassBoostPercent * 10).toShort())
                    it.enabled = isEnabled
                } catch (_: Throwable) {}
            }

            _hasGlobalControl.value = legacyControl
            updateEngineLabel(dpActive = false, legacyEq = legacyEq, legacyControl = legacyControl)
        }

        // 3. Always attach Virtualizer independently for 3D Surround (DP does not virtualize stereo)
        if (virtualizer == null) {
            virtualizer = tryPriorities { p ->
                Virtualizer(p, 0).apply {
                    enabled = isEnabled
                }
            }
        }
        virtualizer?.let {
            try {
                if (it.strengthSupported) it.setStrength((virtualizerPercent * 10).toShort())
                it.enabled = isEnabled
            } catch (_: Throwable) {}
        }

        updateAttachedAppsList()
    }

    private fun releaseLegacyEqAndBassOnly() {
        try { globalEqualizer?.release() } catch (_: Throwable) {}
        globalEqualizer = null
        try { bassBoost?.release() } catch (_: Throwable) {}
        bassBoost = null
    }

    private fun releaseGlobalEffects() {
        try { globalDpEngine?.release() } catch (_: Throwable) {}
        globalDpEngine = null
        releaseLegacyEqAndBassOnly()
        try { loudnessEnhancer?.release() } catch (_: Throwable) {}
        loudnessEnhancer = null
        lastGlobalLoudnessMb = null
        lastGlobalLoudnessEnabled = null
        try { virtualizer?.release() } catch (_: Throwable) {}
        virtualizer = null
    }

    private fun handleGlobalControlChange(granted: Boolean) {
        _hasGlobalControl.value = granted
        if (!granted) {
            val now = System.currentTimeMillis()
            if (now - lastReacquireMs > REACQUIRE_COOLDOWN_MS) {
                lastReacquireMs = now
                initEffects(forceRecreate = true)
            } else {
                _activeEngineLabel.value = "Конфликт контроля (откл. Dolby/EQ)"
            }
        } else {
            syncGlobalState()
        }
    }

    /**
     * Watches Android's AudioPlaybackConfiguration (zero extra permissions required).
     * When TikTok, YouTube, Instagram, or Chrome begins playing media, we verify that
     * our global audio processor is still attached, enabled, and holds the latest curve.
     */
    private fun registerPlaybackMonitor() {
        if (playbackCallbackRegistered || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val callback = object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                    val mediaActive = configs?.any { cfg ->
                        try {
                            cfg.audioAttributes.usage == AudioAttributes.USAGE_MEDIA ||
                                cfg.audioAttributes.usage == AudioAttributes.USAGE_GAME
                        } catch (_: Throwable) {
                            false
                        }
                    } ?: false

                    val becameActive = mediaActive && !_isMediaPlaying.value
                    _isMediaPlaying.value = mediaActive
                    updateAttachedAppsList()

                    if (mediaActive) {
                        audioScope.launch {
                            if (becameActive) {
                                delay(120) // let AudioFlinger finish routing the new YouTube/TikTok stream
                            }
                            ensureGlobalEffectsHealthy()
                        }
                    }
                }
            }
            audioPlaybackCallback = callback
            am.registerAudioPlaybackCallback(callback, Handler(Looper.getMainLooper()))
            playbackCallbackRegistered = true

            // Seed initial state immediately
            val initialMedia = am.activePlaybackConfigurations.any { cfg ->
                try {
                    cfg.audioAttributes.usage == AudioAttributes.USAGE_MEDIA ||
                        cfg.audioAttributes.usage == AudioAttributes.USAGE_GAME
                } catch (_: Throwable) {
                    false
                }
            }
            _isMediaPlaying.value = initialMedia
            updateAttachedAppsList()
        } catch (e: Throwable) {
            Log.w(TAG, "AudioPlaybackCallback registration warning: ${e.message}")
        }
    }

    @Synchronized
    fun ensureGlobalEffectsHealthy() {
        ensureGlobalLoudnessEnhancer()
        val dp = globalDpEngine
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (dp == null || !dp.hasControl()) {
                val now = System.currentTimeMillis()
                if (now - lastReacquireMs > REACQUIRE_COOLDOWN_MS) {
                    lastReacquireMs = now
                    initEffects(forceRecreate = true)
                    return
                }
            } else if (isEnabled && !dp.isEffectEnabled()) {
                applyGlobalDpState(enabled = true, force = true)
            }
        } else {
            val eq = globalEqualizer
            if (eq == null) {
                initEffects(forceRecreate = false)
            } else if (isEnabled) {
                try {
                    if (!eq.enabled) eq.enabled = true
                    applyBandsToEqualizer(eq, currentBands)
                } catch (_: Throwable) {}
            }
        }
    }

    @Synchronized
    private fun syncGlobalState() {
        ensureGlobalLoudnessEnhancer(force = true)
        if (isUsingGlobalDp()) {
            applyGlobalDpState(enabled = isEnabled, force = true)
            _hasGlobalControl.value = true
            updateEngineLabel(dpActive = true)
        } else {
            globalEqualizer?.let {
                applyBandsToEqualizer(it, currentBands)
                try { it.enabled = isEnabled } catch (_: Throwable) {}
            }
            bassBoost?.let {
                try {
                    if (it.strengthSupported) it.setStrength((bassBoostPercent * 10).toShort())
                    it.enabled = isEnabled
                } catch (_: Throwable) {}
            }
            updateEngineLabel(dpActive = false)
        }

        virtualizer?.let {
            try {
                if (it.strengthSupported) it.setStrength((virtualizerPercent * 10).toShort())
                it.enabled = isEnabled
            } catch (_: Throwable) {}
        }
    }

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        _enabledFlow.value = enabled
        if (enabled && globalDpEngine == null && globalEqualizer == null) {
            initEffects(forceRecreate = false)
        }
        try {
            if (isUsingGlobalDp()) {
                applyGlobalDpState(enabled = enabled)
            } else {
                globalEqualizer?.enabled = enabled
                bassBoost?.enabled = enabled
            }
            loudnessEnhancer?.let {
                applyLoudnessToEnhancer(it, isGlobal = true)
                it.enabled = enabled
                lastGlobalLoudnessEnabled = enabled
            }
            virtualizer?.enabled = enabled

            val split = currentSplitGain()
            val hasGlobalLoudness = loudnessEnhancer != null
            activeSessions.values.forEach { s ->
                try {
                    s.dpEngine?.applyState(
                        bands = currentBands,
                        masterGainDb = masterGainDb,
                        preampDb = preampDb,
                        bassBoostPercent = bassBoostPercent,
                        enabled = enabled,
                        overrideInputGainDb = if (hasGlobalLoudness || useSystemVolumeMode) split.dpInputGainDb else null,
                        effectiveBoostDbForLimiter = if (hasGlobalLoudness || useSystemVolumeMode) split.effectiveBoostDb else null
                    )
                } catch (_: Throwable) {}
                try { s.equalizer?.enabled = enabled } catch (_: Throwable) {}
                try { s.bassBoost?.enabled = enabled } catch (_: Throwable) {}
                try { s.virtualizer?.enabled = enabled } catch (_: Throwable) {}
                try {
                    applyLoudnessToEnhancer(s.loudnessEnhancer, isGlobal = false)
                    s.loudnessEnhancer?.enabled = enabled
                } catch (_: Throwable) {}
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error toggling equalizer enabled state: ${e.message}")
        }
    }

    fun isEnabled(): Boolean = isEnabled

    fun setOverlayVisibleState(visible: Boolean) {
        _overlayVisibleFlow.value = visible
    }

    fun getMasterGainDb(): Float = masterGainDb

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
     * Apply the professional frequency curve (1 Hz to 32 kHz) to both global output mix
     * (YouTube, TikTok, browsers, games) and all attached third-party player sessions.
     */
    @Synchronized
    fun applyBands(bands: List<EqBand>) {
        currentBands = bands

        if (isUsingGlobalDp()) {
            applyGlobalDpState(enabled = isEnabled)
        } else {
            applyBandsToEqualizer(globalEqualizer, bands)
        }

        val split = currentSplitGain()
        val hasGlobalLoudness = loudnessEnhancer != null
        activeSessions.values.forEach { s ->
            val dp = s.dpEngine
            if (dp != null && dp.hasControl()) {
                dp.applyState(
                    bands = bands,
                    masterGainDb = masterGainDb,
                    preampDb = preampDb,
                    bassBoostPercent = bassBoostPercent,
                    enabled = isEnabled,
                    overrideInputGainDb = if (hasGlobalLoudness || useSystemVolumeMode) split.dpInputGainDb else null,
                    effectiveBoostDbForLimiter = if (hasGlobalLoudness || useSystemVolumeMode) split.effectiveBoostDb else null
                )
            } else {
                applyBandsToEqualizer(s.equalizer, bands)
            }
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

                val baseDb = interpolateGainAtFreq(hwCenterFreqHz, bands)
                val targetDb = baseDb + (if (!useSystemVolumeMode && masterGainDb < 0f) masterGainDb else 0f)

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
        return DspCurveCalculator.interpolateGainAtFreq(targetFreqHz, bands)
    }

    @Synchronized
    fun setBassBoost(percent: Int) {
        bassBoostPercent = percent.coerceIn(0, 100)
        val strength = (bassBoostPercent * 10).toShort()

        if (isUsingGlobalDp()) {
            // Apply Bass Boost smoothly via DynamicsProcessing low-shelf so TikTok/YouTube always respond
            applyGlobalDpState(enabled = isEnabled)
        } else {
            try {
                bassBoost?.let {
                    if (it.strengthSupported) {
                        it.setStrength(strength)
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Error setting global bass boost: ${e.message}")
            }
        }

        val split = currentSplitGain()
        val hasGlobalLoudness = loudnessEnhancer != null
        activeSessions.values.forEach { s ->
            val dp = s.dpEngine
            if (dp != null && dp.hasControl()) {
                dp.applyState(
                    bands = currentBands,
                    masterGainDb = masterGainDb,
                    preampDb = preampDb,
                    bassBoostPercent = bassBoostPercent,
                    enabled = isEnabled,
                    overrideInputGainDb = if (hasGlobalLoudness || useSystemVolumeMode) split.dpInputGainDb else null,
                    effectiveBoostDbForLimiter = if (hasGlobalLoudness || useSystemVolumeMode) split.effectiveBoostDb else null
                )
            } else {
                try {
                    s.bassBoost?.let {
                        if (it.strengthSupported) {
                            it.setStrength(strength)
                        }
                    }
                } catch (_: Throwable) {}
            }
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
    fun initSystemVolumeMode(enabled: Boolean) {
        useSystemVolumeMode = enabled
        _systemVolumeModeFlow.value = enabled
        updateEngineLabel(dpActive = isUsingGlobalDp())
    }

    /**
     * Toggles global STREAM_MUSIC volume mode for players like AIMP that bypass DP on session 0.
     * When enabled, syncs the slider readout to the current hardware STREAM_MUSIC volume
     * so there is NEVER a sudden volume jump.
     */
    @Synchronized
    fun setSystemVolumeMode(enabled: Boolean): Float {
        useSystemVolumeMode = enabled
        _systemVolumeModeFlow.value = enabled
        if (enabled) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val currVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                val syncedDb = DspCurveCalculator.streamVolumeIndexToGainDb(currVol, maxVol)
                masterGainDb = syncedDb
                _masterGainFlow.value = syncedDb
                _statusInfo.value = _statusInfo.value.copy(masterGainDb = syncedDb)
            }
        }
        applyGainToAllTargets(applyToSystemStream = false)
        updateEngineLabel(dpActive = isUsingGlobalDp())
        return masterGainDb
    }

    @Synchronized
    fun setMasterGain(gainDb: Float, applyToSystemStream: Boolean = true) {
        val clamped = gainDb.coerceIn(-24f, 20f)
        masterGainDb = clamped
        _masterGainFlow.value = clamped
        _statusInfo.value = _statusInfo.value.copy(masterGainDb = clamped)
        applyGainToAllTargets(applyToSystemStream = applyToSystemStream)
    }

    private fun applyGainToAllTargets(applyToSystemStream: Boolean) {
        if (useSystemVolumeMode && applyToSystemStream && masterGainDb <= 0f) {
            try {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (am != null) {
                    val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    val targetIdx = DspCurveCalculator.gainDbToStreamVolumeIndex(masterGainDb, maxVol)
                    if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != targetIdx) {
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, 0)
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Failed to update STREAM_MUSIC volume: ${e.message}")
            }
        }

        // Always update global LoudnessEnhancer(0) so boost works even when DP(0) is bypassed
        ensureGlobalLoudnessEnhancer()

        val split = currentSplitGain()
        val hasGlobalLoudness = loudnessEnhancer != null
        if (isUsingGlobalDp()) {
            applyGlobalDpState(enabled = isEnabled)
        } else {
            applyBandsToEqualizer(globalEqualizer, currentBands)
        }
        activeSessions.values.forEach { s ->
            val dp = s.dpEngine
            if (dp != null && dp.hasControl()) {
                dp.applyState(
                    bands = currentBands,
                    masterGainDb = masterGainDb,
                    preampDb = preampDb,
                    bassBoostPercent = bassBoostPercent,
                    enabled = isEnabled,
                    overrideInputGainDb = if (hasGlobalLoudness || useSystemVolumeMode) split.dpInputGainDb else null,
                    effectiveBoostDbForLimiter = if (hasGlobalLoudness || useSystemVolumeMode) split.effectiveBoostDb else null
                )
            } else {
                applyBandsToEqualizer(s.equalizer, currentBands)
                applyLoudnessToEnhancer(s.loudnessEnhancer, isGlobal = false)
            }
        }
    }

    @Synchronized
    fun setPreamp(preampDb: Float) {
        this.preampDb = preampDb.coerceIn(-12f, 12f)
        applyGainToAllTargets(applyToSystemStream = false)
    }

    @Synchronized
    fun setPhaseShift(degrees: Int) {
        phaseShiftDeg = degrees.coerceIn(0, 180)
    }

    @Synchronized
    fun setPhaseInvert(inverted: Boolean) {
        isPhaseInverted = inverted
    }

    private fun applyLoudnessToEnhancer(
        enhancer: LoudnessEnhancer?,
        isGlobal: Boolean,
        force: Boolean = false
    ) {
        if (enhancer == null) return
        try {
            val targetMb = if (isGlobal || loudnessEnhancer == null) {
                currentSplitGain().loudnessBoostMb.coerceIn(0, 3000)
            } else {
                // Global LoudnessEnhancer(0) already boosts the mix; keep per-session at 0 mB to avoid double-boost.
                0
            }
            if (isGlobal && !force && lastGlobalLoudnessMb == targetMb) return
            enhancer.setTargetGain(targetMb)
            if (isGlobal) {
                lastGlobalLoudnessMb = targetMb
            }
        } catch (e: Throwable) {
            if (isGlobal) lastGlobalLoudnessMb = null
            Log.e(TAG, "Error setting target gain on LoudnessEnhancer: ${e.message}")
        }
    }

    /**
     * Attach full audio effect rack to a specific audio session broadcasted or requested
     * by music players like Spotify, AIMP, Poweramp, YouTube Music, or our built-in test tone.
     */
    @Synchronized
    fun attachAudioSession(sessionId: Int, packageName: String? = null) {
        if (sessionId < 0) return
        if (sessionId == 0) {
            ensureGlobalEffectsHealthy()
            return
        }

        val split = currentSplitGain()
        val hasGlobalLoudness = loudnessEnhancer != null
        if (activeSessions.containsKey(sessionId)) {
            activeSessions[sessionId]?.let { s ->
                val dp = s.dpEngine
                if (dp != null && dp.hasControl()) {
                    dp.applyState(
                        currentBands, masterGainDb, preampDb, bassBoostPercent, isEnabled,
                        overrideInputGainDb = if (hasGlobalLoudness || useSystemVolumeMode) split.dpInputGainDb else null,
                        effectiveBoostDbForLimiter = if (hasGlobalLoudness || useSystemVolumeMode) split.effectiveBoostDb else null
                    )
                } else {
                    s.equalizer?.let { applyBandsToEqualizer(it, currentBands) }
                    s.bassBoost?.let {
                        try { if (it.strengthSupported) it.setStrength((bassBoostPercent * 10).toShort()) } catch (_: Throwable) {}
                    }
                    applyLoudnessToEnhancer(s.loudnessEnhancer, isGlobal = false)
                }
                s.virtualizer?.let {
                    try { if (it.strengthSupported) it.setStrength((virtualizerPercent * 10).toShort()) } catch (_: Throwable) {}
                }
            }
            return
        }

        try {
            val dp: DynamicsProcessingEngine? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                DynamicsProcessingEngine.create(sessionId)?.also { engine ->
                    engine.applyState(
                        bands = currentBands,
                        masterGainDb = masterGainDb,
                        preampDb = preampDb,
                        bassBoostPercent = bassBoostPercent,
                        enabled = isEnabled,
                        overrideInputGainDb = if (hasGlobalLoudness || useSystemVolumeMode) split.dpInputGainDb else null,
                        effectiveBoostDbForLimiter = if (hasGlobalLoudness || useSystemVolumeMode) split.effectiveBoostDb else null
                    )
                }
            } else {
                null
            }

            var eq: Equalizer? = null
            var bb: BassBoost? = null
            var le: LoudnessEnhancer? = null

            if (dp == null || !dp.hasControl()) {
                eq = tryPriorities { p ->
                    Equalizer(p, sessionId).apply { enabled = isEnabled }
                }
                if (eq != null && currentBands.isNotEmpty()) {
                    applyBandsToEqualizer(eq, currentBands)
                }

                bb = tryPriorities { p ->
                    BassBoost(p, sessionId).apply {
                        enabled = isEnabled
                        if (strengthSupported) setStrength((bassBoostPercent * 10).toShort())
                    }
                }

                try {
                    le = LoudnessEnhancer(sessionId).apply {
                        enabled = isEnabled
                        applyLoudnessToEnhancer(this, isGlobal = false)
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "LoudnessEnhancer init warning for session $sessionId: ${e.message}")
                }
            }

            val virt: Virtualizer? = tryPriorities { p ->
                Virtualizer(p, sessionId).apply {
                    enabled = isEnabled
                    if (strengthSupported) setStrength((virtualizerPercent * 10).toShort())
                }
            }

            activeSessions[sessionId] = SessionAudioEffects(sessionId, packageName, dp, eq, bb, virt, le)
            updateAttachedAppsList()
            Log.d(TAG, "Attached effect rack to session $sessionId ($packageName, dp=${dp != null})")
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
        if (_isMediaPlaying.value && activeSessions.isEmpty()) {
            list.add("YouTube / TikTok / Медиа")
        }
        activeSessions.values.forEach { s ->
            val cleanName = when {
                s.packageName?.contains("spotify", ignoreCase = true) == true -> "Spotify"
                s.packageName?.contains("aimp", ignoreCase = true) == true -> "AIMP"
                s.packageName?.contains("youtube", ignoreCase = true) == true -> "YouTube"
                s.packageName?.contains("musically", ignoreCase = true) == true ||
                    s.packageName?.contains("tiktok", ignoreCase = true) == true -> "TikTok"
                s.packageName?.contains("poweramp", ignoreCase = true) == true -> "Poweramp"
                s.packageName == context.packageName -> "Тест звука"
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
     * Forcefully re-acquires the global audio engine (Session 0) with highest priority
     * and reapplies the full curve to every active session.
     * Useful when TikTok/YouTube or system Dolby Atmos steals audio focus/control.
     */
    @Synchronized
    fun rebindAllSessions(forceRecreateGlobal: Boolean = false) {
        try {
            if (forceRecreateGlobal) {
                lastReacquireMs = System.currentTimeMillis()
                initEffects(forceRecreate = true)
            } else {
                ensureGlobalEffectsHealthy()
                syncGlobalState()
            }

            val split = currentSplitGain()
            val hasGlobalLoudness = loudnessEnhancer != null
            activeSessions.values.forEach { s ->
                val dp = s.dpEngine
                if (dp != null && dp.hasControl()) {
                    dp.applyState(
                        currentBands, masterGainDb, preampDb, bassBoostPercent, isEnabled,
                        overrideInputGainDb = if (hasGlobalLoudness || useSystemVolumeMode) split.dpInputGainDb else null,
                        effectiveBoostDbForLimiter = if (hasGlobalLoudness || useSystemVolumeMode) split.effectiveBoostDb else null
                    )
                } else {
                    s.equalizer?.let {
                        applyBandsToEqualizer(it, currentBands)
                        try { it.enabled = isEnabled } catch (_: Throwable) {}
                    }
                    s.bassBoost?.let {
                        try {
                            if (it.strengthSupported) it.setStrength((bassBoostPercent * 10).toShort())
                            it.enabled = isEnabled
                        } catch (_: Throwable) {}
                    }
                    s.loudnessEnhancer?.let {
                        applyLoudnessToEnhancer(it, isGlobal = false)
                        try { it.enabled = isEnabled } catch (_: Throwable) {}
                    }
                }
                s.virtualizer?.let {
                    try {
                        if (it.strengthSupported) it.setStrength((virtualizerPercent * 10).toShort())
                        it.enabled = isEnabled
                    } catch (_: Throwable) {}
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error rebinding sessions: ${e.message}")
        }
    }

    /**
     * Built-in Real-Time Stereo Audio Tone / Sweep Generator for instant in-app listening.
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

                attachAudioSession(audioTrack.audioSessionId, context.packageName)

                val buffer = ShortArray(totalShorts)
                var phase = 0.0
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
        if (playbackCallbackRegistered && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                audioPlaybackCallback?.let { am?.unregisterAudioPlaybackCallback(it) }
            } catch (_: Throwable) {}
            playbackCallbackRegistered = false
        }
        releaseGlobalEffects()
        activeSessions.values.forEach { it.release() }
        activeSessions.clear()
    }
}
