package emsoft.weather.core.data

import emsoft.weather.core.backend.BackendConfigStore
import emsoft.weather.core.backend.ForecastBackend
import emsoft.weather.core.backend.GeocodingBackend
import emsoft.weather.core.backend.RadarMapBackend
import emsoft.weather.core.backend.ReverseGeocodeOutcome
import emsoft.weather.core.backend.TileHttpRule
import emsoft.weather.core.backend.WeatherBackendPlugin
import emsoft.weather.core.data.device.DeviceFix
import emsoft.weather.core.data.device.DeviceLocationSource
import emsoft.weather.core.data.store.SavedLocations
import emsoft.weather.core.data.store.SavedLocationsStore
import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.MapLegendSpec
import emsoft.weather.core.domain.model.RadarTimelineOutcome
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.repository.ForecastQuery
import emsoft.weather.core.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

internal class InMemorySavedLocationsStore(initial: SavedLocations = SavedLocations()) : SavedLocationsStore {
    private val current = MutableStateFlow(initial)

    override val state: Flow<SavedLocations> = current

    override suspend fun update(transform: (SavedLocations) -> SavedLocations) {
        current.update(transform)
    }
}

internal class InMemorySettingsRepository(initial: UserSettings = UserSettings()) : SettingsRepository {
    private val current = MutableStateFlow(initial)

    override val settings: Flow<UserSettings> = current

    override suspend fun update(transform: (UserSettings) -> UserSettings) {
        current.update(transform)
    }
}

internal class InMemoryBackendConfigStore(
    initial: Map<String, Map<String, String>> = emptyMap(),
) : BackendConfigStore {
    private val state = MutableStateFlow(initial)

    override val allConfigs: Flow<Map<String, Map<String, String>>> = state

    override suspend fun read(backendId: BackendId): Map<String, String> =
        state.value[backendId.value].orEmpty()

    override suspend fun write(backendId: BackendId, values: Map<String, String>) {
        state.update { it + (backendId.value to values) }
    }

    override suspend fun clear(backendId: BackendId) {
        state.update { it - backendId.value }
    }
}

internal class FakeDeviceLocationSource(var fix: DeviceFix = DeviceFix.Unavailable) : DeviceLocationSource {
    var reads = 0
        private set

    override suspend fun currentPosition(force: Boolean): DeviceFix {
        reads++
        return fix
    }

    override fun hasPermission(): Boolean = fix != DeviceFix.PermissionMissing
}

internal class FakeForecastBackend : ForecastBackend {
    val forecasts = MutableStateFlow<Map<LocationId, Forecast>>(emptyMap())
    val refreshCalls = mutableListOf<Pair<ForecastQuery, RefreshMode>>()
    var nextRefreshOutcome: RefreshOutcome = RefreshOutcome.Success(emptySet())

    override fun observeForecast(query: ForecastQuery): Flow<Forecast?> =
        forecasts.map { it[query.location.id] }

    override suspend fun refresh(query: ForecastQuery, mode: RefreshMode): RefreshOutcome {
        refreshCalls += query to mode
        return nextRefreshOutcome
    }
}

internal class FakeGeocodingBackend : GeocodingBackend {
    val searchCalls = mutableListOf<Pair<String, String>>()
    val reverseCalls = mutableListOf<Pair<Geocode, String>>()
    var searchResult: SearchOutcome = SearchOutcome.Found(emptyList())
    var reverseResult: ReverseGeocodeOutcome = ReverseGeocodeOutcome.NotFound

    override suspend fun search(query: String, languageTag: String): SearchOutcome {
        searchCalls += query to languageTag
        return searchResult
    }

    override suspend fun reverseGeocode(geocode: Geocode, languageTag: String): ReverseGeocodeOutcome {
        reverseCalls += geocode to languageTag
        return reverseResult
    }
}

internal class FakeRadarBackend(
    override val supportedLayers: List<WeatherMapLayer> = listOf(WeatherMapLayer.PRECIPITATION),
    override val tileHttpRule: TileHttpRule? = null,
    private val legends: Map<WeatherMapLayer, MapLegendSpec> = emptyMap(),
) : RadarMapBackend {
    val calls = mutableListOf<Pair<WeatherMapLayer, Boolean>>()
    var nextOutcome: RadarTimelineOutcome = RadarTimelineOutcome.Unavailable

    override fun legend(layer: WeatherMapLayer): MapLegendSpec? = legends[layer]

    override suspend fun loadTimeline(layer: WeatherMapLayer, forceRefresh: Boolean): RadarTimelineOutcome {
        calls += layer to forceRefresh
        return nextOutcome
    }
}

internal class FakePlugin(
    id: String,
    displayName: String = id,
    capabilities: BackendCapabilities = BackendCapabilities(),
    configSchema: BackendConfigSchema = BackendConfigSchema.Empty,
    homepageUrl: String? = "https://$id.example",
    override val forecast: FakeForecastBackend = FakeForecastBackend(),
    override val geocoding: FakeGeocodingBackend? = FakeGeocodingBackend(),
    override val radar: FakeRadarBackend? = null,
    override val supportsConnectionTest: Boolean = false,
    var validator: (Map<String, String>) -> ConfigValidationResult = { ConfigValidationResult.Valid },
    var connectionTester: suspend (Map<String, String>) -> ConnectionTestResult? = { ConnectionTestResult.Success },
    var urlBuilder: (Location, String) -> String? = { _, _ -> homepageUrl },
) : WeatherBackendPlugin {
    override val descriptor: BackendDescriptor = BackendDescriptor(
        id = BackendId(id),
        displayName = displayName,
        attribution = BackendAttribution(displayName, homepageUrl),
        capabilities = capabilities,
        configSchema = configSchema,
    )

    override fun validateConfig(values: Map<String, String>): ConfigValidationResult = validator(values)

    override suspend fun testConnection(values: Map<String, String>): ConnectionTestResult? = connectionTester(values)

    override fun forecastUrl(location: Location, languageTag: String): String? = urlBuilder(location, languageTag)
}
