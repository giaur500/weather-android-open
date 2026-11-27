package emsoft.weather.feature.metric.presentation

import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.FakeForecastRepository
import emsoft.weather.core.data.fake.FakeLanguageProvider
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.usecase.BuildHourlyTimelineUseCase
import emsoft.weather.core.domain.usecase.ForecastQueryFactory
import emsoft.weather.core.domain.usecase.ObserveForecastUseCase
import emsoft.weather.core.domain.usecase.ObserveLocationUseCase
import emsoft.weather.core.domain.usecase.RefreshForecastUseCase
import emsoft.weather.core.testing.MainDispatcherRule
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.WeatherLabels
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.core.ui.presentation.ForecastFeed
import emsoft.weather.feature.metric.MetricKey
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
class MetricViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val forecasts = FakeForecastRepository()
    private val settings = FakeSettingsRepository()
    private val locations = FakeLocationRepository(saved = listOf(SampleLocations.augustow))
    private val firstDay = SampleForecasts.DEFAULT_OBSERVED_AT.toLocalDate()

    private fun viewModel(metric: MetricKind, date: String? = null, night: Boolean? = null): MetricViewModel {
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
        return MetricViewModel(MetricKey(SampleLocations.augustow.id.value, metric, date, night), feed, MetricUiStateMapper())
    }

    private fun TestScope.observe(viewModel: MetricViewModel) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

    private val MetricViewModel.details get() = assertNotNull(assertIs<MetricUiState.Content>(uiState.value).details)

    @Test
    fun `before the screen observes there is the measure and the hint from navigation`() {
        val viewModel = viewModel(MetricKind.UV, night = true)

        assertEquals(MetricUiState.Loading(MetricKind.UV, isNight = true), viewModel.uiState.value)
        assertTrue(forecasts.refreshRequests.isEmpty())
    }

    @Test
    fun `shows the measure and the day from the navigation key`() = runTest {
        val viewModel = viewModel(MetricKind.PRESSURE, date = firstDay.plusDays(2).toString())

        observe(viewModel)

        assertEquals(MetricKind.PRESSURE, viewModel.details.kind)
        assertEquals("00:00", viewModel.details.hours.first().time)
        assertEquals("hPa", viewModel.details.summary?.value?.unit)
        assertEquals(listOf(RefreshMode.AUTO), forecasts.refreshRequests.map { it.second })
    }

    @Test
    fun `units follow the settings`() = runTest {
        val viewModel = viewModel(MetricKind.WIND)
        observe(viewModel)
        assertEquals("km/h", viewModel.details.summary?.value?.unit)

        settings.update { it.copy(unitSystem = UnitSystem.IMPERIAL) }

        assertEquals("mph", viewModel.details.summary?.value?.unit)
    }

    @Test
    fun `pull to refresh downloads everything`() = runTest {
        val viewModel = viewModel(MetricKind.WIND)
        observe(viewModel)

        viewModel.onRefresh()

        assertEquals(listOf(RefreshMode.AUTO, RefreshMode.FORCE), forecasts.refreshRequests.map { it.second })
    }
}
