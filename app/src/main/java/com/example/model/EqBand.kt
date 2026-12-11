package com.example.model

/**
 * Represents a single frequency equalizer band.
 * Range covers 1 Hz (sub-infra) to 32,000 Hz (ultrasonic air).
 */
data class EqBand(
    val id: Int,
    val freqHz: Float,
    val label: String,
    val category: BandCategory,
    val gainDb: Float = 0f,
    val minDb: Float = -15f,
    val maxDb: Float = 15f
) {
    val gainDisplay: String
        get() {
            val rounded = Math.round(gainDb * 10f) / 10f
            return when {
                rounded > 0f -> "+$rounded dB"
                rounded == 0f || rounded == -0f -> "0 dB"
                else -> "$rounded dB"
            }
        }
}

enum class BandCategory(val titleRu: String, val colorHex: Long) {
    SUB_INFRA("Инфра", 0xFF9333EA),
    SUB_BASS("Саб-бас", 0xFF6366F1),
    BASS("Бас", 0xFF00B0FF),
    LOW_MID("Низ-СЧ", 0xFF14B8A6),
    MID("СЧ", 0xFF10B981),
    HIGH_MID("Верх-СЧ", 0xFFF59E0B),
    TREBLE("ВЧ", 0xFFF97316),
    AIR("Воздух", 0xFFEC4899),
    ULTRA("Ультра", 0xFFE11D48)
}

/**
 * Standard 16 professional frequency points from 1 Hz to 32 kHz.
 */
fun createDefaultBands(): List<EqBand> = listOf(
    EqBand(0, 1f, "1 Hz", BandCategory.SUB_INFRA),
    EqBand(1, 5f, "5 Hz", BandCategory.SUB_INFRA),
    EqBand(2, 10f, "10 Hz", BandCategory.SUB_INFRA),
    EqBand(3, 20f, "20 Hz", BandCategory.SUB_BASS),
    EqBand(4, 40f, "40 Hz", BandCategory.SUB_BASS),
    EqBand(5, 80f, "80 Hz", BandCategory.BASS),
    EqBand(6, 160f, "160 Hz", BandCategory.BASS),
    EqBand(7, 320f, "320 Hz", BandCategory.LOW_MID),
    EqBand(8, 640f, "640 Hz", BandCategory.MID),
    EqBand(9, 1200f, "1.2k", BandCategory.MID),
    EqBand(10, 2500f, "2.5k", BandCategory.HIGH_MID),
    EqBand(11, 5000f, "5k", BandCategory.TREBLE),
    EqBand(12, 10000f, "10k", BandCategory.TREBLE),
    EqBand(13, 16000f, "16k", BandCategory.AIR),
    EqBand(14, 24000f, "24k", BandCategory.AIR),
    EqBand(15, 32000f, "32k", BandCategory.ULTRA)
)

/**
 * Ultra-precision 40 frequency bands spanning 1 Hz to 32 kHz.
 */
fun create40Bands(): List<EqBand> {
    val specs = listOf(
        Pair(1f, BandCategory.SUB_INFRA),
        Pair(2f, BandCategory.SUB_INFRA),
        Pair(3f, BandCategory.SUB_INFRA),
        Pair(5f, BandCategory.SUB_INFRA),
        Pair(7f, BandCategory.SUB_INFRA),
        Pair(10f, BandCategory.SUB_INFRA),
        Pair(14f, BandCategory.SUB_INFRA),
        Pair(20f, BandCategory.SUB_BASS),
        Pair(25f, BandCategory.SUB_BASS),
        Pair(32f, BandCategory.SUB_BASS),
        Pair(40f, BandCategory.SUB_BASS),
        Pair(50f, BandCategory.SUB_BASS),
        Pair(63f, BandCategory.BASS),
        Pair(80f, BandCategory.BASS),
        Pair(100f, BandCategory.BASS),
        Pair(125f, BandCategory.BASS),
        Pair(160f, BandCategory.BASS),
        Pair(200f, BandCategory.BASS),
        Pair(250f, BandCategory.BASS),
        Pair(315f, BandCategory.LOW_MID),
        Pair(400f, BandCategory.LOW_MID),
        Pair(500f, BandCategory.LOW_MID),
        Pair(630f, BandCategory.MID),
        Pair(800f, BandCategory.MID),
        Pair(1000f, BandCategory.MID),
        Pair(1250f, BandCategory.MID),
        Pair(1600f, BandCategory.HIGH_MID),
        Pair(2000f, BandCategory.HIGH_MID),
        Pair(2500f, BandCategory.HIGH_MID),
        Pair(3150f, BandCategory.HIGH_MID),
        Pair(4000f, BandCategory.TREBLE),
        Pair(5000f, BandCategory.TREBLE),
        Pair(6300f, BandCategory.TREBLE),
        Pair(8000f, BandCategory.TREBLE),
        Pair(10000f, BandCategory.TREBLE),
        Pair(12500f, BandCategory.TREBLE),
        Pair(16000f, BandCategory.AIR),
        Pair(20000f, BandCategory.AIR),
        Pair(25000f, BandCategory.AIR),
        Pair(32000f, BandCategory.ULTRA)
    )

    return specs.mapIndexed { index, (freq, category) ->
        val label = when {
            freq < 1000f -> "${freq.toInt()} Hz"
            freq % 1000f == 0f -> "${(freq / 1000f).toInt()}k"
            else -> {
                val inK = freq / 1000f
                val formatted = Math.round(inK * 10f) / 10f
                "${formatted}k"
            }
        }
        EqBand(id = index, freqHz = freq, label = label, category = category)
    }
}
