package emsoft.weather.backend.openmeteo

import emsoft.weather.backend.openmeteo.remote.OpenMeteoEndpoints
import emsoft.weather.backend.openmeteo.remote.OpenMeteoFetchResult
import emsoft.weather.backend.openmeteo.remote.OpenMeteoHttpClient
import emsoft.weather.backend.openmeteo.repository.OpenMeteoForecastBackend
import emsoft.weather.backend.openmeteo.repository.OpenMeteoGeocodingBackend
import emsoft.weather.core.backend.BackendEnvironment
import emsoft.weather.core.backend.ForecastBackend
import emsoft.weather.core.backend.GeocodingBackend
import emsoft.weather.core.backend.WeatherBackendPlugin
import emsoft.weather.core.domain.model.AirQualityScale
import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.Location
import java.util.Locale
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** Klucze pól konfiguracji wbudowanej wtyczki `Open-Meteo`. */
internal object OpenMeteoConfig {
    const val KEY_MODEL = "model"
    const val KEY_FORECAST_DAYS = "forecast_days"
    const val KEY_INCLUDE_AIR_QUALITY = "include_air_quality"
    const val KEY_LICENSE_INFO = "license_info"

    val VALID_MODELS = setOf(
        "best_match",
        "ecmwf_ifs025",
        "icon_seamless",
        "gfs_seamless",
        "meteofrance_seamless",
    )
    val VALID_FORECAST_DAYS = setOf("7", "14", "16")
}

/**
 * Jedyny publiczny punkt wejścia wbudowanej wtyczki backendu `Open-Meteo`.
 * Czysty Kotlin/JVM + OkHttp + `kotlinx.serialization`, bez Androida i bez frameworków DI.
 */
object OpenMeteoBackendPlugin {
    val ID: BackendId = BackendId("openmeteo")

    private const val TIMEOUT_SECONDS = 12L
    private const val CALL_TIMEOUT_SECONDS = 25L
    private const val SOURCE_URL_TEMPLATE = "https://open-meteo.com/en/docs#latitude=%.3f&longitude=%.3f"

    val CONFIG_SCHEMA: BackendConfigSchema = BackendConfigSchema(
        fields = listOf(
            ConfigField.Select(
                key = OpenMeteoConfig.KEY_MODEL,
                label = LocalizedText.of("Weather model", "Model pogodowy"),
                description = LocalizedText.of(
                    "Numerical forecast model used by Open-Meteo.",
                    "Numeryczny model prognozy używany przez Open-Meteo.",
                ),
                options = listOf(
                    ConfigField.Select.Option(
                        value = "best_match",
                        label = LocalizedText.of(
                            "Best match (automatic)",
                            "Najlepsze dopasowanie (automatycznie)",
                        ),
                    ),
                    ConfigField.Select.Option(
                        value = "ecmwf_ifs025",
                        label = LocalizedText.of("ECMWF IFS 0.25°", "ECMWF IFS 0,25°"),
                    ),
                    ConfigField.Select.Option(
                        value = "icon_seamless",
                        label = LocalizedText.of("DWD ICON Seamless", "DWD ICON Seamless"),
                    ),
                    ConfigField.Select.Option(
                        value = "gfs_seamless",
                        label = LocalizedText.of("NOAA GFS Seamless", "NOAA GFS Seamless"),
                    ),
                    ConfigField.Select.Option(
                        value = "meteofrance_seamless",
                        label = LocalizedText.of("Météo-France Seamless", "Météo-France Seamless"),
                    ),
                ),
                defaultValue = OpenMeteoDefaults.DEFAULT_MODEL,
            ),
            ConfigField.Select(
                key = OpenMeteoConfig.KEY_FORECAST_DAYS,
                label = LocalizedText.of("Daily forecast horizon", "Horyzont prognozy dziennej"),
                options = listOf(
                    ConfigField.Select.Option("7", LocalizedText.of("7 days", "7 dni")),
                    ConfigField.Select.Option("14", LocalizedText.of("14 days", "14 dni")),
                    ConfigField.Select.Option("16", LocalizedText.of("16 days", "16 dni")),
                ),
                defaultValue = OpenMeteoDefaults.DEFAULT_FORECAST_DAYS,
            ),
            ConfigField.Toggle(
                key = OpenMeteoConfig.KEY_INCLUDE_AIR_QUALITY,
                label = LocalizedText.of("Air quality (EAQI)", "Jakość powietrza (EAQI)"),
                description = LocalizedText.of(
                    "Fetch European Air Quality Index from Open-Meteo Air Quality API.",
                    "Pobieraj Europejski Indeks Jakości Powietrza z Open-Meteo Air Quality API.",
                ),
                defaultValue = OpenMeteoDefaults.INCLUDE_AIR_QUALITY,
            ),
            ConfigField.Notice(
                key = OpenMeteoConfig.KEY_LICENSE_INFO,
                label = LocalizedText.of(
                    "Data by Open-Meteo.com (CC BY 4.0)",
                    "Dane pogodowe: Open-Meteo.com (CC BY 4.0)",
                ),
                description = LocalizedText.of(
                    "Free open-source weather API for non-commercial use. No API key required.",
                    "Darmowe, otwarte API pogodowe do użytku niekomercyjnego. Nie wymaga klucza API.",
                ),
                linkUrl = "https://open-meteo.com/en/terms",
                linkLabel = LocalizedText.of("Terms", "Warunki"),
            ),
        ),
        allowUserEdit = OpenMeteoDefaults.ALLOW_USER_EDIT,
    )

    val DESCRIPTOR: BackendDescriptor = BackendDescriptor(
        id = ID,
        displayName = "Open-Meteo",
        description = LocalizedText.of(
            "Free open-source forecast (up to 16 days, 15-min timeline, EAQI air quality, NOAA sun times; no API key required).",
            "Darmowa, otwarta prognoza (do 16 dni, oś 15-min, jakość powietrza EAQI, astronomia NOAA; bez klucza API).",
        ),
        attribution = BackendAttribution(
            displayName = "Open-Meteo",
            homepageUrl = "https://open-meteo.com/",
        ),
        capabilities = BackendCapabilities(
            supportedHourlyRanges = HourlyRange.entries.toSet(),
            supportsCoordinatesForecast = true,
            supportsQuarters = true,
            supportsAirQuality = true,
            airQualityScale = AirQualityScale.EAQI,
            supportsAlerts = false,
            supportsTwilight = true,
            supportsLocationSearch = true,
            supportsReverseGeocoding = false,
            mapLayers = emptyList(),
        ),
        configSchema = CONFIG_SCHEMA,
    )

    internal fun defaultOkHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

    fun create(environment: BackendEnvironment): WeatherBackendPlugin =
        createWithEndpoints(environment, OpenMeteoEndpoints(), defaultOkHttpClient())

    internal fun createWithEndpoints(
        environment: BackendEnvironment,
        endpoints: OpenMeteoEndpoints,
        client: OkHttpClient = defaultOkHttpClient(),
    ): WeatherBackendPlugin {
        val http = OpenMeteoHttpClient(
            client = client,
            endpoints = endpoints,
            ioDispatcher = environment.ioDispatcher,
        )
        val forecast = OpenMeteoForecastBackend(
            env = environment,
            http = http,
            configSchema = CONFIG_SCHEMA,
        )
        val geocoding = OpenMeteoGeocodingBackend(
            http = http,
            defaultDispatcher = environment.defaultDispatcher,
        )
        return OpenMeteoPluginImpl(http, forecast, geocoding)
    }

    private class OpenMeteoPluginImpl(
        private val http: OpenMeteoHttpClient,
        override val forecast: ForecastBackend,
        override val geocoding: GeocodingBackend,
    ) : WeatherBackendPlugin {

        override val descriptor: BackendDescriptor = DESCRIPTOR

        override val supportsConnectionTest: Boolean = true

        override fun validateConfig(values: Map<String, String>): ConfigValidationResult {
            val effective = descriptor.configSchema.resolveValues(values)
            val errors = buildMap {
                val model = effective[OpenMeteoConfig.KEY_MODEL].orEmpty()
                if (model !in OpenMeteoConfig.VALID_MODELS) {
                    put(
                        OpenMeteoConfig.KEY_MODEL,
                        LocalizedText.of("Unsupported weather model.", "Nieobsługiwany model pogodowy."),
                    )
                }
                val days = effective[OpenMeteoConfig.KEY_FORECAST_DAYS].orEmpty()
                if (days !in OpenMeteoConfig.VALID_FORECAST_DAYS) {
                    put(
                        OpenMeteoConfig.KEY_FORECAST_DAYS,
                        LocalizedText.of("Unsupported forecast horizon.", "Nieobsługiwany horyzont prognozy."),
                    )
                }
            }
            return if (errors.isEmpty()) ConfigValidationResult.Valid else ConfigValidationResult.Invalid(errors)
        }

        override suspend fun testConnection(values: Map<String, String>): ConnectionTestResult {
            val effective = descriptor.configSchema.resolveValues(values)
            val model = effective[OpenMeteoConfig.KEY_MODEL]
            return when (val result = http.checkConnection(model)) {
                is OpenMeteoFetchResult.Success -> ConnectionTestResult.Success
                is OpenMeteoFetchResult.Failed -> ConnectionTestResult.Failed(result.error)
            }
        }

        override fun forecastUrl(location: Location, languageTag: String): String =
            String.format(Locale.ROOT, SOURCE_URL_TEMPLATE, location.geocode.latitude, location.geocode.longitude)
    }
}
