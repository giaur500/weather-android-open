package emsoft.weather.feature.locations.presentation

import emsoft.weather.core.data.fake.FakeBackendRepository
import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.FakeForecastRepository
import emsoft.weather.core.data.fake.FakeLanguageProvider
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.data.fake.SampleProfile
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.domain.model.CurrentLocationOutcome
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.repository.ForecastScope
import emsoft.weather.core.domain.usecase.ForecastQueryFactory
import emsoft.weather.core.domain.usecase.ObserveLocationOverviewsUseCase
import emsoft.weather.core.domain.usecase.RefreshCurrentLocationUseCase
import emsoft.weather.core.domain.usecase.RefreshOverviewsUseCase
import emsoft.weather.core.testing.MainDispatcherRule
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.WeatherLabels
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.ErrorKind
import java.time.Clock
import java.time.OffsetDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** ViewModel listy na atrapach repozytoriów — bez backendu, bez Androida. */
@OptIn(ExperimentalCoroutinesApi::class)
class LocationsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val evening = OffsetDateTime.parse("2026-11-16T21:20:00+01:00")
    private val forecasts = FakeForecastRepository().apply {
        remoteForecast = { SampleForecasts.forecast(observedAt = evening, profile = SampleProfile.CLOUDY) }
    }
    private val settings = FakeSettingsRepository()
    private val saved = FakeLocationRepository(saved = listOf(SampleLocations.augustow, SampleLocations.zakopane))
    private var currentLocation = FakeCurrentLocationRepository()
    private var backends = FakeBackendRepository()

    private fun viewModel(): LocationsViewModel {
        val queryFactory = ForecastQueryFactory(FakeLanguageProvider())
        return LocationsViewModel(
            observeOverviews = ObserveLocationOverviewsUseCase(saved, currentLocation, settings, forecasts, queryFactory),
            refreshOverviews = RefreshOverviewsUseCase(saved, currentLocation, settings, forecasts, backends, queryFactory),
            refreshCurrentLocation = RefreshCurrentLocationUseCase(currentLocation, queryFactory),
            locationRepository = saved,
            backendRepository = backends,
            settingsRepository = settings,
            mapperFactory = WeatherUiMapperFactory(
                labels = { WeatherLabels() },
                device = { DeviceFormat(Locale.forLanguageTag("pl-PL"), is24Hour = true) },
            ),
            clock = Clock.systemUTC(),
        )
    }

    /** `uiState` działa tylko, gdy ktoś go obserwuje — tak jak ekran. Zwraca zadanie obserwatora. */
    private fun TestScope.observe(viewModel: LocationsViewModel): Job =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

    private val requestedNames get() = forecasts.refreshRequests.map { it.first.location.name }.distinct()

    @Test
    fun `nothing happens until the screen observes the state`() {
        val viewModel = viewModel()

        assertEquals(LocationsUiState(), viewModel.uiState.value)
        assertTrue(viewModel.uiState.value.isLoading)
        assertTrue(forecasts.refreshRequests.isEmpty())
        assertTrue(currentLocation.refreshRequests.isEmpty())
    }

    @Test
    fun `entering the list finds the current location and downloads summaries`() = runTest {
        val viewModel = viewModel()

        observe(viewModel)

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.isRefreshing)
        assertEquals(listOf("pl-PL"), currentLocation.refreshRequests)
        assertEquals(setOf("Białystok", "Augustów", "Zakopane"), requestedNames.toSet())
        assertTrue(forecasts.refreshRequests.all { it.second == RefreshMode.AUTO && it.first.scope == ForecastScope.SUMMARY })
        assertEquals(LocationId.CURRENT.value, assertIs<CurrentLocationUi.Available>(state.current).card.id)
        assertEquals(listOf("Augustów", "Zakopane"), state.saved.map { it.name })
    }

    @Test
    fun `cards carry the weather of the place`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        val card = viewModel.uiState.value.saved.first()

        assertEquals(
            LocationCardUi(
                id = SampleLocations.augustow.id.value,
                name = "Augustów",
                condition = "Pochmurno",
                high = "—",
                low = "3°",
                temperature = "5°",
                glyph = WeatherGlyph.CLOUDY,
                isNight = true,
            ),
            card,
        )
    }

    @Test
    fun `location without a downloaded forecast has an empty card`() = runTest {
        forecasts.refreshError = WeatherError.NoConnection
        val viewModel = viewModel()
        observe(viewModel)

        assertEquals(
            LocationCardUi(id = SampleLocations.augustow.id.value, name = "Augustów"),
            viewModel.uiState.value.saved.first(),
        )
    }

    @Test
    fun `temperatures follow the units from the settings`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        settings.update { it.copy(unitSystem = UnitSystem.IMPERIAL) }

        assertEquals("41°", viewModel.uiState.value.saved.first().temperature)
    }

    @Test
    fun `missing permission asks for it and still shows the saved locations`() = runTest {
        currentLocation = FakeCurrentLocationRepository(nextOutcome = CurrentLocationOutcome.PermissionMissing)
        val viewModel = viewModel()

        observe(viewModel)

        assertEquals(CurrentLocationUi.PermissionNeeded, viewModel.uiState.value.current)
        assertEquals(2, viewModel.uiState.value.saved.size)
        assertNull(viewModel.uiState.value.message)
    }

    @Test
    fun `revoked permission hides the remembered location`() = runTest {
        currentLocation = FakeCurrentLocationRepository(
            initial = SampleLocations.current,
            nextOutcome = CurrentLocationOutcome.PermissionMissing,
        )
        val viewModel = viewModel()

        observe(viewModel)

        assertEquals(CurrentLocationUi.PermissionNeeded, viewModel.uiState.value.current)
    }

    @Test
    fun `granted permission finds the location and its weather`() = runTest {
        currentLocation = FakeCurrentLocationRepository(nextOutcome = CurrentLocationOutcome.PermissionMissing)
        val viewModel = viewModel()
        observe(viewModel)

        currentLocation.nextOutcome = CurrentLocationOutcome.Located(SampleLocations.current)
        viewModel.onPermissionResult(granted = true)

        val card = assertIs<CurrentLocationUi.Available>(viewModel.uiState.value.current).card
        assertEquals("Białystok", card.name)
        assertEquals("5°", card.temperature)
    }

    @Test
    fun `approximate position marks the current card`() = runTest {
        currentLocation = FakeCurrentLocationRepository(
            nextOutcome = CurrentLocationOutcome.Located(SampleLocations.current, approximate = true),
        )
        val viewModel = viewModel()
        observe(viewModel)

        val current = assertIs<CurrentLocationUi.Available>(viewModel.uiState.value.current)
        assertTrue(current.approximate)

        // Użytkownik przyznał dokładną: karta traci oznaczenie.
        currentLocation.nextOutcome = CurrentLocationOutcome.Located(SampleLocations.current)
        viewModel.onPermissionResult(granted = true)
        assertFalse(assertIs<CurrentLocationUi.Available>(viewModel.uiState.value.current).approximate)
    }

    @Test
    fun `denied permission is explained once`() = runTest {
        currentLocation = FakeCurrentLocationRepository(nextOutcome = CurrentLocationOutcome.PermissionMissing)
        val viewModel = viewModel()
        observe(viewModel)

        viewModel.onPermissionResult(granted = false)
        assertEquals(LocationsMessage.PermissionDenied, viewModel.uiState.value.message)

        viewModel.onMessageShown()
        assertNull(viewModel.uiState.value.message)
        assertEquals(CurrentLocationUi.PermissionNeeded, viewModel.uiState.value.current)
    }

    @Test
    fun `position that cannot be found is reported and the last known one stays`() = runTest {
        currentLocation = FakeCurrentLocationRepository(nextOutcome = CurrentLocationOutcome.Unavailable)
        val unknown = viewModel()
        observe(unknown)
        assertEquals(CurrentLocationUi.Unavailable, unknown.uiState.value.current)

        currentLocation = FakeCurrentLocationRepository(
            initial = SampleLocations.current,
            nextOutcome = CurrentLocationOutcome.Failed(WeatherError.NoConnection),
        )
        val remembered = viewModel()
        observe(remembered)
        assertIs<CurrentLocationUi.Available>(remembered.uiState.value.current)
    }

    @Test
    fun `refresh in progress is visible and blocks another one`() = runTest {
        val gate = CompletableDeferred<Unit>()
        forecasts.refreshGate = gate
        val viewModel = viewModel()
        observe(viewModel)
        assertTrue(viewModel.uiState.value.isRefreshing)
        val requests = forecasts.refreshRequests.size

        viewModel.onRefresh()
        assertEquals(requests, forecasts.refreshRequests.size)

        gate.complete(Unit)
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun `pull to refresh downloads everything and finds the position again`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)
        forecasts.refreshRequests.clear()

        viewModel.onRefresh()

        assertEquals(2, currentLocation.refreshRequests.size)
        assertEquals(listOf(RefreshMode.FORCE, RefreshMode.FORCE, RefreshMode.FORCE), forecasts.refreshRequests.map { it.second })
    }

    @Test
    fun `new current location gets its summary in a second saving round`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)
        forecasts.refreshRequests.clear()

        currentLocation.nextOutcome = CurrentLocationOutcome.Located(SampleLocations.warszawa.copy(id = LocationId.CURRENT))
        viewModel.onRefresh()

        assertEquals("Warszawa", assertIs<CurrentLocationUi.Available>(viewModel.uiState.value.current).card.name)
        assertTrue(forecasts.refreshRequests.any { it.first.location.name == "Warszawa" })
        assertEquals(RefreshMode.AUTO, forecasts.refreshRequests.last().second)
    }

    @Test
    fun `failed refresh keeps the cards and reports once`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)
        forecasts.refreshError = WeatherError.Http(503)

        viewModel.onRefresh()

        assertEquals(LocationsMessage.RefreshFailed(ErrorKind.SERVER), viewModel.uiState.value.message)
        assertEquals("5°", viewModel.uiState.value.saved.first().temperature)

        viewModel.onMessageShown()
        assertNull(viewModel.uiState.value.message)
    }

    @Test
    fun `coming back to the list refreshes again in saving mode`() = runTest {
        val viewModel = viewModel()
        observe(viewModel).cancel()
        advanceTimeBy(6_000)
        forecasts.refreshRequests.clear()

        observe(viewModel)

        assertTrue(forecasts.refreshRequests.isNotEmpty())
        assertTrue(forecasts.refreshRequests.all { it.second == RefreshMode.AUTO })
    }

    @Test
    fun `places with the same name are told apart by their region`() = runTest {
        saved.save(SampleLocations.augustowLodzkie)
        val viewModel = viewModel()

        observe(viewModel)

        assertEquals(
            listOf("Augustów, województwo podlaskie", "Zakopane", "Augustów, województwo łódzkie"),
            viewModel.uiState.value.saved.map { it.name },
        )
    }

    @Test
    fun `removed location disappears from the list and the removal can be undone`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        viewModel.onRemove(SampleLocations.augustow.id.value)

        assertEquals(listOf("Zakopane"), viewModel.uiState.value.saved.map { it.name })
        assertEquals(LocationsMessage.Removed("Augustów", token = 1), viewModel.uiState.value.message)

        viewModel.onUndoRemove()

        // wraca na swoje miejsce, nie na koniec listy
        assertEquals(listOf("Augustów", "Zakopane"), viewModel.uiState.value.saved.map { it.name })
        assertEquals("5°", viewModel.uiState.value.saved.first().temperature)
    }

    @Test
    fun `undo brings back only the last removed location`() = runTest {
        saved.save(SampleLocations.warszawa)
        val viewModel = viewModel()
        observe(viewModel)

        viewModel.onRemove(SampleLocations.zakopane.id.value)
        viewModel.onRemove(SampleLocations.augustow.id.value)
        // każde usunięcie to osobny komunikat, także dla miejsc o tej samej nazwie
        assertEquals(LocationsMessage.Removed("Augustów", token = 2), viewModel.uiState.value.message)

        viewModel.onUndoRemove()
        viewModel.onUndoRemove()

        assertEquals(listOf("Augustów", "Warszawa"), viewModel.uiState.value.saved.map { it.name })
    }

    @Test
    fun `new order of the saved locations is kept`() = runTest {
        saved.save(SampleLocations.warszawa)
        val viewModel = viewModel()
        observe(viewModel)

        viewModel.onReorder(
            listOf(SampleLocations.warszawa, SampleLocations.augustow, SampleLocations.zakopane).map { it.id.value },
        )

        assertEquals(listOf("Warszawa", "Augustów", "Zakopane"), viewModel.uiState.value.saved.map { it.name })
        assertEquals(listOf("Warszawa", "Augustów", "Zakopane"), saved.observeSavedLocations().first().map { it.name })
    }

    @Test
    fun `undo puts the location back where it was in the new order`() = runTest {
        saved.save(SampleLocations.warszawa)
        val viewModel = viewModel()
        observe(viewModel)
        viewModel.onReorder(
            listOf(SampleLocations.zakopane, SampleLocations.warszawa, SampleLocations.augustow).map { it.id.value },
        )

        viewModel.onRemove(SampleLocations.warszawa.id.value)
        viewModel.onUndoRemove()

        assertEquals(listOf("Zakopane", "Warszawa", "Augustów"), viewModel.uiState.value.saved.map { it.name })
    }

    @Test
    fun `removing something that is not on the list changes nothing`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        viewModel.onRemove("nieznana")
        viewModel.onUndoRemove()

        assertEquals(listOf("Augustów", "Zakopane"), viewModel.uiState.value.saved.map { it.name })
        assertNull(viewModel.uiState.value.message)
    }

    @Test
    fun `granting permission restarts an in-flight automatic refresh`() = runTest {
        val gate = CompletableDeferred<Unit>()
        forecasts.refreshGate = gate
        currentLocation = FakeCurrentLocationRepository(nextOutcome = CurrentLocationOutcome.PermissionMissing)
        val viewModel = viewModel()
        observe(viewModel)
        assertTrue(viewModel.uiState.value.isRefreshing)

        currentLocation.nextOutcome = CurrentLocationOutcome.Located(SampleLocations.current)
        viewModel.onPermissionResult(granted = true)
        gate.complete(Unit)

        assertFalse(viewModel.uiState.value.isRefreshing)
        assertEquals("Białystok", assertIs<CurrentLocationUi.Available>(viewModel.uiState.value.current).card.name)
    }

    @Test
    fun `changing unit system updates temperatures on location cards`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)
        val metricTemp = viewModel.uiState.value.saved.first().temperature

        settings.update { it.copy(unitSystem = UnitSystem.IMPERIAL) }
        val imperialTemp = viewModel.uiState.value.saved.first().temperature

        assertTrue(metricTemp != imperialTemp, "temperatura powinna przejść na stopnie Fahrenheita")
    }

    @Test
    fun `pull to refresh passes force flag to current location refresh`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        viewModel.onRefresh()

        assertEquals(listOf(false, true), currentLocation.forceRequests)
    }

    @Test
    fun `backend without GPS support hides current location section and skips locating`() = runTest {
        val noGpsDescriptor = FakeBackendRepository.DEFAULT_DESCRIPTOR.copy(
            capabilities = FakeBackendRepository.DEFAULT_DESCRIPTOR.capabilities.copy(
                supportsCoordinatesForecast = false,
            ),
        )
        backends = FakeBackendRepository(descriptors = listOf(noGpsDescriptor))
        val viewModel = viewModel()
        observe(viewModel)

        assertNull(viewModel.uiState.value.current)
        assertTrue(currentLocation.refreshRequests.isEmpty())
        assertEquals(2, viewModel.uiState.value.saved.size)
    }

    @Test
    fun `backend revision change triggers automatic refresh of the list`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)
        val refreshesBefore = forecasts.refreshRequests.size

        backends.bumpRevision()

        assertTrue(forecasts.refreshRequests.size > refreshesBefore)
    }

    @Test
    fun `unsupported locations are marked unavailable without showing a popup`() = runTest {
        forecasts.refreshErrorFor = { query ->
            if (query.location.id == SampleLocations.zakopane.id) WeatherError.LocationNotSupported else null
        }
        val viewModel = viewModel()

        observe(viewModel)

        val state = viewModel.uiState.value
        assertNull(state.message)
        val augustow = state.saved.single { it.id == SampleLocations.augustow.id.value }
        val zakopane = state.saved.single { it.id == SampleLocations.zakopane.id.value }
        assertFalse(augustow.isUnavailable)
        assertEquals("5°", augustow.temperature)
        assertTrue(zakopane.isUnavailable)
        assertNull(zakopane.temperature)
    }

    @Test
    fun `unsupported location error is suppressed while real network errors still surface`() = runTest {
        forecasts.refreshErrorFor = { query ->
            when (query.location.id) {
                SampleLocations.augustow.id -> WeatherError.LocationNotSupported
                SampleLocations.zakopane.id -> WeatherError.NoConnection
                else -> null
            }
        }
        val viewModel = viewModel()

        observe(viewModel)

        val state = viewModel.uiState.value
        assertEquals(LocationsMessage.RefreshFailed(ErrorKind.NO_CONNECTION), state.message)
        assertTrue(state.saved.single { it.id == SampleLocations.augustow.id.value }.isUnavailable)
        assertFalse(state.saved.single { it.id == SampleLocations.zakopane.id.value }.isUnavailable)
    }

    @Test
    fun `switching backend clears unavailable state when the new backend supports the location`() = runTest {
        forecasts.refreshErrorFor = { query ->
            if (query.location.id == SampleLocations.zakopane.id) WeatherError.LocationNotSupported else null
        }
        val viewModel = viewModel()
        observe(viewModel)
        assertTrue(viewModel.uiState.value.saved.single { it.id == SampleLocations.zakopane.id.value }.isUnavailable)

        forecasts.refreshErrorFor = null
        backends.bumpRevision()

        val zakopane = viewModel.uiState.value.saved.single { it.id == SampleLocations.zakopane.id.value }
        assertFalse(zakopane.isUnavailable)
        assertEquals("5°", zakopane.temperature)
        assertNull(viewModel.uiState.value.message)
    }
}
