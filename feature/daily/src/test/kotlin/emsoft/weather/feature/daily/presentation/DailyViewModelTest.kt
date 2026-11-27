package emsoft.weather.feature.daily.presentation

import androidx.lifecycle.SavedStateHandle
import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.FakeForecastRepository
import emsoft.weather.core.data.fake.FakeLanguageProvider
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.usecase.BuildHourlyTimelineUseCase
import emsoft.weather.core.domain.usecase.ForecastQueryFactory
import emsoft.weather.core.domain.usecase.ObserveForecastUseCase
import emsoft.weather.core.domain.usecase.ObserveLocationUseCase
import emsoft.weather.core.domain.usecase.RefreshForecastUseCase
import emsoft.weather.core.testing.MainDispatcherRule
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.WeatherLabels
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.presentation.ForecastFeed
import emsoft.weather.feature.daily.DailyKey
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** ViewModel na atrapach repozytoriów — bez backendu, bez Androida. */
@OptIn(ExperimentalCoroutinesApi::class)
class DailyViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val forecasts = FakeForecastRepository()
    private val settings = FakeSettingsRepository()
    private val locations = FakeLocationRepository(saved = listOf(SampleLocations.augustow))

    /** Dni przykładowej prognozy zaczynają się 15 września 2026. */
    private val firstDay = SampleForecasts.DEFAULT_OBSERVED_AT.toLocalDate()

    private fun viewModel(
        date: String? = null,
        night: Boolean? = null,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ): DailyViewModel {
        val queryFactory = ForecastQueryFactory(FakeLanguageProvider())
        val observeLocation = ObserveLocationUseCase(locations, FakeCurrentLocationRepository())
        val feed = ForecastFeed(
            observeForecast = ObserveForecastUseCase(
                observeLocation, settings, forecasts, queryFactory, BuildHourlyTimelineUseCase(),
            ),
            refreshForecast = RefreshForecastUseCase(observeLocation, settings, forecasts, queryFactory),
            settingsRepository = settings,
            backendRepository = emsoft.weather.core.data.fake.FakeBackendRepository(),
            mapperFactory = WeatherUiMapperFactory(
                labels = { WeatherLabels() },
                device = { DeviceFormat(Locale.forLanguageTag("pl-PL"), is24Hour = true) },
            ),
        )
        return DailyViewModel(
            DailyKey(SampleLocations.augustow.id.value, date, night),
            savedStateHandle,
            feed,
            DailyUiStateMapper(),
        )
    }

    private fun TestScope.observe(viewModel: DailyViewModel) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

    private val DailyViewModel.selected get() = assertIs<DailyUiState.Content>(uiState.value).selected

    @Test
    fun `before the screen observes there is only the hint from navigation`() {
        val viewModel = viewModel(night = true)

        assertEquals(DailyUiState.Loading(isNight = true), viewModel.uiState.value)
        assertTrue(forecasts.refreshRequests.isEmpty())
    }

    @Test
    fun `opens on the day from the navigation key`() = runTest {
        val viewModel = viewModel(date = firstDay.plusDays(4).toString())

        observe(viewModel)

        assertEquals(firstDay.plusDays(4).toString(), viewModel.selected.id)
        assertEquals("19 września", viewModel.selected.date)
        assertEquals(listOf(RefreshMode.AUTO), forecasts.refreshRequests.map { it.second })
    }

    @Test
    fun `without a date opens on today`() = runTest {
        val viewModel = viewModel()

        observe(viewModel)

        assertEquals(firstDay.toString(), viewModel.selected.id)
    }

    @Test
    fun `choosing a pill changes the day without touching the network`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        viewModel.onDaySelected(firstDay.plusDays(2).toString())

        assertEquals("17 września", viewModel.selected.date)
        assertEquals("00:00", viewModel.selected.hours.first().time)
        assertEquals(1, forecasts.refreshRequests.size)
    }

    @Test
    fun `pull to refresh downloads everything and keeps the chosen day`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)
        viewModel.onDaySelected(firstDay.plusDays(3).toString())

        viewModel.onRefresh()

        assertEquals(listOf(RefreshMode.AUTO, RefreshMode.FORCE), forecasts.refreshRequests.map { it.second })
        assertEquals(firstDay.plusDays(3).toString(), viewModel.selected.id)
    }

    @Test
    fun `selected day survives process death via SavedStateHandle`() = runTest {
        val handle = SavedStateHandle()
        val original = viewModel(savedStateHandle = handle)
        observe(original)
        val chosen = firstDay.plusDays(5).toString()
        original.onDaySelected(chosen)

        val restored = viewModel(savedStateHandle = handle)
        observe(restored)

        assertEquals(chosen, restored.selected.id)
    }
}
