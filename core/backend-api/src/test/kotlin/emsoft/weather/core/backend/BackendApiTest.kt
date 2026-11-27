package emsoft.weather.core.backend

import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Freshness
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.repository.ForecastQuery
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest

class BackendApiTest {
    @Test
    fun `localized text resolves full tag, primary tag and default fallback`() {
        val text = LocalizedText(
            default = "API key",
            translations = mapOf("pl" to "Klucz API", "en-gb" to "API Key (UK)"),
        )
        assertEquals("Klucz API", text.resolve("pl-PL"))
        assertEquals("Klucz API", text.resolve("pl_PL"))
        assertEquals("API Key (UK)", text.resolve("en-GB"))
        assertEquals("API key", text.resolve("de-DE"))
        assertEquals("API key", text.resolve(""))
    }

    @Test
    fun `tile http rule matches exact host and subdomains without false suffix match`() {
        val rule = TileHttpRule(hostSuffixes = setOf("tiles.example.org"))
        assertTrue(rule.matchesHost("tiles.example.org"))
        assertTrue(rule.matchesHost("api.tiles.example.org"))
        assertTrue(rule.matchesHost("CDN.API.TILES.EXAMPLE.ORG"))
        assertFalse(rule.matchesHost("nottiles.example.org"))
        assertFalse(rule.matchesHost("tiles.example.org.evil.net"))
    }

    @Test
    fun `plugin configStatus distinguishes not required, configured and required missing`() {
        val schema = BackendConfigSchema(
            fields = listOf(
                ConfigField.Text(
                    key = "api_key",
                    label = LocalizedText.of("API key", "Klucz API"),
                    defaultValue = "",
                    required = true,
                    secret = true,
                ),
            ),
        )
        val configurable = testPlugin(schema) { values ->
            if (values["api_key"].isNullOrBlank()) {
                ConfigValidationResult.Invalid(mapOf("api_key" to LocalizedText.of("Required", "Wymagane")))
            } else {
                ConfigValidationResult.Valid
            }
        }
        val noConfig = testPlugin(BackendConfigSchema.Empty)

        assertEquals(BackendConfigStatus.NOT_REQUIRED, noConfig.configStatus(emptyMap()))
        assertEquals(BackendConfigStatus.REQUIRED_MISSING, configurable.configStatus(emptyMap()))
        assertEquals(BackendConfigStatus.CONFIGURED, configurable.configStatus(mapOf("api_key" to "secret123")))
    }

    @Test
    fun `single endpoint forecast backend caches with ttl and preserves cached forecast on failure`() = runTest {
        var now = Instant.parse("2026-11-26T10:00:00Z")
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId) = this
            override fun instant(): Instant = now
        }
        val cache = InMemoryScopedCache()
        val env = BackendEnvironment(
            backendId = BackendId("simple"),
            cache = cache,
            config = object : ScopedConfigStore {
                override val values: Flow<Map<String, String>> = MutableStateFlow(emptyMap())
                override suspend fun read(): Map<String, String> = emptyMap()
            },
            state = object : ScopedStateStore {
                override suspend fun read(key: String): String? = null
                override suspend fun write(key: String, value: String) = Unit
                override suspend fun remove(key: String) = Unit
            },
            clock = clock,
            ioDispatcher = Dispatchers.Unconfined,
            defaultDispatcher = Dispatchers.Unconfined,
        )
        var fetches = 0
        var failNext = false
        val backend = object : SingleEndpointForecastBackend(env, ttl = Duration.ofMinutes(15)) {
            override suspend fun fetchRaw(query: ForecastQuery): RawFetchResult {
                fetches++
                return if (failNext) {
                    RawFetchResult.Failed(WeatherError.NoConnection)
                } else {
                    RawFetchResult.Success("ok-$fetches")
                }
            }

            override fun parse(payload: String, fetchedAt: Instant, expiresAt: Instant): Forecast = Forecast(
                current = null,
                days = emptyList(),
                hours = emptyList(),
                quarters = emptyList(),
                freshness = Freshness(fetchedAt = fetchedAt, expiresAt = expiresAt),
            )
        }
        val query = ForecastQuery(
            location = Location(LocationId("1"), "Augustów", Geocode(53.84, 22.98)),
            languageTag = "pl-PL",
            hourlyRange = HourlyRange.DAY_1,
            includeQuarters = false,
        )

        // Pierwsze pobranie: sieć
        assertEquals(RefreshOutcome.Success(fromNetwork = true), backend.refresh(query, RefreshMode.AUTO))
        assertEquals(1, fetches)
        assertNotNull(backend.observeForecast(query).first())

        // W oknie TTL: AUTO pomija sieć
        now = now.plus(Duration.ofMinutes(5))
        assertEquals(RefreshOutcome.Success(fromNetwork = false), backend.refresh(query, RefreshMode.AUTO))
        assertEquals(1, fetches)

        // FORCE pobiera mimo ważnego cache; błąd zachowuje dotychczasowy cache
        failNext = true
        assertEquals(
            RefreshOutcome.Failed(WeatherError.NoConnection, hasCachedData = true),
            backend.refresh(query, RefreshMode.FORCE),
        )
        assertEquals(2, fetches)
        assertNotNull(backend.observeForecast(query).first())

        // Po wygaśnięciu TTL: AUTO znowu pobiera
        failNext = false
        now = now.plus(Duration.ofMinutes(20))
        assertEquals(RefreshOutcome.Success(fromNetwork = true), backend.refresh(query, RefreshMode.AUTO))
        assertEquals(3, fetches)
    }

    private fun testPlugin(
        schema: BackendConfigSchema,
        validator: (Map<String, String>) -> ConfigValidationResult = { ConfigValidationResult.Valid },
    ): WeatherBackendPlugin = object : WeatherBackendPlugin {
        override val descriptor = BackendDescriptor(
            id = BackendId("test"),
            displayName = "Test",
            attribution = BackendAttribution("Test"),
            capabilities = BackendCapabilities(),
            configSchema = schema,
        )
        override val forecast = object : ForecastBackend {
            override fun observeForecast(query: ForecastQuery): Flow<Forecast?> = MutableStateFlow(null)
            override suspend fun refresh(query: ForecastQuery, mode: RefreshMode) = RefreshOutcome.Success()
        }
        override fun validateConfig(values: Map<String, String>) = validator(values)
    }

    private class InMemoryScopedCache : ScopedCacheStore {
        private val data = MutableStateFlow<Map<CacheKey, Map<String, CachedEntry>>>(emptyMap())

        override fun observe(key: CacheKey): Flow<List<CachedEntry>> =
            data.map { all -> all[key]?.values?.sortedBy { it.entryId }.orEmpty() }

        override suspend fun read(key: CacheKey): List<CachedEntry> =
            data.value[key]?.values?.sortedBy { it.entryId }.orEmpty()

        override suspend fun upsert(key: CacheKey, entries: List<CachedEntry>) {
            val current = data.value.toMutableMap()
            val bucket = current[key].orEmpty().toMutableMap()
            entries.forEach { bucket[it.entryId] = it }
            current[key] = bucket
            data.value = current
        }
    }
}
