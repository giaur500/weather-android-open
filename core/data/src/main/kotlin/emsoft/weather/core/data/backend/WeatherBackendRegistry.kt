package emsoft.weather.core.data.backend

import emsoft.weather.core.backend.BackendCacheStore
import emsoft.weather.core.backend.BackendConfigStore
import emsoft.weather.core.backend.BackendStateStore
import emsoft.weather.core.backend.CacheKey
import emsoft.weather.core.backend.CachedEntry
import emsoft.weather.core.backend.CloseableBackendPlugin
import emsoft.weather.core.backend.CustomBackendLoader
import emsoft.weather.core.backend.CustomBackendPackageStore
import emsoft.weather.core.backend.CustomBackendRecord
import emsoft.weather.core.backend.ParsedCustomBackend
import emsoft.weather.core.backend.TileHttpRule
import emsoft.weather.core.backend.TileHttpRulesProvider
import emsoft.weather.core.backend.WeatherBackendPlugin
import emsoft.weather.core.domain.model.ActiveBackendSnapshot
import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.BackendOrigin
import emsoft.weather.core.domain.model.BackendSummary
import emsoft.weather.core.domain.model.CustomBackendIds
import emsoft.weather.core.domain.model.CustomBackendImportConflict
import emsoft.weather.core.domain.model.CustomBackendImportError
import emsoft.weather.core.domain.model.CustomBackendImportOutcome
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.RemoveCustomBackendOutcome
import emsoft.weather.core.domain.repository.SettingsRepository
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Stan aktywnej wtyczki w danym momencie (wtyczka + aktualny status jej konfiguracji). */
internal data class ActiveBackendState(
    val plugin: WeatherBackendPlugin,
    val status: BackendConfigStatus,
    val revision: Long,
)

/**
 * Rejestr wtyczek backendu: łączy niemutowalną listę wtyczek wbudowanych z dynamiczną listą
 * niestandardowych dostawców wczytanych z pliku.
 *
 * Odpowiada za wybór aktywnego dostawcy (z bezpiecznym fallbackiem do pierwszej wbudowanej wtyczki,
 * gdy zapisany dostawca jest niedostępny albo nie uruchomił się), podbijanie rewizji zmian przy
 * przełączeniu/edycji/nadpisaniu oraz izolację reguł kafelków HTTP wyłącznie do aktywnej wtyczki.
 */
@Singleton
internal class WeatherBackendRegistry @Inject constructor(
    private val builtInPlugins: List<@JvmSuppressWildcards WeatherBackendPlugin>,
    private val settings: SettingsRepository,
    private val configStore: BackendConfigStore,
    private val cacheStore: BackendCacheStore,
    private val stateStore: BackendStateStore,
    private val customPackageStore: CustomBackendPackageStore,
    private val customLoader: CustomBackendLoader,
    private val environmentFactory: BackendEnvironmentFactory,
    private val policy: BackendConfigPolicy,
    private val clock: Clock,
) : TileHttpRulesProvider {

    /** Uproszczony konstruktor pomocniczy dla testów jednostkowych pracujących wyłącznie na wtyczkach wbudowanych. */
    internal constructor(
        plugins: List<WeatherBackendPlugin>,
        settings: SettingsRepository,
        configStore: BackendConfigStore,
        policy: BackendConfigPolicy = BackendConfigPolicy(),
    ) : this(
        builtInPlugins = plugins,
        settings = settings,
        configStore = configStore,
        cacheStore = NoopBackendCacheStore,
        stateStore = NoopBackendStateStore,
        customPackageStore = CustomBackendPackageStore.Empty,
        customLoader = CustomBackendLoader.Unsupported,
        environmentFactory = BackendEnvironmentFactory(
            cache = NoopBackendCacheStore,
            config = configStore,
            state = NoopBackendStateStore,
            clock = Clock.systemUTC(),
            ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
            defaultDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
            policy = policy,
        ),
        policy = policy,
        clock = Clock.systemUTC(),
    )

    private sealed interface CustomEntry {
        val record: CustomBackendRecord
        val backendId: BackendId get() = record.backendId

        data class Loaded(
            override val record: CustomBackendRecord,
            val plugin: WeatherBackendPlugin,
            val allowedHosts: Set<String>,
            val generation: Long,
        ) : CustomEntry

        data class Broken(
            override val record: CustomBackendRecord,
            val error: LocalizedText,
        ) : CustomEntry
    }

    private val builtInById: Map<BackendId, WeatherBackendPlugin>
    private val customEntries = MutableStateFlow<List<CustomEntry>>(emptyList())
    private val loadMutex = Mutex()

    @Volatile
    private var initialized: Boolean = false

    private var nextGeneration: Long = 1L

    /**
     * Ostatnio zaobserwowany aktywny plugin i jego dozwolone hosty dla synchronicznych wywołań
     * (np. [forecastUrl], [rules]). Wywołania `suspend` rozwiązują aktywną wtyczkę z magazynów.
     */
    @Volatile
    private var latestActive: ActiveResolved

    private var lastRevisionKey: RevisionKey? = null
    private var currentRevision: Long = 0L

    init {
        require(builtInPlugins.isNotEmpty()) { "Aplikacja wymaga co najmniej jednej wtyczki backendu." }
        val unique = builtInPlugins.associateBy { it.descriptor.id }
        require(unique.size == builtInPlugins.size) {
            "Zduplikowane identyfikatory wtyczek backendu: ${builtInPlugins.map { it.descriptor.id.value }}"
        }
        builtInById = unique
        latestActive = ActiveResolved(plugin = builtInPlugins.first(), allowedHosts = null, generation = 0L)
    }

    val supportsCustomBackends: Boolean
        get() = customLoader.isSupported

    fun allPlugins(): List<WeatherBackendPlugin> =
        builtInPlugins + customEntries.value.filterIsInstance<CustomEntry.Loaded>().map { it.plugin }

    fun find(id: BackendId): WeatherBackendPlugin? =
        builtInById[id]
            ?: customEntries.value.filterIsInstance<CustomEntry.Loaded>().firstOrNull { it.backendId == id }?.plugin

    suspend fun findSuspended(id: BackendId): WeatherBackendPlugin? {
        ensureLoaded()
        return find(id)
    }

    /** Czy użytkownik może edytować konfigurację tej wtyczki (polityka aplikacji + deklaracja wtyczki). */
    fun isUserEditable(plugin: WeatherBackendPlugin): Boolean =
        policy.allowUserEdit && !plugin.descriptor.configSchema.isEmpty && plugin.descriptor.configSchema.allowUserEdit

    fun currentActivePluginSync(): WeatherBackendPlugin = latestActive.plugin

    /**
     * Reguły HTTP kafelków wyłącznie dla aktualnie aktywnej wtyczki. Dla niestandardowych wtyczek
     * sufiksy hostów są dodatkowo przycinane do zadeklarowanych `allowedHosts`.
     */
    override fun rules(): List<TileHttpRule> {
        val active = latestActive
        val rule = active.plugin.radar?.tileHttpRule ?: return emptyList()
        val allowed = active.allowedHosts ?: return listOf(rule)
        val safeSuffixes = rule.hostSuffixes.filterTo(linkedSetOf()) { suffix ->
            allowed.any { host -> hostMatchesAllowed(suffix, host) }
        }
        if (safeSuffixes.isEmpty()) return emptyList()
        return listOf(rule.copy(hostSuffixes = safeSuffixes))
    }

    /** Obserwuje pełną listę dostępnych wtyczek (najpierw wbudowane, potem niestandardowe). */
    fun observeSummaries(): Flow<List<BackendSummary>> =
        combine(activeBackendIdFlow(), configStore.allConfigs, customEntries) { activeId, allConfigs, custom ->
            val resolved = resolveActive(activeId, custom)
            latestActive = resolved
            val activeIdResolved = resolved.plugin.descriptor.id

            val builtInSummaries = builtInPlugins.map { plugin ->
                val editable = isUserEditable(plugin)
                val overrides = if (editable) allConfigs[plugin.descriptor.id.value].orEmpty() else emptyMap()
                BackendSummary(
                    descriptor = plugin.descriptor,
                    status = plugin.configStatus(overrides),
                    isActive = plugin.descriptor.id == activeIdResolved,
                    isUserEditable = editable,
                    origin = BackendOrigin.BuiltIn,
                )
            }

            val customSummaries = custom.map { entry ->
                when (entry) {
                    is CustomEntry.Loaded -> {
                        val editable = isUserEditable(entry.plugin)
                        val overrides = if (editable) allConfigs[entry.backendId.value].orEmpty() else emptyMap()
                        BackendSummary(
                            descriptor = entry.plugin.descriptor,
                            status = entry.plugin.configStatus(overrides),
                            isActive = entry.backendId == activeIdResolved,
                            isUserEditable = editable,
                            origin = BackendOrigin.Custom(
                                manifestId = entry.record.manifestId,
                                version = entry.record.version,
                            ),
                        )
                    }
                    is CustomEntry.Broken -> BackendSummary(
                        descriptor = BackendDescriptor(
                            id = entry.backendId,
                            displayName = entry.record.displayName,
                            attribution = BackendAttribution(displayName = entry.record.displayName),
                            capabilities = BackendCapabilities(),
                        ),
                        status = BackendConfigStatus.NOT_REQUIRED,
                        isActive = false,
                        isUserEditable = false,
                        origin = BackendOrigin.Custom(
                            manifestId = entry.record.manifestId,
                            version = entry.record.version,
                            loadError = entry.error,
                        ),
                    )
                }
            }

            builtInSummaries + customSummaries
        }
            .onStart { ensureLoaded() }
            .distinctUntilChanged()

    /** Obserwuje aktywną wtyczkę razem ze statusem konfiguracji i monotoniczną rewizją zmian. */
    fun observeActiveState(): Flow<ActiveBackendState> =
        combine(activeBackendIdFlow(), configStore.allConfigs, customEntries) { activeId, allConfigs, custom ->
            val resolved = resolveActive(activeId, custom)
            latestActive = resolved
            val plugin = resolved.plugin
            val overrides = if (isUserEditable(plugin)) allConfigs[plugin.descriptor.id.value].orEmpty() else emptyMap()
            val status = plugin.configStatus(overrides)
            val revision = revisionFor(RevisionKey(plugin.descriptor.id, overrides, resolved.generation))
            ActiveBackendState(plugin = plugin, status = status, revision = revision)
        }
            .onStart { ensureLoaded() }
            .distinctUntilChanged()

    fun observeActivePlugin(): Flow<WeatherBackendPlugin> =
        combine(activeBackendIdFlow(), customEntries) { id, custom ->
            resolveActive(id, custom).also { latestActive = it }.plugin
        }
            .onStart { ensureLoaded() }
            .distinctUntilChanged { old, new -> old === new }

    fun observeActiveSnapshot(): Flow<ActiveBackendSnapshot> =
        observeActiveState()
            .map { state ->
                ActiveBackendSnapshot(
                    descriptor = state.plugin.descriptor,
                    status = state.status,
                    revision = state.revision,
                )
            }
            .distinctUntilChanged()

    /** Rozwiązuje aktualnie aktywną wtyczkę i jej status konfiguracji (bezpośrednio z magazynów). */
    suspend fun currentActiveState(): ActiveBackendState {
        ensureLoaded()
        val activeId = settings.settings.first().activeBackendId?.takeIf { it.isNotBlank() }?.let(::BackendId)
        val resolved = resolveActive(activeId, customEntries.value)
        latestActive = resolved
        val plugin = resolved.plugin
        val overrides = if (isUserEditable(plugin)) configStore.read(plugin.descriptor.id) else emptyMap()
        val status = plugin.configStatus(overrides)
        val revision = revisionFor(RevisionKey(plugin.descriptor.id, overrides, resolved.generation))
        return ActiveBackendState(plugin = plugin, status = status, revision = revision)
    }

    /**
     * Waliduje i trwale importuje niestandardowego dostawcę z pliku (`.wplug`/`.zip`).
     *
     * Zasady duplikatów:
     * - inna wersja tego samego `manifestId` ma inny `BackendId` → dodawana obok jako osobny wpis,
     * - ta sama wersja przy `overwriteSameVersion == false` → zwraca [CustomBackendImportOutcome.ConflictSameVersion],
     * - ta sama wersja przy `overwriteSameVersion == true` → atomowo podmienia paczkę, czyści cache
     *   prognoz i **zachowuje** zapisaną konfigurację użytkownika.
     */
    suspend fun importCustomBackend(
        bytes: ByteArray,
        @Suppress("UNUSED_PARAMETER") fileName: String?,
        overwriteSameVersion: Boolean,
    ): CustomBackendImportOutcome {
        if (!supportsCustomBackends) {
            return CustomBackendImportOutcome.Failed(CustomBackendImportError.UNSUPPORTED)
        }
        val envFactory = environmentFactory

        return loadMutex.withLock {
            ensureLoadedLocked()

            val parsed = when (val result = customLoader.parseAndValidate(bytes)) {
                is ParsedCustomBackend.Invalid -> {
                    return@withLock CustomBackendImportOutcome.Failed(result.error, result.detail)
                }
                is ParsedCustomBackend.Valid -> result
            }

            val existing = customEntries.value.firstOrNull { it.backendId == parsed.backendId }
            if (existing != null && !overwriteSameVersion) {
                return@withLock CustomBackendImportOutcome.ConflictSameVersion(
                    CustomBackendImportConflict(
                        backendId = parsed.backendId,
                        manifestId = parsed.manifestId,
                        version = parsed.version,
                        existingDisplayName = existing.record.displayName,
                        incomingDisplayName = parsed.descriptor.displayName,
                    ),
                )
            }

            val newPlugin = try {
                parsed.createPlugin(
                    envFactory.create(
                        backendId = parsed.backendId,
                        allowUserConfigEdit = parsed.descriptor.configSchema.allowUserEdit,
                    ),
                )
            } catch (t: Throwable) {
                return@withLock CustomBackendImportOutcome.Failed(
                    CustomBackendImportError.SCRIPT_LOAD_FAILED,
                    t.message,
                )
            }

            val generation = nextGeneration++
            val storageKey = "${parsed.manifestId}__${parsed.version}__r${clock.millis()}_$generation"
            val record = CustomBackendRecord(
                backendId = parsed.backendId,
                manifestId = parsed.manifestId,
                version = parsed.version,
                displayName = parsed.descriptor.displayName,
                sha256 = parsed.sha256,
                storageKey = storageKey,
                importedAt = clock.instant(),
            )

            try {
                customPackageStore.savePackage(record, bytes)
            } catch (t: Throwable) {
                closeQuietly(newPlugin)
                return@withLock CustomBackendImportOutcome.Failed(
                    CustomBackendImportError.STORAGE_FAILED,
                    t.message,
                )
            }

            if (existing != null) {
                // Przy nadpisaniu tej samej wersji czyścimy stary cache prognoz, ale ZACHOWUJEMY konfigurację użytkownika.
                runCatching { cacheStore.clear(parsed.backendId) }
                if (existing is CustomEntry.Loaded) {
                    closeQuietly(existing.plugin)
                }
            }

            val newEntry = CustomEntry.Loaded(
                record = record,
                plugin = newPlugin,
                allowedHosts = parsed.allowedHosts,
                generation = generation,
            )
            customEntries.value = customEntries.value.filterNot { it.backendId == parsed.backendId } + newEntry

            val activeId = settings.settings.first().activeBackendId?.takeIf { it.isNotBlank() }?.let(::BackendId)
            val resolved = resolveActive(activeId, customEntries.value)
            latestActive = resolved

            val editable = isUserEditable(newPlugin)
            val overrides = if (editable) configStore.read(parsed.backendId) else emptyMap()
            val summary = BackendSummary(
                descriptor = newPlugin.descriptor,
                status = newPlugin.configStatus(overrides),
                isActive = resolved.plugin.descriptor.id == parsed.backendId,
                isUserEditable = editable,
                origin = BackendOrigin.Custom(
                    manifestId = record.manifestId,
                    version = record.version,
                ),
            )
            CustomBackendImportOutcome.Imported(summary = summary, overwritten = existing != null)
        }
    }

    /**
     * Usuwa nieaktywnego dostawcę niestandardowego razem z jego paczką, cache, konfiguracją i stanem.
     * Usunięcie dostawcy wbudowanego zwraca [RemoveCustomBackendOutcome.NOT_REMOVABLE],
     * a aktualnie używanego dostawcy niestandardowego — [RemoveCustomBackendOutcome.IN_USE].
     */
    suspend fun removeCustomBackend(id: BackendId): RemoveCustomBackendOutcome {
        if (!CustomBackendIds.isCustom(id) || id in builtInById) {
            return RemoveCustomBackendOutcome.NOT_REMOVABLE
        }
        return loadMutex.withLock {
            ensureLoadedLocked()
            val existing = customEntries.value.firstOrNull { it.backendId == id }
                ?: return@withLock RemoveCustomBackendOutcome.NOT_REMOVABLE

            val activeId = settings.settings.first().activeBackendId?.takeIf { it.isNotBlank() }?.let(::BackendId)
            val activeResolved = resolveActive(activeId, customEntries.value)
            if (activeResolved.plugin.descriptor.id == id) {
                return@withLock RemoveCustomBackendOutcome.IN_USE
            }

            if (existing is CustomEntry.Loaded) {
                closeQuietly(existing.plugin)
            }
            customEntries.value = customEntries.value.filterNot { it.backendId == id }

            runCatching { customPackageStore.deletePackage(id) }
            runCatching { cacheStore.clear(id) }
            runCatching { configStore.clear(id) }
            runCatching { stateStore.clearAll(id) }

            latestActive = resolveActive(activeId, customEntries.value)
            RemoveCustomBackendOutcome.REMOVED
        }
    }

    private suspend fun ensureLoaded() {
        if (initialized || !supportsCustomBackends) return
        loadMutex.withLock {
            ensureLoadedLocked()
        }
    }

    private suspend fun ensureLoadedLocked() {
        if (initialized) return
        if (!supportsCustomBackends) {
            initialized = true
            return
        }
        val envFactory = environmentFactory
        val records = runCatching { customPackageStore.list() }.getOrElse { emptyList() }
        val loaded = records.map { record -> loadRecordSafely(record, envFactory) }
        customEntries.value = loaded
        initialized = true
    }

    private suspend fun loadRecordSafely(
        record: CustomBackendRecord,
        envFactory: BackendEnvironmentFactory,
    ): CustomEntry {
        val bytes = runCatching { customPackageStore.readPackageBytes(record) }.getOrNull()
            ?: return CustomEntry.Broken(
                record = record,
                error = LocalizedText.of(
                    en = "Plugin package file is missing",
                    pl = "Brak pliku paczki wtyczki",
                ),
            )
        val parsed = runCatching { customLoader.parseAndValidate(bytes) }.getOrElse { t ->
            return CustomEntry.Broken(
                record = record,
                error = LocalizedText.of(
                    en = "Failed to load plugin: ${t.message ?: t::class.simpleName}",
                    pl = "Nie udało się uruchomić wtyczki: ${t.message ?: t::class.simpleName}",
                ),
            )
        }
        return when (parsed) {
            is ParsedCustomBackend.Invalid -> CustomEntry.Broken(
                record = record,
                error = LocalizedText.of(
                    en = parsed.detail ?: "Invalid plugin package (${parsed.error.name})",
                    pl = parsed.detail ?: "Uszkodzona paczka wtyczki (${parsed.error.name})",
                ),
            )
            is ParsedCustomBackend.Valid -> try {
                val plugin = parsed.createPlugin(
                    envFactory.create(
                        backendId = parsed.backendId,
                        allowUserConfigEdit = parsed.descriptor.configSchema.allowUserEdit,
                    ),
                )
                CustomEntry.Loaded(
                    record = record,
                    plugin = plugin,
                    allowedHosts = parsed.allowedHosts,
                    generation = nextGeneration++,
                )
            } catch (t: Throwable) {
                CustomEntry.Broken(
                    record = record,
                    error = LocalizedText.of(
                        en = "Failed to initialize plugin: ${t.message ?: t::class.simpleName}",
                        pl = "Błąd inicjalizacji wtyczki: ${t.message ?: t::class.simpleName}",
                    ),
                )
            }
        }
    }

    private fun activeBackendIdFlow(): Flow<BackendId?> =
        settings.settings
            .map { userSettings -> userSettings.activeBackendId?.takeIf { it.isNotBlank() }?.let(::BackendId) }
            .distinctUntilChanged()

    private fun resolveActive(requested: BackendId?, custom: List<CustomEntry>): ActiveResolved {
        if (requested != null) {
            builtInById[requested]?.let { plugin ->
                return ActiveResolved(plugin = plugin, allowedHosts = null, generation = 0L)
            }
            custom.filterIsInstance<CustomEntry.Loaded>()
                .firstOrNull { it.backendId == requested }
                ?.let { entry ->
                    return ActiveResolved(
                        plugin = entry.plugin,
                        allowedHosts = entry.allowedHosts,
                        generation = entry.generation,
                    )
                }
        }
        return ActiveResolved(plugin = builtInPlugins.first(), allowedHosts = null, generation = 0L)
    }

    @Synchronized
    private fun revisionFor(key: RevisionKey): Long {
        val previous = lastRevisionKey
        if (previous == null) {
            lastRevisionKey = key
            return currentRevision
        }
        if (previous != key) {
            lastRevisionKey = key
            currentRevision += 1L
        }
        return currentRevision
    }

    private fun closeQuietly(plugin: WeatherBackendPlugin) {
        if (plugin is CloseableBackendPlugin) {
            runCatching { plugin.close() }
        }
    }

    private data class ActiveResolved(
        val plugin: WeatherBackendPlugin,
        val allowedHosts: Set<String>?,
        val generation: Long,
    )

    private data class RevisionKey(
        val backendId: BackendId,
        val activeOverrides: Map<String, String>,
        val pluginGeneration: Long,
    )

    private companion object {
        fun hostMatchesAllowed(host: String, allowed: String): Boolean {
            val h = host.lowercase()
            val a = allowed.lowercase()
            return h == a || h.endsWith(".$a")
        }

        val NoopBackendCacheStore = object : BackendCacheStore {
            override fun observe(backendId: BackendId, key: CacheKey): Flow<List<CachedEntry>> = flowOf(emptyList())
            override suspend fun read(backendId: BackendId, key: CacheKey): List<CachedEntry> = emptyList()
            override suspend fun upsert(backendId: BackendId, key: CacheKey, entries: List<CachedEntry>) = Unit
        }

        val NoopBackendStateStore = object : BackendStateStore {
            override suspend fun read(backendId: BackendId, key: String): String? = null
            override suspend fun write(backendId: BackendId, key: String, value: String) = Unit
            override suspend fun remove(backendId: BackendId, key: String) = Unit
        }
    }
}
