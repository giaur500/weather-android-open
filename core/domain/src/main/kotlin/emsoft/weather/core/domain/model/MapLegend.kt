package emsoft.weather.core.domain.model

/**
 * Opis paska kolorów w zwiniętej pastylce legendy mapy — czysty Kotlin (kolory ARGB jako `Long`),
 * bez zależności od Compose.
 */
data class LegendMiniStripSpec(
    val colorsArgb: List<Long>,
    val segmentWidthDp: Int,
)

/** Pojedynczy wiersz rozwiniętej legendy warstwy mapy. */
data class LegendRowSpec(
    val colorArgb: Long,
    val metricLabel: LocalizedText,
    val imperialLabel: LocalizedText = metricLabel,
)

/** Sekcja rozwiniętej legendy warstwy mapy (np. „Deszcz”, „Grad”, „Śnieg”). */
data class LegendSectionSpec(
    val metricTitle: LocalizedText,
    val imperialTitle: LocalizedText = metricTitle,
    val rows: List<LegendRowSpec>,
)

/**
 * Kompletna definicja legendy warstwy mapy dostarczana przez wtyczkę backendu. Dzięki temu ekran
 * mapy rysuje paletę dowolnego dostawcy kafelków bez zaszytych kolorów konkretnego serwisu.
 */
data class MapLegendSpec(
    val collapsedLeftMetric: LocalizedText,
    val collapsedLeftImperial: LocalizedText = collapsedLeftMetric,
    val collapsedRightMetric: LocalizedText? = null,
    val collapsedRightImperial: LocalizedText? = collapsedRightMetric,
    val miniStrips: List<LegendMiniStripSpec>,
    val sections: List<LegendSectionSpec>,
)
