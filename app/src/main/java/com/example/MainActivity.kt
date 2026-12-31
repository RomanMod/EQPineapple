package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.EqMode
import com.example.ui.components.BandSliderColumn
import com.example.ui.components.FloatingOverlayToggleCard
import com.example.ui.components.FrequencyRangeDialog
import com.example.ui.components.FullScreenCurveEditorDialog
import com.example.ui.components.HeaderBar
import com.example.ui.components.HorizontalScrollNavigator
import com.example.ui.components.MasterControlCard
import com.example.ui.components.PinnedCurveMonitor
import com.example.ui.components.PresetSelectorSheet
import com.example.ui.components.SavePresetDialog
import com.example.ui.components.SimpleThreeBandView
import com.example.ui.components.StudioEffectsRack
import com.example.service.AudioEffectManager
import com.example.service.FloatingVolumeOverlay
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.StudioBackground
import com.example.viewmodel.EqualizerViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: EqualizerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleAudioIntent(intent)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                val context = LocalContext.current
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        viewModel.startEqualizerService()
                    }
                }

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        if (ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.startEqualizerService()
                        }
                    } else {
                        viewModel.startEqualizerService()
                    }
                }

                EqualizerMainScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAudioIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        AudioEffectManager.getInstance(applicationContext).rebindAllSessions()
        viewModel.startEqualizerService()
    }

    private fun handleAudioIntent(intent: Intent?) {
        if (intent == null) return
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
        val packageName = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
        if (sessionId != AudioEffect.ERROR && sessionId >= 0) {
            AudioEffectManager.getInstance(applicationContext).attachAudioSession(sessionId, packageName)
        }
        setResult(RESULT_OK)
    }
}

@Composable
fun EqualizerMainScreen(viewModel: EqualizerViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val verticalScrollState = rememberScrollState()
    val bandsHorizontalScrollState = rememberScrollState()
    val context = LocalContext.current

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (FloatingVolumeOverlay.canDrawOverlays(context)) {
            viewModel.setOverlayEnabled(true)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBackground),
        containerColor = StudioBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        val curveMonitorSlot: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                PinnedCurveMonitor(
                    bands = uiState.activeBands,
                    isEnabled = uiState.isEnabled,
                    bandsCount = uiState.activeBands.size,
                    minFreqHz = uiState.minFreqHz,
                    maxFreqHz = uiState.maxFreqHz,
                    rangeLabel = uiState.rangeLabel,
                    isPinned = uiState.isCurveMonitorPinned,
                    isCollapsed = uiState.isCurveMonitorCollapsed,
                    isLocked = uiState.isControlsLocked,
                    canUndo = uiState.canUndo,
                    canRedo = uiState.canRedo,
                    heightDp = uiState.curveMonitorHeightDp,
                    masterGainDb = uiState.masterGainDb,
                    onMasterGainChanged = { viewModel.setMasterGain(it) },
                    onNudgeMasterGain = { viewModel.nudgeMasterGain(it) },
                    onResetMasterGain = { viewModel.resetMasterGain() },
                    onUndo = { viewModel.undo() },
                    onRedo = { viewModel.redo() },
                    onToggleLock = { viewModel.toggleControlsLocked() },
                    onTogglePin = { viewModel.toggleCurveMonitorPinned() },
                    onToggleCollapse = { viewModel.toggleCurveMonitorCollapsed() },
                    onHeightChanged = { viewModel.setCurveMonitorHeight(it) },
                    onOpenRangeSelector = { viewModel.openRangeSelector() },
                    onOpenFullScreenEditor = { viewModel.openFullScreenCurveEditor() }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            // 1. Optional PINNED monitor (only stays fixed when user turns Pin ON)
            if (uiState.isCurveMonitorPinned) {
                curveMonitorSlot()
            }

            // 2. SCROLLABLE CONTENT (Monitor scrolls along with everything when unpinned)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(verticalScrollState)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 24.dp)
            ) {
                if (!uiState.isCurveMonitorPinned) {
                    curveMonitorSlot()
                }

                Spacer(modifier = Modifier.height(4.dp))

                // HeaderBar: PRO EQUALIZER, 3/16/40 bands tabs, Preset picker, Flat reset, Range selector
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    HeaderBar(
                        isEnabled = uiState.isEnabled,
                        mode = uiState.mode,
                        activePresetName = uiState.activePresetName,
                        rangeLabel = uiState.rangeLabel,
                        onTogglePower = { viewModel.toggleEqualizer(it) },
                        onSwitchMode = { viewModel.switchMode(it) },
                        onOpenPresets = { viewModel.setPresetSheetVisible(true) },
                        onOpenRangeSelector = { viewModel.openRangeSelector() },
                        onResetFlat = { viewModel.resetToFlat() },
                        isLocked = uiState.isControlsLocked
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Master Power Button & Volume / Gain Slider in Decibels (-24 dB to +20 dB)
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    MasterControlCard(
                        isEnabled = uiState.isEnabled,
                        masterGainDb = uiState.masterGainDb,
                        onTogglePower = { viewModel.toggleEqualizer(it) },
                        onMasterGainChanged = { viewModel.setMasterGain(it) },
                        onNudgeMasterGain = { viewModel.nudgeMasterGain(it) },
                        onResetMasterGain = { viewModel.resetMasterGain() },
                        attachedApps = uiState.attachedApps,
                        activeEngineLabel = uiState.activeEngineLabel,
                        hasGlobalControl = uiState.hasGlobalControl,
                        useSystemVolumeMode = uiState.useSystemVolumeMode,
                        isLocked = uiState.isControlsLocked,
                        onToggleSystemVolumeMode = { viewModel.toggleSystemVolumeMode(it) },
                        onRebindSessions = { viewModel.rebindSessions() }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Equalizer Bands: 3-Band Simple, 16-Band Pro, or 40-Band Ultra
                if (uiState.mode == EqMode.SIMPLE_3_BAND) {
                    // Simple 3-Band Mode: Bass (1-250Hz), Mid (250-4kHz), Treble (4-32kHz)
                    SimpleThreeBandView(
                        bassGainDb = uiState.simpleBassDb,
                        midGainDb = uiState.simpleMidDb,
                        trebleGainDb = uiState.simpleTrebleDb,
                        isEnabled = uiState.isEnabled,
                        isLocked = uiState.isControlsLocked,
                        onGainChanged = { type, gain ->
                            viewModel.setSimpleBandGain(type, gain)
                        },
                        onNudge = { type, delta ->
                            viewModel.nudgeSimpleBand(type, delta)
                        },
                        onReset = { type ->
                            viewModel.resetSimpleBand(type)
                        }
                    )
                } else {
                    // Multi-band Mode: 16-Band Pro or 40-Band Ultra
                    val currentBands = uiState.activeBands

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Wide Horizontal Scroll Navigator Strip (Smooth drag & jump without touching sliders)
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            HorizontalScrollNavigator(
                                scrollState = bandsHorizontalScrollState,
                                totalBandsCount = currentBands.size,
                                minFreqHz = uiState.minFreqHz,
                                maxFreqHz = uiState.maxFreqHz
                            )
                        }

                        // Horizontal Scrollable Channel Strips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(bandsHorizontalScrollState)
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            currentBands.forEachIndexed { index, band ->
                                BandSliderColumn(
                                    band = band,
                                    bandIndex = index,
                                    isEnabled = uiState.isEnabled,
                                    isLocked = uiState.isControlsLocked,
                                    onGainChanged = { newGain ->
                                        viewModel.setBandGain(band.id, newGain)
                                    },
                                    onNudge = { deltaDb ->
                                        viewModel.nudgeBand(band.id, deltaDb)
                                    },
                                    onReset = {
                                        viewModel.resetBand(band.id)
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.width(36.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Studio Effects Rack (Preamp with ±1 dB, Bass Boost, 3D Surround, 2nd Speaker Phase Shift, Real-Time Audio Generator)
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    StudioEffectsRack(
                        preampDb = uiState.preampDb,
                        bassBoostPercent = uiState.bassBoostPercent,
                        virtualizerPercent = uiState.virtualizerPercent,
                        phaseShiftDeg = uiState.phaseShiftDeg,
                        isPhaseInverted = uiState.isPhaseInverted,
                        isEnabled = uiState.isEnabled,
                        isLocked = uiState.isControlsLocked,
                        testAudioMode = uiState.testAudioMode,
                        isTestPlaying = uiState.isTestPlaying,
                        onPreampChanged = { viewModel.setPreamp(it) },
                        onBassBoostChanged = { viewModel.setBassBoost(it) },
                        onVirtualizerChanged = { viewModel.setVirtualizer(it) },
                        onPhaseShiftChanged = { viewModel.setPhaseShift(it) },
                        onPhaseInvertChanged = { viewModel.togglePhaseInvert(it) },
                        onToggleTestAudio = { viewModel.toggleTestAudio(it) }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Floating Mini Volume Window Over All Apps (placed at the very bottom)
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    FloatingOverlayToggleCard(
                        isOverlayEnabled = uiState.isOverlayEnabled,
                        overlayStyle = uiState.overlayStyle,
                        onToggleOverlay = { enable ->
                            if (enable && !FloatingVolumeOverlay.canDrawOverlays(context)) {
                                try {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    overlayPermissionLauncher.launch(intent)
                                } catch (_: Throwable) {
                                    try {
                                        overlayPermissionLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                                    } catch (_: Throwable) {}
                                }
                            } else {
                                viewModel.setOverlayEnabled(enable)
                            }
                        },
                        onSelectStyle = { style ->
                            viewModel.setOverlayStyle(style)
                        }
                    )
                }
            }
        }

        // Full Screen Wave Drawing Dialog
        if (uiState.isFullScreenCurveEditorOpen) {
            FullScreenCurveEditorDialog(
                initialBands = uiState.activeBands,
                minFreqHz = uiState.minFreqHz,
                maxFreqHz = uiState.maxFreqHz,
                rangeLabel = uiState.rangeLabel,
                onApply = { newBands ->
                    viewModel.applyFullScreenCurve(newBands)
                },
                onDismiss = { viewModel.closeFullScreenCurveEditor() }
            )
        }

        // Frequency Range Selection Dialog (e.g. 1Hz–32kHz vs 20Hz–20kHz)
        if (uiState.isRangeSelectorOpen) {
            FrequencyRangeDialog(
                currentMinHz = uiState.minFreqHz,
                currentMaxHz = uiState.maxFreqHz,
                onApplyRange = { minHz, maxHz ->
                    viewModel.setFrequencyRange(minHz, maxHz)
                },
                onDismiss = { viewModel.closeRangeSelector() }
            )
        }

        // Preset Bottom Sheet
        if (uiState.isPresetSheetVisible) {
            PresetSelectorSheet(
                presets = uiState.presets,
                activePresetId = uiState.activePresetId,
                onPresetSelected = { viewModel.applyPreset(it) },
                onDeletePreset = { viewModel.deletePreset(it) },
                onOpenSaveDialog = { viewModel.openSavePresetDialog() },
                onDismiss = { viewModel.setPresetSheetVisible(false) }
            )
        }

        // Save Custom Preset Dialog
        if (uiState.isSavePresetDialogVisible) {
            SavePresetDialog(
                onDismiss = { viewModel.closeSavePresetDialog() },
                onSave = { name -> viewModel.saveCurrentPreset(name) }
            )
        }
    }
}
