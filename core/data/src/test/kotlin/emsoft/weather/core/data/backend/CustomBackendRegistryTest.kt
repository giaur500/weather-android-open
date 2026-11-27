package emsoft.weather.core.data.backend

import app.cash.turbine.test
import emsoft.weather.core.backend.BackendCacheStore
import emsoft.weather.core.backend.BackendStateStore
import emsoft.weather.core.backend.CacheKey
import emsoft.weather.core.backend.CachedEntry
import emsoft.weather.core.backend.CloseableBackendPlugin
import emsoft.weather.core.backend.CustomBackendLoader
import emsoft.weather.core.backend.CustomBackendPackageStore
import emsoft.weather.core.backend.CustomBackendRecord
import emsoft.weather.core.backend.ParsedCustomBackend
import emsoft.weather.core.backend.TileHttpRule
import emsoft.weather.core.backend.WeatherBackendPlugin
import emsoft.weather.core.data.FakePlugin
import emsoft.weather.core.data.FakeRadarBackend
import emsoft.weather.core.data.InMemoryBackendConfigStore
import emsoft.weather.core.data.InMemorySettingsRepository
import emsoft.weather.core.data.repository.DefaultBackendRepository
import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.BackendOrigin
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.CustomBackendIds
import emsoft.weather.core.domain.model.CustomBackendImportError
import emsoft.weather.core.domain.model.CustomBackendImportOutcome
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.RemoveCustomBackendOutcome
import emsoft.weather.core.domain.model.WeatherMapLayer
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest

/**
 * Testy pełnego cyklu życia niestandardowych dostawców w [WeatherBackendRegistry]:
 * import, duplikaty (inna wersja obok, ta sama wersja z nadpisaniem i zachowaniem konfiguracji),
 * blokada usunięcia aktywnego dostawcy, czyszczenie zasobów, crash-guard oraz izolacja reguł HTTP.
 */
class CustomBackendRegistryTest {

    private val settings = InMemorySettingsRepository()
    private val configStore = InMemoryBackendConfigStore()
    private val cacheStore = RecordingCacheStore()
    private val stateStore = RecordingStateStore()
    private val packageStore = InMemoryCustomPackageStore()
    private val clock = Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC)

    private val builtIn = FakePlugin(
        id = "openmeteo",
        displayName = "Open-Meteo",
        radar = FakeRadarBackend(
            supportedLayers = listOf(WeatherMapLayer.PRECIPITATION),
            tileHttpRule = TileHttpRule(hostSuffixes = setOf("tiles.builtin.example")),
        ),
    )

    private val envFactory = BackendEnvironmentFactory(
        cache = cacheStore,
        config = configStore,
        state = stateStore,
        clock = clock,
        ioDispatcher = Dispatchers.Unconfined,
        defaultDispatcher = Dispatchers.Unconfined,
    )

    private val closedPluginIds = mutableListOf<BackendId>()

    private fun createRegistry(loader: CustomBackendLoader = fakeLoader()): WeatherBackendRegistry =
        WeatherBackendRegistry(
            builtInPlugins = listOf(builtIn),
            settings = settings,
            configStore = configStore,
            cacheStore = cacheStore,
            stateStore = stateStore,
            customPackageStore = packageStore,
            customLoader = loader,
            environmentFactory = envFactory,
            policy = BackendConfigPolicy(allowUserEdit = true),
            clock = clock,
        )

    private fun fakeLoader(
        failOnPayload: (String) -> CustomBackendImportError? = { null },
    ): CustomBackendLoader = object : CustomBackendLoader {
        override val isSupported: Boolean = true

        override suspend fun parseAndValidate(bytes: ByteArray): ParsedCustomBackend {
            val spec = bytes.toString(Charsets.UTF_8)
            failOnPayload(spec)?.let { err ->
                return ParsedCustomBackend.Invalid(err, "Simulated error for $spec")
            }
            // Format testowy: "manifestId|version|displayName|allowedHost|tileHost"
            val parts = spec.split('|')
            val manifestId = parts[0]
            val version = parts[1]
            val displayName = parts[2]
            val allowedHost = parts.getOrNull(3)?.takeIf { it.isNotBlank() } ?: "api.example.com"
            val tileHost = parts.getOrNull(4)?.takeIf { it.isNotBlank() }
            val backendId = CustomBackendIds.create(manifestId, version)
            val schema = BackendConfigSchema(
                fields = listOf(
                    ConfigField.Text(
                        key = "apiKey",
                        label = LocalizedText("API Key"),
                        required = true,
                    ),
                ),
            )
            val descriptor = BackendDescriptor(
                id = backendId,
                displayName = displayName,
                attribution = BackendAttribution(displayName),
                capabilities = BackendCapabilities(
                    mapLayers = if (tileHost != null) listOf(WeatherMapLayer.PRECIPITATION) else emptyList(),
                ),
                configSchema = schema,
            )
            val radar = tileHost?.let { host ->
                FakeRadarBackend(
                    supportedLayers = listOf(WeatherMapLayer.PRECIPITATION),
                    tileHttpRule = TileHttpRule(hostSuffixes = setOf(host, "tiles.builtin.example")),
                )
            }
            return ParsedCustomBackend.Valid(
                backendId = backendId,
                manifestId = manifestId,
                version = version,
                descriptor = descriptor,
                sha256 = "sha-$manifestId-$version-${bytes.size}",
                allowedHosts = setOf(allowedHost),
                createPlugin = { _ ->
                    CloseableFakePlugin(
                        delegate = FakePlugin(
                            id = backendId.value,
                            displayName = displayName,
                            capabilities = descriptor.capabilities,
                            configSchema = schema,
                            radar = radar,
                            validator = { values ->
                                if (values["apiKey"].isNullOrBlank()) {
                                    ConfigValidationResult.Invalid(mapOf("apiKey" to LocalizedText("Required")))
                                } else {
                                    ConfigValidationResult.Valid
                                }
                            },
                        ),
                        onClose = { closedPluginIds += backendId },
                    )
                },
            )
        }
    }

    @Test
    fun `imports custom provider with colliding built-in id and adds different versions side by side`() = runTest {
        val registry = createRegistry()
        val repo = DefaultBackendRepository(registry, settings, configStore)
        assertTrue(repo.supportsCustomBackends)

        // Kolizja manifestId z wbudowanym "openmeteo" jest dozwolona (osobna przestrzeń custom:)
        val imported1 = assertIs<CustomBackendImportOutcome.Imported>(
            repo.importCustomBackend("openmeteo|1.0.0|OpenMeteo Custom".toByteArray(), "om-1.wplug", false),
        )
        assertFalse(imported1.overwritten)
        assertEquals(BackendId("custom:openmeteo@1.0.0"), imported1.summary.descriptor.id)
        assertEquals(BackendOrigin.Custom("openmeteo", "1.0.0"), imported1.summary.origin)

        // Inna wersja tego samego manifestId -> dodaje się obok bez konfliktu
        val imported2 = assertIs<CustomBackendImportOutcome.Imported>(
            repo.importCustomBackend("openmeteo|1.1.0|OpenMeteo Custom Next".toByteArray(), "om-11.wplug", false),
        )
        assertFalse(imported2.overwritten)
        assertEquals(BackendId("custom:openmeteo@1.1.0"), imported2.summary.descriptor.id)

        val summaries = repo.observeBackends().first()
        assertEquals(3, summaries.size)
        assertEquals(BackendOrigin.BuiltIn, summaries[0].origin)
        assertEquals(BackendOrigin.Custom("openmeteo", "1.0.0"), summaries[1].origin)
        assertEquals(BackendOrigin.Custom("openmeteo", "1.1.0"), summaries[2].origin)
    }

    @Test
    fun `same version conflict prompts and overwrite preserves config clears cache and bumps revision`() = runTest {
        val registry = createRegistry()
        val repo = DefaultBackendRepository(registry, settings, configStore)

        val id = BackendId("custom:openmeteo@1.0.0")
        assertIs<CustomBackendImportOutcome.Imported>(
            repo.importCustomBackend("openmeteo|1.0.0|Open-Meteo".toByteArray(), "om.wplug", false),
        )
        repo.saveConfig(id, mapOf("apiKey" to "my-secret-key"))
        repo.selectBackend(id)
        cacheStore.upsert(
            backendId = id,
            key = CacheKey("52,21", "pl-PL", "m"),
            entries = listOf(CachedEntry("forecast", "{}", Instant.now(), fetchedAt = Instant.now())),
        )

        // Ponowny import tej samej wersji bez zgody -> ConflictSameVersion
        val conflict = assertIs<CustomBackendImportOutcome.ConflictSameVersion>(
            repo.importCustomBackend("openmeteo|1.0.0|Open-Meteo Fixed".toByteArray(), "om-fix.wplug", false),
        )
        assertEquals(id, conflict.conflict.backendId)
        assertEquals("Open-Meteo", conflict.conflict.existingDisplayName)
        assertEquals("Open-Meteo Fixed", conflict.conflict.incomingDisplayName)

        // Nadpisanie tej samej wersji: podbija rewizję, czyści cache, ZACHOWUJE konfigurację i zamyka stary plugin
        repo.observeActiveBackend().test {
            val before = awaitItem()
            assertEquals(id, before.descriptor.id)
            assertEquals("Open-Meteo", before.descriptor.displayName)
            assertEquals(BackendConfigStatus.CONFIGURED, before.status)

            val overwritten = assertIs<CustomBackendImportOutcome.Imported>(
                repo.importCustomBackend("openmeteo|1.0.0|Open-Meteo Fixed".toByteArray(), "om-fix.wplug", true),
            )
            assertTrue(overwritten.overwritten)
            assertTrue(overwritten.summary.isActive)
            assertEquals(BackendConfigStatus.CONFIGURED, overwritten.summary.status)

            val after = awaitItem()
            assertEquals("Open-Meteo Fixed", after.descriptor.displayName)
            assertEquals(before.revision + 1L, after.revision)
            assertEquals(BackendConfigStatus.CONFIGURED, after.status)
        }

        // Konfiguracja zachowana, cache wyczyszczony, stary plugin zamknięty!
        assertEquals(mapOf("apiKey" to "my-secret-key"), repo.readConfig(id))
        assertTrue(id in cacheStore.clearedBackendIds)
        assertEquals(listOf(id), closedPluginIds)
    }

    @Test
    fun `blocks deleting built-in or active custom backend and cleans up inactive custom backend`() = runTest {
        val registry = createRegistry()
        val repo = DefaultBackendRepository(registry, settings, configStore)

        // Wbudowany nieusuwalny
        assertEquals(RemoveCustomBackendOutcome.NOT_REMOVABLE, repo.removeCustomBackend(BackendId("openmeteo")))

        val id = BackendId("custom:openmeteo@1.0.0")
        assertIs<CustomBackendImportOutcome.Imported>(
            repo.importCustomBackend("openmeteo|1.0.0|Open-Meteo".toByteArray(), "om.wplug", false),
        )
        repo.saveConfig(id, mapOf("apiKey" to "keep-me"))
        stateStore.write(id, "token", "abc")
        repo.selectBackend(id)

        // Aktywny niestandardowy -> zablokowane (IN_USE), zero zmian!
        assertEquals(RemoveCustomBackendOutcome.IN_USE, repo.removeCustomBackend(id))
        assertEquals(1, packageStore.list().size)
        assertEquals(mapOf("apiKey" to "keep-me"), configStore.read(id))
        assertEquals("abc", stateStore.read(id, "token"))

        // Po przełączeniu na wbudowany -> usunięcie dozwolone i czyści wszystkie zasoby
        repo.selectBackend(BackendId("openmeteo"))
        assertEquals(RemoveCustomBackendOutcome.REMOVED, repo.removeCustomBackend(id))
        assertTrue(packageStore.list().isEmpty())
        assertEquals(emptyMap(), configStore.read(id))
        assertEquals(null, stateStore.read(id, "token"))
        assertTrue(id in cacheStore.clearedBackendIds)
        assertEquals(listOf(id), closedPluginIds)
        assertEquals(1, repo.observeBackends().first().size)
    }

    @Test
    fun `crash-guard falls back to built-in when persisted active custom plugin fails to load and allows deleting it`() = runTest {
        val brokenId = BackendId("custom:broken@1.0.0")
        packageStore.savePackage(
            record = CustomBackendRecord(
                backendId = brokenId,
                manifestId = "broken",
                version = "1.0.0",
                displayName = "Broken Provider",
                sha256 = "abc",
                storageKey = "broken_key",
                importedAt = clock.instant(),
            ),
            bytes = "broken|1.0.0|Broken Provider".toByteArray(),
        )
        settings.update { it.copy(activeBackendId = brokenId.value) }

        val registry = createRegistry(loader = fakeLoader { CustomBackendImportError.SCRIPT_LOAD_FAILED })
        val repo = DefaultBackendRepository(registry, settings, configStore)

        // Fallback na wbudowanego dostawcę, brak wyjątku
        val active = repo.observeActiveBackend().first()
        assertEquals(BackendId("openmeteo"), active.descriptor.id)

        // Uszkodzona wtyczka jest widoczna na liście z loadError i nieaktywna — można ją usunąć
        val summaries = repo.observeBackends().first()
        val brokenSummary = summaries.first { it.descriptor.id == brokenId }
        assertFalse(brokenSummary.isActive)
        val origin = assertIs<BackendOrigin.Custom>(brokenSummary.origin)
        assertNotNull(origin.loadError)

        assertEquals(RemoveCustomBackendOutcome.REMOVED, repo.removeCustomBackend(brokenId))
        assertEquals(1, repo.observeBackends().first().size)
    }

    @Test
    fun `tile http rules only expose active plugin rule filtered by allowedHosts`() = runTest {
        val registry = createRegistry()
        val repo = DefaultBackendRepository(registry, settings, configStore)

        // Domyślnie aktywny wbudowany dostawca -> reguła tiles.builtin.example
        assertEquals(listOf(setOf("tiles.builtin.example")), registry.rules().map { it.hostSuffixes })

        val customId = BackendId("custom:radartest@1.0.0")
        // Wtyczka próbuje zadeklarować host kafelków tiles.radartest.example oraz tiles.builtin.example,
        // ale allowedHosts zezwala wyłącznie na radartest.example.
        assertIs<CustomBackendImportOutcome.Imported>(
            repo.importCustomBackend(
                "radartest|1.0.0|RadarTest|radartest.example|tiles.radartest.example".toByteArray(),
                "rt.wplug",
                false,
            ),
        )
        repo.selectBackend(customId)
        // Wymuszenie odświeżenia latestActive
        repo.observeActiveBackend().first()

        val rules = registry.rules()
        assertEquals(1, rules.size)
        assertEquals(setOf("tiles.radartest.example"), rules.single().hostSuffixes)
        assertFalse(rules.single().matchesHost("tiles.builtin.example"))
    }

    private class CloseableFakePlugin(
        private val delegate: FakePlugin,
        private val onClose: () -> Unit,
    ) : CloseableBackendPlugin, WeatherBackendPlugin by delegate {
        override fun close() = onClose()
    }

    private class RecordingCacheStore : BackendCacheStore {
        private val entries = MutableStateFlow<Map<Pair<BackendId, CacheKey>, List<CachedEntry>>>(emptyMap())
        val clearedBackendIds = mutableListOf<BackendId>()

        override fun observe(backendId: BackendId, key: CacheKey): Flow<List<CachedEntry>> =
            entries.map { it[backendId to key].orEmpty() }

        override suspend fun read(backendId: BackendId, key: CacheKey): List<CachedEntry> =
            entries.value[backendId to key].orEmpty()

        override suspend fun upsert(backendId: BackendId, key: CacheKey, entries: List<CachedEntry>) {
            this.entries.update { it + ((backendId to key) to entries) }
        }

        override suspend fun clear(backendId: BackendId) {
            clearedBackendIds += backendId
            entries.update { map -> map.filterKeys { it.first != backendId } }
        }
    }

    private class RecordingStateStore : BackendStateStore {
        private val values = linkedMapOf<Pair<BackendId, String>, String>()
        override suspend fun read(backendId: BackendId, key: String): String? = values[backendId to key]
        override suspend fun write(backendId: BackendId, key: String, value: String) {
            values[backendId to key] = value
        }

        override suspend fun remove(backendId: BackendId, key: String) {
            values.remove(backendId to key)
        }

        override suspend fun clearAll(backendId: BackendId) {
            values.keys.removeIf { it.first == backendId }
        }
    }

    private class InMemoryCustomPackageStore : CustomBackendPackageStore {
        private val listState = MutableStateFlow<List<CustomBackendRecord>>(emptyList())
        private val payloads = linkedMapOf<String, ByteArray>()

        override val records: Flow<List<CustomBackendRecord>> = listState
        override suspend fun list(): List<CustomBackendRecord> = listState.value
        override suspend fun readPackageBytes(record: CustomBackendRecord): ByteArray? = payloads[record.storageKey]
        override suspend fun savePackage(record: CustomBackendRecord, bytes: ByteArray) {
            payloads[record.storageKey] = bytes.copyOf()
            listState.update { it.filterNot { r -> r.backendId == record.backendId } + record }
        }

        override suspend fun deletePackage(backendId: BackendId) {
            val old = listState.value.firstOrNull { it.backendId == backendId }
            listState.update { it.filterNot { r -> r.backendId == backendId } }
            old?.let { payloads.remove(it.storageKey) }
        }
    }
}
