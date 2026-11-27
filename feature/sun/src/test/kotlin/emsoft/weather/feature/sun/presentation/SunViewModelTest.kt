package emsoft.weather.feature.sun.presentation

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
import emsoft.weather.feature.sun.SunKey
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** ViewModel na atrapach repozytoriów — bez backendu, bez Androida. */
@OptIn(ExperimentalCoroutinesApi::class)
class SunViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val forecasts = FakeForecastRepository()
    private val settings = FakeSettingsRepository()
    private val locations = FakeLocationRepository(saved = listOf(SampleLocations.augustow))
    private val firstDay = SampleForecasts.DEFAULT_OBSERVED_AT.toLocalDate()

    private fun viewModel(date: String? = null, night: Boolean? = null): SunViewModel {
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
        return SunViewModel(SunKey(SampleLocations.augustow.id.value, date, night), feed, SunUiStateMapper())
    }

    private fun TestScope.observe(viewModel: SunViewModel) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

    private val SunViewModel.content get() = assertIs<SunUiState.Content>(uiState.value)

    @Test
    fun `before the screen observes there is only the hint from navigation`() {
        val viewModel = viewModel(night = true)

        assertEquals(SunUiState.Loading(isNight = true), viewModel.uiState.value)
        assertTrue(forecasts.refreshRequests.isEmpty())
    }

    @Test
    fun `shows the sun of today with its position during the day`() = runTest {
        val viewModel = viewModel()

        observe(viewModel)

        val sun = assertNotNull(viewModel.content.sun)
        assertEquals(listOf("06:26", "06:57", "17:28", "17:59"), listOf(sun.dawn, sun.sunrise, sun.sunset, sun.dusk))
        // przykładowa obserwacja jest z 13:31, między wschodem a zachodem: znacznik nad horyzontem z kątem
        assertNotNull(sun.position)
        assertEquals(false, sun.belowHorizon)
        assertEquals("37°", sun.elevation)
        assertNull(viewModel.content.date)
        assertEquals(listOf(RefreshMode.AUTO), forecasts.refreshRequests.map { it.second })
    }

    @Test
    fun `shows the day from the navigation key`() = runTest {
        val viewModel = viewModel(date = firstDay.plusDays(2).toString())

        observe(viewModel)

        assertEquals("17 września", viewModel.content.date)
        assertNull(assertNotNull(viewModel.content.sun).position)
    }

    @Test
    fun `pull to refresh downloads everything`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        viewModel.onRefresh()

        assertEquals(listOf(RefreshMode.AUTO, RefreshMode.FORCE), forecasts.refreshRequests.map { it.second })
    }
}
