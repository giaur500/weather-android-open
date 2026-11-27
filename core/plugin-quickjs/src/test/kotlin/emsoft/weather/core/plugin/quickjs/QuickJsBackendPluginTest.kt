package emsoft.weather.core.plugin.quickjs

import emsoft.weather.core.backend.CloseableBackendPlugin
import emsoft.weather.core.backend.ParsedCustomBackend
import emsoft.weather.core.backend.ReverseGeocodeOutcome
import emsoft.weather.core.domain.model.AlertSeverity
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.CustomBackendImportError
import emsoft.weather.core.domain.model.ForecastPart
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RadarTimelineOutcome
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.model.WeatherCondition
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.repository.ForecastQuery
import emsoft.weather.core.domain.repository.ForecastScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class QuickJsBackendPluginTest {

    private lateinit var server: MockWebServer
    private lateinit var okHttp: OkHttpClient

    private val warsaw = Location(
        id = LocationId("warsaw"),
        name = "Warszawa",
        geocode = Geocode(52.23, 21.01),
    )

    private val defaultQuery = ForecastQuery(
        location = warsaw,
        languageTag = "pl-PL",
        hourlyRange = HourlyRange.DAY_1,
        includeQuarters = false,
        scope = ForecastScope.FULL,
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        okHttp = OkHttpClient()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun loader(
        evalTimeoutMs: Long = 5_000L,
        validationTimeoutMs: Long = 3_000L,
    ) = QuickJsCustomBackendLoader(
        baseHttpClient = okHttp,
        defaultDispatcher = Dispatchers.Default,
        evaluationTimeoutMs = evalTimeoutMs,
        validationTimeoutMs = validationTimeoutMs,
        allowInsecureLoopbackForTests = true,
    )

    @Test
    fun `rejects script with syntax error or missing required export`() = runBlocking {
        val manifest = minimalManifestJson()

        val syntaxErr = loader().parseAndValidate(buildWplugBytes(manifest, "function broken( {"))
        assertTrue(syntaxErr is ParsedCustomBackend.Invalid)
        assertEquals(CustomBackendImportError.SCRIPT_LOAD_FAILED, (syntaxErr as ParsedCustomBackend.Invalid).error)

        val missingExport = loader().parseAndValidate(buildWplugBytes(manifest, "globalThis.weatherPlugin = {};"))
        assertTrue(missingExport is ParsedCustomBackend.Invalid)
        assertEquals(CustomBackendImportError.SCRIPT_LOAD_FAILED, (missingExport as ParsedCustomBackend.Invalid).error)

        val infiniteInit = loader(validationTimeoutMs = 300L)
            .parseAndValidate(buildWplugBytes(manifest, "while (true) {}"))
        assertTrue(infiniteInit is ParsedCustomBackend.Invalid)
        assertEquals(CustomBackendImportError.SCRIPT_LOAD_FAILED, (infiniteInit as ParsedCustomBackend.Invalid).error)
    }

    @Test
    fun `executes forecast geocoding radar config and caches without waking js`() = runBlocking {
        val baseUrl = server.url("").toString().trimEnd('/')
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body("""{"temp":18.5,"wind":12.0,"city":"Warszawa"}""")
                .build(),
        )
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body("""{"results":[{"id":"waw","name":"Warszawa","lat":52.23,"lon":21.01,"country":"Polska"}]}""")
                .build(),
        )
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body("""{"name":"Warszawa Śródmieście","country":"Polska"}""")
                .build(),
        )
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .body("""{"frames":[{"ts":1795694400,"url":"$baseUrl/tile/{z}/{x}/{y}.png"}]}""")
                .build(),
        )
        server.enqueue(MockResponse.Builder().code(200).body("""{"ok":true}""").build())

        val manifest = """
            {
              "pluginApiVersion": 1,
              "id": "fulltest",
              "version": "1.0.0",
              "displayName": "Full Test",
              "attribution": { "displayName": "FullTest", "homepageUrl": "https://example.com" },
              "allowedHosts": ["localhost", "127.0.0.1"],
              "forecastUrlTemplate": "https://example.com/w/{lat},{lon}?lang={lang}",
              "supportsConnectionTest": true,
              "capabilities": {
                "supportedHourlyRanges": ["DAY_1", "DAYS_7"],
                "supportsCoordinatesForecast": true,
                "supportsAirQuality": true,
                "supportsAlerts": true,
                "supportsTwilight": true,
                "supportsLocationSearch": true,
                "supportsReverseGeocoding": true,
                "mapLayers": ["PRECIPITATION"]
              },
              "configSchema": {
                "fields": [
                  { "type": "text", "key": "apiKey", "label": "API Key", "required": true, "secret": true }
                ]
              }
            }
        """.trimIndent()

        val js = """
            globalThis.weatherPlugin = {
              async refreshForecast(req) {
                var key = req.config.apiKey;
                await host.state.write("lastKey", key);
                var res = await host.http.get("$baseUrl/forecast?key=" + key);
                if (!res.ok) throw host.error("HTTP", "HTTP error", res.status);
                var data = JSON.parse(res.body);
                return {
                  ttlSeconds: 1800,
                  current: {
                    observedAt: "2026-11-26T12:00:00+01:00",
                    temperature: data.temp,
                    condition: "Pogodnie",
                    conditionKind: "CLEAR_DAY",
                    dayOrNight: "DAY",
                    wind: { speed: data.wind, directionDegrees: 180, directionCardinal: "S" }
                  },
                  days: [{
                    date: "2026-11-26",
                    tempMax: 20.0,
                    tempMin: 9.0,
                    conditionKind: "CLEAR_DAY",
                    conditionText: "Słonecznie"
                  }],
                  hours: [{
                    time: "2026-11-26T13:00:00+01:00",
                    temperature: 19.0,
                    conditionKind: "CLEAR_DAY",
                    precipChance: 10
                  }],
                  airQuality: { index: 2, category: "Dobra", categoryIndex: 2, primaryPollutant: "PM2.5" },
                  twilights: [{ date: "2026-11-26", dawn: "2026-11-26T06:45:00+01:00", dusk: "2026-11-26T16:15:00+01:00" }],
                  alerts: [{ id: "a1", title: "Silny wiatr", severity: "MODERATE" }]
                };
              },
              async searchLocations(req) {
                var res = await host.http.get("$baseUrl/search?q=" + encodeURIComponent(req.query));
                var json = JSON.parse(res.body);
                return {
                  locations: json.results.map(function(r) {
                    return { id: r.id, name: r.name, latitude: r.lat, longitude: r.lon, country: r.country };
                  })
                };
              },
              async reverseGeocode(req) {
                var res = await host.http.get("$baseUrl/rev");
                var json = JSON.parse(res.body);
                return {
                  location: { name: json.name, latitude: req.latitude, longitude: req.longitude, country: json.country }
                };
              },
              async loadRadarTimeline(req) {
                var res = await host.http.get("$baseUrl/radar");
                var json = JSON.parse(res.body);
                return {
                  frames: json.frames.map(function(f) {
                    return { timestampEpochSec: f.ts, tileUrlTemplate: f.url, isForecast: false, maxZoom: 10 };
                  })
                };
              },
              async testConnection(values) {
                var res = await host.http.get("$baseUrl/ping?key=" + values.apiKey);
                return { ok: res.ok };
              }
            };
        """.trimIndent()

        val parsed = loader().parseAndValidate(buildWplugBytes(manifest, js)) as ParsedCustomBackend.Valid
        val cache = InMemoryScopedCacheStore()
        val config = InMemoryScopedConfigStore(emptyMap())
        val state = InMemoryScopedStateStore()
        val env = testBackendEnvironment(parsed.backendId, cache = cache, config = config, state = state)
        val plugin = parsed.createPlugin(env) as CloseableBackendPlugin
        try {
            // Brak wymaganego klucza -> ConfigurationRequired bez dotykania sieci
            assertEquals(BackendConfigStatus.REQUIRED_MISSING, plugin.configStatus(emptyMap()))
            val unconfigured = plugin.forecast.refresh(defaultQuery, RefreshMode.FORCE) as RefreshOutcome.Failed
            assertEquals(WeatherError.ConfigurationRequired, unconfigured.error)
            assertEquals(0, server.requestCount)

            // Po podaniu klucza -> konfiguracja gotowa i pobieranie działa
            config.set(mapOf("apiKey" to "secret123"))
            assertEquals(BackendConfigStatus.CONFIGURED, plugin.configStatus(mapOf("apiKey" to "secret123")))

            val refreshed = plugin.forecast.refresh(defaultQuery, RefreshMode.FORCE) as RefreshOutcome.Success
            assertTrue(refreshed.fromNetwork)
            assertTrue(ForecastPart.OBSERVATIONS in refreshed.fetched)
            assertEquals("secret123", state.snapshot()["lastKey"])
            assertEquals(1, server.requestCount)

            val forecast = plugin.forecast.observeForecast(defaultQuery).first()
            assertNotNull(forecast)
            assertEquals(18.5, forecast!!.current?.temperature)
            assertEquals(WeatherCondition.CLEAR_DAY, forecast.current?.conditionKind)
            assertEquals(1, forecast.days.size)
            assertEquals(1, forecast.hours.size)
            assertEquals("PM2.5", forecast.airQuality?.primaryPollutant)
            assertEquals(1, forecast.twilights.size)
            assertEquals(AlertSeverity.MODERATE, forecast.alerts.first().severity)

            // Ponowne AUTO przed expiresAt -> brak zapytania sieciowego!
            val cachedAuto = plugin.forecast.refresh(defaultQuery, RefreshMode.AUTO) as RefreshOutcome.Success
            assertEquals(false, cachedAuto.fromNetwork)
            assertEquals(1, server.requestCount)

            // Świeża instancja pluginu czyta cache bez uruchamiania QuickJS
            val coldPlugin = parsed.createPlugin(env) as CloseableBackendPlugin
            assertEquals(18.5, coldPlugin.forecast.observeForecast(defaultQuery).first()?.current?.temperature)
            coldPlugin.close()

            // Geocoding, reverseGeocode, radar, testConnection, forecastUrl
            val search = plugin.geocoding!!.search("Warszawa", "pl-PL") as SearchOutcome.Found
            assertEquals("Warszawa", search.locations.single().name)

            val reverse = plugin.geocoding!!.reverseGeocode(warsaw.geocode, "pl-PL") as ReverseGeocodeOutcome.Found
            assertEquals("Warszawa Śródmieście", reverse.location.name)

            val radar = plugin.radar!!.loadTimeline(WeatherMapLayer.PRECIPITATION) as RadarTimelineOutcome.Ready
            assertEquals(1, radar.timeline.frames.size)

            assertEquals(ConnectionTestResult.Success, plugin.testConnection(mapOf("apiKey" to "secret123")))
            assertEquals("https://example.com/w/52.23,21.01?lang=pl-PL", plugin.forecastUrl(warsaw, "pl-PL"))
        } finally {
            plugin.close()
        }
    }

    @Test
    fun `maps plugin domain errors and enforces sandboxed hosts`() = runBlocking {
        val manifest = minimalManifestJson()
        val js = """
            globalThis.weatherPlugin = {
              async refreshForecast(req) {
                if (req.mode === "FORCE") {
                  throw host.error("API_KEY_REJECTED", "Bad key");
                }
                // Próba połączenia poza allowedHosts
                await host.http.get("https://evil.example.org/data");
                return {};
              }
            };
        """.trimIndent()
        val parsed = loader().parseAndValidate(buildWplugBytes(manifest, js)) as ParsedCustomBackend.Valid
        val plugin = parsed.createPlugin(testBackendEnvironment(parsed.backendId)) as CloseableBackendPlugin
        try {
            val rejected = plugin.forecast.refresh(defaultQuery, RefreshMode.FORCE) as RefreshOutcome.Failed
            assertEquals(WeatherError.ApiKeyRejected, rejected.error)

            val blocked = plugin.forecast.refresh(defaultQuery, RefreshMode.AUTO) as RefreshOutcome.Failed
            assertTrue(blocked.error is WeatherError.Unknown)
            assertTrue((blocked.error as WeatherError.Unknown).detail.orEmpty().contains("allowedHosts"))
        } finally {
            plugin.close()
        }
    }

    @Test
    fun `interrupts infinite loop by timeout and recovers on next call`() = runBlocking {
        val manifest = minimalManifestJson()
        val js = """
            globalThis.weatherPlugin = {
              async refreshForecast(req) {
                if (req.mode === "FORCE") {
                  while (true) {}
                }
                return {
                  current: { temperature: 11.0, conditionKind: "CLOUDY" }
                };
              }
            };
        """.trimIndent()
        val parsed = loader(evalTimeoutMs = 350L).parseAndValidate(buildWplugBytes(manifest, js)) as ParsedCustomBackend.Valid
        val env = testBackendEnvironment(parsed.backendId)
        val plugin = parsed.createPlugin(env) as CloseableBackendPlugin
        try {
            val timedOut = plugin.forecast.refresh(defaultQuery, RefreshMode.FORCE)
            assertTrue("Expected timeout failure, got $timedOut", timedOut is RefreshOutcome.Failed)

            // Po przerwaniu runtime jest resetowany — kolejne poprawne wywołanie musi zadziałać!
            val recovered = plugin.forecast.refresh(defaultQuery, RefreshMode.AUTO)
            assertTrue("Expected recovery success, got $recovered", recovered is RefreshOutcome.Success)
            assertEquals(11.0, plugin.forecast.observeForecast(defaultQuery).first()?.current?.temperature)
        } finally {
            plugin.close()
        }
    }

    @Test
    fun `exposes frozen host defaults synchronously and merges defaults json into config`() = runBlocking {
        val manifest = """
            {
              "pluginApiVersion": 1,
              "id": "defaultsrt",
              "version": "1.0.0",
              "displayName": "Defaults RT",
              "attribution": { "displayName": "Defaults RT" },
              "configSchema": {
                "fields": [
                  { "type": "text", "key": "apiKey", "label": "Key", "required": true }
                ]
              }
            }
        """.trimIndent()
        val defaults = """
            {
              "allowUserEdit": false,
              "values": {
                "apiKey": "from-defaults",
                "baseTemp": 14.5
              }
            }
        """.trimIndent()
        val js = """
            var TOP_TEMP = host.defaults.baseTemp;
            globalThis.weatherPlugin = {
              async refreshForecast(req) {
                var frozen = Object.isFrozen(host.defaults);
                var fromRead = (await host.config.read()).apiKey;
                return {
                  current: {
                    temperature: TOP_TEMP,
                    condition: (frozen ? "frozen:" : "mutable:") + req.config.apiKey + ":" + fromRead,
                    conditionKind: "CLEAR_DAY"
                  }
                };
              }
            };
        """.trimIndent()

        val parsed = loader().parseAndValidate(
            buildWplugBytes(manifest, js, defaultsJson = defaults),
        ) as ParsedCustomBackend.Valid
        assertEquals(false, parsed.descriptor.configSchema.allowUserEdit)

        val plugin = parsed.createPlugin(testBackendEnvironment(parsed.backendId)) as CloseableBackendPlugin
        try {
            assertEquals(BackendConfigStatus.CONFIGURED, plugin.configStatus(emptyMap()))
            val outcome = plugin.forecast.refresh(defaultQuery, RefreshMode.FORCE)
            assertTrue(outcome is RefreshOutcome.Success)
            val forecast = plugin.forecast.observeForecast(defaultQuery).first()
            assertEquals(14.5, forecast?.current?.temperature)
            assertEquals("frozen:from-defaults:from-defaults", forecast?.current?.condition)
        } finally {
            plugin.close()
        }
    }

    @Test
    fun `loads multi-file ES module plugin with nested relative imports and export default`() = runBlocking {
        val manifest = minimalManifestJson()
        val zip = buildZipBytes(
            mapOf(
                "manifest.json" to manifest.toByteArray(Charsets.UTF_8),
                "plugin.js" to """
                    import { buildForecast } from "./features/forecast.js";
                    export default {
                      refreshForecast: buildForecast
                    };
                """.trimIndent().toByteArray(Charsets.UTF_8),
                "features/forecast.js" to """
                    import { formatCondition } from "../lib/text.js";
                    export async function buildForecast(req) {
                      return {
                        current: {
                          temperature: 21.5,
                          condition: formatCondition(req.location.name),
                          conditionKind: "CLEAR_DAY"
                        }
                      };
                    }
                """.trimIndent().toByteArray(Charsets.UTF_8),
                "lib/text.js" to """
                    export function formatCondition(city) {
                      return "Slonecznie: " + city;
                    }
                """.trimIndent().toByteArray(Charsets.UTF_8),
            ),
        )

        val parsed = loader().parseAndValidate(zip) as ParsedCustomBackend.Valid
        val plugin = parsed.createPlugin(testBackendEnvironment(parsed.backendId)) as CloseableBackendPlugin
        try {
            val outcome = plugin.forecast.refresh(defaultQuery, RefreshMode.FORCE)
            assertTrue("Expected Success, got $outcome", outcome is RefreshOutcome.Success)
            val forecast = plugin.forecast.observeForecast(defaultQuery).first()
            assertEquals(21.5, forecast?.current?.temperature)
            assertEquals("Slonecznie: Warszawa", forecast?.current?.condition)
        } finally {
            plugin.close()
        }
    }

    @Test
    fun `rejects multi-file plugin importing missing or parent-escaping module`() = runBlocking {
        val manifest = minimalManifestJson()
        val zip = buildZipBytes(
            mapOf(
                "manifest.json" to manifest.toByteArray(Charsets.UTF_8),
                "plugin.js" to """
                    import { secret } from "../../outside.js";
                    export default { async refreshForecast() { return {}; } };
                """.trimIndent().toByteArray(Charsets.UTF_8),
            ),
        )
        val result = loader().parseAndValidate(zip)
        assertTrue(result is ParsedCustomBackend.Invalid)
        assertEquals(CustomBackendImportError.SCRIPT_LOAD_FAILED, (result as ParsedCustomBackend.Invalid).error)
    }

    private fun minimalManifestJson(): String = """
        {
          "pluginApiVersion": 1,
          "id": "simple",
          "version": "1.0.0",
          "displayName": "Simple",
          "attribution": { "displayName": "Simple" },
          "allowedHosts": ["localhost", "127.0.0.1"]
        }
    """.trimIndent()
}
