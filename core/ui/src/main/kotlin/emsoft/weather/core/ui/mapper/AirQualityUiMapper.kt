package emsoft.weather.core.ui.mapper

import emsoft.weather.core.domain.model.AirQuality
import emsoft.weather.core.domain.model.AirQualityScale
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.ui.format.WeatherFormatter
import emsoft.weather.core.ui.model.AirQualityDetailsUi
import emsoft.weather.core.ui.model.AirQualityGroup
import emsoft.weather.core.ui.model.AirQualityMessageUi
import emsoft.weather.core.ui.model.AirQualityTileUi

/** Mapowanie kafelka i ekranu szczegółów jakości powietrza EAQI. */
internal class AirQualityUiMapper(private val format: WeatherFormatter) {

    fun tile(airQuality: AirQuality?): AirQualityTileUi? {
        airQuality ?: return null
        val levels = airQuality.maxCategoryIndex.coerceAtLeast(1)
        val level = level(airQuality, levels) ?: return null
        val caption = caption(airQuality, level) ?: return null
        return AirQualityTileUi(caption = caption, position = WeatherUiMapper.airQualityPosition(level, levels))
    }

    fun details(forecast: Forecast): AirQualityDetailsUi? {
        val airQuality = forecast.airQuality ?: return null
        val levels = airQuality.maxCategoryIndex.coerceAtLeast(1)
        val level = level(airQuality, levels) ?: return null
        val category = caption(airQuality, level) ?: return null
        return AirQualityDetailsUi(
            headline = format.airQualityHeadline(category),
            position = WeatherUiMapper.airQualityPosition(level, levels),
            primaryPollutant = airQuality.primaryPollutant?.let(format::pollutant),
            messages = messages(airQuality),
            isEaqiScale = airQuality.scale == AirQualityScale.EAQI,
        )
    }

    /** Poziom `1..levels`: numer kategorii, a gdy go brak — indeks (w EAQI równy poziomowi). */
    private fun level(airQuality: AirQuality, levels: Int): Int? =
        (airQuality.categoryIndex ?: airQuality.index)?.coerceIn(1, levels)

    private fun caption(airQuality: AirQuality, level: Int): String? =
        airQuality.category?.takeIf { it.isNotBlank() } ?: format.airQualityCategoryName(level)

    /**
     * Opisy z serwisu: jednakowe dla obu grup — jeden, bez etykiety; różne — po etykiecie grupy,
     * od małej litery.
     */
    private fun messages(airQuality: AirQuality): List<AirQualityMessageUi> {
        val general = airQuality.generalMessage
        val sensitive = airQuality.sensitiveMessage
        if (general != null && sensitive != null && sameText(general, sensitive)) return listOf(AirQualityMessageUi(null, general))
        return listOfNotNull(
            general?.let { AirQualityMessageUi(AirQualityGroup.GENERAL, afterLabel(it)) },
            sensitive?.let { AirQualityMessageUi(AirQualityGroup.SENSITIVE, afterLabel(it)) },
        )
    }

    private fun sameText(first: String, second: String): Boolean =
        first.replace('\u00A0', ' ').trim().equals(second.replace('\u00A0', ' ').trim(), ignoreCase = true)

    /** Po etykiecie z dwukropkiem zdanie idzie od małej litery — chyba że zaczyna się skrótem („PM2.5”). */
    private fun afterLabel(text: String): String {
        val acronym = text.length > 1 && text[0].isUpperCase() && (text[1].isUpperCase() || text[1].isDigit())
        return if (acronym) text else text.replaceFirstChar { it.lowercase(format.locale) }
    }
}
