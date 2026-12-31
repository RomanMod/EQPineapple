package com.example.model

/**
 * Display variants for the floating mini volume window over other apps.
 */
enum class OverlayStyle(
    val shortTitleRu: String,
    val subtitleRu: String
) {
    FULL(
        shortTitleRu = "Шкала и ±1",
        subtitleRu = "Ползунок и кнопки ±1 поверх приложений"
    ),
    SLIDER_ONLY(
        shortTitleRu = "Ползунок",
        subtitleRu = "Только ползунок поверх приложений"
    ),
    BUTTONS_ONLY(
        shortTitleRu = "Только ±1",
        subtitleRu = "Только кнопки ±1 поверх приложений"
    ),
    SLIM(
        shortTitleRu = "Одна строка",
        subtitleRu = "Без полосы переноса • удержание 1 сек"
    ),
    SLIM_FAST(
        shortTitleRu = "Громкость 1 с",
        subtitleRu = "Общая громкость телефона (0–100) • удержание 1 сек"
    )
}
