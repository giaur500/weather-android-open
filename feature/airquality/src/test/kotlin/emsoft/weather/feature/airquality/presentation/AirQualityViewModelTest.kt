package emsoft.weather.feature.airquality.presentation

import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.FakeForecastRepository
import emsoft.weather.core.data.fake.FakeLanguageProvider
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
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
import emsoft.weather.feature.airquality.AirQualityKey
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** ViewModel na atrapach repozytoriów — bez backendu, bez Androida. */
@OptIn(ExperimentalCoroutinesApi::class)
class AirQualityViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val forecasts = FakeForecastRepository()
    private val settings = FakeSettingsRepository()
    private val locations = FakeLocationRepository(saved = listOf(SampleLocations.augustow))

    private fun viewModel(night: Boolean? = null): AirQualityViewModel {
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
        return AirQualityViewModel(AirQualityKey(SampleLocations.augustow.id.value, night), feed, AirQualityUiStateMapper())
    }

    private fun TestScope.observe(viewModel: AirQualityViewModel) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

    @Test
    fun `before the screen observes there is only the hint from navigation`() {
        val viewModel = viewModel(night = true)

        assertEquals(AirQualityUiState.Loading(isNight = true), viewModel.uiState.value)
        assertTrue(forecasts.refreshRequests.isEmpty())
    }

    @Test
    fun `shows the current air quality of the place`() = runTest {
        val viewModel = viewModel()

        observe(viewModel)

        val details = assertNotNull(assertIs<AirQualityUiState.Content>(viewModel.uiState.value).details)
        assertEquals("Dobra air quality", details.headline)
        assertEquals(listOf(RefreshMode.AUTO), forecasts.refreshRequests.map { it.second })
    }

    @Test
    fun `pull to refresh downloads everything`() = runTest {
        val viewModel = viewModel()
        observe(viewModel)

        viewModel.onRefresh()

        assertEquals(listOf(RefreshMode.AUTO, RefreshMode.FORCE), forecasts.refreshRequests.map { it.second })
    }
}
