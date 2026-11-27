package emsoft.weather.feature.forecast.presentation

import androidx.lifecycle.SavedStateHandle
import emsoft.weather.core.data.fake.FakeBackendRepository
import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.FakeForecastRepository
import emsoft.weather.core.data.fake.FakeLanguageProvider
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.FakeRadarMapRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.DailyForecast
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Freshness
import emsoft.weather.core.domain.model.Moon
import emsoft.weather.core.domain.model.SunTimes
import emsoft.weather.core.domain.model.WeatherCondition
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.Wind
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
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/**
 * Weryfikacja graceful degradation dla minimalnego backendu: brak obserwacji bieżącej, brak pór
 * `DayPart` (tylko podsumowanie doby), brak godzin, kwadransów, AQI, ostrzeżeń, zmierzchów,
 * warstw mapy i linku źródła — oraz błąd `LocationNotSupported` dla nieobsługiwanej miejscowości.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GracefulDegradationTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val minimalDescriptor = BackendDescriptor(
        id = BackendId("minimal"),
        displayName = "Minimal Provider",
        attribution = BackendAttribution(displayName = "Minimal Provider", homepageUrl = null),
        capabilities = BackendCapabilities(
            supportsCoordinatesForecast = false,
            supportsQuarters = false,
            supportsAirQuality = false,
            supportsAlerts = false,
            supportsTwilight = false,
            supportsLocationSearch = false,
            supportsReverseGeocoding = false,
            mapLayers = emptyList(),
        ),
        configSchema = BackendConfigSchema.Empty,
    )

    private val minimalForecast = Forecast(
        current = null,
        days = listOf(
            DailyForecast(
                date = LocalDate.parse("2026-09-15"),
                tempMax = 21.0,
                tempMin = 11.0,
                calendarDayTempMax = 21.0,
                calendarDayTempMin = 11.0,
                precipChance = null,
                precipAmount = null,
                snowAmount = null,
                wind = Wind(speed = null, gust = null, directionCardinal = null, directionDegrees = null),
                narrative = null,
                sun = SunTimes(sunrise = null, sunset = null),
                moon = Moon(moonrise = null, moonset = null, phase = null, phaseCode = null, phaseDay = null),
                day = null,
                night = null,
                conditionKind = WeatherCondition.CLEAR_DAY,
                conditionText = "Słonecznie",
                uvIndex = 5,
                humidity = 52,
            ),
        ),
        hours = emptyList(),
        quarters = emptyList(),
        freshness = Freshness(Instant.parse("2026-09-15T10:00:00Z"), Instant.parse("2026-09-15T11:00:00Z")),
        airQuality = null,
        twilights = emptyList(),
        alerts = emptyList(),
    )

    private fun createViewModel(
        forecasts: FakeForecastRepository,
        radarMaps: FakeRadarMapRepository = FakeRadarMapRepository(supportedLayers = emptyList()),
    ): ForecastViewModel {
        val settings = FakeSettingsRepository()
        val locations = FakeLocationRepository(saved = listOf(SampleLocations.augustow))
        val currentLocations = FakeCurrentLocationRepository()
        val backends = FakeBackendRepository(descriptors = listOf(minimalDescriptor))
        val language = FakeLanguageProvider()
        val queryFactory = ForecastQueryFactory(language)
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
            key = ForecastKey(SampleLocations.augustow.id.value),
            savedStateHandle = SavedStateHandle(),
            feed = feed,
            mapper = ForecastUiStateMapper(Clock.systemUTC()),
            locationRepository = locations,
            radarMapRepository = radarMaps,
            backendRepository = backends,
            languageProvider = language,
        )
    }

    @Test
    fun `minimal backend renders available fields, hides map preview and omits source link`() = runTest {
        val forecasts = FakeForecastRepository().apply { remoteForecast = { minimalForecast } }
        val radarMaps = FakeRadarMapRepository(supportedLayers = emptyList())
        val viewModel = createViewModel(forecasts, radarMaps)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val content = assertIs<ForecastUiState.Content>(viewModel.uiState.value)
        assertEquals("Augustów", content.locationName)
        assertEquals("Minimal Provider", content.sourceName)
        assertNull(content.sourceUrl)
        assertNull(content.mapPreview)
        assertTrue(radarMaps.requestedLayers.isEmpty(), "nie wolno pytać o radar przy pustych mapLayers")
        assertTrue(content.hours.isEmpty())
        assertTrue(content.alerts.isEmpty())
        assertNull(content.trends)
        assertNull(content.tiles.airQuality)
        assertNull(content.tiles.sun)
        assertEquals(1, content.days.size)
        assertEquals(WeatherGlyph.CLEAR_DAY, content.days.single().glyph)
        assertEquals("21°", content.days.single().high)
        assertEquals("11°", content.days.single().low)
    }

    @Test
    fun `unsupported location error surfaces as LOCATION_NOT_SUPPORTED`() = runTest {
        val forecasts = FakeForecastRepository().apply {
            refreshError = WeatherError.LocationNotSupported
        }
        val viewModel = createViewModel(forecasts)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val error = assertIs<ForecastUiState.Error>(viewModel.uiState.value)
        assertEquals(ErrorKind.LOCATION_NOT_SUPPORTED, error.error)
    }
}
