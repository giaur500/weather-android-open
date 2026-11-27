package emsoft.weather.feature.map.presentation

import app.cash.turbine.test
import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.FakeRadarMapRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.usecase.ObserveLocationUseCase
import emsoft.weather.core.testing.MainDispatcherRule
import emsoft.weather.core.testing.MutableClock
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.feature.map.PrecipitationMapKey
import java.time.Instant
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** Testy ViewModelu mapy opadów: formatowanie strefy, animacja Play/Pause, legenda i ponowienie błędu. */
@OptIn(ExperimentalCoroutinesApi::class)
class PrecipitationMapViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    // 13:46 UTC = 14:46 CET w Polsce (Europe/Warsaw) → bieżąca klatka 14:45.
    private val clock = MutableClock(Instant.parse("2026-11-24T13:46:00Z"))
    private val locationRepo = FakeLocationRepository(saved = listOf(SampleLocations.augustow))
    private val currentLocationRepo = FakeCurrentLocationRepository()
    private val settingsRepo = FakeSettingsRepository()
    private val radarRepo = FakeRadarMapRepository(clock = clock)

    private fun createViewModel(locationId: String = SampleLocations.augustow.id.value) =
        PrecipitationMapViewModel(
            key = PrecipitationMapKey(locationId = locationId, night = false),
            observeLocation = ObserveLocationUseCase(locationRepo, currentLocationRepo),
            settingsRepository = settingsRepo,
            deviceFormatProvider = { DeviceFormat(Locale.forLanguageTag("pl-PL"), is24Hour = true) },
            radarMapRepository = radarRepo,
        )

    @Test
    fun `loads timeline formatted in location time zone and toggles legend`() = runTest {
        val vm = createViewModel()

        vm.uiState.test {
            var state = awaitItem()
            while (state !is PrecipitationMapUiState.Content || state.overlay !is RadarOverlayUi.Ready) {
                state = awaitItem()
            }
            val ready = assertIs<RadarOverlayUi.Ready>(state.overlay)
            assertEquals("Augustów", state.locationName)
            assertEquals("14:45", ready.current.timeLabel)
            assertEquals("15", ready.frames[ready.selectedIndex + 1].hourTickLabel)
            assertFalse(state.isLegendExpanded)

            vm.onToggleLegend()
            val expanded = assertIs<PrecipitationMapUiState.Content>(awaitItem())
            assertTrue(expanded.isLegendExpanded)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `playback advances frames and manual frame selection pauses playback`() = runTest {
        val vm = createViewModel()

        vm.uiState.test {
            var state = awaitItem()
            while (state !is PrecipitationMapUiState.Content || state.overlay !is RadarOverlayUi.Ready) {
                state = awaitItem()
            }
            val startIdx = state.overlay.selectedIndex

            vm.onTogglePlayback()
            val playing = assertIs<RadarOverlayUi.Ready>((awaitItem() as PrecipitationMapUiState.Content).overlay)
            assertTrue(playing.isPlaying)

            advanceTimeBy(PrecipitationMapViewModel.PLAYBACK_STEP_MILLIS)
            runCurrent()
            val advanced = assertIs<RadarOverlayUi.Ready>((awaitItem() as PrecipitationMapUiState.Content).overlay)
            assertEquals(startIdx + 1, advanced.selectedIndex)
            assertTrue(advanced.isPlaying)

            // Ręczny wybór klatki zatrzymuje odtwarzanie.
            vm.onSelectFrame(0)
            val paused = assertIs<RadarOverlayUi.Ready>((awaitItem() as PrecipitationMapUiState.Content).overlay)
            assertEquals(0, paused.selectedIndex)
            assertFalse(paused.isPlaying)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `radar failure keeps map visible and retry recovers`() = runTest {
        radarRepo.failure = WeatherError.NoConnection
        val vm = createViewModel()

        vm.uiState.test {
            var state = awaitItem()
            while (state !is PrecipitationMapUiState.Content || state.overlay !is RadarOverlayUi.Error) {
                state = awaitItem()
            }
            val error = assertIs<RadarOverlayUi.Error>(state.overlay)
            assertEquals(ErrorKind.NO_CONNECTION, error.kind)

            radarRepo.failure = null
            vm.onRetryRadar()
            var recovered = awaitItem()
            while (recovered !is PrecipitationMapUiState.Content || recovered.overlay !is RadarOverlayUi.Ready) {
                recovered = awaitItem()
            }
            assertEquals("14:45", recovered.overlay.current.timeLabel)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `defaults to precipitation and preserves selected timestamp when switching layers`() = runTest {
        val vm = createViewModel()

        vm.uiState.test {
            var state = awaitItem()
            while (state !is PrecipitationMapUiState.Content || state.overlay !is RadarOverlayUi.Ready) {
                state = awaitItem()
            }
            assertEquals(WeatherMapLayer.PRECIPITATION, state.selectedLayer)
            val ready = state.overlay as RadarOverlayUi.Ready
            val targetIdx = (ready.selectedIndex + 2).coerceAtMost(ready.frames.lastIndex)
            val expectedTime = ready.frames[targetIdx].timeLabel

            vm.onSelectFrame(targetIdx)
            awaitItem()

            vm.onSelectLayer(WeatherMapLayer.TEMPERATURE)
            var switched = awaitItem()
            while (
                switched !is PrecipitationMapUiState.Content ||
                switched.selectedLayer != WeatherMapLayer.TEMPERATURE ||
                switched.overlay !is RadarOverlayUi.Ready ||
                !switched.overlay.current.frame.tileUrlTemplate.contains("temperature")
            ) {
                switched = awaitItem()
            }
            assertEquals(expectedTime, switched.overlay.current.timeLabel)
            assertEquals(listOf(WeatherMapLayer.PRECIPITATION, WeatherMapLayer.TEMPERATURE), radarRepo.requestedLayers)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `forecast-only snow layer starts at first frame with multi-day labels and cannot scrub backwards`() = runTest {
        val vm = createViewModel()

        vm.uiState.test {
            var state = awaitItem()
            while (state !is PrecipitationMapUiState.Content || state.overlay !is RadarOverlayUi.Ready) {
                state = awaitItem()
            }
            // Wybieramy klatkę wstecz na opadach, po czym przełączamy na prognozę śniegu bez danych wstecz.
            vm.onSelectFrame(0)
            awaitItem()

            vm.onSelectLayer(WeatherMapLayer.SNOW_FORECAST)
            var snow = awaitItem()
            while (
                snow !is PrecipitationMapUiState.Content ||
                snow.selectedLayer != WeatherMapLayer.SNOW_FORECAST ||
                snow.overlay !is RadarOverlayUi.Ready ||
                !snow.overlay.current.frame.tileUrlTemplate.contains("snow_forecast")
            ) {
                snow = awaitItem()
            }
            val ready = snow.overlay as RadarOverlayUi.Ready
            assertEquals(48, ready.frames.size)
            assertEquals(0, ready.selectedIndex)
            assertTrue(ready.frames.all { it.frame.isForecast })
            // Wielodniowa prognoza godzinowa zawiera dzień tygodnia w nagłówku (np. „wt., 15:00”).
            assertTrue(ready.current.timeLabel.contains("15:00"), "etykieta: ${ready.current.timeLabel}")
            assertTrue(ready.current.timeLabel.contains(","), "oczekiwano dnia tygodnia w ${ready.current.timeLabel}")

            // Próba cofnięcia poniżej indeksu 0 zostaje zatrzymana na 0.
            vm.onSelectFrame(-1)
            assertEquals(0, (vm.uiState.value as PrecipitationMapUiState.Content).let { (it.overlay as RadarOverlayUi.Ready).selectedIndex })

            // Warstwa obserwacyjna (bez prognozy) ustawia się na ostatniej klatce obserwacji.
            vm.onSelectLayer(WeatherMapLayer.WIND_GUST)
            var gust = awaitItem()
            while (
                gust !is PrecipitationMapUiState.Content ||
                gust.selectedLayer != WeatherMapLayer.WIND_GUST ||
                gust.overlay !is RadarOverlayUi.Ready ||
                !gust.overlay.current.frame.tileUrlTemplate.contains("wind_gust")
            ) {
                gust = awaitItem()
            }
            val gustReady = gust.overlay as RadarOverlayUi.Ready
            assertEquals(8, gustReady.frames.size)
            assertEquals(7, gustReady.selectedIndex)
            assertTrue(gustReady.frames.all { !it.frame.isForecast })

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `selects first supported layer when backend offers only a subset`() = runTest {
        radarRepo.setSupportedLayers(listOf(WeatherMapLayer.TEMPERATURE))
        val vm = createViewModel()

        vm.uiState.test {
            var state = awaitItem()
            while (state !is PrecipitationMapUiState.Content || state.overlay !is RadarOverlayUi.Ready) {
                state = awaitItem()
            }
            assertEquals(listOf(WeatherMapLayer.TEMPERATURE), state.availableLayers)
            assertEquals(WeatherMapLayer.TEMPERATURE, state.selectedLayer)
            assertEquals(listOf(WeatherMapLayer.TEMPERATURE), radarRepo.requestedLayers)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `empty supported layers reports unsupported overlay without requesting timelines`() = runTest {
        radarRepo.setSupportedLayers(emptyList())
        val vm = createViewModel()

        vm.uiState.test {
            var state = awaitItem()
            while (state !is PrecipitationMapUiState.Content || state.overlay !is RadarOverlayUi.Error) {
                state = awaitItem()
            }
            assertTrue(state.availableLayers.isEmpty())
            assertEquals(null, state.legend)
            assertEquals(ErrorKind.LOCATION_NOT_SUPPORTED, state.overlay.kind)
            assertTrue(radarRepo.requestedLayers.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
