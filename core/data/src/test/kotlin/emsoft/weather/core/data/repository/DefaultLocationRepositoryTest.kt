package emsoft.weather.core.data.repository

import emsoft.weather.core.backend.ReverseGeocodeOutcome
import emsoft.weather.core.data.FakeDeviceLocationSource
import emsoft.weather.core.data.FakeGeocodingBackend
import emsoft.weather.core.data.FakePlugin
import emsoft.weather.core.data.InMemoryBackendConfigStore
import emsoft.weather.core.data.InMemorySavedLocationsStore
import emsoft.weather.core.data.InMemorySettingsRepository
import emsoft.weather.core.data.backend.WeatherBackendRegistry
import emsoft.weather.core.data.device.DeviceFix
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.CurrentLocationOutcome
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.model.WeatherError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** Testy repozytoriów lokalizacji i GPS z wieloma wtyczkami (w tym brak geocodera i brak GPS). */
class DefaultLocationRepositoryTest {
    private val store = InMemorySavedLocationsStore()
    private val settings = InMemorySettingsRepository()
    private val configStore = InMemoryBackendConfigStore()
    private val device = FakeDeviceLocationSource()
    private val geocoding = FakeGeocodingBackend().apply {
        reverseResult = ReverseGeocodeOutcome.Found(
            Location(
                id = LocationId.CURRENT,
                name = "Białystok",
                geocode = Geocode(53.13, 23.17),
                timeZone = "Europe/Warsaw",
            ),
        )
    }

    private val fullPlugin = FakePlugin(
        id = "full",
        capabilities = BackendCapabilities(
            supportsCoordinatesForecast = true,
            supportsLocationSearch = true,
            supportsReverseGeocoding = true,
        ),
        geocoding = geocoding,
    )

    private val noGeocodingPlugin = FakePlugin(
        id = "coords-only",
        capabilities = BackendCapabilities(
            supportsCoordinatesForecast = true,
            supportsLocationSearch = false,
            supportsReverseGeocoding = false,
        ),
        geocoding = null,
    )

    private val catalogOnlyPlugin = FakePlugin(
        id = "catalog-only",
        capabilities = BackendCapabilities(
            supportsCoordinatesForecast = false,
            supportsLocationSearch = true,
            supportsReverseGeocoding = false,
        ),
        geocoding = FakeGeocodingBackend(),
    )

    private val unconfiguredPlugin = FakePlugin(
        id = "needs-key",
        capabilities = BackendCapabilities(supportsCoordinatesForecast = true, supportsLocationSearch = true),
        configSchema = BackendConfigSchema(
            fields = listOf(ConfigField.Text("key", LocalizedText("Key"), required = true)),
        ),
        geocoding = FakeGeocodingBackend(),
        validator = { ConfigValidationResult.Invalid(mapOf("key" to LocalizedText("Required"))) },
    )

    private val registry = WeatherBackendRegistry(
        plugins = listOf(fullPlugin, noGeocodingPlugin, catalogOnlyPlugin, unconfiguredPlugin),
        settings = settings,
        configStore = configStore,
    )

    private val augustow = Location(LocationId("a"), "Augustów", Geocode(53.843, 22.982), timeZone = "Europe/Warsaw")
    private val warszawa = Location(LocationId("w"), "Warszawa", Geocode(52.23, 21.01), timeZone = "Europe/Warsaw")

    private fun TestScope.repository() = DefaultLocationRepository(
        registry = registry,
        store = store,
        defaultDispatcher = StandardTestDispatcher(testScheduler),
    )

    private fun TestScope.currentRepository() = DefaultCurrentLocationRepository(
        device = device,
        registry = registry,
        store = store,
        defaultDispatcher = StandardTestDispatcher(testScheduler),
    )

    @Test
    fun `search delegates to active plugin geocoding`() = runTest {
        geocoding.searchResult = SearchOutcome.Found(listOf(augustow, warszawa))

        val outcome = assertIs<SearchOutcome.Found>(repository().search("Augustow", "pl-PL"))

        assertEquals(listOf(augustow, warszawa), outcome.locations)
        assertEquals(listOf("Augustow" to "pl-PL"), geocoding.searchCalls)
    }

    @Test
    fun `search returns Unsupported when active plugin has no geocoding`() = runTest {
        settings.update { it.copy(activeBackendId = "coords-only") }

        assertEquals(SearchOutcome.Unsupported, repository().search("Augustow", "pl-PL"))
    }

    @Test
    fun `search returns ConfigurationRequired when active plugin needs configuration`() = runTest {
        settings.update { it.copy(activeBackendId = "needs-key") }

        assertEquals(
            SearchOutcome.Failed(WeatherError.ConfigurationRequired),
            repository().search("Augustow", "pl-PL"),
        )
    }

    @Test
    fun `saved locations keep order, deduplicate by id and merge provider keys across backends`() = runTest {
        val repository = repository()
        val fromFirstBackend = augustow.copy(providerKeys = mapOf("openmeteo" to "place-123"))
        repository.save(fromFirstBackend)
        repository.save(warszawa)

        // Ta sama miejscowość z innego backendu (inne ID, odległość < 1 km, ta sama nazwa):
        // nie tworzy duplikatu, zachowuje stare ID i scala providerKeys.
        val fromOtherBackend = Location(
            id = LocationId("custom:demo@1.0.0:12345"),
            name = "Augustów",
            geocode = Geocode(53.844, 22.983),
            country = "Polska",
            providerKeys = mapOf("custom:demo@1.0.0" to "station-42"),
        )
        repository.save(fromOtherBackend)

        val saved = repository.observeSavedLocations().first()
        assertEquals(2, saved.size)
        assertEquals(LocationId("a"), saved.first().id)
        assertEquals(mapOf("openmeteo" to "place-123", "custom:demo@1.0.0" to "station-42"), saved.first().providerKeys)
        assertEquals("Polska", saved.first().country)
    }

    @Test
    fun `same name far away is saved as a separate location`() = runTest {
        val repository = repository()
        val augustowLodzkie = Location(LocationId("b"), "Augustów", Geocode(51.9, 19.5))

        repository.save(augustow)
        repository.save(augustowLodzkie)

        assertEquals(2, repository.observeSavedLocations().first().size)
    }

    @Test
    fun `remove, reorder, position restore and viewed location work independently of active backend`() = runTest {
        val repository = repository()
        repository.save(augustow)
        repository.save(warszawa)
        repository.reorder(listOf(warszawa.id, augustow.id))
        assertEquals(listOf(warszawa, augustow), repository.observeSavedLocations().first())

        repository.remove(warszawa.id)
        repository.save(warszawa, position = 0)
        assertEquals(listOf(warszawa, augustow), repository.observeSavedLocations().first())

        repository.view(warszawa)
        assertEquals(warszawa, repository.observeViewedLocation().first())
    }

    @Test
    fun `missing permission and unavailable position are reported without asking the plugin`() = runTest {
        val repository = currentRepository()

        device.fix = DeviceFix.PermissionMissing
        assertEquals(CurrentLocationOutcome.PermissionMissing, repository.refresh("pl-PL"))

        device.fix = DeviceFix.Unavailable
        assertEquals(CurrentLocationOutcome.Unavailable, repository.refresh("pl-PL"))

        assertTrue(geocoding.reverseCalls.isEmpty())
        assertNull(repository.observeCurrentLocation().first())
    }

    @Test
    fun `backend without coordinates forecast returns Unavailable without reading GPS`() = runTest {
        settings.update { it.copy(activeBackendId = "catalog-only") }
        device.fix = DeviceFix.Position(53.13, 23.17)

        assertEquals(CurrentLocationOutcome.Unavailable, currentRepository().refresh("pl-PL"))
        assertEquals(0, device.reads)
    }

    @Test
    fun `position is rounded, reverse-geocoded and cached in grid with approximate hysteresis`() = runTest {
        device.fix = DeviceFix.Position(53.13249, 23.16883, precise = false)
        val repository = currentRepository()

        val first = assertIs<CurrentLocationOutcome.Located>(repository.refresh("pl-PL"))
        assertEquals("Białystok", first.location.name)
        assertEquals(Geocode(53.13, 23.17), first.location.geocode)
        assertTrue(first.approximate)

        // Dryf ok. 1,5 km przy pozycji przybliżonej — zostajemy w znanym miejscu bez ponownego wywołania.
        device.fix = DeviceFix.Position(53.14, 23.18, precise = false)
        val jittered = assertIs<CurrentLocationOutcome.Located>(repository.refresh("pl-PL"))
        assertEquals(first.location, jittered.location)
        assertEquals(1, geocoding.reverseCalls.size)

        // Zmiana języka pyta od nowa.
        repository.refresh("en-US")
        assertEquals(2, geocoding.reverseCalls.size)
    }

    @Test
    fun `backend without geocoder or NotFound falls back to coordinates as name`() = runTest {
        settings.update { it.copy(activeBackendId = "coords-only") }
        device.fix = DeviceFix.Position(53.132, 23.169)

        val outcome = assertIs<CurrentLocationOutcome.Located>(currentRepository().refresh("pl-PL"))
        assertEquals("53.13,23.17", outcome.location.name)
        assertEquals(LocationId.CURRENT, outcome.location.id)

        // Z geocoderem zwracającym NotFound — ten sam bezpieczny fallback.
        settings.update { it.copy(activeBackendId = "full") }
        geocoding.reverseResult = ReverseGeocodeOutcome.NotFound
        device.fix = DeviceFix.Position(0.004, -30.0)
        val ocean = assertIs<CurrentLocationOutcome.Located>(currentRepository().refresh("pl-PL"))
        assertEquals("0.0,-30.0", ocean.location.name)
    }

    @Test
    fun `reverse geocode failure keeps previously known current location`() = runTest {
        device.fix = DeviceFix.Position(53.13, 23.17)
        val repository = currentRepository()
        val known = assertIs<CurrentLocationOutcome.Located>(repository.refresh("pl-PL")).location

        device.fix = DeviceFix.Position(50.0, 20.0)
        geocoding.reverseResult = ReverseGeocodeOutcome.Failed(WeatherError.NoConnection)
        assertEquals(CurrentLocationOutcome.Failed(WeatherError.NoConnection), repository.refresh("pl-PL"))
        assertEquals(known, repository.observeCurrentLocation().first())
    }

    @Test
    fun `permission check delegates to device source without waking GPS`() {
        val repository = DefaultCurrentLocationRepository(device, registry, store, StandardTestDispatcher())
        device.fix = DeviceFix.Position(53.13, 23.17)
        assertTrue(repository.hasPermission())
        device.fix = DeviceFix.PermissionMissing
        assertFalse(repository.hasPermission())
        assertEquals(0, device.reads)
    }
}
