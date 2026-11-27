package emsoft.weather.backend.openmeteo

import emsoft.weather.backend.openmeteo.remote.OpenMeteoEndpoints
import emsoft.weather.core.backend.BackendEnvironment
import emsoft.weather.core.backend.CacheKey
import emsoft.weather.core.backend.CachedEntry
import emsoft.weather.core.backend.ReverseGeocodeOutcome
import emsoft.weather.core.backend.ScopedCacheStore
import emsoft.weather.core.backend.ScopedConfigStore
import emsoft.weather.core.backend.ScopedStateStore
import emsoft.weather.core.domain.model.AirQualityScale
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.DetailSource
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.model.WeatherCondition
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.repository.ForecastQuery
import emsoft.weather.core.domain.repository.ForecastScope
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OpenMeteoBackendPluginTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `default config passes validation and invalid model or horizon is rejected`() {
        val plugin = OpenMeteoBackendPlugin.create(testEnv())
        val defaults = OpenMeteoBackendPlugin.CONFIG_SCHEMA.defaultValues()
        assertEquals(ConfigValidationResult.Valid, plugin.validateConfig(defaults))
        assertEquals(BackendConfigStatus.CONFIGURED, plugin.configStatus(defaults))

        val invalid = plugin.validateConfig(mapOf("model" to "unknown", "forecast_days" to "99"))
        assertTrue(invalid is ConfigValidationResult.Invalid)
        assertEquals(setOf("model", "forecast_days"), (invalid as ConfigValidationResult.Invalid).fieldErrors.keys)

        val loc = Location(LocationId("waw"), "Warszawa", Geocode(52.23, 21.01))
        assertEquals(
            "https://open-meteo.com/en/docs#latitude=52.230&longitude=21.010",
            plugin.forecastUrl(loc, "pl-PL"),
        )
    }

    @Test
    fun `offline-first summary upgrades to full with quarters eaqi twilight and honors model config`() = runBlocking {
        val forecastCalls = AtomicInteger(0)
        val aqCalls = AtomicInteger(0)
        var lastForecastRequest: RecordedRequest? = null
        var aqStatus = 200

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/v1/forecast" -> {
                    forecastCalls.incrementAndGet()
                    lastForecastRequest = request
                    val hasHourly = request.url.queryParameter("hourly") != null
                    MockResponse.Builder()
                        .code(200)
                        .body(if (hasHourly) FULL_FORECAST_FIXTURE else SUMMARY_FORECAST_FIXTURE)
                        .build()
                }
                "/v1/air-quality" -> {
                    aqCalls.incrementAndGet()
                    if (aqStatus == 200) {
                        MockResponse.Builder().code(200).body(AIR_QUALITY_FIXTURE).build()
                    } else {
                        MockResponse.Builder().code(aqStatus).body("""{"error":true}""").build()
                    }
                }
                "/v1/search" -> MockResponse.Builder().code(200).body(GEOCODING_FIXTURE).build()
                else -> MockResponse.Builder().code(404).build()
            }
        }

        val baseUrl = server.url("").toString().trimEnd('/')
        val config = InMemoryConfigStore(
            mapOf(
                "model" to "ecmwf_ifs025",
                "forecast_days" to "7",
                "include_air_quality" to "true",
            ),
        )
        val plugin = OpenMeteoBackendPlugin.createWithEndpoints(
            environment = testEnv(config = config),
            endpoints = OpenMeteoEndpoints(
                forecastBaseUrl = baseUrl,
                airQualityBaseUrl = baseUrl,
                geocodingBaseUrl = baseUrl,
            ),
        )

        val warsaw = Location(LocationId("waw"), "Warszawa", Geocode(52.23, 21.01))
        val summaryQuery = ForecastQuery(
            location = warsaw,
            languageTag = "pl-PL",
            hourlyRange = HourlyRange.DAY_1,
            includeQuarters = false,
            scope = ForecastScope.SUMMARY,
        )

        // 1. SUMMARY pobiera tylko current + daily (bez hourly i bez air-quality).
        val summaryFirst = plugin.forecast.refresh(summaryQuery, RefreshMode.AUTO) as RefreshOutcome.Success
        assertTrue(summaryFirst.fromNetwork)
        assertEquals(1, forecastCalls.get())
        assertEquals(0, aqCalls.get())
        assertEquals("ecmwf_ifs025", lastForecastRequest?.url?.queryParameter("models"))
        assertEquals("7", lastForecastRequest?.url?.queryParameter("forecast_days"))

        // 2. Ponowne SUMMARY w AUTO trafia w cache bez wyjścia w sieć.
        val summaryCached = plugin.forecast.refresh(summaryQuery, RefreshMode.AUTO) as RefreshOutcome.Success
        assertEquals(false, summaryCached.fromNetwork)
        assertEquals(1, forecastCalls.get())

        // 3. Wejście na szczegóły (FULL) automatycznie rozszerza cache o hourly + minutely_15 + EAQI.
        val fullQuery = summaryQuery.copy(scope = ForecastScope.FULL, includeQuarters = true)
        val fullRefreshed = plugin.forecast.refresh(fullQuery, RefreshMode.AUTO) as RefreshOutcome.Success
        assertTrue(fullRefreshed.fromNetwork)
        assertEquals(2, forecastCalls.get())
        assertEquals(1, aqCalls.get())

        val forecast = plugin.forecast.observeForecast(fullQuery).first()!!
        val current = forecast.current!!
        assertEquals(0.2, current.temperature!!, 0.01)
        assertEquals(-4.3, current.feelsLike!!, 0.01)
        assertEquals(WeatherCondition.CLOUDY, current.conditionKind)
        assertEquals("Pochmurno", current.condition)
        assertEquals("Wsch", current.wind.directionCardinal)
        assertEquals(27.0, current.wind.gust!!, 0.01)
        assertEquals(-2.8, current.dewPoint!!, 0.01)
        assertEquals(18.0, current.visibility!!, 0.01)
        assertEquals(1, current.uvIndex)
        assertEquals(OffsetDateTime.parse("2026-11-27T10:30:00+01:00"), current.observedAt)

        assertEquals(2, forecast.days.size)
        assertEquals(2, forecast.hours.size)
        assertEquals(2, forecast.quarters.size)
        assertEquals(DetailSource.HOUR, forecast.quarters.first().detailSource)
        assertEquals(1027.1, forecast.quarters.first().pressure!!, 0.01)
        assertEquals(0.8, forecast.quarters[1].precipRate!!, 0.01) // 0.2 mm/15min * 4

        // Jakość powietrza (EAQI = 27 -> kategoria 2 „Dobra”, główne zanieczyszczenie PM2.5)
        val aq = forecast.airQuality!!
        assertEquals(AirQualityScale.EAQI, aq.scale)
        assertEquals(27, aq.index)
        assertEquals(2, aq.categoryIndex)
        assertEquals("Dobra", aq.category)
        assertEquals("PM2.5", aq.primaryPollutant)

        // Astronomia NOAA dla każdego dnia prognozy
        assertEquals(2, forecast.twilights.size)
        assertNotNull(forecast.twilights.first().dawn)
        assertNotNull(forecast.twilights.first().dusk)

        // 4. Zmiana konfiguracji (np. modelu) natychmiast pomija ważny TTL cache w RefreshMode.AUTO.
        config.update(
            mapOf(
                "model" to "icon_seamless",
                "forecast_days" to "7",
                "include_air_quality" to "true",
            ),
        )
        val afterModelChange = plugin.forecast.refresh(fullQuery, RefreshMode.AUTO) as RefreshOutcome.Success
        assertTrue(afterModelChange.fromNetwork)
        assertEquals(3, forecastCalls.get())
        assertEquals("icon_seamless", lastForecastRequest?.url?.queryParameter("models"))

        // 5. Błąd endpointu jakości powietrza (500) nie przerywa odświeżania prognozy (graceful degradation).
        aqStatus = 500
        val forceWithoutAq = plugin.forecast.refresh(fullQuery, RefreshMode.FORCE) as RefreshOutcome.Success
        assertTrue(forceWithoutAq.fromNetwork)
        assertNull(plugin.forecast.observeForecast(fullQuery).first()!!.airQuality)

        // 6. Geocoding & reverseGeocode & testConnection
        val search = plugin.geocoding!!.search("Warszawa", "pl-PL") as SearchOutcome.Found
        assertEquals("Warszawa", search.locations.single().name)
        assertEquals("PL", search.locations.single().countryCode)
        assertEquals("Europe/Warsaw", search.locations.single().timeZone)
        assertEquals(
            ReverseGeocodeOutcome.NotFound,
            plugin.geocoding!!.reverseGeocode(Geocode(52.23, 21.01), "pl-PL"),
        )
        assertEquals(ConnectionTestResult.Success, plugin.testConnection(emptyMap()))
    }

    @Test
    fun `testConnection reports http error when api fails`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse.Builder().code(503).body("unavailable").build()
        }
        val baseUrl = server.url("").toString().trimEnd('/')
        val plugin = OpenMeteoBackendPlugin.createWithEndpoints(
            environment = testEnv(),
            endpoints = OpenMeteoEndpoints(
                forecastBaseUrl = baseUrl,
                airQualityBaseUrl = baseUrl,
                geocodingBaseUrl = baseUrl,
            ),
        )
        assertEquals(
            ConnectionTestResult.Failed(WeatherError.Http(503)),
            plugin.testConnection(emptyMap()),
        )
    }

    private fun testEnv(
        config: ScopedConfigStore = InMemoryConfigStore(),
    ): BackendEnvironment = BackendEnvironment(
        backendId = OpenMeteoBackendPlugin.ID,
        cache = InMemoryCacheStore(),
        config = config,
        state = InMemoryStateStore(),
        clock = Clock.fixed(Instant.parse("2026-11-27T09:30:00Z"), ZoneOffset.UTC),
        ioDispatcher = Dispatchers.IO,
        defaultDispatcher = Dispatchers.Default,
    )

    private class InMemoryCacheStore : ScopedCacheStore {
        private val state = MutableStateFlow<Map<CacheKey, Map<String, CachedEntry>>>(emptyMap())
        override fun observe(key: CacheKey): Flow<List<CachedEntry>> =
            state.map { it[key]?.values?.toList().orEmpty() }
        override suspend fun read(key: CacheKey): List<CachedEntry> =
            state.value[key]?.values?.toList().orEmpty()
        override suspend fun upsert(key: CacheKey, entries: List<CachedEntry>) {
            val current = state.value.toMutableMap()
            val bucket = current[key].orEmpty().toMutableMap()
            for (e in entries) bucket[e.entryId] = e
            current[key] = bucket
            state.value = current
        }
    }

    private class InMemoryConfigStore(initial: Map<String, String> = emptyMap()) : ScopedConfigStore {
        private val flow = MutableStateFlow(initial)
        override val values: Flow<Map<String, String>> = flow
        override suspend fun read(): Map<String, String> = flow.value
        fun update(newValues: Map<String, String>) { flow.value = newValues }
    }

    private class InMemoryStateStore : ScopedStateStore {
        private val map = linkedMapOf<String, String>()
        override suspend fun read(key: String): String? = map[key]
        override suspend fun write(key: String, value: String) { map[key] = value }
        override suspend fun remove(key: String) { map.remove(key) }
    }

    private companion object {
        val SUMMARY_FORECAST_FIXTURE = """
            {
              "latitude": 52.23,
              "longitude": 21.01,
              "utc_offset_seconds": 3600,
              "timezone": "Europe/Warsaw",
              "current": {
                "time": "2026-11-27T10:30",
                "temperature_2m": 0.2,
                "relative_humidity_2m": 78,
                "apparent_temperature": -4.3,
                "is_day": 1,
                "precipitation": 0.0,
                "snowfall": 0.0,
                "weather_code": 3,
                "cloud_cover": 100,
                "pressure_msl": 1027.1,
                "wind_speed_10m": 13.3,
                "wind_direction_10m": 70,
                "wind_gusts_10m": 27.0
              },
              "daily": {
                "time": ["2026-11-27", "2026-11-28"],
                "weather_code": [3, 71],
                "temperature_2m_max": [1.5, 0.0],
                "temperature_2m_min": [-3.0, -5.0],
                "sunrise": ["2026-11-27T07:17", "2026-11-28T07:19"],
                "sunset": ["2026-11-27T15:27", "2026-11-28T15:26"],
                "uv_index_max": [1.2, 0.9],
                "precipitation_sum": [0.2, 3.0],
                "snowfall_sum": [0.0, 2.5],
                "precipitation_probability_max": [20, 80],
                "wind_speed_10m_max": [16.0, 20.0],
                "wind_direction_10m_dominant": [70, 90]
              }
            }
        """.trimIndent()

        val FULL_FORECAST_FIXTURE = """
            {
              "latitude": 52.23,
              "longitude": 21.01,
              "utc_offset_seconds": 3600,
              "timezone": "Europe/Warsaw",
              "current": {
                "time": "2026-11-27T10:30",
                "temperature_2m": 0.2,
                "relative_humidity_2m": 78,
                "apparent_temperature": -4.3,
                "is_day": 1,
                "precipitation": 0.0,
                "snowfall": 0.0,
                "weather_code": 3,
                "cloud_cover": 100,
                "pressure_msl": 1027.1,
                "wind_speed_10m": 13.3,
                "wind_direction_10m": 70,
                "wind_gusts_10m": 27.0
              },
              "minutely_15": {
                "time": ["2026-11-27T10:30", "2026-11-27T10:45"],
                "temperature_2m": [0.2, 0.3],
                "apparent_temperature": [-4.3, -4.1],
                "relative_humidity_2m": [78, 77],
                "dew_point_2m": [-2.8, -2.9],
                "precipitation": [0.0, 0.2],
                "snowfall": [0.0, 0.0],
                "weather_code": [3, 61],
                "visibility": [18000, 15000],
                "wind_speed_10m": [13.3, 14.0],
                "wind_direction_10m": [70, 75],
                "wind_gusts_10m": [27.0, 28.0],
                "is_day": [1, 1]
              },
              "hourly": {
                "time": ["2026-11-27T10:00", "2026-11-27T11:00"],
                "temperature_2m": [0.2, 0.8],
                "relative_humidity_2m": [78, 75],
                "dew_point_2m": [-2.8, -2.6],
                "apparent_temperature": [-4.3, -3.5],
                "precipitation_probability": [15, 25],
                "precipitation": [0.0, 0.2],
                "snowfall": [0.0, 0.0],
                "weather_code": [3, 61],
                "pressure_msl": [1027.1, 1026.8],
                "cloud_cover": [100, 90],
                "visibility": [18000, 16000],
                "wind_speed_10m": [13.3, 14.2],
                "wind_direction_10m": [70, 80],
                "wind_gusts_10m": [27.0, 28.0],
                "uv_index": [1.1, 1.3],
                "is_day": [1, 1]
              },
              "daily": {
                "time": ["2026-11-27", "2026-11-28"],
                "weather_code": [3, 71],
                "temperature_2m_max": [1.5, 0.0],
                "temperature_2m_min": [-3.0, -5.0],
                "sunrise": ["2026-11-27T07:17", "2026-11-28T07:19"],
                "sunset": ["2026-11-27T15:27", "2026-11-28T15:26"],
                "uv_index_max": [1.2, 0.9],
                "precipitation_sum": [0.2, 3.0],
                "snowfall_sum": [0.0, 2.5],
                "precipitation_probability_max": [20, 80],
                "wind_speed_10m_max": [16.0, 20.0],
                "wind_direction_10m_dominant": [70, 90]
              }
            }
        """.trimIndent()

        val AIR_QUALITY_FIXTURE = """
            {
              "utc_offset_seconds": 3600,
              "current": {
                "time": "2026-11-27T10:00",
                "european_aqi": 27,
                "european_aqi_pm2_5": 27,
                "european_aqi_pm10": 13,
                "european_aqi_nitrogen_dioxide": 21,
                "european_aqi_ozone": 14,
                "european_aqi_sulphur_dioxide": 7
              }
            }
        """.trimIndent()

        val GEOCODING_FIXTURE = """
            {
              "results": [
                {
                  "id": 756135,
                  "name": "Warszawa",
                  "latitude": 52.22977,
                  "longitude": 21.01178,
                  "country": "Polska",
                  "country_code": "PL",
                  "admin1": "Województwo mazowieckie",
                  "timezone": "Europe/Warsaw"
                }
              ]
            }
        """.trimIndent()
    }
}
