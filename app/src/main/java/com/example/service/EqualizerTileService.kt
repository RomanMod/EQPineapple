package com.example.service

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.R
import com.example.data.PresetRepository
import com.example.model.EqMode
import com.example.model.EqPreset

/**
 * Android Quick Settings Tile (Шторка быстрых настроек сверху экрана).
 * Displays live EQ ON/OFF status, active preset, and toggles Pro EQ directly from the pull-down shade.
 */
class EqualizerTileService : TileService() {

    companion object {
        fun requestTileUpdate(context: Context) {
            try {
                requestListeningState(
                    context,
                    ComponentName(context, EqualizerTileService::class.java)
                )
            } catch (_: Throwable) {}
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        syncAndRefreshTile()
    }

    override fun onClick() {
        super.onClick()
        val repo = PresetRepository(applicationContext)
        val audioManager = AudioEffectManager.getInstance(applicationContext)

        val currentEnabled = repo.loadIsEnabled()
        val newState = !currentEnabled

        repo.saveIsEnabled(newState)
        audioManager.setEnabled(newState)

        // Ensure saved audio effects & shade summary are loaded even on cold start
        loadSavedSettingsToManager(repo, audioManager)

        // Start or refresh foreground service notification in the shade
        try {
            EqualizerService.start(applicationContext)
        } catch (_: Throwable) {}

        updateTileUi(newState, audioManager.statusInfo.value)
    }

    private fun syncAndRefreshTile() {
        val repo = PresetRepository(applicationContext)
        val audioManager = AudioEffectManager.getInstance(applicationContext)
        val isEnabled = repo.loadIsEnabled()
        if (audioManager.isEnabled() != isEnabled) {
            audioManager.setEnabled(isEnabled)
        }
        loadSavedSettingsToManager(repo, audioManager)
        updateTileUi(isEnabled, audioManager.statusInfo.value)
    }

    private fun loadSavedSettingsToManager(
        repo: PresetRepository,
        audioManager: AudioEffectManager
    ) {
        val mode = repo.loadMode()
        val activePresetId = repo.loadActivePresetId()
        val presetName = repo.getAllPresets().find { it.id == activePresetId }?.name ?: EqPreset.FLAT.name
        val masterGain = repo.loadMasterGain()
        val preamp = repo.loadPreamp()
        val bassBoost = repo.loadBassBoost()
        val virtualizer = repo.loadVirtualizer()
        val modeShort = when (mode) {
            EqMode.SIMPLE_3_BAND -> "3 пол."
            EqMode.PRO_16_BAND -> "16 пол."
            EqMode.ULTRA_40_BAND -> "40 пол."
        }
        audioManager.updateShadeStatus(
            presetName = presetName,
            masterGainDb = masterGain,
            preampDb = preamp,
            modeTitle = modeShort,
            bassBoostPercent = bassBoost,
            virtualizerPercent = virtualizer
        )
    }

    private fun updateTileUi(isEnabled: Boolean, status: EqualizerShadeStatus) {
        val tile = qsTile ?: return
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_equalizer)
        tile.label = "Эквалайзер"
        tile.state = if (isEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (isEnabled) {
                "ВКЛ • ${status.presetName}"
            } else {
                "ВЫКЛ"
            }
        }
        tile.updateTile()
    }
}
