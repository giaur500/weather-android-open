package emsoft.weather.backend.openmeteo.remote

import emsoft.weather.backend.openmeteo.OpenMeteoDefaults

/** Adresy bazowe endpointów Open-Meteo (nadpisywane w testach na MockWebServer). */
internal data class OpenMeteoEndpoints(
    val forecastBaseUrl: String = OpenMeteoDefaults.FORECAST_BASE_URL,
    val airQualityBaseUrl: String = OpenMeteoDefaults.AIR_QUALITY_BASE_URL,
    val geocodingBaseUrl: String = OpenMeteoDefaults.GEOCODING_BASE_URL,
)
