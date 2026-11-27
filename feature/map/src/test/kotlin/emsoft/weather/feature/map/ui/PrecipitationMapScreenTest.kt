package emsoft.weather.feature.map.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.LegendMiniStripSpec
import emsoft.weather.core.domain.model.LegendRowSpec
import emsoft.weather.core.domain.model.LegendSectionSpec
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.MapLegendSpec
import emsoft.weather.core.domain.model.RadarFrame
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.map.RadarMapController
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.feature.map.presentation.PrecipitationMapUiState
import emsoft.weather.feature.map.presentation.RadarFrameUi
import emsoft.weather.feature.map.presentation.RadarOverlayUi
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Testy UI ekranu mapy pogody: oś czasu, generyczna legenda [MapLegendSpec], przełącznik warstw i błędy. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w412dp-h915dp")
class PrecipitationMapScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val precipLegend = MapLegendSpec(
        collapsedLeftMetric = LocalizedText.of("Light", "Lekkie"),
        collapsedRightMetric = LocalizedText.of("Heavy", "Obfite"),
        miniStrips = listOf(LegendMiniStripSpec(listOf(0xFF6AD44E, 0xFFE89238), segmentWidthDp = 14)),
        sections = listOf(
            LegendSectionSpec(
                metricTitle = LocalizedText.of("Rain (mm/hr)", "Deszcz (mm/godz.)"),
                imperialTitle = LocalizedText.of("Rain (in/hr)", "Deszcz (cal/godz.)"),
                rows = listOf(
                    LegendRowSpec(0xFFE89238, LocalizedText.of("Heavy (>15)", "Obfite (>15)")),
                    LegendRowSpec(0xFF6AD44E, LocalizedText.of("Light (0,2–1)", "Lekkie (0,2–1)")),
                ),
            ),
            LegendSectionSpec(
                metricTitle = LocalizedText.of("Snow (cm/hr)", "Śnieg (cm/godz.)"),
                imperialTitle = LocalizedText.of("Snow (in/hr)", "Śnieg (cal/godz.)"),
                rows = listOf(LegendRowSpec(0xFF4A7CEB, LocalizedText.of("Heavy", "Obfite"))),
            ),
        ),
    )

    private val tempLegend = MapLegendSpec(
        collapsedLeftMetric = LocalizedText("−25°"),
        collapsedLeftImperial = LocalizedText("−13°"),
        collapsedRightMetric = LocalizedText("+30°"),
        collapsedRightImperial = LocalizedText("+86°"),
        miniStrips = listOf(LegendMiniStripSpec(listOf(0xFF24299E, 0xFFB3263C), segmentWidthDp = 18)),
        sections = listOf(
            LegendSectionSpec(
                metricTitle = LocalizedText.of("Temperature (°C)", "Temperatura (°C)"),
                imperialTitle = LocalizedText.of("Temperature (°F)", "Temperatura (°F)"),
                rows = listOf(LegendRowSpec(0xFFB3263C, LocalizedText(">30°"), LocalizedText(">86°"))),
            ),
        ),
    )

    private fun legendFor(layer: WeatherMapLayer): MapLegendSpec = when (layer) {
        WeatherMapLayer.TEMPERATURE -> tempLegend
        else -> precipLegend
    }

    private fun sampleFrames(): List<RadarFrameUi> {
        val base = Instant.parse("2026-11-24T13:45:00Z")
        return listOf(
            RadarFrameUi(RadarFrame(base, "https://tiles.example/0", isForecast = false, maxZoom = 13), "14:45", null),
            RadarFrameUi(RadarFrame(base.plusSeconds(900), "https://tiles.example/1", isForecast = true, maxZoom = 15), "15:00", "15"),
            RadarFrameUi(RadarFrame(base.plusSeconds(1800), "https://tiles.example/2", isForecast = true, maxZoom = 15), "15:15", null),
            RadarFrameUi(RadarFrame(base.plusSeconds(2700), "https://tiles.example/3", isForecast = true, maxZoom = 15), "15:30", null),
            RadarFrameUi(RadarFrame(base.plusSeconds(3600), "https://tiles.example/4", isForecast = true, maxZoom = 15), "15:45", null),
            RadarFrameUi(RadarFrame(base.plusSeconds(4500), "https://tiles.example/5", isForecast = true, maxZoom = 15), "16:00", "16"),
        )
    }

    private fun readyState(
        selectedIndex: Int = 0,
        isPlaying: Boolean = false,
        isLegendExpanded: Boolean = false,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        availableLayers: List<WeatherMapLayer> = listOf(WeatherMapLayer.PRECIPITATION, WeatherMapLayer.TEMPERATURE),
        selectedLayer: WeatherMapLayer = availableLayers.first(),
        legend: MapLegendSpec? = legendFor(selectedLayer),
    ) = PrecipitationMapUiState.Content(
        locationName = "Białystok",
        geocode = Geocode(53.132, 23.168),
        isNight = false,
        unitSystem = unitSystem,
        availableLayers = availableLayers,
        selectedLayer = selectedLayer,
        legend = legend,
        overlay = RadarOverlayUi.Ready(
            frames = sampleFrames(),
            selectedIndex = selectedIndex,
            isPlaying = isPlaying,
        ),
        isLegendExpanded = isLegendExpanded,
    )

    @Test
    fun `shows map title, timeline, attribution and toggles legend cleanly`() {
        var state by mutableStateOf(readyState())
        var selectedCalls = -1
        var playClicks = 0
        var backClicks = 0

        composeRule.setContent {
            PrecipitationMapScreen(
                uiState = state,
                onBack = { backClicks++ },
                onSelectLayer = { layer -> state = state.copy(selectedLayer = layer, legend = legendFor(layer)) },
                onToggleLegend = { state = state.copy(isLegendExpanded = !state.isLegendExpanded) },
                onSelectFrame = { idx ->
                    selectedCalls = idx
                    val overlay = state.overlay as RadarOverlayUi.Ready
                    state = state.copy(overlay = overlay.copy(selectedIndex = idx))
                },
                onTogglePlayback = { playClicks++ },
                onRetryRadar = {},
            )
        }

        composeRule.onNodeWithTag(MapTestTags.layerChip(WeatherMapLayer.PRECIPITATION)).assertIsSelected()
        composeRule.onNodeWithTag(MapTestTags.SURFACE).assertExists()
        composeRule.onNodeWithTag(MapTestTags.ATTRIBUTION).assertExists()
        composeRule.onNodeWithTag(MapTestTags.TIMELINE_TIME).assertTextEquals("14:45")
        composeRule.onNodeWithTag(MapTestTags.LEGEND_PILL).assertExists()
        composeRule.onNodeWithTag(MapTestTags.LEGEND_CARD).assertDoesNotExist()

        // Rozwinięcie legendy
        composeRule.onNodeWithTag(MapTestTags.LEGEND_PILL).performClick()
        composeRule.onNodeWithTag(MapTestTags.LEGEND_CARD).assertExists()
        composeRule.onNodeWithText("Deszcz (mm/godz.)").assertExists()
        composeRule.onNodeWithText("Śnieg (cm/godz.)").assertExists()

        // Zwinięcie legendy
        composeRule.onNodeWithTag(MapTestTags.LEGEND_COLLAPSE).performClick()
        composeRule.onNodeWithTag(MapTestTags.LEGEND_PILL).assertExists()

        // Wybór klatki 15:00 i Play + Wstecz
        composeRule.onNodeWithContentDescription("15:00").performClick()
        assertEquals(1, selectedCalls)
        composeRule.onNodeWithTag(MapTestTags.TIMELINE_TIME).assertTextEquals("15:00")

        composeRule.onNodeWithTag(MapTestTags.PLAY_PAUSE).performClick()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        assertEquals(1, playClicks)
        assertEquals(1, backClicks)
    }

    @Test
    fun `switching layers updates chip selection and renders new legend spec`() {
        var state by mutableStateOf(readyState(isLegendExpanded = true))
        composeRule.setContent {
            PrecipitationMapScreen(
                uiState = state,
                onBack = {},
                onSelectLayer = { layer -> state = state.copy(selectedLayer = layer, legend = legendFor(layer)) },
                onToggleLegend = {},
                onSelectFrame = {},
                onTogglePlayback = {},
                onRetryRadar = {},
            )
        }

        composeRule.onNodeWithText("Deszcz (mm/godz.)").assertExists()

        composeRule.onNodeWithTag(MapTestTags.LAYER_SWITCHER)
            .performScrollToNode(hasTestTag(MapTestTags.layerChip(WeatherMapLayer.TEMPERATURE)))
        composeRule.onNodeWithTag(MapTestTags.layerChip(WeatherMapLayer.TEMPERATURE)).performClick()
        composeRule.onNodeWithTag(MapTestTags.layerChip(WeatherMapLayer.TEMPERATURE)).assertIsSelected()
        composeRule.onNodeWithText("Temperatura (°C)").assertExists()
    }

    @Test
    fun `single supported layer hides layer switcher and missing legend hides legend pill`() {
        composeRule.setContent {
            PrecipitationMapScreen(
                uiState = readyState(
                    availableLayers = listOf(WeatherMapLayer.PRECIPITATION),
                    legend = null,
                ),
                onBack = {},
                onSelectLayer = {},
                onToggleLegend = {},
                onSelectFrame = {},
                onTogglePlayback = {},
                onRetryRadar = {},
            )
        }

        composeRule.onNodeWithTag(MapTestTags.LAYER_SWITCHER).assertDoesNotExist()
        composeRule.onNodeWithTag(MapTestTags.LEGEND_PILL).assertDoesNotExist()
        composeRule.onNodeWithTag(MapTestTags.SURFACE).assertExists()
    }

    @Test
    fun `expanded legend uses imperial labels when imperial units are active`() {
        var state by mutableStateOf(readyState(isLegendExpanded = true, unitSystem = UnitSystem.IMPERIAL))
        composeRule.setContent {
            PrecipitationMapScreen(
                uiState = state,
                onBack = {},
                onSelectLayer = { layer -> state = state.copy(selectedLayer = layer, legend = legendFor(layer)) },
                onToggleLegend = {},
                onSelectFrame = {},
                onTogglePlayback = {},
                onRetryRadar = {},
            )
        }

        composeRule.onNodeWithText("Deszcz (cal/godz.)").assertExists()
        composeRule.onNodeWithText("Śnieg (cal/godz.)").assertExists()

        state = state.copy(selectedLayer = WeatherMapLayer.TEMPERATURE, legend = tempLegend)
        composeRule.onNodeWithText("Temperatura (°F)").assertExists()
    }

    @Test
    fun `radar error keeps map surface rendered and exposes retry button`() {
        var retries = 0
        composeRule.setContent {
            PrecipitationMapScreen(
                uiState = PrecipitationMapUiState.Content(
                    locationName = "Białystok",
                    geocode = Geocode(53.132, 23.168),
                    isNight = false,
                    unitSystem = UnitSystem.METRIC,
                    overlay = RadarOverlayUi.Error(kind = ErrorKind.NO_CONNECTION, isRetrying = false),
                ),
                onBack = {},
                onSelectLayer = {},
                onToggleLegend = {},
                onSelectFrame = {},
                onTogglePlayback = {},
                onRetryRadar = { retries++ },
            )
        }

        composeRule.onNodeWithTag(MapTestTags.SURFACE).assertExists()
        composeRule.onNodeWithTag(MapTestTags.RADAR_ERROR).assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun `zoom buttons adjust map controller zoom and respect limits`() {
        val controller = RadarMapController(initialZoom = 5.0, minZoom = 4.0, maxZoom = 6.0)
        composeRule.setContent {
            PrecipitationMapScreen(
                uiState = readyState(),
                mapController = controller,
                onBack = {},
                onSelectLayer = {},
                onToggleLegend = {},
                onSelectFrame = {},
                onTogglePlayback = {},
                onRetryRadar = {},
            )
        }

        composeRule.onNodeWithTag(MapTestTags.ZOOM_IN).assertIsEnabled().performClick()
        assertEquals(6.0, controller.zoom)
        composeRule.onNodeWithTag(MapTestTags.ZOOM_IN).assertIsNotEnabled()

        composeRule.onNodeWithTag(MapTestTags.ZOOM_OUT).assertIsEnabled().performClick()
        composeRule.onNodeWithTag(MapTestTags.ZOOM_OUT).performClick()
        assertEquals(4.0, controller.zoom)
        composeRule.onNodeWithTag(MapTestTags.ZOOM_OUT).assertIsNotEnabled()
    }

    @Test
    fun `scrolling timeline scrubber updates selected time directly without tapping`() {
        var state by mutableStateOf(readyState(selectedIndex = 0))
        composeRule.setContent {
            PrecipitationMapScreen(
                uiState = state,
                onBack = {},
                onSelectLayer = {},
                onToggleLegend = {},
                onSelectFrame = { idx ->
                    val overlay = state.overlay as RadarOverlayUi.Ready
                    state = state.copy(overlay = overlay.copy(selectedIndex = idx))
                },
                onTogglePlayback = {},
                onRetryRadar = {},
            )
        }

        composeRule.onNodeWithTag(MapTestTags.TIMELINE_CENTER_INDICATOR).assertExists()
        composeRule.onNodeWithTag(MapTestTags.TIMELINE_TIME).assertTextEquals("14:45")

        composeRule.onNodeWithTag(MapTestTags.TIMELINE_SCRUBBER).performTouchInput {
            swipeLeft(startX = right * 0.75f, endX = left + width * 0.25f, durationMillis = 300)
        }
        composeRule.waitForIdle()

        val selected = (state.overlay as RadarOverlayUi.Ready).selectedIndex
        assertTrue(selected > 0, "oczekiwano zmiany klatki po scrollu, aktualny indeks: $selected")
        composeRule.onNodeWithTag(MapTestTags.TIMELINE_TIME)
            .assertTextEquals((state.overlay as RadarOverlayUi.Ready).current.timeLabel)
    }
}
