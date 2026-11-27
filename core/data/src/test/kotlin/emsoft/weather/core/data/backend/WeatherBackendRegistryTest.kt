package emsoft.weather.core.data.backend

import app.cash.turbine.test
import emsoft.weather.core.backend.BackendCacheStore
import emsoft.weather.core.backend.BackendStateStore
import emsoft.weather.core.backend.CacheKey
import emsoft.weather.core.backend.CachedEntry
import emsoft.weather.core.backend.ScopedConfigStore
import emsoft.weather.core.backend.TileHttpRule
import emsoft.weather.core.data.FakeForecastBackend
import emsoft.weather.core.data.FakePlugin
import emsoft.weather.core.data.FakeRadarBackend
import emsoft.weather.core.data.InMemoryBackendConfigStore
import emsoft.weather.core.data.InMemorySettingsRepository
import emsoft.weather.core.data.repository.DefaultBackendRepository
import emsoft.weather.core.data.repository.DelegatingForecastRepository
import emsoft.weather.core.data.repository.DelegatingRadarMapRepository
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Freshness
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RadarFrame
import emsoft.weather.core.domain.model.RadarTimeline
import emsoft.weather.core.domain.model.RadarTimelineOutcome
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.repository.ForecastQuery
import java.time.Clock
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/**
 * Testy orkiestracji wtyczek: przełączanie aktywnego dostawcy, rewizja zmian, izolacja cache/konfiguracji,
 * egzekwowanie wymaganej konfiguracji, delegacja radaru i zbieranie reguł kafelków HTTP.
 */
class WeatherBackendRegistryTest {
    private val settings = InMemorySettingsRepository()
    private val configStore = InMemoryBackendConfigStore()

    private val apiKeySchema = BackendConfigSchema(
        fields = listOf(
            ConfigField.Text(
                key = "api_key",
                label = LocalizedText("API key"),
                defaultValue = "",
                required = true,
                secret = true,
            ),
            ConfigField.Toggle(
                key = "extra",
                label = LocalizedText("Extra"),
                defaultValue = true,
            ),
        ),
    )

    private val pluginA = FakePlugin(
        id = "alpha",
        displayName = "Alpha Weather",
        capabilities = BackendCapabilities(
            supportsCoordinatesForecast = true,
            mapLayers = listOf(WeatherMapLayer.PRECIPITATION, WeatherMapLayer.TEMPERATURE),
        ),
        configSchema = apiKeySchema,
        radar = FakeRadarBackend(
            supportedLayers = listOf(WeatherMapLayer.PRECIPITATION, WeatherMapLayer.TEMPERATURE),
            tileHttpRule = TileHttpRule(hostSuffixes = setOf("alpha.example")),
        ).apply {
            nextOutcome = RadarTimelineOutcome.Ready(
                RadarTimeline(
                    frames = listOf(RadarFrame(Instant.EPOCH, "https://alpha.example/{z}/{x}/{y}", false, 10)),
                    initialFrameIndex = 0,
                    fetchedAt = Instant.EPOCH,
                ),
            )
        },
        supportsConnectionTest = true,
        validator = { values ->
            if (values["api_key"].isNullOrBlank()) {
                ConfigValidationResult.Invalid(mapOf("api_key" to LocalizedText("Required")))
            } else {
                ConfigValidationResult.Valid
            }
        },
    )

    private val pluginB = FakePlugin(
        id = "beta",
        displayName = "Beta Offline",
        capabilities = BackendCapabilities(supportsCoordinatesForecast = false),
        configSchema = BackendConfigSchema.Empty,
        radar = null,
    )

    private val registry = WeatherBackendRegistry(listOf(pluginA, pluginB), settings, configStore)
    private val backendRepo = DefaultBackendRepository(registry, settings, configStore)
    private val forecastRepo = DelegatingForecastRepository(registry)
    private val radarRepo = DelegatingRadarMapRepository(registry)

    private val augustow = Location(LocationId("aug"), "Augustów", Geocode(53.843, 22.982))
    private val query = ForecastQuery(augustow, "pl-PL", HourlyRange.DAYS_2, includeQuarters = false)

    private fun emptyForecast(fetchedAtEpoch: Long) = Forecast(
        current = null,
        days = emptyList(),
        hours = emptyList(),
        quarters = emptyList(),
        freshness = Freshness(Instant.ofEpochSecond(fetchedAtEpoch), Instant.ofEpochSecond(fetchedAtEpoch + 600)),
    )

    @Test
    fun `rejects empty or duplicate backend lists`() {
        assertFailsWith<IllegalArgumentException> {
            WeatherBackendRegistry(emptyList(), settings, configStore)
        }
        assertFailsWith<IllegalArgumentException> {
            WeatherBackendRegistry(listOf(pluginA, FakePlugin("alpha")), settings, configStore)
        }
    }

    @Test
    fun `defaults to first registered backend and falls back when persisted id is not compiled in`() = runTest {
        val initial = backendRepo.observeActiveBackend().first()
        assertEquals(BackendId("alpha"), initial.descriptor.id)
        assertEquals(BackendConfigStatus.REQUIRED_MISSING, initial.status)

        settings.update { it.copy(activeBackendId = "removed-plugin") }
        assertEquals(BackendId("alpha"), backendRepo.observeActiveBackend().first().descriptor.id)
    }

    @Test
    fun `switching backend and saving active backend config bumps revision monotonically`() = runTest {
        backendRepo.observeActiveBackend().test {
            val first = awaitItem()
            assertEquals(BackendId("alpha"), first.descriptor.id)
            assertEquals(BackendConfigStatus.REQUIRED_MISSING, first.status)
            assertEquals(0L, first.revision)

            // Zapis konfiguracji aktywnego backendu zmienia status i podbija rewizję.
            assertEquals(
                ConfigValidationResult.Valid,
                backendRepo.saveConfig(BackendId("alpha"), mapOf("api_key" to "secret-1")),
            )
            val configured = awaitItem()
            assertEquals(BackendConfigStatus.CONFIGURED, configured.status)
            assertEquals(1L, configured.revision)

            // Przełączenie na beta zmienia backend i podbija rewizję.
            backendRepo.selectBackend(BackendId("beta"))
            val beta = awaitItem()
            assertEquals(BackendId("beta"), beta.descriptor.id)
            assertEquals(BackendConfigStatus.NOT_REQUIRED, beta.status)
            assertEquals(2L, beta.revision)

            // Edycja konfiguracji nieaktywnego backendu nie podbija rewizji aktywnego.
            backendRepo.saveConfig(BackendId("alpha"), mapOf("api_key" to "secret-2"))
            expectNoEvents()

            // Powrót na alpha podbija rewizję (nie wraca do starej wartości).
            backendRepo.selectBackend(BackendId("alpha"))
            val backToAlpha = awaitItem()
            assertEquals(BackendId("alpha"), backToAlpha.descriptor.id)
            assertEquals(3L, backToAlpha.revision)
        }
    }

    @Test
    fun `observeBackends reports all compiled backends with active flag and config statuses`() = runTest {
        val initial = backendRepo.observeBackends().first()
        assertEquals(listOf(BackendId("alpha"), BackendId("beta")), initial.map { it.descriptor.id })
        assertEquals(listOf(true, false), initial.map { it.isActive })
        assertEquals(
            listOf(BackendConfigStatus.REQUIRED_MISSING, BackendConfigStatus.NOT_REQUIRED),
            initial.map { it.status },
        )

        backendRepo.saveConfig(BackendId("alpha"), mapOf("api_key" to "ok"))
        backendRepo.selectBackend(BackendId("beta"))
        val updated = backendRepo.observeBackends().first()
        assertEquals(listOf(false, true), updated.map { it.isActive })
        assertEquals(
            listOf(BackendConfigStatus.CONFIGURED, BackendConfigStatus.NOT_REQUIRED),
            updated.map { it.status },
        )
    }

    @Test
    fun `invalid config is rejected without persisting and reset restores schema defaults`() = runTest {
        val invalid = assertIs<ConfigValidationResult.Invalid>(
            backendRepo.saveConfig(BackendId("alpha"), mapOf("api_key" to "  ")),
        )
        assertTrue("api_key" in invalid.fieldErrors)
        assertEquals(emptyMap(), configStore.read(BackendId("alpha")))

        assertEquals(
            ConfigValidationResult.Valid,
            backendRepo.saveConfig(BackendId("alpha"), mapOf("api_key" to "custom", "extra" to "false")),
        )
        assertEquals(mapOf("api_key" to "custom", "extra" to "false"), backendRepo.readConfig(BackendId("alpha")))

        backendRepo.resetConfig(BackendId("alpha"))
        assertEquals(mapOf("api_key" to "", "extra" to "true"), backendRepo.readConfig(BackendId("alpha")))
    }

    @Test
    fun `connection test is delegated only when plugin supports it`() = runTest {
        assertTrue(backendRepo.supportsConnectionTest(BackendId("alpha")))
        assertFalse(backendRepo.supportsConnectionTest(BackendId("beta")))

        assertEquals(
            ConnectionTestResult.Success,
            backendRepo.testConnection(BackendId("alpha"), mapOf("api_key" to "k")),
        )
        assertNull(backendRepo.testConnection(BackendId("beta"), emptyMap()))
    }

    @Test
    fun `forecast repository switches observed cache and guards configuration and GPS capabilities`() = runTest {
        val forecastA = emptyForecast(100)
        val forecastB = emptyForecast(200)
        pluginA.forecast.forecasts.value = mapOf(augustow.id to forecastA)
        pluginB.forecast.forecasts.value = mapOf(augustow.id to forecastB)

        // Brak konfiguracji alpha -> ConfigurationRequired bez wywołania pluginA.forecast.refresh.
        val missingConfig = forecastRepo.refresh(query, RefreshMode.AUTO)
        assertEquals(RefreshOutcome.Failed(WeatherError.ConfigurationRequired, hasCachedData = true), missingConfig)
        assertTrue(pluginA.forecast.refreshCalls.isEmpty())

        // Po konfiguracji odświeżenie deleguje do alpha.
        backendRepo.saveConfig(BackendId("alpha"), mapOf("api_key" to "ok"))
        assertIs<RefreshOutcome.Success>(forecastRepo.refresh(query, RefreshMode.AUTO))
        assertEquals(1, pluginA.forecast.refreshCalls.size)

        // Obserwacja reaguje na przełączenie backendu.
        forecastRepo.observeForecast(query).test {
            assertEquals(forecastA, awaitItem())
            backendRepo.selectBackend(BackendId("beta"))
            assertEquals(forecastB, awaitItem())
        }

        // Beta nie obsługuje GPS -> LocationNotSupported dla LocationId.CURRENT.
        val currentQuery = query.copy(location = augustow.copy(id = LocationId.CURRENT))
        assertEquals(
            RefreshOutcome.Failed(WeatherError.LocationNotSupported, hasCachedData = false),
            forecastRepo.refresh(currentQuery, RefreshMode.AUTO),
        )
    }

    @Test
    fun `radar repository delegates layers, checks config and returns Unavailable when unsupported`() = runTest {
        assertEquals(
            listOf(WeatherMapLayer.PRECIPITATION, WeatherMapLayer.TEMPERATURE),
            radarRepo.observeSupportedLayers().first(),
        )
        // Nieobsługiwana warstwa -> Unavailable; wymagana konfiguracja -> ConfigurationRequired.
        assertEquals(RadarTimelineOutcome.Unavailable, radarRepo.loadPrecipitationTimeline(WeatherMapLayer.WIND))
        assertEquals(
            RadarTimelineOutcome.Failed(WeatherError.ConfigurationRequired),
            radarRepo.loadPrecipitationTimeline(WeatherMapLayer.PRECIPITATION),
        )

        backendRepo.saveConfig(BackendId("alpha"), mapOf("api_key" to "ok"))
        assertIs<RadarTimelineOutcome.Ready>(radarRepo.loadPrecipitationTimeline(WeatherMapLayer.PRECIPITATION))

        // Przełączenie na beta (brak radaru) -> pusta lista warstw i Unavailable.
        backendRepo.selectBackend(BackendId("beta"))
        assertEquals(emptyList(), radarRepo.observeSupportedLayers().first())
        assertEquals(RadarTimelineOutcome.Unavailable, radarRepo.loadPrecipitationTimeline(WeatherMapLayer.PRECIPITATION))
    }

    @Test
    fun `tile http rules provider collects rules from all compiled plugins`() {
        val rules = registry.rules()
        assertEquals(1, rules.size)
        assertTrue(rules.single().matchesHost("tiles.alpha.example"))
    }

    @Test
    fun `hourly range is clamped to the closest range supported by the active plugin`() = runTest {
        backendRepo.saveConfig(BackendId("alpha"), mapOf("api_key" to "ok"))
        // pluginA ma domyślne supportedHourlyRanges = setOf(DAY_1); żądanie DAYS_15 musi zostać przycięte do DAY_1.
        val longQuery = query.copy(hourlyRange = HourlyRange.DAYS_15)

        assertIs<RefreshOutcome.Success>(forecastRepo.refresh(longQuery, RefreshMode.AUTO))
        assertEquals(HourlyRange.DAY_1, pluginA.forecast.refreshCalls.single().first.hourlyRange)
    }

    @Test
    fun `locked plugin ignores stored overrides and blocks save and reset`() = runTest {
        val lockedSchema = BackendConfigSchema(
            fields = listOf(
                ConfigField.Text(
                    key = "api_key",
                    label = LocalizedText("API key"),
                    defaultValue = "compiled-default-key",
                    required = true,
                    secret = true,
                ),
            ),
            allowUserEdit = false,
        )
        val locked = FakePlugin(
            id = "locked",
            displayName = "Locked Provider",
            configSchema = lockedSchema,
            validator = { values ->
                if (values["api_key"].isNullOrBlank()) {
                    ConfigValidationResult.Invalid(mapOf("api_key" to LocalizedText("Required")))
                } else {
                    ConfigValidationResult.Valid
                }
            },
        )
        // Symulacja starego, błędnego nadpisania z poprzedniej wersji aplikacji w DataStore.
        configStore.write(BackendId("locked"), mapOf("api_key" to ""))

        val lockedRegistry = WeatherBackendRegistry(listOf(locked, pluginB), settings, configStore)
        val lockedRepo = DefaultBackendRepository(lockedRegistry, settings, configStore)

        val summaries = lockedRepo.observeBackends().first()
        assertEquals(listOf(false, false), summaries.map { it.isUserEditable })
        assertEquals(BackendConfigStatus.CONFIGURED, summaries[0].status)
        assertEquals(mapOf("api_key" to "compiled-default-key"), lockedRepo.readConfig(BackendId("locked")))

        // Zapis i reset są ignorowane (nie modyfikują magazynu ani efektywnej konfiguracji).
        assertEquals(
            ConfigValidationResult.Valid,
            lockedRepo.saveConfig(BackendId("locked"), mapOf("api_key" to "attempted-change")),
        )
        assertEquals(mapOf("api_key" to ""), configStore.read(BackendId("locked")))
        lockedRepo.resetConfig(BackendId("locked"))
        assertEquals(mapOf("api_key" to ""), configStore.read(BackendId("locked")))
        assertEquals(mapOf("api_key" to "compiled-default-key"), lockedRepo.readConfig(BackendId("locked")))
    }

    @Test
    fun `global BackendConfigPolicy locks all plugins and ignores stored overrides`() = runTest {
        val withDefaultKey = FakePlugin(
            id = "alpha",
            displayName = "Alpha",
            configSchema = BackendConfigSchema(
                fields = listOf(
                    ConfigField.Text(
                        key = "api_key",
                        label = LocalizedText("API key"),
                        defaultValue = "built-in-key",
                        required = true,
                    ),
                ),
                allowUserEdit = true,
            ),
        )
        configStore.write(BackendId("alpha"), mapOf("api_key" to "stale-user-key"))

        val lockedRegistry = WeatherBackendRegistry(
            plugins = listOf(withDefaultKey, pluginB),
            settings = settings,
            configStore = configStore,
            policy = BackendConfigPolicy(allowUserEdit = false),
        )
        val lockedRepo = DefaultBackendRepository(lockedRegistry, settings, configStore)

        val summaries = lockedRepo.observeBackends().first()
        assertEquals(listOf(false, false), summaries.map { it.isUserEditable })
        assertEquals(mapOf("api_key" to "built-in-key"), lockedRepo.readConfig(BackendId("alpha")))
    }

    @Test
    fun `environment factory gives ScopedConfigStore Empty when user editing is disabled`() = runTest {
        val dummyCache = object : BackendCacheStore {
            override fun observe(backendId: BackendId, key: CacheKey): Flow<List<CachedEntry>> = flowOf(emptyList())
            override suspend fun read(backendId: BackendId, key: CacheKey): List<CachedEntry> = emptyList()
            override suspend fun upsert(backendId: BackendId, key: CacheKey, entries: List<CachedEntry>) = Unit
        }
        val dummyState = object : BackendStateStore {
            override suspend fun read(backendId: BackendId, key: String): String? = null
            override suspend fun write(backendId: BackendId, key: String, value: String) = Unit
            override suspend fun remove(backendId: BackendId, key: String) = Unit
        }
        configStore.write(BackendId("alpha"), mapOf("api_key" to "user-key"))

        val openFactory = BackendEnvironmentFactory(
            cache = dummyCache,
            config = configStore,
            state = dummyState,
            clock = Clock.systemUTC(),
            ioDispatcher = Dispatchers.Unconfined,
            defaultDispatcher = Dispatchers.Unconfined,
            policy = BackendConfigPolicy(allowUserEdit = true),
        )
        assertEquals(mapOf("api_key" to "user-key"), openFactory.create(BackendId("alpha"), allowUserConfigEdit = true).config.read())
        assertSame(ScopedConfigStore.Empty, openFactory.create(BackendId("alpha"), allowUserConfigEdit = false).config)

        val lockedFactory = BackendEnvironmentFactory(
            cache = dummyCache,
            config = configStore,
            state = dummyState,
            clock = Clock.systemUTC(),
            ioDispatcher = Dispatchers.Unconfined,
            defaultDispatcher = Dispatchers.Unconfined,
            policy = BackendConfigPolicy(allowUserEdit = false),
        )
        assertSame(ScopedConfigStore.Empty, lockedFactory.create(BackendId("alpha"), allowUserConfigEdit = true).config)
    }
}
