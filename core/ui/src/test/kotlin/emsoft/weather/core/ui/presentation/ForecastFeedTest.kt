package emsoft.weather.core.ui.presentation

import emsoft.weather.core.data.fake.FakeBackendRepository
import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.FakeForecastRepository
import emsoft.weather.core.data.fake.FakeLanguageProvider
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.domain.model.CurrentLocationOutcome
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.ThemeMode
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.usecase.BuildHourlyTimelineUseCase
import emsoft.weather.core.domain.usecase.ForecastQueryFactory
import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.domain.usecase.ObserveForecastUseCase
import emsoft.weather.core.domain.usecase.ObserveLocationUseCase
import emsoft.weather.core.domain.usecase.RefreshForecastUseCase
import emsoft.weather.core.ui.TestFormat
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.ErrorKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** Źródło stanu ekranów lokalizacji na atrapach repozytoriów — bez backendu i bez Androida. */
@OptIn(ExperimentalCoroutinesApi::class)
class ForecastFeedTest {
    private val forecasts = FakeForecastRepository()
    private val settings = FakeSettingsRepository()
    private val locations = FakeLocationRepository(saved = listOf(SampleLocations.augustow))
    private val currentLocation = FakeCurrentLocationRepository()
    private val backends = FakeBackendRepository()
    private val augustow = SampleLocations.augustow.id

    private val feed: ForecastFeed
        get() {
            val queryFactory = ForecastQueryFactory(FakeLanguageProvider())
            val observeLocation = ObserveLocationUseCase(locations, currentLocation)
            return ForecastFeed(
                observeForecast = ObserveForecastUseCase(
                    observeLocation, settings, forecasts, queryFactory, BuildHourlyTimelineUseCase(),
                ),
                refreshForecast = RefreshForecastUseCase(observeLocation, settings, forecasts, queryFactory),
                settingsRepository = settings,
                backendRepository = backends,
                mapperFactory = WeatherUiMapperFactory(
                    labels = { TestFormat.polishLabels },
                    device = { DeviceFormat(TestFormat.polish, is24Hour = true) },
                ),
            )
        }

    private val modes get() = forecasts.refreshRequests.map { it.second }

    /** Obserwator zbierający kolejne stany, tak jak robi to ekran. */
    private class Observer(val job: Job, val snapshots: MutableList<ForecastSnapshot>) {
        val last get() = snapshots.last()
    }

    private fun TestScope.observe(session: ForecastFeed.Session): Observer {
        val seen = mutableListOf<ForecastSnapshot>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { session.snapshots.collect { seen += it } }
        return Observer(job, seen)
    }

    @Test
    fun `nothing happens until somebody observes`() = runTest {
        feed.open(augustow, backgroundScope)

        assertTrue(forecasts.refreshRequests.isEmpty())
    }

    @Test
    fun `observing refreshes in saving mode and delivers the forecast`() = runTest(UnconfinedTestDispatcher()) {
        val observer = observe(feed.open(augustow, backgroundScope))

        assertEquals(listOf(RefreshMode.AUTO), modes)
        val state = assertIs<ForecastState.Available>(observer.last.state)
        assertEquals("Augustów", state.location.name)
        assertNotNull(state.forecast)
        assertEquals(RefreshUi(), observer.last.refresh)
    }

    @Test
    fun `every return to the screen refreshes again`() = runTest(UnconfinedTestDispatcher()) {
        val session = feed.open(augustow, backgroundScope)
        observe(session).job.cancel()

        observe(session)

        assertEquals(listOf(RefreshMode.AUTO, RefreshMode.AUTO), modes)
    }

    @Test
    fun `refresh on demand fetches everything`() = runTest(UnconfinedTestDispatcher()) {
        val session = feed.open(augustow, backgroundScope)
        observe(session)

        session.refresh()

        assertEquals(listOf(RefreshMode.AUTO, RefreshMode.FORCE), modes)
    }

    @Test
    fun `refresh in progress is visible and blocks another one`() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<Unit>()
        forecasts.refreshGate = gate
        val session = feed.open(augustow, backgroundScope)
        val observer = observe(session)

        assertTrue(observer.last.refresh.isRefreshing)
        session.refresh()
        assertEquals(1, forecasts.refreshRequests.size)

        gate.complete(Unit)
        assertFalse(observer.last.refresh.isRefreshing)
    }

    @Test
    fun `failure without data is reported as the state of the screen`() = runTest(UnconfinedTestDispatcher()) {
        forecasts.refreshError = WeatherError.NoConnection

        val observer = observe(feed.open(augustow, backgroundScope))

        val state = assertIs<ForecastState.Available>(observer.last.state)
        assertNull(state.forecast)
        assertEquals(RefreshUi(failure = ErrorKind.NO_CONNECTION), observer.last.refresh)
    }

    @Test
    fun `failure with cached data asks for a one-time message`() = runTest(UnconfinedTestDispatcher()) {
        forecasts.setForecast(augustow, SampleForecasts.forecast())
        forecasts.refreshError = WeatherError.Http(503)
        val session = feed.open(augustow, backgroundScope)
        val observer = observe(session)

        assertEquals(RefreshUi(failure = ErrorKind.SERVER, pendingMessage = ErrorKind.SERVER), observer.last.refresh)

        session.messageShown()

        assertEquals(RefreshUi(failure = ErrorKind.SERVER), observer.last.refresh)
        assertNotNull(assertIs<ForecastState.Available>(observer.last.state).forecast)
    }

    @Test
    fun `successful refresh clears the failure`() = runTest(UnconfinedTestDispatcher()) {
        forecasts.refreshError = WeatherError.NoConnection
        val session = feed.open(augustow, backgroundScope)
        val observer = observe(session)

        forecasts.refreshError = null
        session.refresh()

        assertEquals(RefreshUi(), observer.last.refresh)
    }

    @Test
    fun `unknown location has no forecast and is not refreshed`() = runTest(UnconfinedTestDispatcher()) {
        val observer = observe(feed.open(LocationId("nieznana"), backgroundScope))

        assertEquals(ForecastState.NoLocation, observer.last.state)
        assertTrue(forecasts.refreshRequests.isEmpty())
    }

    @Test
    fun `current location is refreshed once it is known and again when it moves`() = runTest(UnconfinedTestDispatcher()) {
        val observer = observe(feed.open(LocationId.CURRENT, backgroundScope))
        assertEquals(ForecastState.NoLocation, observer.last.state)

        currentLocation.refresh("pl-PL")
        assertEquals(listOf(SampleLocations.current), forecasts.refreshRequests.map { it.first.location })

        val moved = SampleLocations.warszawa.copy(id = LocationId.CURRENT)
        currentLocation.nextOutcome = CurrentLocationOutcome.Located(moved)
        currentLocation.refresh("pl-PL")

        assertEquals(listOf(SampleLocations.current, moved), forecasts.refreshRequests.map { it.first.location })
        assertEquals("Warszawa", assertIs<ForecastState.Available>(observer.last.state).location.name)
    }

    @Test
    fun `mapping follows the units from the settings`() = runTest(UnconfinedTestDispatcher()) {
        val observer = observe(feed.open(augustow, backgroundScope))
        assertEquals("0°", observer.last.mapper.format.temperature(0.0))

        settings.update { it.copy(unitSystem = UnitSystem.IMPERIAL) }

        assertEquals("32°", observer.last.mapper.format.temperature(0.0))
    }

    @Test
    fun `changing theme or scale does not emit a new snapshot`() = runTest(UnconfinedTestDispatcher()) {
        val observer = observe(feed.open(augustow, backgroundScope))
        val countBefore = observer.snapshots.size

        settings.update { it.copy(themeMode = ThemeMode.DARK, uiScale = 1.25f) }

        assertEquals(countBefore, observer.snapshots.size)
    }

    @Test
    fun `switching backend or saving active backend config triggers an automatic refresh`() =
        runTest(UnconfinedTestDispatcher()) {
            observe(feed.open(augustow, backgroundScope))
            assertEquals(listOf(RefreshMode.AUTO), modes)

            backends.bumpRevision()

            assertEquals(listOf(RefreshMode.AUTO, RefreshMode.AUTO), modes)
        }
}
