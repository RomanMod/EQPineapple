package com.example.model

enum class EqMode(val titleRu: String, val descriptionRu: String) {
    SIMPLE_3_BAND("3 полосы (Simple)", "Быстрая настройка: Низкие, Средние, Высокие частоты"),
    PRO_16_BAND("16 полос (Pro)", "Студийный контроль от 1 Гц до 32 кГц с шагом ±1 dB"),
    ULTRA_40_BAND("40 полос (Ultra)", "Ультра-прецизионный мастеринг от 1 Гц до 32 кГц")
}

enum class SimpleBandType(
    val titleRu: String,
    val subtitleRu: String,
    val freqRangeRu: String,
    val colorHex: Long
) {
    BASS("Низкие", "Бас и суб-бас", "1 Гц – 250 Гц", 0xFF00E5FF),
    MID("Средние", "Вокал и инструменты", "250 Гц – 4 кГц", 0xFF10B981),
    TREBLE("Высокие", "Воздух и детализация", "4 кГц – 32 кГц", 0xFFF59E0B)
}
