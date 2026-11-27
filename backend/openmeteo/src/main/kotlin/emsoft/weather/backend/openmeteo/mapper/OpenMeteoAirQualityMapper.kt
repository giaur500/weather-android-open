package emsoft.weather.backend.openmeteo.mapper

import emsoft.weather.backend.openmeteo.remote.dto.AirQualityResponseDto
import emsoft.weather.core.domain.model.AirQuality
import emsoft.weather.core.domain.model.AirQualityScale
import kotlin.math.roundToInt

/**
 * Mapuje odpowiedź Open-Meteo Air Quality API (`european_aqi` + podindeksy poszczególnych
 * zanieczyszczeń) na domenowy [AirQuality] w 6-stopniowej europejskiej skali [AirQualityScale.EAQI].
 */
internal class OpenMeteoAirQualityMapper {

    fun map(dto: AirQualityResponseDto, languageTag: String): AirQuality? {
        val cur = dto.current ?: return null
        val rawIndex = cur.europeanAqi?.roundToInt() ?: return null
        val categoryIndex = eaqiCategoryIndex(rawIndex)
        val polish = WmoConditionMapper.isPolish(languageTag)

        val primaryPollutant = listOf(
            "PM2.5" to cur.europeanAqiPm25,
            "PM10" to cur.europeanAqiPm10,
            "NO2" to cur.europeanAqiNo2,
            "O3" to cur.europeanAqiO3,
            "SO2" to cur.europeanAqiSo2,
        )
            .mapNotNull { (name, value) -> value?.let { name to it } }
            .maxByOrNull { it.second }
            ?.first

        val texts = guidance(categoryIndex, polish)
        return AirQuality(
            index = rawIndex,
            category = texts.category,
            categoryIndex = categoryIndex,
            primaryPollutant = primaryPollutant,
            generalMessage = texts.general,
            sensitiveMessage = texts.sensitive,
            scale = AirQualityScale.EAQI,
            maxCategoryIndex = AirQualityScale.EAQI.levels,
        )
    }

    private fun eaqiCategoryIndex(aqi: Int): Int = when {
        aqi <= 20 -> 1
        aqi <= 40 -> 2
        aqi <= 60 -> 3
        aqi <= 80 -> 4
        aqi <= 100 -> 5
        else -> 6
    }

    private data class EaqiTexts(
        val category: String,
        val general: String,
        val sensitive: String,
    )

    private fun guidance(level: Int, polish: Boolean): EaqiTexts = when (level) {
        1 -> if (polish) {
            EaqiTexts(
                category = "Bardzo dobra",
                general = "Powietrze jest czyste — idealne warunki do aktywności na świeżym powietrzu.",
                sensitive = "Brak ograniczeń dla osób wrażliwych.",
            )
        } else {
            EaqiTexts(
                category = "Good",
                general = "Air quality is good — enjoy your usual outdoor activities.",
                sensitive = "No restrictions for sensitive groups.",
            )
        }
        2 -> if (polish) {
            EaqiTexts(
                category = "Dobra",
                general = "Dobre warunki do aktywności na zewnątrz.",
                sensitive = "Większość osób może bezpiecznie przebywać na zewnątrz.",
            )
        } else {
            EaqiTexts(
                category = "Fair",
                general = "Enjoy your usual outdoor activities.",
                sensitive = "Acceptable air quality for most people.",
            )
        }
        3 -> if (polish) {
            EaqiTexts(
                category = "Umiarkowana",
                general = "Warunki akceptowalne dla ogółu populacji.",
                sensitive = "Osoby wrażliwe powinny rozważyć ograniczenie intensywnego wysiłku na zewnątrz.",
            )
        } else {
            EaqiTexts(
                category = "Moderate",
                general = "Acceptable conditions for the general population.",
                sensitive = "Sensitive individuals should consider reducing intense outdoor exertion.",
            )
        }
        4 -> if (polish) {
            EaqiTexts(
                category = "Dostateczna",
                general = "Rozważ ograniczenie intensywnej aktywności fizycznej na zewnątrz.",
                sensitive = "Osoby wrażliwe powinny ograniczyć przebywanie i wysiłek na zewnątrz.",
            )
        } else {
            EaqiTexts(
                category = "Poor",
                general = "Consider reducing intense outdoor activities if you experience symptoms.",
                sensitive = "Sensitive groups should reduce outdoor physical activities.",
            )
        }
        5 -> if (polish) {
            EaqiTexts(
                category = "Zła",
                general = "Ogranicz intensywną aktywność fizyczną na świeżym powietrzu.",
                sensitive = "Osoby wrażliwe powinny unikać wysiłku na zewnątrz.",
            )
        } else {
            EaqiTexts(
                category = "Very poor",
                general = "Reduce physical exertion outdoors, especially if you experience symptoms.",
                sensitive = "Sensitive groups should avoid outdoor physical activities.",
            )
        }
        else -> if (polish) {
            EaqiTexts(
                category = "Bardzo zła",
                general = "Unikaj aktywności fizycznej na zewnątrz.",
                sensitive = "Pozostań w pomieszczeniach i unikaj wietrzenia.",
            )
        } else {
            EaqiTexts(
                category = "Extremely poor",
                general = "Avoid physical activities outdoors.",
                sensitive = "Stay indoors and avoid outdoor exposure.",
            )
        }
    }
}
