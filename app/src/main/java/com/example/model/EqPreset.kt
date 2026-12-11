package com.example.model

/**
 * Equalizer preset model supporting both 16-band and 3-band modes.
 */
data class EqPreset(
    val id: String,
    val name: String,
    val isCustom: Boolean,
    val gains: List<Float>, // 16 values for each band (-15f to +15f)
    val bass3: Float = 0f,
    val mid3: Float = 0f,
    val treble3: Float = 0f
) {
    companion object {
        val FLAT = EqPreset(
            id = "preset_flat",
            name = "Flat (Нейтральный)",
            isCustom = false,
            gains = List(16) { 0f },
            bass3 = 0f,
            mid3 = 0f,
            treble3 = 0f
        )

        fun getDefaultPresets(): List<EqPreset> = listOf(
            FLAT,
            EqPreset(
                id = "preset_bass_boost",
                name = "Усиление басов (Bass Boost)",
                isCustom = false,
                // 1Hz, 5Hz, 10Hz, 20Hz, 40Hz, 80Hz, 160Hz, 320Hz, 640Hz, 1.2k, 2.5k, 5k, 10k, 16k, 24k, 32k
                gains = listOf(4f, 5f, 6f, 7f, 8f, 6f, 4f, 2f, 0f, 0f, 0f, 0f, 1f, 1f, 0f, 0f),
                bass3 = 6f, mid3 = 0f, treble3 = 1f
            ),
            EqPreset(
                id = "preset_sub_extreme",
                name = "Субвуфер Экстрим (1-40 Гц)",
                isCustom = false,
                gains = listOf(8f, 9f, 10f, 11f, 9f, 6f, 3f, 0f, -1f, -2f, -1f, 0f, 0f, 0f, 0f, 0f),
                bass3 = 9f, mid3 = -1f, treble3 = 0f
            ),
            EqPreset(
                id = "preset_rock_metal",
                name = "Рок / Метал (Punch & Drive)",
                isCustom = false,
                gains = listOf(2f, 3f, 4f, 5f, 6f, 4f, 1f, -1f, -2f, 1f, 3f, 5f, 6f, 5f, 3f, 1f),
                bass3 = 5f, mid3 = -1f, treble3 = 5f
            ),
            EqPreset(
                id = "preset_pop",
                name = "Поп-музыка (Bright Pop)",
                isCustom = false,
                gains = listOf(0f, 1f, 2f, 3f, 4f, 3f, 1f, 0f, 1f, 2f, 3f, 4f, 5f, 4f, 2f, 1f),
                bass3 = 3f, mid3 = 1f, treble3 = 4f
            ),
            EqPreset(
                id = "preset_electronic",
                name = "Электроника / Клуб (EDM)",
                isCustom = false,
                gains = listOf(5f, 6f, 7f, 8f, 9f, 7f, 3f, -1f, -2f, 0f, 2f, 5f, 7f, 6f, 4f, 2f),
                bass3 = 7f, mid3 = -1f, treble3 = 6f
            ),
            EqPreset(
                id = "preset_acoustic",
                name = "Акустика и сцена (Acoustic)",
                isCustom = false,
                gains = listOf(0f, 0f, 1f, 2f, 3f, 2f, 1f, 2f, 3f, 3f, 4f, 4f, 5f, 5f, 3f, 2f),
                bass3 = 2f, mid3 = 3f, treble3 = 4f
            ),
            EqPreset(
                id = "preset_jazz",
                name = "Джаз и блюз (Smooth Jazz)",
                isCustom = false,
                gains = listOf(1f, 2f, 3f, 4f, 4f, 3f, 2f, 2f, 2f, 2f, 3f, 3f, 4f, 3f, 2f, 1f),
                bass3 = 3f, mid3 = 2f, treble3 = 3f
            ),
            EqPreset(
                id = "preset_vocal",
                name = "Четкий голос (Vocal & Podcasts)",
                isCustom = false,
                gains = listOf(-6f, -5f, -4f, -3f, -2f, -1f, 0f, 1f, 3f, 5f, 4f, 3f, 2f, 1f, 0f, -1f),
                bass3 = -3f, mid3 = 4f, treble3 = 2f
            ),
            EqPreset(
                id = "preset_crystal_air",
                name = "Кристальный воздух (16-32 кГц)",
                isCustom = false,
                gains = listOf(0f, 0f, 0f, 0f, 1f, 1f, 0f, 0f, 1f, 2f, 3f, 5f, 8f, 10f, 11f, 12f),
                bass3 = 1f, mid3 = 1f, treble3 = 8f
            ),
            EqPreset(
                id = "preset_gaming",
                name = "Гейминг (Шаги и позиционирование)",
                isCustom = false,
                gains = listOf(-3f, -2f, -1f, 0f, 1f, 2f, -2f, -1f, 1f, 3f, 6f, 7f, 5f, 3f, 1f, 0f),
                bass3 = 1f, mid3 = 2f, treble3 = 6f
            ),
            EqPreset(
                id = "preset_v_shape",
                name = "V-образная АЧХ (Loudness V-Curve)",
                isCustom = false,
                gains = listOf(5f, 6f, 7f, 8f, 7f, 5f, 2f, -1f, -3f, -2f, 1f, 4f, 6f, 8f, 6f, 4f),
                bass3 = 7f, mid3 = -2f, treble3 = 6f
            ),
            EqPreset(
                id = "preset_night",
                name = "Ночной режим (Тихий / Без гула)",
                isCustom = false,
                gains = listOf(-8f, -8f, -7f, -6f, -5f, -4f, -2f, 1f, 2f, 2f, 1f, 0f, -1f, -2f, -3f, -4f),
                bass3 = -6f, mid3 = 2f, treble3 = -1f
            )
        )
    }
}
