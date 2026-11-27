package emsoft.weather.feature.forecast.presentation

import androidx.lifecycle.SavedStateHandle
import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.FakeForecastRepository
import emsoft.weather.core.data.fake.FakeLanguageProvider
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.FakeRadarMapRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.usecase.BuildHourlyTimelineUseCase
import emsoft.weather.core.domain.usecase.ForecastQueryFactory
import emsoft.weather.core.domain.usecase.ObserveForecastUseCase
import emsoft.weather.core.domain.usecase.ObserveLocationUseCase
import emsoft.weather.core.domain.usecase.RefreshForecastUseCase
import emsoft.weather.core.testing.MainDispatcherRule
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.WeatherLabels
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.presentation.ForecastFeed
import emsoft.weather.feature.forecast.ForecastKey
import java.time.Clock
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** ViewModel na atrapach repozytoriów — bez backendu, bez Androida. */
@OptIn(ExperimentalCoroutinesApi::class)
class ForecastViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val forecasts = FakeForecastRepository()
    private val settings = FakeSettingsRepository()
    private val locations = FakeLocationRepository(saved = listOf(SampleLocations.augustow))
    private val currentLocations = FakeCurrentLocationRepository(initial = SampleLocations.current)
    private val radarMaps = FakeRadarMapRepository()
    private var backends = emsoft.weather.core.data.fake.FakeBackendRepository()
    private val languageProvider = FakeLanguageProvider()

    private fun viewModel(
        key: ForecastKey = ForecastKey(SampleLocations.augustow.id.value),
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ): ForecastViewModel {
        val queryFactory = ForecastQueryFactory(languageProvider)
        val observeLocation = ObserveLocationUseCase(locations, currentLocations)
        val feed = ForecastFeed(
            observeForecast = ObserveForecastUseCase(
                observeLocation, settings, forecasts, queryFactory, BuildHourlyTimelineUseCase(),
            ),
            refreshForecast = RefreshForecastUseCase(observeLocation, settings, forecasts, queryFactory),
            settingsRepository = settings,
            backendRepository = backends,
            mapperFactory = WeatherUiMapperFactory(
                labels = { WeatherLabels() },
                device = { DeviceFormat(Locale.forLanguageTag("pl-PL"), is24Hour = true) },
            ),
        )
        return ForecastViewModel(
            key = key,
            savedStateHandle = savedStateHandle,
            feed = feed,
            mapper = ForecastUiStateMapper(Clock.systemUTC()),
            locationRepository = locations,
            radarMapRepository = radarMaps,
            backendRepository = backends,
            languageProvider = languageProvider,
        )
    }

    /** `uiState` działa tylko, gdy ktoś go obserwuje — tak jak ekran. Zwraca zadanie obserwatora. */
    private fun TestScope.observe(viewModel: ForecastViewModel): Job =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

    @Test
    fun `before the screen observes there is only the hint from navigation`() {
        val viewModel = viewModel(ForecastKey(SampleLocations.augustow.id.value, night = true))

        assertEquals(ForecastUiState.Loading(isNight = true), viewModel.uiState.value)
        assertTrue(forecasts.refreshRequests.isEmpty())
    }

    @Test
    fun `entering the screen downloads and shows the forecast`() = runTest {
        val viewModel = viewModel()

        observe(viewModel)

        val state = assertIs<ForecastUiState.Content>(viewModel.uiState.value)
        assertEquals("Augustów", state.locationName)
        assertEquals(listOf(RefreshMode.AUTO), forecasts.refreshRequests.map { it.second })
    }

    @Test
    fun `coming back after a pause refreshes again but a brief interruption does not`() = runTest {
        val viewModel = viewModel()
        observe(viewModel).cancel()
        advanceTimeBy(1_000)
        observe(viewModel).cancel()
        assertEquals(1, forecasts.refreshRequests.size)

        advanceTimeBy(6_000)
        observe(viewModel)

        assertEquals(listOf(RefreshMode.AUTO, RefreshMode.AUTO), forecasts.refreshRequests.map { it.second })
    }

    @Test
    fun `pull to refresh downloads everything`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        viewModel.onRefresh()

        assertEquals(listOf(RefreshMode.AUTO, RefreshMode.FORCE), forecasts.refreshRequests.map { it.second })
    }

    @Test
    fun `no data and no network is an error that can be retried`() = runTest {
        forecasts.refreshError = WeatherError.NoConnection
        val viewModel = viewModel()
        observe(viewModel)
        assertEquals(
            ForecastUiState.Error("Augustów", ErrorKind.NO_CONNECTION, isRefreshing = false),
            viewModel.uiState.value,
        )

        forecasts.refreshError = null
        viewModel.onRefresh()

        assertIs<ForecastUiState.Content>(viewModel.uiState.value)
    }

    @Test
    fun `failed refresh keeps the data and reports once`() = runTest {
        forecasts.setForecast(SampleLocations.augustow.id, SampleForecasts.forecast())
        forecasts.refreshError = WeatherError.Http(500)
        val viewModel = viewModel()
        observe(viewModel)
        assertEquals(ErrorKind.SERVER, assertIs<ForecastUiState.Content>(viewModel.uiState.value).refreshError)

        viewModel.onMessageShown()

        assertNull(assertIs<ForecastUiState.Content>(viewModel.uiState.value).refreshError)
    }

    @Test
    fun `location removed from the list`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        locations.remove(SampleLocations.augustow.id)

        assertEquals(ForecastUiState.Missing(), viewModel.uiState.value)
    }

    @Test
    fun `search result opened without saving offers to save it`() = runTest {
        locations.view(SampleLocations.zakopane)
        val viewModel = viewModel(ForecastKey(SampleLocations.zakopane.id.value))
        observe(viewModel)

        assertEquals(SaveUi.OFFERED, assertIs<ForecastUiState.Content>(viewModel.uiState.value).save)
    }

    @Test
    fun `save puts the viewed location at the end of the list and shows it as saved`() = runTest {
        locations.view(SampleLocations.zakopane)
        val viewModel = viewModel(ForecastKey(SampleLocations.zakopane.id.value))
        observe(viewModel)

        viewModel.onSaveClick()

        assertEquals(
            listOf(SampleLocations.augustow, SampleLocations.zakopane),
            locations.observeSavedLocations().first(),
        )
        val state = assertIs<ForecastUiState.Content>(viewModel.uiState.value)
        assertEquals("Zakopane", state.locationName)
        assertEquals(SaveUi.SAVED, state.save)
        // to samo miejsce — bez drugiego pobrania prognozy
        assertEquals(1, forecasts.refreshRequests.size)
    }

    @Test
    fun `saved badge stays after returning to the screen`() = runTest {
        locations.view(SampleLocations.zakopane)
        val viewModel = viewModel(ForecastKey(SampleLocations.zakopane.id.value))
        observe(viewModel)
        viewModel.onSaveClick()
        observe(viewModel).cancel()

        advanceTimeBy(6_000)
        observe(viewModel)

        assertEquals(SaveUi.SAVED, assertIs<ForecastUiState.Content>(viewModel.uiState.value).save)
    }

    @Test
    fun `location from the list has nothing to save`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        assertEquals(SaveUi.NONE, assertIs<ForecastUiState.Content>(viewModel.uiState.value).save)
    }

    @Test
    fun `current location has nothing to save`() = runTest {
        val viewModel = viewModel(ForecastKey(LocationId.CURRENT.value))
        observe(viewModel)

        assertEquals(SaveUi.NONE, assertIs<ForecastUiState.Content>(viewModel.uiState.value).save)
        viewModel.onSaveClick()
        assertEquals(listOf(SampleLocations.augustow), locations.observeSavedLocations().first())
    }

    @Test
    fun `removing a different location does not disturb the shown forecast`() = runTest {
        locations.save(SampleLocations.zakopane)
        val viewModel = viewModel()
        observe(viewModel)
        val before = assertIs<ForecastUiState.Content>(viewModel.uiState.value)

        locations.remove(SampleLocations.zakopane.id)

        assertEquals(before, viewModel.uiState.value)
    }

    @Test
    fun `saved badge survives process death via SavedStateHandle`() = runTest {
        locations.view(SampleLocations.zakopane)
        val handle = SavedStateHandle()
        val original = viewModel(ForecastKey(SampleLocations.zakopane.id.value), savedStateHandle = handle)
        observe(original)
        original.onSaveClick()
        assertEquals(SaveUi.SAVED, assertIs<ForecastUiState.Content>(original.uiState.value).save)

        val restored = viewModel(ForecastKey(SampleLocations.zakopane.id.value), savedStateHandle = handle)
        observe(restored)

        assertEquals(SaveUi.SAVED, assertIs<ForecastUiState.Content>(restored.uiState.value).save)
    }
}
