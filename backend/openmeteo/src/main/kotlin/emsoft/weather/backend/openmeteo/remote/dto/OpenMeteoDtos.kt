package emsoft.weather.backend.openmeteo.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val OpenMeteoJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

/** Zapisany w [emsoft.weather.core.backend.ScopedCacheStore] pakiet surowych odpowiedzi JSON. */
@Serializable
internal data class CachedOpenMeteoBundleDto(
    val forecastJson: String,
    val airQualityJson: String? = null,
    val fullScope: Boolean,
    val latitude: Double,
    val longitude: Double,
    val languageTag: String,
    val configFingerprint: String = "",
)

@Serializable
internal data class ForecastResponseDto(
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("utc_offset_seconds")
    val utcOffsetSeconds: Int = 0,
    val timezone: String? = null,
    val current: CurrentDto? = null,
    @SerialName("minutely_15")
    val minutely15: Minutely15Dto? = null,
    val hourly: HourlyDto? = null,
    val daily: DailyDto? = null,
)

@Serializable
internal data class CurrentDto(
    val time: String? = null,
    @SerialName("temperature_2m")
    val temperature2m: Double? = null,
    @SerialName("relative_humidity_2m")
    val relativeHumidity2m: Double? = null,
    @SerialName("apparent_temperature")
    val apparentTemperature: Double? = null,
    @SerialName("is_day")
    val isDay: Int? = null,
    val precipitation: Double? = null,
    val snowfall: Double? = null,
    @SerialName("weather_code")
    val weatherCode: Int? = null,
    @SerialName("cloud_cover")
    val cloudCover: Double? = null,
    @SerialName("pressure_msl")
    val pressureMsl: Double? = null,
    @SerialName("wind_speed_10m")
    val windSpeed10m: Double? = null,
    @SerialName("wind_direction_10m")
    val windDirection10m: Double? = null,
    @SerialName("wind_gusts_10m")
    val windGusts10m: Double? = null,
)

@Serializable
internal data class Minutely15Dto(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m")
    val temperature2m: List<Double?> = emptyList(),
    @SerialName("apparent_temperature")
    val apparentTemperature: List<Double?> = emptyList(),
    @SerialName("relative_humidity_2m")
    val relativeHumidity2m: List<Double?> = emptyList(),
    @SerialName("dew_point_2m")
    val dewPoint2m: List<Double?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
    val snowfall: List<Double?> = emptyList(),
    @SerialName("weather_code")
    val weatherCode: List<Int?> = emptyList(),
    val visibility: List<Double?> = emptyList(),
    @SerialName("wind_speed_10m")
    val windSpeed10m: List<Double?> = emptyList(),
    @SerialName("wind_direction_10m")
    val windDirection10m: List<Double?> = emptyList(),
    @SerialName("wind_gusts_10m")
    val windGusts10m: List<Double?> = emptyList(),
    @SerialName("is_day")
    val isDay: List<Int?> = emptyList(),
)

@Serializable
internal data class HourlyDto(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m")
    val temperature2m: List<Double?> = emptyList(),
    @SerialName("relative_humidity_2m")
    val relativeHumidity2m: List<Double?> = emptyList(),
    @SerialName("dew_point_2m")
    val dewPoint2m: List<Double?> = emptyList(),
    @SerialName("apparent_temperature")
    val apparentTemperature: List<Double?> = emptyList(),
    @SerialName("precipitation_probability")
    val precipitationProbability: List<Int?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
    val snowfall: List<Double?> = emptyList(),
    @SerialName("weather_code")
    val weatherCode: List<Int?> = emptyList(),
    @SerialName("pressure_msl")
    val pressureMsl: List<Double?> = emptyList(),
    @SerialName("cloud_cover")
    val cloudCover: List<Double?> = emptyList(),
    val visibility: List<Double?> = emptyList(),
    @SerialName("wind_speed_10m")
    val windSpeed10m: List<Double?> = emptyList(),
    @SerialName("wind_direction_10m")
    val windDirection10m: List<Double?> = emptyList(),
    @SerialName("wind_gusts_10m")
    val windGusts10m: List<Double?> = emptyList(),
    @SerialName("uv_index")
    val uvIndex: List<Double?> = emptyList(),
    @SerialName("is_day")
    val isDay: List<Int?> = emptyList(),
)

@Serializable
internal data class DailyDto(
    val time: List<String> = emptyList(),
    @SerialName("weather_code")
    val weatherCode: List<Int?> = emptyList(),
    @SerialName("temperature_2m_max")
    val temperature2mMax: List<Double?> = emptyList(),
    @SerialName("temperature_2m_min")
    val temperature2mMin: List<Double?> = emptyList(),
    val sunrise: List<String?> = emptyList(),
    val sunset: List<String?> = emptyList(),
    @SerialName("uv_index_max")
    val uvIndexMax: List<Double?> = emptyList(),
    @SerialName("precipitation_sum")
    val precipitationSum: List<Double?> = emptyList(),
    @SerialName("snowfall_sum")
    val snowfallSum: List<Double?> = emptyList(),
    @SerialName("precipitation_probability_max")
    val precipitationProbabilityMax: List<Int?> = emptyList(),
    @SerialName("wind_speed_10m_max")
    val windSpeed10mMax: List<Double?> = emptyList(),
    @SerialName("wind_direction_10m_dominant")
    val windDirection10mDominant: List<Double?> = emptyList(),
)

@Serializable
internal data class AirQualityResponseDto(
    @SerialName("utc_offset_seconds")
    val utcOffsetSeconds: Int = 0,
    val current: AirQualityCurrentDto? = null,
)

@Serializable
internal data class AirQualityCurrentDto(
    val time: String? = null,
    @SerialName("european_aqi")
    val europeanAqi: Double? = null,
    @SerialName("european_aqi_pm2_5")
    val europeanAqiPm25: Double? = null,
    @SerialName("european_aqi_pm10")
    val europeanAqiPm10: Double? = null,
    @SerialName("european_aqi_nitrogen_dioxide")
    val europeanAqiNo2: Double? = null,
    @SerialName("european_aqi_ozone")
    val europeanAqiO3: Double? = null,
    @SerialName("european_aqi_sulphur_dioxide")
    val europeanAqiSo2: Double? = null,
)

@Serializable
internal data class GeocodingResponseDto(
    val results: List<GeocodingResultDto> = emptyList(),
)

@Serializable
internal data class GeocodingResultDto(
    val id: Long? = null,
    val name: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val country: String? = null,
    @SerialName("country_code")
    val countryCode: String? = null,
    val admin1: String? = null,
    val timezone: String? = null,
)
