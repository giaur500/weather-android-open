package emsoft.weather.backend.openmeteo.repository

import emsoft.weather.backend.openmeteo.mapper.OpenMeteoLocationMapper
import emsoft.weather.backend.openmeteo.mapper.WmoConditionMapper
import emsoft.weather.backend.openmeteo.remote.OpenMeteoFetchResult
import emsoft.weather.backend.openmeteo.remote.OpenMeteoHttpClient
import emsoft.weather.backend.openmeteo.remote.dto.GeocodingResponseDto
import emsoft.weather.backend.openmeteo.remote.dto.OpenMeteoJson
import emsoft.weather.core.backend.GeocodingBackend
import emsoft.weather.core.backend.ReverseGeocodeOutcome
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.model.WeatherError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Wyszukiwarka miejscowości oparta o Open-Meteo Geocoding API.
 * Open-Meteo nie udostępnia reverse geocodingu, więc [reverseGeocode] zwraca [ReverseGeocodeOutcome.NotFound].
 */
internal class OpenMeteoGeocodingBackend(
    private val http: OpenMeteoHttpClient,
    private val mapper: OpenMeteoLocationMapper = OpenMeteoLocationMapper(),
    private val defaultDispatcher: CoroutineDispatcher,
) : GeocodingBackend {

    override suspend fun search(query: String, languageTag: String): SearchOutcome {
        val trimmed = query.trim()
        if (trimmed.length < 2) return SearchOutcome.Found(emptyList())
        val langCode = if (WmoConditionMapper.isPolish(languageTag)) {
            "pl"
        } else {
            languageTag.substringBefore('-').substringBefore('_').lowercase().ifBlank { "en" }
        }
        return when (val res = http.searchLocations(trimmed, langCode)) {
            is OpenMeteoFetchResult.Failed -> SearchOutcome.Failed(res.error)
            is OpenMeteoFetchResult.Success -> withContext(defaultDispatcher) {
                val dto = runCatching {
                    OpenMeteoJson.decodeFromString<GeocodingResponseDto>(res.body)
                }.getOrNull() ?: return@withContext SearchOutcome.Failed(
                    WeatherError.Malformed("Nieprawidłowy JSON wyszukiwarki Open-Meteo"),
                )
                SearchOutcome.Found(mapper.map(dto))
            }
        }
    }

    override suspend fun reverseGeocode(geocode: Geocode, languageTag: String): ReverseGeocodeOutcome =
        ReverseGeocodeOutcome.NotFound
}
