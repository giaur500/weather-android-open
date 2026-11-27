package emsoft.weather.core.plugin.quickjs

import emsoft.weather.core.backend.CloseableBackendPlugin
import emsoft.weather.core.backend.ParsedCustomBackend
import emsoft.weather.core.backend.ReverseGeocodeOutcome
import emsoft.weather.core.domain.model.AirQualityScale
import emsoft.weather.core.domain.model.AlertSeverity
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.DayOrNight
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.Granularity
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
import emsoft.weather.core.domain.model.activeAt
import emsoft.weather.core.domain.repository.ForecastQuery
import emsoft.weather.core.domain.repository.ForecastScope
import emsoft.weather.core.domain.trend.ForecastTrends
import emsoft.weather.core.domain.trend.TrendHorizon
import emsoft.weather.core.domain.trend.TrendKind
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Testuje zewnętrzną wtyczkę demonstracyjną offline `tools/plugins/demo/`:
 * - ścisłą walidację paczki `.wplug`, wszystkich 4 typów pól konfiguracji, 11 warstw mapy i legend,
 * - pełne pokrycie wszystkich pól modelu domenowego (current, 15 dni, 360 godz., 28 kwadransów,
 *   temperatury gruntu min/śr./max, ciśnienie stacyjne, jakość powietrza, świt/zmierzch/południe,
 *   ostrzeżenia, komentarz synoptyka, trendy `ForecastTrends`),
 * - działanie 100% offline (klient HTTP blokuje wszelkie zapytania sieciowe),
 * - przełączniki konfiguracji, walidację regex, `testConnection`, wyszukiwarkę i `LOCATION_NOT_SUPPORTED`.
 */
class DemoPluginTest {

    private fun pluginDir(): File {
        val candidates = listOf(
            File("tools/plugins/demo"),
            File("../../tools/plugins/demo"),
        )
        return candidates.first { it.isDirectory }
    }

    /** Klient HTTP odrzucający każde połączenie — potwierdza pełną pracę offline. */
    private fun offlineOnlyHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            throw AssertionError("Wtyczka demo offline nie może wykonywać żądań HTTP: ${chain.request().url}")
        }
        .build()

    private suspend fun loadValidPackage(): ParsedCustomBackend.Valid {
        val loader = QuickJsCustomBackendLoader(
            baseHttpClient = offlineOnlyHttpClient(),
            defaultDispatcher = Dispatchers.Default,
            allowInsecureLoopbackForTests = false,
        )
        return loader.parseAndValidate(buildWplugFromDir(pluginDir())) as ParsedCustomBackend.Valid
    }

    @Test
    fun `production demo package passes strict validation with full capabilities, config fields and 11 map legends`() = runBlocking {
        val parsed = loadValidPackage()

        assertEquals(BackendId("custom:demo@1.0.0"), parsed.backendId)
        assertEquals("Demo (offline)", parsed.descriptor.displayName)
        assertEquals(setOf("demo.invalid"), parsed.allowedHosts)

        val caps = parsed.descriptor.capabilities
        assertEquals(HourlyRange.entries.toSet(), caps.supportedHourlyRanges)
        assertTrue(caps.supportsCoordinatesForecast)
        assertTrue(caps.supportsQuarters)
        assertTrue(caps.supportsAirQuality)
        assertEquals(AirQualityScale.EAQI, caps.airQualityScale)
        assertTrue(caps.supportsAlerts)
        assertTrue(caps.supportsTwilight)
        assertTrue(caps.supportsLocationSearch)
        assertTrue(caps.supportsReverseGeocoding)
        assertEquals(WeatherMapLayer.entries, caps.mapLayers)

        val schema = parsed.descriptor.configSchema
        assertTrue(schema.allowUserEdit)
        assertTrue(schema.fields.any { it is ConfigField.Notice })
        assertTrue(schema.fields.any { it is ConfigField.Select })
        assertTrue(schema.fields.any { it is ConfigField.Toggle })
        assertTrue(schema.fields.any { it is ConfigField.Text && !it.secret })
        assertTrue(schema.fields.any { it is ConfigField.Text && it.secret })

        val plugin = parsed.createPlugin(testBackendEnvironment(parsed.backendId)) as CloseableBackendPlugin
        try {
            assertEquals(BackendConfigStatus.CONFIGURED, plugin.configStatus(emptyMap()))
            assertTrue(plugin.supportsConnectionTest)

            val radar = plugin.radar!!
            assertEquals(setOf("demo.invalid"), radar.tileHttpRule?.hostSuffixes)
            assertEquals(true, radar.tileHttpRule?.shortCircuitNoContent)
            for (layer in WeatherMapLayer.entries) {
                assertNotNull("Brak legendy dla warstwy $layer", radar.legend(layer))
            }
        } finally {
            plugin.close()
        }
    }

    @Test
    fun `full showcase forecast covers every domain and GUI field offline`() = runBlocking {
        val parsed = loadValidPackage()
        val fixedNow = Instant.parse("2026-07-15T10:20:00Z")
        val plugin = parsed.createPlugin(
            testBackendEnvironment(parsed.backendId, now = fixedNow),
        ) as CloseableBackendPlugin

        try {
            val warsaw = Location(
                id = LocationId("demo-pl-warszawa"),
                name = "Warszawa",
                geocode = Geocode(52.2297, 21.0122),
                timeZone = "Europe/Warsaw",
                providerKeys = mapOf(parsed.backendId.value to "pl-warszawa"),
            )
            val query = ForecastQuery(
                location = warsaw,
                languageTag = "pl-PL",
                hourlyRange = HourlyRange.DAYS_15,
                includeQuarters = true,
                scope = ForecastScope.FULL,
            )

            val outcome = plugin.forecast.refresh(query, RefreshMode.FORCE)
            assertTrue("Oczekiwano sukcesu, otrzymano $outcome", outcome is RefreshOutcome.Success)

            val forecast = plugin.forecast.observeForecast(query).first()!!
            val current = forecast.current!!
            assertNotNull(current.observedAt)
            assertNotNull(current.temperature)
            assertNotNull(current.feelsLike)
            assertNotNull(current.condition)
            assertNotNull(current.conditionKind)
            assertNotNull(current.dayOrNight)
            assertNotNull(current.cloudCover)
            assertNotNull(current.cloudCoverPhrase)
            assertNotNull(current.cloudCeiling)
            assertNotNull(current.humidity)
            assertNotNull(current.dewPoint)
            assertNotNull(current.pressure)
            assertNotNull(current.pressureAltimeter)
            assertNotNull(current.pressureTrend)
            assertNotNull(current.pressureChange)
            assertNotNull(current.surfacePressure)
            assertTrue(current.surfacePressure!! < current.pressure!!)
            assertNotNull(current.visibility)
            assertTrue("Widoczność w pełnym pokazie przekracza 16 km", current.visibility!! > 16.0)
            assertNotNull(current.uvIndex)
            assertNotNull(current.uvDescription)
            assertNotNull(current.wind.speed)
            assertNotNull(current.wind.gust)
            assertNotNull(current.wind.directionCardinal)
            assertNotNull(current.wind.directionDegrees)
            assertNotNull(current.wind.phrase)
            assertNotNull(current.precip.last1h)
            assertNotNull(current.precip.last6h)
            assertNotNull(current.precip.last24h)
            assertNotNull(current.snow.last1h)
            assertNotNull(current.snow.last6h)
            assertNotNull(current.snow.last24h)
            assertNotNull(current.temperature24h.max)
            assertNotNull(current.temperature24h.min)
            assertNotNull(current.temperature24h.change)
            assertNotNull(current.temperature24h.maxSince7am)
            assertNotNull(current.heatIndex)
            assertNotNull(current.windChill)
            assertNotNull(current.qualifier)
            assertNotNull(current.sun.sunrise)
            assertNotNull(current.sun.sunset)
            assertNotNull(current.groundTemperature)
            assertNotNull(current.groundTemperatureMin)
            assertNotNull(current.groundTemperatureMax)
            assertTrue(current.groundTemperatureMin!! < current.groundTemperature!!)
            assertTrue(current.groundTemperature!! < current.groundTemperatureMax!!)

            // 15 dni z pełnym DayPart, słońcem i księżycem
            assertEquals(15, forecast.days.size)
            val firstDay = forecast.days.first()
            assertNotNull(firstDay.tempMax)
            assertNotNull(firstDay.tempMin)
            assertNotNull(firstDay.calendarDayTempMax)
            assertNotNull(firstDay.calendarDayTempMin)
            assertNotNull(firstDay.precipChance)
            assertNotNull(firstDay.precipAmount)
            assertNotNull(firstDay.snowAmount)
            assertNotNull(firstDay.narrative)
            assertNotNull(firstDay.sun.sunrise)
            assertNotNull(firstDay.sun.sunset)
            assertNotNull(firstDay.moon.moonrise)
            assertNotNull(firstDay.moon.moonset)
            assertNotNull(firstDay.moon.phase)
            assertNotNull(firstDay.moon.phaseCode)
            assertNotNull(firstDay.moon.phaseDay)
            assertNotNull(firstDay.day)
            assertNotNull(firstDay.night)
            assertNotNull(firstDay.day!!.thunderCategory)
            assertNotNull(firstDay.day!!.thunderIndex)

            // 360 godzin + 28 kwadransów z temperaturami gruntu i ciśnieniem stacyjnym
            assertEquals(360, forecast.hours.size)
            val firstHour = forecast.hours.first()
            assertEquals(Granularity.HOUR, firstHour.granularity)
            assertNotNull(firstHour.surfacePressure)
            assertNotNull(firstHour.groundTemperatureMin)
            assertNotNull(firstHour.groundTemperature)
            assertNotNull(firstHour.groundTemperatureMax)

            assertEquals(28, forecast.quarters.size)
            val firstQuarter = forecast.quarters.first()
            assertEquals(Granularity.QUARTER, firstQuarter.granularity)
            assertNotNull(firstQuarter.precipRate)
            assertNotNull(firstQuarter.snowRate)
            assertNotNull(firstQuarter.groundTemperature)

            // Jakość powietrza, 15 zmierzchów (z południem słonecznym), aktywne ostrzeżenie, komentarz synoptyka
            val aq = forecast.airQuality!!
            assertEquals(AirQualityScale.EAQI, aq.scale)
            assertNotNull(aq.index)
            assertNotNull(aq.category)
            assertNotNull(aq.primaryPollutant)
            assertNotNull(aq.generalMessage)
            assertNotNull(aq.sensitiveMessage)
            assertTrue(aq.generalMessage != aq.sensitiveMessage)

            assertEquals(15, forecast.twilights.size)
            assertNotNull(forecast.twilights.first().dawn)
            assertNotNull(forecast.twilights.first().dusk)
            assertNotNull(forecast.twilights.first().solarNoon)

            val activeAlerts = forecast.alerts.activeAt(fixedNow)
            assertTrue("Warszawa w profilu pokazowym ma aktywne ostrzeżenie", activeAlerts.isNotEmpty())
            assertNotNull(activeAlerts.first().disclaimer)
            assertTrue(activeAlerts.first().texts.isNotEmpty())

            val commentary = forecast.synopticCommentary!!
            assertTrue(commentary.title.contains("Komentarz synoptyka"))
            assertTrue(commentary.body.contains("\n\n"))
            assertNotNull(commentary.author)
            assertNotNull(commentary.publishedAt)
            assertEquals("https://weather.example/synoptic-commentary", commentary.sourceUrl)

            // Trendy „Nadchodzące zmiany” wykrywają oba horyzonty (3- i 7-dniowy)
            val trends = ForecastTrends.detect(forecast, current.observedAt!!.toLocalDate())
            assertTrue("Oczekiwano wykrycia trendów, otrzymano $trends", trends.isNotEmpty())
            assertTrue(trends.any { it.horizon == TrendHorizon.DAYS_3 })
            assertTrue(trends.any { it.horizon == TrendHorizon.DAYS_7 })

            // Klikalny link źródła z szablonu
            val url = plugin.forecastUrl(warsaw, "pl-PL")
            assertNotNull(url)
            assertTrue(url!!.startsWith("https://weather.example/forecast?"))
        } finally {
            plugin.close()
        }
    }

    @Test
    fun `config options toggle optional GUI fields, validate patterns and control connection test`() = runBlocking {
        val parsed = loadValidPackage()
        val configStore = InMemoryScopedConfigStore(
            mapOf(
                "scenario_preset" to "storm",
                "alert_mode" to "all_levels",
                "aqi_scale" to "US_EPA",
                "include_synoptic_commentary" to "true",
                "include_ground_temperature" to "false",
                "include_surface_pressure" to "false",
                "include_quarters" to "false",
                "commentary_tag" to "Lab 1",
            ),
        )
        val plugin = parsed.createPlugin(
            testBackendEnvironment(parsed.backendId, config = configStore),
        ) as CloseableBackendPlugin

        try {
            // Walidacja pola tekstowego regexem
            assertEquals(ConfigValidationResult.Valid, plugin.validateConfig(mapOf("commentary_tag" to "Test_1.2")))
            assertTrue(plugin.validateConfig(mapOf("commentary_tag" to "bad!@#\$")) is ConfigValidationResult.Invalid)

            // Test połączenia: sukces + symulowane błędy
            assertEquals(ConnectionTestResult.Success, plugin.testConnection(emptyMap()))
            assertEquals(
                ConnectionTestResult.Failed(WeatherError.ApiKeyRejected),
                plugin.testConnection(mapOf("test_token" to "invalid")),
            )
            assertEquals(
                ConnectionTestResult.Failed(WeatherError.NoConnection),
                plugin.testConnection(mapOf("test_token" to "offline")),
            )
            assertEquals(
                ConnectionTestResult.Failed(WeatherError.Http(503)),
                plugin.testConnection(mapOf("test_token" to "server")),
            )

            val query = ForecastQuery(
                location = Location(
                    id = LocationId("any-point"),
                    name = "Kraków",
                    geocode = Geocode(50.0647, 19.9450),
                ),
                languageTag = "en-US",
                hourlyRange = HourlyRange.DAY_1,
                includeQuarters = true,
                scope = ForecastScope.FULL,
            )
            val outcome = plugin.forecast.refresh(query, RefreshMode.FORCE)
            assertTrue(outcome is RefreshOutcome.Success)

            val forecast = plugin.forecast.observeForecast(query).first()!!
            assertEquals(24, forecast.hours.size)
            assertTrue("Wyłączone kwadranse powinny dawać pustą listę", forecast.quarters.isEmpty())
            assertNull(forecast.current!!.groundTemperature)
            assertNull(forecast.current!!.groundTemperatureMin)
            assertNull(forecast.current!!.groundTemperatureMax)
            assertNull(forecast.current!!.surfacePressure)
            assertNull(forecast.hours.first().groundTemperature)
            assertNull(forecast.hours.first().surfacePressure)
            assertEquals(AirQualityScale.US_EPA, forecast.airQuality!!.scale)
            assertEquals(
                listOf(AlertSeverity.EXTREME, AlertSeverity.SEVERE, AlertSeverity.MODERATE),
                forecast.alerts.map { it.severity },
            )
            assertTrue(forecast.synopticCommentary!!.title.startsWith("[Lab 1] "))
            assertTrue(forecast.synopticCommentary!!.title.contains("Synoptic commentary"))

            // Wyłączenie komentarza i alertów
            configStore.set(
                mapOf(
                    "include_synoptic_commentary" to "false",
                    "alert_mode" to "none",
                ),
            )
            plugin.forecast.refresh(query, RefreshMode.FORCE)
            val updated = plugin.forecast.observeForecast(query).first()!!
            assertNull(updated.synopticCommentary)
            assertTrue(updated.alerts.isEmpty())
        } finally {
            plugin.close()
        }
    }

    @Test
    fun `search, reverse geocode, unsupported locations and all 11 radar timelines work offline`() = runBlocking {
        val parsed = loadValidPackage()
        val configStore = InMemoryScopedConfigStore()
        val plugin = parsed.createPlugin(
            testBackendEnvironment(parsed.backendId, config = configStore),
        ) as CloseableBackendPlugin

        try {
            val geo = plugin.geocoding!!

            // Wyszukiwanie wszystkich 8 największych polskich miast (także bez polskich znaków)
            val expectedPolishCities = listOf(
                "Warszawa" to "Warszawa",
                "Bialystok" to "Białystok",
                "Wroclaw" to "Wrocław",
                "Poznan" to "Poznań",
                "Lodz" to "Łódź",
                "Szczecin" to "Szczecin",
                "Krakow" to "Kraków",
                "Gdansk" to "Gdańsk",
            )
            for ((queryText, expectedName) in expectedPolishCities) {
                val found = (geo.search(queryText, "pl-PL") as SearchOutcome.Found).locations
                assertTrue("Brak miasta $expectedName dla zapytania '$queryText'", found.any { it.name == expectedName })
                assertTrue(found.all { it.providerKeys[parsed.backendId.value] != null })
            }

            val unsupportedResults = (geo.search("Biegun", "pl-PL") as SearchOutcome.Found).locations
            val southPole = unsupportedResults.single { it.providerKeys[parsed.backendId.value] == "unsupported-south-pole" }

            val unsupportedOutcome = plugin.forecast.refresh(
                ForecastQuery(southPole, "pl-PL", HourlyRange.DAY_1, includeQuarters = false, scope = ForecastScope.SUMMARY),
                RefreshMode.FORCE,
            )
            assertTrue(unsupportedOutcome is RefreshOutcome.Failed)
            assertEquals(WeatherError.LocationNotSupported, (unsupportedOutcome as RefreshOutcome.Failed).error)

            // Przełącznik reject_outside_poland odrzuca np. Ojmiakon, ale przepuszcza Warszawę
            configStore.set(mapOf("reject_outside_poland" to "true"))
            val ojmiakon = Location(
                id = LocationId("demo-ru-ojmiakon"),
                name = "Ojmiakon",
                geocode = Geocode(63.46, 142.79),
                providerKeys = mapOf(parsed.backendId.value to "ru-ojmiakon"),
            )
            val rejected = plugin.forecast.refresh(
                ForecastQuery(ojmiakon, "pl-PL", HourlyRange.DAY_1, includeQuarters = false, scope = ForecastScope.SUMMARY),
                RefreshMode.FORCE,
            )
            assertEquals(WeatherError.LocationNotSupported, (rejected as RefreshOutcome.Failed).error)

            // Reverse geocoding: znane miasto + dowolne współrzędne na oceanie
            val nearWarsaw = geo.reverseGeocode(Geocode(52.23, 21.01), "pl-PL") as ReverseGeocodeOutcome.Found
            assertEquals("Warszawa", nearWarsaw.location.name)
            val remoteGps = geo.reverseGeocode(Geocode(10.5, -30.2), "en-US") as ReverseGeocodeOutcome.Found
            assertEquals("Demo Location", remoteGps.location.name)

            // Wszystkie 11 warstw radaru na demo.invalid
            val radar = plugin.radar!!
            for (layer in WeatherMapLayer.entries) {
                val res = radar.loadTimeline(layer, forceRefresh = false)
                assertTrue("Brak osi czasu dla warstwy $layer: $res", res is RadarTimelineOutcome.Ready)
                val timeline = (res as RadarTimelineOutcome.Ready).timeline
                assertTrue(timeline.frames.isNotEmpty())
                assertTrue(timeline.frames.all { it.tileUrlTemplate.startsWith("https://demo.invalid/tiles/") })
                if (layer == WeatherMapLayer.SNOW_FORECAST) {
                    assertEquals(48, timeline.frames.size)
                    assertEquals(0, timeline.initialFrameIndex)
                    assertTrue(timeline.frames.all { it.isForecast })
                }
            }
        } finally {
            plugin.close()
        }
    }

    @Test
    fun `sky scenes and trend pattern locations produce expected conditions and ForecastTrends`() = runBlocking {
        val parsed = loadValidPackage()
        val fixedNow = Instant.parse("2026-09-15T10:00:00Z")
        val plugin = parsed.createPlugin(
            testBackendEnvironment(parsed.backendId, now = fixedNow),
        ) as CloseableBackendPlugin

        try {
            val geo = plugin.geocoding!!
            val scenes = (geo.search("Burza", "pl-PL") as SearchOutcome.Found).locations
            val stormNight = scenes.single { it.providerKeys[parsed.backendId.value] == "scene-storm-night" }
            val stormQuery = ForecastQuery(stormNight, "pl-PL", HourlyRange.DAY_1, includeQuarters = false, scope = ForecastScope.FULL)
            assertTrue(plugin.forecast.refresh(stormQuery, RefreshMode.FORCE) is RefreshOutcome.Success)
            val stormForecast = plugin.forecast.observeForecast(stormQuery).first()!!
            assertEquals(DayOrNight.NIGHT, stormForecast.current!!.dayOrNight)
            assertEquals(WeatherCondition.THUNDERSTORM_NIGHT, stormForecast.current!!.conditionKind)

            val trendChecks = mapOf(
                "trend-cooling" to TrendKind.COOLING,
                "trend-warming" to TrendKind.WARMING,
                "trend-rain" to TrendKind.RAIN,
                "trend-snow" to TrendKind.SNOW,
                "trend-freezing-rain" to TrendKind.FREEZING_RAIN,
                "trend-storm" to TrendKind.STORM,
                "trend-fog" to TrendKind.FOG,
                "trend-wind" to TrendKind.WIND,
            )
            val allTrends = (geo.search("Zmiana", "pl-PL") as SearchOutcome.Found).locations
            for ((key, expectedKind) in trendChecks) {
                val loc = allTrends.single { it.providerKeys[parsed.backendId.value] == key }
                val q = ForecastQuery(loc, "pl-PL", HourlyRange.DAYS_7, includeQuarters = false, scope = ForecastScope.FULL)
                assertTrue(plugin.forecast.refresh(q, RefreshMode.FORCE) is RefreshOutcome.Success)
                val f = plugin.forecast.observeForecast(q).first()!!
                val detected = ForecastTrends.detect(f, f.current!!.observedAt!!.toLocalDate())
                assertTrue(
                    "Wzornik $key powinien wykryć $expectedKind, a wykrył $detected",
                    detected.any { it.kind == expectedKind },
                )
            }
        } finally {
            plugin.close()
        }
    }
}
