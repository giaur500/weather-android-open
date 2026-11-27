package emsoft.weather.core.data.fake

import emsoft.weather.core.domain.model.ActiveBackendSnapshot
import emsoft.weather.core.domain.model.AirQualityScale
import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.BackendOrigin
import emsoft.weather.core.domain.model.BackendSummary
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.CustomBackendImportError
import emsoft.weather.core.domain.model.CustomBackendImportOutcome
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.RemoveCustomBackendOutcome
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.repository.BackendRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update

/** Atrapa rejestru backendów do testów jednostkowych i dymnych. */
class FakeBackendRepository(
    descriptors: List<BackendDescriptor> = listOf(DEFAULT_DESCRIPTOR),
    activeId: BackendId = descriptors.first().id,
    initialConfigs: Map<BackendId, Map<String, String>> = emptyMap(),
    private val connectionTestSupported: Set<BackendId> = emptySet(),
    private val allowUserConfigEdit: Boolean = true,
    initialOrigins: Map<BackendId, BackendOrigin> = emptyMap(),
    override val supportsCustomBackends: Boolean = false,
) : BackendRepository {

    private val entries = MutableStateFlow(
        descriptors.map { desc -> desc to (initialOrigins[desc.id] ?: BackendOrigin.BuiltIn) },
    )
    private val active = MutableStateFlow(activeId)
    private val configs = MutableStateFlow(initialConfigs)
    private val revision = MutableStateFlow(0L)

    var validator: (BackendId, Map<String, String>) -> ConfigValidationResult = { id, values ->
        val schema = descriptor(id)?.configSchema ?: BackendConfigSchema.Empty
        val missing = schema.fields
            .filterIsInstance<emsoft.weather.core.domain.model.ConfigField.Text>()
            .filter { it.required && values[it.key].isNullOrBlank() }
        if (missing.isEmpty()) {
            ConfigValidationResult.Valid
        } else {
            ConfigValidationResult.Invalid(
                missing.associate { it.key to emsoft.weather.core.domain.model.LocalizedText.of("Required", "Wymagane") },
            )
        }
    }

    var connectionTester: suspend (BackendId, Map<String, String>) -> ConnectionTestResult? = { _, _ ->
        ConnectionTestResult.Success
    }

    var forecastUrlProvider: (BackendId, Location, String) -> String? = { id, _, _ ->
        descriptor(id)?.attribution?.homepageUrl
    }

    var importHandler: (suspend (ByteArray, String?, Boolean) -> CustomBackendImportOutcome)? = null

    val selectRequests = mutableListOf<BackendId>()
    val saveRequests = mutableListOf<Pair<BackendId, Map<String, String>>>()
    val resetRequests = mutableListOf<BackendId>()
    val connectionTestRequests = mutableListOf<Pair<BackendId, Map<String, String>>>()
    val removeRequests = mutableListOf<BackendId>()

    override fun observeBackends(): Flow<List<BackendSummary>> =
        combine(entries, active, configs) { allEntries, activeId, configMap ->
            allEntries.map { (desc, origin) ->
                val editable = isUserEditable(desc) && (origin as? BackendOrigin.Custom)?.loadError == null
                val overrides = if (editable) configMap[desc.id].orEmpty() else emptyMap()
                BackendSummary(
                    descriptor = desc,
                    status = statusFor(desc, overrides),
                    isActive = desc.id == activeId,
                    isUserEditable = editable,
                    origin = origin,
                )
            }
        }.distinctUntilChanged()

    override fun observeActiveBackend(): Flow<ActiveBackendSnapshot> =
        combine(entries, active, configs, revision) { allEntries, activeId, configMap, rev ->
            val desc = allEntries.firstOrNull { it.first.id == activeId }?.first ?: allEntries.first().first
            val overrides = if (isUserEditable(desc)) configMap[desc.id].orEmpty() else emptyMap()
            ActiveBackendSnapshot(
                descriptor = desc,
                status = statusFor(desc, overrides),
                revision = rev,
            )
        }.distinctUntilChanged()

    override suspend fun selectBackend(id: BackendId) {
        val entry = entries.value.firstOrNull { it.first.id == id } ?: return
        if ((entry.second as? BackendOrigin.Custom)?.loadError != null) return
        selectRequests += id
        if (active.value != id) {
            active.value = id
            revision.update { it + 1L }
        }
    }

    override suspend fun readConfig(id: BackendId): Map<String, String> {
        val desc = descriptor(id) ?: return emptyMap()
        val overrides = if (isUserEditable(desc)) configs.value[id].orEmpty() else emptyMap()
        return desc.configSchema.resolveValues(overrides)
    }

    override fun validateConfig(id: BackendId, values: Map<String, String>): ConfigValidationResult {
        val desc = descriptor(id) ?: return ConfigValidationResult.Valid
        return validator(id, desc.configSchema.resolveValues(values))
    }

    override suspend fun saveConfig(id: BackendId, values: Map<String, String>): ConfigValidationResult {
        val desc = descriptor(id) ?: return ConfigValidationResult.Valid
        if (!isUserEditable(desc)) return ConfigValidationResult.Valid
        val effective = desc.configSchema.resolveValues(values)
        val result = validator(id, effective)
        if (result is ConfigValidationResult.Invalid) return result
        saveRequests += id to effective
        configs.update { it + (id to effective) }
        if (active.value == id) revision.update { it + 1L }
        return ConfigValidationResult.Valid
    }

    override suspend fun resetConfig(id: BackendId) {
        val desc = descriptor(id) ?: return
        if (!isUserEditable(desc)) return
        resetRequests += id
        configs.update { it - id }
        if (active.value == id) revision.update { it + 1L }
    }

    override fun supportsConnectionTest(id: BackendId): Boolean = id in connectionTestSupported

    override suspend fun testConnection(id: BackendId, values: Map<String, String>): ConnectionTestResult? {
        if (id !in connectionTestSupported) return null
        val desc = descriptor(id) ?: return null
        val effective = desc.configSchema.resolveValues(values)
        connectionTestRequests += id to effective
        return connectionTester(id, effective)
    }

    override fun forecastUrl(location: Location, languageTag: String): String? =
        forecastUrlProvider(active.value, location, languageTag)

    override suspend fun importCustomBackend(
        bytes: ByteArray,
        fileName: String?,
        overwriteSameVersion: Boolean,
    ): CustomBackendImportOutcome {
        if (!supportsCustomBackends) {
            return CustomBackendImportOutcome.Failed(CustomBackendImportError.UNSUPPORTED)
        }
        val handler = importHandler
            ?: return CustomBackendImportOutcome.Failed(CustomBackendImportError.UNSUPPORTED)
        return handler(bytes, fileName, overwriteSameVersion)
    }

    override suspend fun removeCustomBackend(id: BackendId): RemoveCustomBackendOutcome {
        removeRequests += id
        val entry = entries.value.firstOrNull { it.first.id == id } ?: return RemoveCustomBackendOutcome.NOT_REMOVABLE
        if (entry.second !is BackendOrigin.Custom) return RemoveCustomBackendOutcome.NOT_REMOVABLE
        if (active.value == id) return RemoveCustomBackendOutcome.IN_USE
        entries.update { list -> list.filterNot { it.first.id == id } }
        configs.update { it - id }
        return RemoveCustomBackendOutcome.REMOVED
    }

    /** Dodaje albo podmienia niestandardowego dostawcę w atrapie (do użycia w testach UI i VM). */
    fun putCustomBackend(descriptor: BackendDescriptor, origin: BackendOrigin.Custom) {
        entries.update { list -> list.filterNot { it.first.id == descriptor.id } + (descriptor to origin) }
        if (active.value == descriptor.id) revision.update { it + 1L }
    }

    /** Ręczne podbicie rewizji aktywnego backendu (przydatne w testach odświeżania). */
    fun bumpRevision() {
        revision.update { it + 1L }
    }

    private fun descriptor(id: BackendId): BackendDescriptor? = entries.value.firstOrNull { it.first.id == id }?.first

    private fun isUserEditable(desc: BackendDescriptor): Boolean =
        allowUserConfigEdit && !desc.configSchema.isEmpty && desc.configSchema.allowUserEdit

    private fun statusFor(desc: BackendDescriptor, overrides: Map<String, String>): BackendConfigStatus {
        if (desc.configSchema.isEmpty) return BackendConfigStatus.NOT_REQUIRED
        val effective = desc.configSchema.resolveValues(overrides)
        return if (validator(desc.id, effective) is ConfigValidationResult.Valid) {
            BackendConfigStatus.CONFIGURED
        } else {
            BackendConfigStatus.REQUIRED_MISSING
        }
    }

    companion object {
        val DEFAULT_DESCRIPTOR = BackendDescriptor(
            id = BackendId("demo"),
            displayName = "Demo",
            attribution = BackendAttribution(
                displayName = "Demo",
                homepageUrl = "https://weather.example",
            ),
            capabilities = BackendCapabilities(
                supportedHourlyRanges = HourlyRange.entries.toSet(),
                supportsCoordinatesForecast = true,
                supportsQuarters = true,
                supportsAirQuality = true,
                airQualityScale = AirQualityScale.EAQI,
                supportsAlerts = true,
                supportsTwilight = true,
                supportsLocationSearch = true,
                supportsReverseGeocoding = true,
                mapLayers = WeatherMapLayer.entries,
            ),
            configSchema = BackendConfigSchema.Empty,
        )
    }
}
