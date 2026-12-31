package com.example.model

/**
 * Display variants for the floating mini volume window over other apps.
 */
enum class OverlayStyle(
    val shortTitleRu: String,
    val subtitleRu: String
) {
    FULL(
        shortTitleRu = "Шкала ±",
        subtitleRu = "Ползунок и кнопки ±1 поверх приложений"
    ),
    SLIDER_ONLY(
        shortTitleRu = "Ползунок",
        subtitleRu = "Только ползунок поверх приложений"
    ),
    BUTTONS_ONLY(
        shortTitleRu = "Только ±",
        subtitleRu = "Только кнопки ±1 поверх приложений"
    )
}
