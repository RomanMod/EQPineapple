package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.EqBand
import com.example.model.EqMode
import com.example.model.EqPreset
import com.example.model.OverlayStyle
import com.example.model.createDefaultBands
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.UUID

class PresetRepository(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("pro_eq_prefs", Context.MODE_PRIVATE)

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val presetListType = Types.newParameterizedType(List::class.java, PresetDto::class.java)
    private val presetAdapter = moshi.adapter<List<PresetDto>>(presetListType)

    data class PresetDto(
        val id: String,
        val name: String,
        val gains: List<Float>,
        val bass3: Float,
        val mid3: Float,
        val treble3: Float
    )

    fun getAllPresets(): List<EqPreset> {
        val builtIn = EqPreset.getDefaultPresets()
        val custom = getCustomPresets()
        return builtIn + custom
    }

    fun getCustomPresets(): List<EqPreset> {
        val json = prefs.getString("custom_presets_json", null) ?: return emptyList()
        return try {
            val dtos = presetAdapter.fromJson(json) ?: emptyList()
            dtos.map { dto ->
                EqPreset(
                    id = dto.id,
                    name = dto.name,
                    isCustom = true,
                    gains = dto.gains,
                    bass3 = dto.bass3,
                    mid3 = dto.mid3,
                    treble3 = dto.treble3
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveCustomPreset(name: String, bands: List<EqBand>, bass3: Float, mid3: Float, treble3: Float): EqPreset {
        val currentCustom = getCustomPresets().toMutableList()
        val newPreset = EqPreset(
            id = "custom_" + UUID.randomUUID().toString().take(8),
            name = name.trim().ifEmpty { "Мой пресет ${currentCustom.size + 1}" },
            isCustom = true,
            gains = bands.map { it.gainDb },
            bass3 = bass3,
            mid3 = mid3,
            treble3 = treble3
        )
        currentCustom.add(0, newPreset)
        persistCustomPresets(currentCustom)
        return newPreset
    }

    fun deleteCustomPreset(presetId: String) {
        val currentCustom = getCustomPresets().filterNot { it.id == presetId }
        persistCustomPresets(currentCustom)
    }

    private fun persistCustomPresets(presets: List<EqPreset>) {
        val dtos = presets.map {
            PresetDto(
                id = it.id,
                name = it.name,
                gains = it.gains,
                bass3 = it.bass3,
                mid3 = it.mid3,
                treble3 = it.treble3
            )
        }
        val json = presetAdapter.toJson(dtos)
        prefs.edit().putString("custom_presets_json", json).apply()
    }

    // Active state persistence
    fun saveActiveState(
        isEnabled: Boolean,
        mode: EqMode,
        activePresetId: String?,
        bands16: List<EqBand>,
        bands40: List<EqBand>,
        bass3: Float,
        mid3: Float,
        treble3: Float,
        bassBoost: Int,
        virtualizer: Int,
        preamp: Float,
        masterGain: Float = 0f
    ) {
        val editor = prefs.edit()
        editor.putBoolean("is_enabled", isEnabled)
        editor.putString("mode", mode.name)
        editor.putString("active_preset_id", activePresetId)
        editor.putFloat("bass3", bass3)
        editor.putFloat("mid3", mid3)
        editor.putFloat("treble3", treble3)
        editor.putInt("bass_boost", bassBoost)
        editor.putInt("virtualizer", virtualizer)
        editor.putFloat("preamp", preamp)
        editor.putFloat("master_gain", masterGain)

        bands16.forEachIndexed { index, band ->
            editor.putFloat("band16_$index", band.gainDb)
            editor.putFloat("band_$index", band.gainDb)
        }
        bands40.forEachIndexed { index, band ->
            editor.putFloat("band40_$index", band.gainDb)
        }
        editor.apply()
    }

    fun saveIsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("is_enabled", enabled).apply()
    }

    fun loadIsEnabled(): Boolean = prefs.getBoolean("is_enabled", true)
    fun loadMasterGain(): Float = prefs.getFloat("master_gain", 0f)

    fun loadMode(): EqMode {
        val name = prefs.getString("mode", EqMode.PRO_16_BAND.name)
        return try {
            EqMode.valueOf(name ?: EqMode.PRO_16_BAND.name)
        } catch (_: Throwable) {
            EqMode.PRO_16_BAND
        }
    }

    fun loadActivePresetId(): String? = prefs.getString("active_preset_id", EqPreset.FLAT.id)

    fun loadBands16(): List<EqBand> {
        val defaultBands = createDefaultBands()
        return defaultBands.mapIndexed { index, band ->
            val savedGain = prefs.getFloat("band16_$index", prefs.getFloat("band_$index", band.gainDb))
            band.copy(gainDb = savedGain)
        }
    }

    fun loadBands40(): List<EqBand> {
        val defaultBands = com.example.model.create40Bands()
        return defaultBands.mapIndexed { index, band ->
            val savedGain = prefs.getFloat("band40_$index", band.gainDb)
            band.copy(gainDb = savedGain)
        }
    }

    fun loadBass3(): Float = prefs.getFloat("bass3", 0f)
    fun loadMid3(): Float = prefs.getFloat("mid3", 0f)
    fun loadTreble3(): Float = prefs.getFloat("treble3", 0f)
    fun loadBassBoost(): Int = prefs.getInt("bass_boost", 0)
    fun loadVirtualizer(): Int = prefs.getInt("virtualizer", 0)
    fun loadPreamp(): Float = prefs.getFloat("preamp", 0f)

    fun saveFrequencyRange(minHz: Float, maxHz: Float) {
        prefs.edit()
            .putFloat("min_freq_hz", minHz)
            .putFloat("max_freq_hz", maxHz)
            .apply()
    }

    fun loadMinFreqHz(): Float = prefs.getFloat("min_freq_hz", 1f)
    fun loadMaxFreqHz(): Float = prefs.getFloat("max_freq_hz", 32000f)

    fun savePhaseShift(degrees: Int, inverted: Boolean) {
        prefs.edit()
            .putInt("phase_shift_deg", degrees)
            .putBoolean("phase_inverted", inverted)
            .apply()
    }

    fun loadPhaseShiftDeg(): Int = prefs.getInt("phase_shift_deg", 0)
    fun loadPhaseInverted(): Boolean = prefs.getBoolean("phase_inverted", false)

    fun saveCurveMonitorPinned(pinned: Boolean) {
        prefs.edit().putBoolean("curve_monitor_pinned", pinned).apply()
    }

    fun loadCurveMonitorPinned(): Boolean = prefs.getBoolean("curve_monitor_pinned", false)

    fun saveCurveMonitorCollapsed(collapsed: Boolean) {
        prefs.edit().putBoolean("curve_monitor_collapsed", collapsed).apply()
    }

    fun loadCurveMonitorCollapsed(): Boolean = prefs.getBoolean("curve_monitor_collapsed", false)

    fun saveCurveMonitorHeightDp(heightDp: Float) {
        prefs.edit().putFloat("curve_monitor_height_dp", heightDp.coerceIn(56f, 240f)).apply()
    }

    fun loadCurveMonitorHeightDp(): Float = prefs.getFloat("curve_monitor_height_dp", 130f).coerceIn(56f, 240f)

    fun saveFloatingOverlayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("floating_overlay_enabled", enabled).apply()
    }

    fun loadFloatingOverlayEnabled(): Boolean = prefs.getBoolean("floating_overlay_enabled", false)

    fun saveFloatingOverlayStyle(style: OverlayStyle) {
        prefs.edit().putString("floating_overlay_style", style.name).apply()
    }

    fun loadFloatingOverlayStyle(): OverlayStyle {
        val raw = prefs.getString("floating_overlay_style", OverlayStyle.FULL.name)
        return try {
            OverlayStyle.valueOf(raw ?: OverlayStyle.FULL.name)
        } catch (_: Throwable) {
            OverlayStyle.FULL
        }
    }

    fun saveControlsLocked(locked: Boolean) {
        prefs.edit().putBoolean("controls_locked", locked).apply()
    }

    fun loadControlsLocked(): Boolean = prefs.getBoolean("controls_locked", false)

    fun saveSystemVolumeMode(enabled: Boolean) {
        prefs.edit().putBoolean("system_volume_mode", enabled).apply()
    }

    fun loadSystemVolumeMode(): Boolean = prefs.getBoolean("system_volume_mode", false)
}
