package emsoft.weather.backend.openmeteo

import java.time.Duration

/**
 * Wkompilowana domyślna konfiguracja wbudowanej wtyczki `Open-Meteo`.
 *
 * Open-Meteo jest darmowym, otwartym API (CC BY 4.0) niewymagającym klucza ani rejestracji.
 * Zmiana [ALLOW_USER_EDIT] na `false` ukrywa przycisk „Konfiguruj” w Ustawieniach i wymusza
 * korzystanie wyłącznie ze stałych domyślnych poniżej.
 */
internal object OpenMeteoDefaults {
    const val FORECAST_BASE_URL: String = "https://api.open-meteo.com"
    const val AIR_QUALITY_BASE_URL: String = "https://air-quality-api.open-meteo.com"
    const val GEOCODING_BASE_URL: String = "https://geocoding-api.open-meteo.com"

    const val DEFAULT_MODEL: String = "best_match"
    const val DEFAULT_FORECAST_DAYS: String = "14"
    const val INCLUDE_AIR_QUALITY: Boolean = true
    const val ALLOW_USER_EDIT: Boolean = true

    val FORECAST_TTL: Duration = Duration.ofMinutes(15)
}
