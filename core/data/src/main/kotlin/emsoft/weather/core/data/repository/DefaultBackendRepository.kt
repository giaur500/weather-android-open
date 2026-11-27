package emsoft.weather.core.data.repository

import emsoft.weather.core.backend.BackendConfigStore
import emsoft.weather.core.data.backend.WeatherBackendRegistry
import emsoft.weather.core.domain.model.ActiveBackendSnapshot
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.BackendSummary
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.CustomBackendImportOutcome
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.RemoveCustomBackendOutcome
import emsoft.weather.core.domain.repository.BackendRepository
import emsoft.weather.core.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** Implementacja [BackendRepository] oparta na [WeatherBackendRegistry] i [BackendConfigStore]. */
@Singleton
internal class DefaultBackendRepository @Inject constructor(
    private val registry: WeatherBackendRegistry,
    private val settings: SettingsRepository,
    private val configStore: BackendConfigStore,
) : BackendRepository {

    override val supportsCustomBackends: Boolean
        get() = registry.supportsCustomBackends

    override fun observeBackends(): Flow<List<BackendSummary>> = registry.observeSummaries()

    override fun observeActiveBackend(): Flow<ActiveBackendSnapshot> = registry.observeActiveSnapshot()

    override suspend fun selectBackend(id: BackendId) {
        if (registry.findSuspended(id) == null) return
        settings.update { it.copy(activeBackendId = id.value) }
    }

    override suspend fun readConfig(id: BackendId): Map<String, String> {
        val plugin = registry.findSuspended(id) ?: return emptyMap()
        val overrides = if (registry.isUserEditable(plugin)) configStore.read(id) else emptyMap()
        return plugin.descriptor.configSchema.resolveValues(overrides)
    }

    override fun validateConfig(id: BackendId, values: Map<String, String>): ConfigValidationResult {
        val plugin = registry.find(id) ?: return ConfigValidationResult.Valid
        val effective = plugin.descriptor.configSchema.resolveValues(values)
        return plugin.validateConfig(effective)
    }

    override suspend fun saveConfig(id: BackendId, values: Map<String, String>): ConfigValidationResult {
        val plugin = registry.findSuspended(id) ?: return ConfigValidationResult.Valid
        if (!registry.isUserEditable(plugin)) return ConfigValidationResult.Valid
        val schema = plugin.descriptor.configSchema
        val defaults = schema.defaultValues()
        val effective = schema.resolveValues(values)
        val validation = plugin.validateConfig(effective)
        if (validation is ConfigValidationResult.Invalid) return validation

        // Zapisujemy tylko pola różniące się od domyślnych ze schematu, żeby aktualizacje wartości
        // domyślnych w kolejnych wydaniach (np. domyślnego klucza) działały bez ręcznego resetu.
        val editableKeys = defaults.keys
        val overrides = effective.filter { (key, value) -> key in editableKeys && defaults[key] != value }
        if (overrides.isEmpty()) {
            configStore.clear(id)
        } else {
            configStore.write(id, overrides)
        }
        return ConfigValidationResult.Valid
    }

    override suspend fun resetConfig(id: BackendId) {
        val plugin = registry.findSuspended(id) ?: return
        if (!registry.isUserEditable(plugin)) return
        configStore.clear(id)
    }

    override fun supportsConnectionTest(id: BackendId): Boolean =
        registry.find(id)?.supportsConnectionTest == true

    override suspend fun testConnection(id: BackendId, values: Map<String, String>): ConnectionTestResult? {
        val plugin = registry.findSuspended(id) ?: return null
        if (!plugin.supportsConnectionTest) return null
        val effective = plugin.descriptor.configSchema.resolveValues(values)
        return plugin.testConnection(effective)
    }

    override fun forecastUrl(location: Location, languageTag: String): String? =
        registry.currentActivePluginSync().forecastUrl(location, languageTag)

    override suspend fun importCustomBackend(
        bytes: ByteArray,
        fileName: String?,
        overwriteSameVersion: Boolean,
    ): CustomBackendImportOutcome =
        registry.importCustomBackend(bytes = bytes, fileName = fileName, overwriteSameVersion = overwriteSameVersion)

    override suspend fun removeCustomBackend(id: BackendId): RemoveCustomBackendOutcome =
        registry.removeCustomBackend(id)
}
