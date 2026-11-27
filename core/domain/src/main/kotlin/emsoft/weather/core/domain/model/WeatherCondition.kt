package emsoft.weather.core.domain.model

/**
 * Niezależny od backendu rodzaj warunków pogodowych. Każda wtyczka tłumaczy własne kody pogodowe
 * (np. numeryczne kody dostawcy albo standardu WMO) na ten zbiór, dzięki czemu UI oraz wykrywanie
 * trendów nie znają żadnego konkretnego API.
 */
enum class WeatherCondition {
    CLEAR_DAY,
    CLEAR_NIGHT,
    PARTLY_CLOUDY_DAY,
    PARTLY_CLOUDY_NIGHT,
    MOSTLY_CLOUDY_DAY,
    MOSTLY_CLOUDY_NIGHT,
    CLOUDY,
    FOG,
    HAZE,
    DRIZZLE,
    FREEZING_DRIZZLE,
    RAIN,
    FREEZING_RAIN,
    HEAVY_RAIN,
    SHOWERS_DAY,
    SHOWERS_NIGHT,
    THUNDERSTORM,
    SEVERE_STORM,
    THUNDERSTORM_DAY,
    THUNDERSTORM_NIGHT,
    SNOW,
    HEAVY_SNOW,
    SNOW_SHOWERS_DAY,
    SNOW_SHOWERS_NIGHT,
    RAIN_SLEET,
    SNOW_SLEET,
    HAIL,
    WIND,
    HOT,
    COLD,
    UNKNOWN,
    ;

    /** Silna burza lub zjawisko konwekcyjne o dużej gwałtowności. */
    val isStrongStorm: Boolean
        get() = this == THUNDERSTORM || this == SEVERE_STORM

    /** Przelotne / rozproszone burze. */
    val isScatteredStorm: Boolean
        get() = this == THUNDERSTORM_DAY || this == THUNDERSTORM_NIGHT

    /** Jakikolwiek opad albo burza (do odróżniania opadu od mgły przy niskiej widzialności). */
    val isPrecipitationOrStorm: Boolean
        get() = this in PRECIPITATION_OR_STORM

    private companion object {
        val PRECIPITATION_OR_STORM = setOf(
            DRIZZLE,
            FREEZING_DRIZZLE,
            RAIN,
            FREEZING_RAIN,
            HEAVY_RAIN,
            SHOWERS_DAY,
            SHOWERS_NIGHT,
            THUNDERSTORM,
            SEVERE_STORM,
            THUNDERSTORM_DAY,
            THUNDERSTORM_NIGHT,
            SNOW,
            HEAVY_SNOW,
            SNOW_SHOWERS_DAY,
            SNOW_SHOWERS_NIGHT,
            RAIN_SLEET,
            SNOW_SLEET,
            HAIL,
        )
    }
}
