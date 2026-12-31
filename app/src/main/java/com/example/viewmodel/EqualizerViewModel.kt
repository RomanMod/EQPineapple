package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PresetRepository
import com.example.model.BandCategory
import com.example.model.EqBand
import com.example.model.EqMode
import com.example.model.EqPreset
import com.example.model.OverlayStyle
import com.example.model.SimpleBandType
import com.example.model.create40Bands
import com.example.model.createDefaultBands
import com.example.service.AudioEffectManager
import com.example.service.EqualizerService
import com.example.service.EqualizerTileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class EqHistorySnapshot(
    val bands16: List<EqBand>,
    val bands40: List<EqBand>,
    val simpleBassDb: Float,
    val simpleMidDb: Float,
    val simpleTrebleDb: Float,
    val masterGainDb: Float,
    val preampDb: Float,
    val bassBoostPercent: Int,
    val virtualizerPercent: Int,
    val activePresetId: String?,
    val activePresetName: String
)

data class EqualizerUiState(
    val isEnabled: Boolean = true,
    val mode: EqMode = EqMode.PRO_16_BAND,
    val bands16: List<EqBand> = createDefaultBands(),
    val bands40: List<EqBand> = create40Bands(),
    val simpleBassDb: Float = 0f,
    val simpleMidDb: Float = 0f,
    val simpleTrebleDb: Float = 0f,
    val preampDb: Float = 0f,
    val masterGainDb: Float = 0f,
    val bassBoostPercent: Int = 0,
    val virtualizerPercent: Int = 0,
    val presets: List<EqPreset> = emptyList(),
    val activePresetId: String? = EqPreset.FLAT.id,
    val activePresetName: String = "Flat (Нейтральный)",
    val isSavePresetDialogVisible: Boolean = false,
    val isPresetSheetVisible: Boolean = false,
    val isFullScreenCurveEditorOpen: Boolean = false,
    val isRangeSelectorOpen: Boolean = false,
    val minFreqHz: Float = 1f,
    val maxFreqHz: Float = 32000f,
    val testAudioMode: AudioEffectManager.TestAudioMode = AudioEffectManager.TestAudioMode.OFF,
    val isTestPlaying: Boolean = false,
    val phaseShiftDeg: Int = 0,
    val isPhaseInverted: Boolean = false,
    val attachedApps: List<String> = listOf("Система (Global)"),
    val activeEngineLabel: String = "",
    val hasGlobalControl: Boolean = true,
    val isCurveMonitorPinned: Boolean = false,
    val isCurveMonitorCollapsed: Boolean = false,
    val curveMonitorHeightDp: Float = 130f,
    val isOverlayEnabled: Boolean = false,
    val overlayStyle: OverlayStyle = OverlayStyle.FULL,
    val useSystemVolumeMode: Boolean = false,
    val isControlsLocked: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false
) {
    val allBands: List<EqBand>
        get() = if (mode == EqMode.ULTRA_40_BAND) bands40 else bands16

    val activeBands: List<EqBand>
        get() {
            val filtered = allBands.filter { it.freqHz in (minFreqHz - 0.05f)..(maxFreqHz + 0.05f) }
            return if (filtered.isNotEmpty()) filtered else allBands
        }

    val bands: List<EqBand>
        get() = activeBands

    val rangeLabel: String
        get() {
            fun fmt(f: Float): String = when {
                f < 1000f -> "${f.toInt()} Гц"
                f % 1000f == 0f -> "${(f / 1000f).toInt()} кГц"
                else -> {
                    val inK = f / 1000f
                    val formatted = Math.round(inK * 10f) / 10f
                    "${formatted} кГц"
                }
            }
            return "${fmt(minFreqHz)} – ${fmt(maxFreqHz)}"
        }
}

class EqualizerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PresetRepository(application)
    private val audioManager = AudioEffectManager.getInstance(application)

    private val _uiState = MutableStateFlow(EqualizerUiState())
    val uiState: StateFlow<EqualizerUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<EqHistorySnapshot>()
    private val redoStack = ArrayDeque<EqHistorySnapshot>()
    private var lastHistoryPushMs: Long = 0L
    private var isRestoringHistory: Boolean = false

    companion object {
        private const val MAX_HISTORY_SIZE = 50
        private const val HISTORY_BURST_MS = 700L
    }

    init {
        loadInitialState()
        startEqualizerService()
        observeAttachedApps()
        observeEnabledState()
        observeEngineStatus()
        observeOverlayAndGain()
    }

    private fun observeAttachedApps() {
        viewModelScope.launch {
            audioManager.attachedApps.collect { apps ->
                _uiState.update { it.copy(attachedApps = apps) }
            }
        }
    }

    private fun observeEngineStatus() {
        viewModelScope.launch {
            audioManager.activeEngineLabel.collect { label ->
                _uiState.update { it.copy(activeEngineLabel = label) }
            }
        }
        viewModelScope.launch {
            audioManager.hasGlobalControl.collect { hasControl ->
                _uiState.update { it.copy(hasGlobalControl = hasControl) }
            }
        }
    }

    private fun observeOverlayAndGain() {
        viewModelScope.launch {
            audioManager.masterGainFlow.collect { gainDb ->
                if (_uiState.value.masterGainDb != gainDb) {
                    _uiState.update { it.copy(masterGainDb = gainDb) }
                    saveState()
                }
            }
        }
        viewModelScope.launch {
            audioManager.overlayVisibleFlow.collect { visible ->
                if (_uiState.value.isOverlayEnabled != visible) {
                    _uiState.update { it.copy(isOverlayEnabled = visible) }
                }
            }
        }
    }

    private fun observeEnabledState() {
        viewModelScope.launch {
            audioManager.enabledFlow.collect { enabled ->
                if (_uiState.value.isEnabled != enabled) {
                    _uiState.update { it.copy(isEnabled = enabled) }
                    repository.saveIsEnabled(enabled)
                }
            }
        }
    }

    fun rebindSessions() {
        audioManager.rebindAllSessions(forceRecreateGlobal = true)
    }

    private fun loadInitialState() {
        val isEnabled = repository.loadIsEnabled()
        val mode = repository.loadMode()
        val bands16 = repository.loadBands16()
        val bands40 = repository.loadBands40()
        val bass3 = repository.loadBass3()
        val mid3 = repository.loadMid3()
        val treble3 = repository.loadTreble3()
        val bassBoost = repository.loadBassBoost()
        val virtualizer = repository.loadVirtualizer()
        val preamp = repository.loadPreamp()
        val masterGain = repository.loadMasterGain()
        val allPresets = repository.getAllPresets()
        val activePresetId = repository.loadActivePresetId()
        val activePreset = allPresets.find { it.id == activePresetId } ?: EqPreset.FLAT
        val minFreq = repository.loadMinFreqHz()
        val maxFreq = repository.loadMaxFreqHz()
        val phaseShift = repository.loadPhaseShiftDeg()
        val phaseInverted = repository.loadPhaseInverted()
        val monitorPinned = repository.loadCurveMonitorPinned()
        val monitorCollapsed = repository.loadCurveMonitorCollapsed()
        val monitorHeightDp = repository.loadCurveMonitorHeightDp()
        val overlayEnabled = repository.loadFloatingOverlayEnabled()
        val overlayStyle = repository.loadFloatingOverlayStyle()
        val systemVolumeMode = repository.loadSystemVolumeMode()
        val controlsLocked = repository.loadControlsLocked()

        _uiState.update {
            it.copy(
                isEnabled = isEnabled,
                mode = mode,
                bands16 = bands16,
                bands40 = bands40,
                simpleBassDb = bass3,
                simpleMidDb = mid3,
                simpleTrebleDb = treble3,
                bassBoostPercent = bassBoost,
                virtualizerPercent = virtualizer,
                preampDb = preamp,
                masterGainDb = masterGain,
                presets = allPresets,
                activePresetId = activePreset.id,
                activePresetName = activePreset.name,
                minFreqHz = minFreq,
                maxFreqHz = maxFreq,
                phaseShiftDeg = phaseShift,
                isPhaseInverted = phaseInverted,
                isCurveMonitorPinned = monitorPinned,
                isCurveMonitorCollapsed = monitorCollapsed,
                curveMonitorHeightDp = monitorHeightDp,
                isOverlayEnabled = overlayEnabled,
                overlayStyle = overlayStyle,
                useSystemVolumeMode = systemVolumeMode,
                isControlsLocked = controlsLocked
            )
        }

        val activeBands = if (mode == EqMode.ULTRA_40_BAND) bands40 else bands16

        // Apply loaded parameters to hardware audio effects
        audioManager.initSystemVolumeMode(systemVolumeMode)
        audioManager.setEnabled(isEnabled)
        audioManager.applyBands(activeBands)
        audioManager.setBassBoost(bassBoost)
        audioManager.setVirtualizer(virtualizer)
        audioManager.setPreamp(preamp)
        audioManager.setMasterGain(masterGain, applyToSystemStream = false)
        audioManager.setPhaseShift(phaseShift)
        audioManager.setPhaseInvert(phaseInverted)
        syncShadeStatus()
    }

    fun startEqualizerService() {
        try {
            EqualizerService.start(getApplication())
        } catch (_: Throwable) {}
    }

    fun toggleEqualizer(enabled: Boolean) {
        _uiState.update { it.copy(isEnabled = enabled) }
        audioManager.setEnabled(enabled)
        saveState()
    }

    fun switchMode(mode: EqMode) {
        _uiState.update {
            it.copy(mode = mode)
        }
        val activeBands = if (mode == EqMode.ULTRA_40_BAND) _uiState.value.bands40 else _uiState.value.bands16
        audioManager.applyBands(activeBands)
        saveState()
    }

    fun openRangeSelector() {
        _uiState.update { it.copy(isRangeSelectorOpen = true) }
    }

    fun closeRangeSelector() {
        _uiState.update { it.copy(isRangeSelectorOpen = false) }
    }

    fun setFrequencyRange(minHz: Float, maxHz: Float) {
        val validMin = minHz.coerceAtLeast(1f)
        val validMax = maxHz.coerceAtMost(32000f).coerceAtLeast(validMin + 10f)
        _uiState.update {
            it.copy(
                minFreqHz = validMin,
                maxFreqHz = validMax,
                isRangeSelectorOpen = false
            )
        }
        repository.saveFrequencyRange(validMin, validMax)
    }

    fun openFullScreenCurveEditor() {
        _uiState.update { it.copy(isFullScreenCurveEditorOpen = true) }
    }

    fun closeFullScreenCurveEditor() {
        _uiState.update { it.copy(isFullScreenCurveEditorOpen = false) }
    }

    fun toggleCurveMonitorPinned() {
        val next = !_uiState.value.isCurveMonitorPinned
        _uiState.update { it.copy(isCurveMonitorPinned = next) }
        repository.saveCurveMonitorPinned(next)
    }

    fun toggleCurveMonitorCollapsed() {
        val next = !_uiState.value.isCurveMonitorCollapsed
        _uiState.update { it.copy(isCurveMonitorCollapsed = next) }
        repository.saveCurveMonitorCollapsed(next)
    }

    fun setCurveMonitorHeight(heightDp: Float) {
        val clamped = heightDp.coerceIn(56f, 240f)
        _uiState.update { it.copy(curveMonitorHeightDp = clamped, isCurveMonitorCollapsed = false) }
        repository.saveCurveMonitorHeightDp(clamped)
    }

    fun setOverlayEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isOverlayEnabled = enabled) }
        repository.saveFloatingOverlayEnabled(enabled)
        try {
            EqualizerService.setOverlayVisible(getApplication(), enabled)
        } catch (_: Throwable) {}
    }

    fun setOverlayStyle(style: OverlayStyle) {
        _uiState.update { it.copy(overlayStyle = style) }
        repository.saveFloatingOverlayStyle(style)
        try {
            EqualizerService.setOverlayStyle(getApplication(), style)
        } catch (_: Throwable) {}
    }

    fun toggleControlsLocked() {
        val next = !_uiState.value.isControlsLocked
        _uiState.update { it.copy(isControlsLocked = next) }
        repository.saveControlsLocked(next)
    }

    fun toggleSystemVolumeMode(enabled: Boolean) {
        val syncedGainDb = audioManager.setSystemVolumeMode(enabled)
        _uiState.update {
            it.copy(
                useSystemVolumeMode = enabled,
                masterGainDb = syncedGainDb
            )
        }
        repository.saveSystemVolumeMode(enabled)
        saveState()
    }

    private fun captureSnapshot(s: EqualizerUiState = _uiState.value) = EqHistorySnapshot(
        bands16 = s.bands16,
        bands40 = s.bands40,
        simpleBassDb = s.simpleBassDb,
        simpleMidDb = s.simpleMidDb,
        simpleTrebleDb = s.simpleTrebleDb,
        masterGainDb = s.masterGainDb,
        preampDb = s.preampDb,
        bassBoostPercent = s.bassBoostPercent,
        virtualizerPercent = s.virtualizerPercent,
        activePresetId = s.activePresetId,
        activePresetName = s.activePresetName
    )

    private fun recordHistory(forceNewEntry: Boolean = false) {
        if (isRestoringHistory) return
        val now = System.currentTimeMillis()
        if (!forceNewEntry && undoStack.isNotEmpty() && (now - lastHistoryPushMs) < HISTORY_BURST_MS) {
            lastHistoryPushMs = now
            return
        }
        undoStack.addLast(captureSnapshot())
        while (undoStack.size > MAX_HISTORY_SIZE) {
            undoStack.removeFirst()
        }
        redoStack.clear()
        lastHistoryPushMs = now
        syncHistoryFlags()
    }

    private fun syncHistoryFlags() {
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    private fun applySnapshot(snapshot: EqHistorySnapshot) {
        isRestoringHistory = true
        try {
            val currentMode = _uiState.value.mode
            _uiState.update {
                it.copy(
                    bands16 = snapshot.bands16,
                    bands40 = snapshot.bands40,
                    simpleBassDb = snapshot.simpleBassDb,
                    simpleMidDb = snapshot.simpleMidDb,
                    simpleTrebleDb = snapshot.simpleTrebleDb,
                    masterGainDb = snapshot.masterGainDb,
                    preampDb = snapshot.preampDb,
                    bassBoostPercent = snapshot.bassBoostPercent,
                    virtualizerPercent = snapshot.virtualizerPercent,
                    activePresetId = snapshot.activePresetId,
                    activePresetName = snapshot.activePresetName,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }
            val activeBands = if (currentMode == EqMode.ULTRA_40_BAND) snapshot.bands40 else snapshot.bands16
            audioManager.applyBands(activeBands)
            audioManager.setMasterGain(snapshot.masterGainDb)
            audioManager.setPreamp(snapshot.preampDb)
            audioManager.setBassBoost(snapshot.bassBoostPercent)
            audioManager.setVirtualizer(snapshot.virtualizerPercent)
            saveState()
        } finally {
            isRestoringHistory = false
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(captureSnapshot())
        val previous = undoStack.removeLast()
        lastHistoryPushMs = 0L
        applySnapshot(previous)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(captureSnapshot())
        val next = redoStack.removeLast()
        lastHistoryPushMs = 0L
        applySnapshot(next)
    }

    /**
     * Precision nudge by deltaDb (+1 or -1 dB) on a specific band slider by ID.
     */
    fun nudgeBand(bandId: Int, deltaDb: Float) {
        val is40 = _uiState.value.mode == EqMode.ULTRA_40_BAND
        val fullList = (if (is40) _uiState.value.bands40 else _uiState.value.bands16).toMutableList()
        val targetIndex = fullList.indexOfFirst { it.id == bandId }
        if (targetIndex == -1) return

        val target = fullList[targetIndex]
        val newGain = ((target.gainDb + deltaDb) * 10f).roundToInt() / 10f
        val clamped = newGain.coerceIn(target.minDb, target.maxDb)

        fullList[targetIndex] = target.copy(gainDb = clamped)
        updateActiveBandsInternal(fullList)
    }

    fun setBandGain(bandId: Int, gainDb: Float) {
        val is40 = _uiState.value.mode == EqMode.ULTRA_40_BAND
        val fullList = (if (is40) _uiState.value.bands40 else _uiState.value.bands16).toMutableList()
        val targetIndex = fullList.indexOfFirst { it.id == bandId }
        if (targetIndex == -1) return

        val target = fullList[targetIndex]
        val rounded = (gainDb * 10f).roundToInt() / 10f
        val clamped = rounded.coerceIn(target.minDb, target.maxDb)

        fullList[targetIndex] = target.copy(gainDb = clamped)
        updateActiveBandsInternal(fullList)
    }

    fun resetBand(bandId: Int) {
        setBandGain(bandId, 0f)
    }

    /**
     * Applies full-screen drawn curve smoothly to active bands, keeps 16 and 40 in sync.
     */
    fun applyFullScreenCurve(newBands: List<EqBand>) {
        val is40 = _uiState.value.mode == EqMode.ULTRA_40_BAND
        val fullList = (if (is40) _uiState.value.bands40 else _uiState.value.bands16).toMutableList()
        val newBandsMap = newBands.associateBy { it.id }
        val merged = fullList.map { band ->
            newBandsMap[band.id] ?: band
        }
        updateActiveBandsInternal(merged)
    }

    private fun updateActiveBandsInternal(newActiveBands: List<EqBand>) {
        recordHistory()
        val is40 = _uiState.value.mode == EqMode.ULTRA_40_BAND
        val b16: List<EqBand>
        val b40: List<EqBand>

        if (is40) {
            b40 = newActiveBands
            // Sample into 16 bands
            b16 = _uiState.value.bands16.map { b ->
                val interpolated = audioManager.interpolateGainAtFreq(b.freqHz, b40)
                b.copy(gainDb = ((interpolated * 10f).roundToInt() / 10f).coerceIn(-15f, 15f))
            }
        } else {
            b16 = newActiveBands
            // Sample into 40 bands
            b40 = _uiState.value.bands40.map { b ->
                val interpolated = audioManager.interpolateGainAtFreq(b.freqHz, b16)
                b.copy(gainDb = ((interpolated * 10f).roundToInt() / 10f).coerceIn(-15f, 15f))
            }
        }

        // Derive 3-band values
        val bassAvg = b16.subList(0, 7).map { it.gainDb }.average().toFloat()
        val midAvg = b16.subList(7, 11).map { it.gainDb }.average().toFloat()
        val trebleAvg = b16.subList(11, 16).map { it.gainDb }.average().toFloat()

        _uiState.update {
            it.copy(
                bands16 = b16,
                bands40 = b40,
                simpleBassDb = ((bassAvg * 10f).roundToInt() / 10f),
                simpleMidDb = ((midAvg * 10f).roundToInt() / 10f),
                simpleTrebleDb = ((trebleAvg * 10f).roundToInt() / 10f),
                activePresetId = null,
                activePresetName = "Пользовательский"
            )
        }

        audioManager.applyBands(if (is40) b40 else b16)
        saveState()
    }

    /**
     * Precision nudge (+1 or -1 dB) on 3-band simple mode.
     */
    fun nudgeSimpleBand(type: SimpleBandType, deltaDb: Float) {
        val current = when (type) {
            SimpleBandType.BASS -> _uiState.value.simpleBassDb
            SimpleBandType.MID -> _uiState.value.simpleMidDb
            SimpleBandType.TREBLE -> _uiState.value.simpleTrebleDb
        }
        val target = ((current + deltaDb) * 10f).roundToInt() / 10f
        setSimpleBandGain(type, target)
    }

    fun setSimpleBandGain(type: SimpleBandType, gainDb: Float) {
        recordHistory()
        val clamped = gainDb.coerceIn(-15f, 15f)
        val state = _uiState.value

        var b3 = state.simpleBassDb
        var m3 = state.simpleMidDb
        var t3 = state.simpleTrebleDb

        when (type) {
            SimpleBandType.BASS -> b3 = clamped
            SimpleBandType.MID -> m3 = clamped
            SimpleBandType.TREBLE -> t3 = clamped
        }

        // Project 3-band curve onto 16 and 40 bands
        val new16Bands = state.bands16.map { band ->
            val gain = calculate16BandFrom3Bands(band.freqHz, b3, m3, t3)
            band.copy(gainDb = ((gain * 10f).roundToInt() / 10f).coerceIn(-15f, 15f))
        }

        val new40Bands = state.bands40.map { band ->
            val gain = calculate16BandFrom3Bands(band.freqHz, b3, m3, t3)
            band.copy(gainDb = ((gain * 10f).roundToInt() / 10f).coerceIn(-15f, 15f))
        }

        _uiState.update {
            it.copy(
                simpleBassDb = b3,
                simpleMidDb = m3,
                simpleTrebleDb = t3,
                bands16 = new16Bands,
                bands40 = new40Bands,
                activePresetId = null,
                activePresetName = "Пользовательский (3 полосы)"
            )
        }

        val active = if (state.mode == EqMode.ULTRA_40_BAND) new40Bands else new16Bands
        audioManager.applyBands(active)
        saveState()
    }

    fun resetSimpleBand(type: SimpleBandType) {
        setSimpleBandGain(type, 0f)
    }

    private fun calculate16BandFrom3Bands(freqHz: Float, bass: Float, mid: Float, treble: Float): Float {
        return when {
            freqHz <= 80f -> bass
            freqHz <= 250f -> {
                val ratio = (freqHz - 80f) / (250f - 80f)
                bass * (1f - ratio) + mid * ratio
            }
            freqHz <= 2500f -> mid
            freqHz <= 8000f -> {
                val ratio = (freqHz - 2500f) / (8000f - 2500f)
                mid * (1f - ratio) + treble * ratio
            }
            else -> treble
        }
    }

    fun applyPreset(preset: EqPreset) {
        recordHistory(forceNewEntry = true)
        val new16 = _uiState.value.bands16.mapIndexed { index, band ->
            val gain = preset.gains.getOrElse(index) { 0f }
            band.copy(gainDb = gain)
        }

        // Interpolate preset into 40 bands
        val new40 = _uiState.value.bands40.map { b ->
            val interpolated = audioManager.interpolateGainAtFreq(b.freqHz, new16)
            b.copy(gainDb = ((interpolated * 10f).roundToInt() / 10f).coerceIn(-15f, 15f))
        }

        _uiState.update {
            it.copy(
                bands16 = new16,
                bands40 = new40,
                simpleBassDb = preset.bass3,
                simpleMidDb = preset.mid3,
                simpleTrebleDb = preset.treble3,
                activePresetId = preset.id,
                activePresetName = preset.name,
                isPresetSheetVisible = false
            )
        }

        val active = if (_uiState.value.mode == EqMode.ULTRA_40_BAND) new40 else new16
        audioManager.applyBands(active)
        saveState()
    }

    fun resetToFlat() {
        applyPreset(EqPreset.FLAT)
    }

    fun openSavePresetDialog() {
        _uiState.update { it.copy(isSavePresetDialogVisible = true) }
    }

    fun closeSavePresetDialog() {
        _uiState.update { it.copy(isSavePresetDialogVisible = false) }
    }

    fun setPresetSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(isPresetSheetVisible = visible) }
    }

    fun saveCurrentPreset(name: String) {
        val state = _uiState.value
        val newPreset = repository.saveCustomPreset(
            name = name,
            bands = state.bands16,
            bass3 = state.simpleBassDb,
            mid3 = state.simpleMidDb,
            treble3 = state.simpleTrebleDb
        )
        val updatedPresets = repository.getAllPresets()

        _uiState.update {
            it.copy(
                presets = updatedPresets,
                activePresetId = newPreset.id,
                activePresetName = newPreset.name,
                isSavePresetDialogVisible = false
            )
        }
        saveState()
    }

    fun deletePreset(presetId: String) {
        repository.deleteCustomPreset(presetId)
        val updated = repository.getAllPresets()
        _uiState.update {
            it.copy(
                presets = updated,
                activePresetId = if (it.activePresetId == presetId) EqPreset.FLAT.id else it.activePresetId,
                activePresetName = if (it.activePresetId == presetId) EqPreset.FLAT.name else it.activePresetName
            )
        }
        saveState()
    }

    // Preamp & Enhancement effects
    fun setPreamp(preampDb: Float) {
        recordHistory()
        val clamped = preampDb.coerceIn(-12f, 12f)
        _uiState.update { it.copy(preampDb = clamped) }
        audioManager.setPreamp(clamped)
        saveState()
    }

    fun setBassBoost(percent: Int) {
        recordHistory()
        val clamped = percent.coerceIn(0, 100)
        _uiState.update { it.copy(bassBoostPercent = clamped) }
        audioManager.setBassBoost(clamped)
        saveState()
    }

    fun setVirtualizer(percent: Int) {
        recordHistory()
        val clamped = percent.coerceIn(0, 100)
        _uiState.update { it.copy(virtualizerPercent = clamped) }
        audioManager.setVirtualizer(clamped)
        saveState()
    }

    // Master Volume & Gain in dB
    fun setMasterGain(gainDb: Float) {
        recordHistory()
        val rounded = (gainDb * 10f).roundToInt() / 10f
        val clamped = rounded.coerceIn(-24f, 20f)
        _uiState.update { it.copy(masterGainDb = clamped) }
        audioManager.setMasterGain(clamped)
        saveState()
    }

    fun nudgeMasterGain(deltaDb: Float) {
        val current = _uiState.value.masterGainDb
        setMasterGain(current + deltaDb)
    }

    fun resetMasterGain() {
        setMasterGain(0f)
    }

    // Second Speaker Phase Shift & Polarity
    fun setPhaseShift(deg: Int) {
        val clamped = deg.coerceIn(0, 180)
        _uiState.update { it.copy(phaseShiftDeg = clamped) }
        audioManager.setPhaseShift(clamped)
        repository.savePhaseShift(clamped, _uiState.value.isPhaseInverted)
    }

    fun nudgePhaseShift(delta: Int) {
        val current = _uiState.value.phaseShiftDeg
        setPhaseShift(current + delta)
    }

    fun togglePhaseInvert(inverted: Boolean) {
        _uiState.update { it.copy(isPhaseInverted = inverted) }
        audioManager.setPhaseInvert(inverted)
        repository.savePhaseShift(_uiState.value.phaseShiftDeg, inverted)
    }

    // Built-in Sound Generator
    fun toggleTestAudio(mode: AudioEffectManager.TestAudioMode) {
        val currentMode = _uiState.value.testAudioMode
        if (currentMode == mode) {
            audioManager.stopTestTone()
            _uiState.update { it.copy(testAudioMode = AudioEffectManager.TestAudioMode.OFF, isTestPlaying = false) }
        } else {
            audioManager.startTestTone(mode) {
                _uiState.update { it.copy(testAudioMode = AudioEffectManager.TestAudioMode.OFF, isTestPlaying = false) }
            }
            _uiState.update { it.copy(testAudioMode = mode, isTestPlaying = true) }
        }
    }

    private fun syncShadeStatus() {
        val s = _uiState.value
        val modeShort = when (s.mode) {
            EqMode.SIMPLE_3_BAND -> "3 пол."
            EqMode.PRO_16_BAND -> "16 пол."
            EqMode.ULTRA_40_BAND -> "40 пол."
        }
        audioManager.updateShadeStatus(
            presetName = s.activePresetName,
            masterGainDb = s.masterGainDb,
            preampDb = s.preampDb,
            modeTitle = modeShort,
            bassBoostPercent = s.bassBoostPercent,
            virtualizerPercent = s.virtualizerPercent
        )
        EqualizerTileService.requestTileUpdate(getApplication())
    }

    private fun saveState() {
        val s = _uiState.value
        repository.saveActiveState(
            isEnabled = s.isEnabled,
            mode = s.mode,
            activePresetId = s.activePresetId,
            bands16 = s.bands16,
            bands40 = s.bands40,
            bass3 = s.simpleBassDb,
            mid3 = s.simpleMidDb,
            treble3 = s.simpleTrebleDb,
            bassBoost = s.bassBoostPercent,
            virtualizer = s.virtualizerPercent,
            preamp = s.preampDb,
            masterGain = s.masterGainDb
        )
        syncShadeStatus()
    }

    override fun onCleared() {
        super.onCleared()
        audioManager.stopTestTone()
    }
}
