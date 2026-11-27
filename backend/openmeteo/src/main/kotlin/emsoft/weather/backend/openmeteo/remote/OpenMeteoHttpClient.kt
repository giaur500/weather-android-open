package emsoft.weather.backend.openmeteo.remote

import emsoft.weather.core.domain.model.WeatherError
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

internal sealed interface OpenMeteoFetchResult {
    data class Success(val body: String) : OpenMeteoFetchResult
    data class Failed(val error: WeatherError) : OpenMeteoFetchResult
}

/**
 * Lekki klient HTTP dla endpointów Open-Meteo (prognoza, jakość powietrza EAQI, wyszukiwarka).
 */
internal class OpenMeteoHttpClient(
    private val client: OkHttpClient,
    private val endpoints: OpenMeteoEndpoints,
    private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun fetchForecast(
        latitude: Double,
        longitude: Double,
        forecastDays: Int,
        model: String?,
        includeHourly: Boolean,
        includeQuarters: Boolean,
    ): OpenMeteoFetchResult {
        val url = (endpoints.forecastBaseUrl.trimEnd('/') + "/v1/forecast").toHttpUrl().newBuilder()
            .addQueryParameter("latitude", formatCoord(latitude))
            .addQueryParameter("longitude", formatCoord(longitude))
            .addQueryParameter("timezone", "auto")
            .addQueryParameter("forecast_days", forecastDays.coerceIn(1, 16).toString())
            .addQueryParameter("wind_speed_unit", "kmh")
            .addQueryParameter("precipitation_unit", "mm")
            .addQueryParameter("current", CURRENT_FIELDS)
            .addQueryParameter("daily", DAILY_FIELDS)
            .apply {
                if (includeHourly) {
                    addQueryParameter("hourly", HOURLY_FIELDS)
                }
                if (includeQuarters) {
                    addQueryParameter("minutely_15", MINUTELY_15_FIELDS)
                    addQueryParameter("forecast_minutely_15", QUARTERS_COUNT.toString())
                }
                if (!model.isNullOrBlank() && model != "best_match") {
                    addQueryParameter("models", model)
                }
            }
            .build()
        return executeGet(url.toString())
    }

    suspend fun fetchAirQuality(latitude: Double, longitude: Double): OpenMeteoFetchResult {
        val url = (endpoints.airQualityBaseUrl.trimEnd('/') + "/v1/air-quality").toHttpUrl().newBuilder()
            .addQueryParameter("latitude", formatCoord(latitude))
            .addQueryParameter("longitude", formatCoord(longitude))
            .addQueryParameter("timezone", "auto")
            .addQueryParameter("current", AIR_QUALITY_FIELDS)
            .build()
        return executeGet(url.toString())
    }

    suspend fun searchLocations(query: String, languageCode: String): OpenMeteoFetchResult {
        val url = (endpoints.geocodingBaseUrl.trimEnd('/') + "/v1/search").toHttpUrl().newBuilder()
            .addQueryParameter("name", query)
            .addQueryParameter("count", SEARCH_LIMIT.toString())
            .addQueryParameter("language", languageCode)
            .addQueryParameter("format", "json")
            .build()
        return executeGet(url.toString())
    }

    suspend fun checkConnection(model: String?): OpenMeteoFetchResult {
        val url = (endpoints.forecastBaseUrl.trimEnd('/') + "/v1/forecast").toHttpUrl().newBuilder()
            .addQueryParameter("latitude", "52.23")
            .addQueryParameter("longitude", "21.01")
            .addQueryParameter("current", "temperature_2m")
            .addQueryParameter("forecast_days", "1")
            .apply {
                if (!model.isNullOrBlank() && model != "best_match") {
                    addQueryParameter("models", model)
                }
            }
            .build()
        return executeGet(url.toString())
    }

    private suspend fun executeGet(url: String): OpenMeteoFetchResult = withContext(ioDispatcher) {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body.string()
                if (!response.isSuccessful) {
                    OpenMeteoFetchResult.Failed(WeatherError.Http(response.code))
                } else if (body.isBlank()) {
                    OpenMeteoFetchResult.Failed(WeatherError.Malformed("Pusta odpowiedź Open-Meteo"))
                } else {
                    OpenMeteoFetchResult.Success(body)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            OpenMeteoFetchResult.Failed(WeatherError.NoConnection)
        } catch (e: Exception) {
            OpenMeteoFetchResult.Failed(WeatherError.Unknown(e.message))
        }
    }

    private fun formatCoord(value: Double): String = String.format(Locale.ROOT, "%.4f", value)

    private companion object {
        const val USER_AGENT = "WeatherAndroid/1.0 (Open-Meteo)"
        const val SEARCH_LIMIT = 10
        const val QUARTERS_COUNT = 28

        const val CURRENT_FIELDS =
            "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation," +
                "snowfall,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m"

        const val DAILY_FIELDS =
            "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max," +
                "precipitation_sum,snowfall_sum,precipitation_probability_max,wind_speed_10m_max,wind_direction_10m_dominant"

        const val HOURLY_FIELDS =
            "temperature_2m,relative_humidity_2m,dew_point_2m,apparent_temperature,precipitation_probability," +
                "precipitation,snowfall,weather_code,pressure_msl,cloud_cover,visibility," +
                "wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,is_day"

        const val MINUTELY_15_FIELDS =
            "temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation," +
                "snowfall,weather_code,visibility,wind_speed_10m,wind_direction_10m,wind_gusts_10m,is_day"

        const val AIR_QUALITY_FIELDS =
            "european_aqi,european_aqi_pm2_5,european_aqi_pm10," +
                "european_aqi_nitrogen_dioxide,european_aqi_ozone,european_aqi_sulphur_dioxide"
    }
}
