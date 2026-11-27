package emsoft.weather.feature.forecast.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.forecast.presentation.ForecastUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ekran dostaje gotowy stan — test nie potrzebuje ViewModelu, domeny ani backendu. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w412dp-h900dp")
class ForecastScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var backClicks = 0
    private var refreshClicks = 0
    private var messagesShown = 0
    private var sunClicks = 0
    private var airQualityClicks = 0
    private var mapClicks = 0
    private var saveClicks = 0
    private val days = mutableListOf<String>()
    private val metrics = mutableListOf<MetricKind>()

    private fun show(state: ForecastUiState) {
        composeRule.setContent {
            ForecastScreen(
                uiState = state,
                onBack = { backClicks++ },
                onRefresh = { refreshClicks++ },
                onDayClick = { days += it },
                onMetricClick = { metrics += it },
                onSunClick = { sunClicks++ },
                onAirQualityClick = { airQualityClicks++ },
                onMapClick = { mapClicks++ },
                onMessageShown = { messagesShown++ },
                onSave = { saveClicks++ },
            )
        }
    }

    @Test
    fun `content shows the header from the mockup`() {
        show(ForecastSampleStates.night)

        composeRule.onNodeWithText("Augustów").assertExists()
        composeRule.onNodeWithText("Stan na: 21:20").assertExists()
        composeRule.onNodeWithTag(ForecastTestTags.CONDITION).assertTextEquals("Pochmurno")
        composeRule.onNodeWithTag(ForecastTestTags.TEMPERATURE).assertTextEquals("6°")
        composeRule.onNodeWithText("Odczuwalna 3°").assertExists()
        composeRule.onNodeWithText("Maks. 6° · Min. 0°").assertExists()
    }

    @Test
    fun `state time disappears when the service gave no observation`() {
        show(ForecastSampleStates.night.copy(asOf = null))

        composeRule.onNodeWithText("Augustów").assertExists()
        composeRule.onNodeWithText("Stan na", substring = true).assertDoesNotExist()
    }

    private fun scrollToTag(tag: String) {
        composeRule.onNodeWithTag(UiTestTags.CONTENT).performScrollToNode(hasTestTag(tag))
    }

    @Test
    fun `content shows hours days tiles and the source`() {
        show(ForecastSampleStates.night)

        composeRule.onNodeWithText("Prognoza godzinowa").assertExists()
        composeRule.onNodeWithText("Teraz").assertExists()
        // etykieta liczy dni, które podał serwis
        composeRule.onNodeWithText("Prognoza 15-dniowa").assertExists()
        composeRule.onNodeWithText("Dziś").assertExists()
        scrollToTag(UiTestTags.TILE_PRESSURE)
        composeRule.onNodeWithTag(UiTestTags.TILE_PRESSURE).assertExists()
        scrollToTag(UiTestTags.SOURCE)
        composeRule.onNodeWithTag(UiTestTags.SOURCE).assertExists()
    }

    @Test
    fun `day pill opens that day`() {
        show(ForecastSampleStates.night)

        composeRule.onNodeWithText("Czw.").performScrollTo().performClick()

        assertEquals(listOf("2026-11-19"), days)
    }

    @Test
    fun `weather map card appears below daily forecast and opens the map`() {
        show(ForecastSampleStates.night)

        scrollToTag(ForecastTestTags.MAP_CARD)
        composeRule.onNodeWithText("Mapa pogody").assertExists()
        composeRule.onNodeWithTag(ForecastTestTags.MAP_CARD).performClick()

        assertEquals(1, mapClicks)
    }

    @Test
    fun `tile opens its hourly screen`() {
        show(ForecastSampleStates.night)

        scrollToTag(UiTestTags.TILE_WIND)
        composeRule.onNodeWithTag(UiTestTags.TILE_WIND).performClick()
        scrollToTag(UiTestTags.TILE_PRESSURE)
        composeRule.onNodeWithTag(UiTestTags.TILE_PRESSURE).performClick()

        assertEquals(listOf(MetricKind.WIND, MetricKind.PRESSURE), metrics)
    }

    @Test
    fun `sun tile opens the sunrise and sunset screen even before the hours arrive`() {
        show(ForecastSampleStates.summaryOnly)

        scrollToTag(UiTestTags.TILE_SUN)
        composeRule.onNodeWithTag(UiTestTags.TILE_SUN).performClick()

        assertEquals(1, sunClicks)
        assertEquals(emptyList<MetricKind>(), metrics)
    }

    @Test
    fun `back arrow goes back`() {
        show(ForecastSampleStates.day)

        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()

        assertEquals(1, backClicks)
        composeRule.onNodeWithText("San Antonio de los Cobres").assertExists()
        composeRule.onNodeWithTag(ForecastTestTags.TEMPERATURE).assertTextEquals("17°")
    }

    @Test
    fun `hourly card waits for the hourly forecast`() {
        show(ForecastSampleStates.summaryOnly)

        composeRule.onNodeWithText("Prognoza godzinowa").assertDoesNotExist()
        composeRule.onNodeWithText("Prognoza 15-dniowa").assertExists()
        composeRule.onAllNodesWithTag(UiTestTags.DAY).onFirst().assertExists()
    }

    @Test
    fun `tiles do not lead to hourly screens before the hours arrive`() {
        show(ForecastSampleStates.summaryOnly)

        scrollToTag(UiTestTags.TILE_WIND)
        composeRule.onNodeWithTag(UiTestTags.TILE_WIND).assertHasNoClickAction()
        scrollToTag(UiTestTags.TILE_PRESSURE)
        composeRule.onNodeWithTag(UiTestTags.TILE_PRESSURE).assertHasNoClickAction()
    }

    @Test
    fun `label counts the days it shows`() {
        show(ForecastSampleStates.night.copy(days = ForecastSampleStates.night.days.take(14)))

        composeRule.onNodeWithText("Prognoza 14-dniowa").assertExists()
    }

    @Test
    fun `stale data is announced once`() {
        show(ForecastSampleStates.staleData)

        composeRule.onNodeWithText("Brak połączenia z siecią. Pokazuję wcześniej pobrane dane.").assertExists()
        composeRule.onNodeWithTag(ForecastTestTags.TEMPERATURE).assertExists()
        composeRule.mainClock.advanceTimeBy(15_000)
        composeRule.waitForIdle()
        assertEquals(1, messagesShown)
    }

    @Test
    fun `loading shows a progress indicator under the known name`() {
        show(ForecastSampleStates.loading)

        composeRule.onNodeWithTag(UiTestTags.LOADING).assertExists()
        composeRule.onNodeWithText("Augustów").assertExists()
    }

    @Test
    fun `error can be retried`() {
        show(ForecastSampleStates.error)

        composeRule.onNodeWithText("Brak połączenia z siecią.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).performClick()

        assertEquals(1, refreshClicks)
    }

    @Test
    fun `removed location only lets the user go back`() {
        show(ForecastSampleStates.missing)

        composeRule.onNodeWithText("Tej lokalizacji nie ma już na liście.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.BACK).assertExists()
    }

    @Test
    fun `search result opened without saving has a save button in the title bar`() {
        show(ForecastSampleStates.saveOffered)

        composeRule.onNodeWithTag(ForecastTestTags.SAVE)
            .assertTextEquals("Zapisz")
            .assertContentDescriptionEquals("Zapisz San Antonio de los Cobres na liście")
            .performClick()

        assertEquals(1, saveClicks)
        composeRule.onNodeWithTag(ForecastTestTags.SAVED).assertDoesNotExist()
    }

    @Test
    fun `saved location shows a badge that does nothing`() {
        show(ForecastSampleStates.saved)

        composeRule.onNodeWithTag(ForecastTestTags.SAVE).assertDoesNotExist()
        composeRule.onNodeWithTag(ForecastTestTags.SAVED)
            .assertTextEquals("Zapisano")
            .assertContentDescriptionEquals("San Antonio de los Cobres jest na liście zapisanych")
            .assertHasNoClickAction()
    }

    @Test
    fun `location from the list has neither button nor badge`() {
        show(ForecastSampleStates.day)

        composeRule.onNodeWithTag(ForecastTestTags.SAVE).assertDoesNotExist()
        composeRule.onNodeWithTag(ForecastTestTags.SAVED).assertDoesNotExist()
    }

    @Test
    fun `long name gives way to the save button`() {
        show(ForecastSampleStates.saveOffered.copy(locationName = "Bardzo długa nazwa miejscowości ".repeat(4).trim()))

        composeRule.onNodeWithTag(ForecastTestTags.SAVE).assertIsDisplayed()
        composeRule.onNodeWithTag(UiTestTags.BACK).assertIsDisplayed()
    }

    @Test
    fun `alerts come under the header and upcoming changes follow the hourly forecast`() {
        show(ForecastSampleStates.alerts)

        val temperature = composeRule.onNodeWithTag(ForecastTestTags.TEMPERATURE).getBoundsInRoot()
        val alerts = composeRule.onNodeWithTag(UiTestTags.ALERT_CARD).getBoundsInRoot()
        val hours = composeRule.onNodeWithTag(ForecastTestTags.HOURS_CARD).getBoundsInRoot()
        val trends = composeRule.onNodeWithTag(ForecastTestTags.TRENDS_CARD).getBoundsInRoot()
        assertTrue(temperature.bottom < alerts.top && alerts.bottom < hours.top && hours.bottom < trends.top)
        composeRule.onNodeWithTag(UiTestTags.ALERT_COUNTER).assertTextEquals("1/3")
        composeRule.onNodeWithText(
            "W kolejnych 3 dniach wystąpią znaczne opady deszczu, a w kolejnych 7 dniach nastąpi ochłodzenie.",
        ).assertExists()
    }

    @Test
    fun `upcoming changes open the day of the first change`() {
        show(ForecastSampleStates.alerts)

        composeRule.onNodeWithTag(ForecastTestTags.TRENDS_CARD).performScrollTo().performClick()

        assertEquals(listOf("2026-11-20"), days)
    }

    @Test
    fun `single alert without a pager and no cards without alerts or changes`() {
        show(ForecastSampleStates.oneAlert)
        composeRule.onNodeWithTag(UiTestTags.ALERT_CARD).assertExists()
        composeRule.onNodeWithTag(UiTestTags.ALERT_COUNTER).assertDoesNotExist()
        composeRule.onNodeWithTag(ForecastTestTags.TRENDS_CARD).assertDoesNotExist()
    }

    @Test
    fun `calm weather has neither alerts nor changes`() {
        show(ForecastSampleStates.day)

        composeRule.onNodeWithTag(UiTestTags.ALERT_CARD).assertDoesNotExist()
        composeRule.onNodeWithTag(ForecastTestTags.TRENDS_CARD).assertDoesNotExist()
    }

    @Test
    fun `air quality tile opens its screen`() {
        show(ForecastSampleStates.night)

        scrollToTag(UiTestTags.TILE_AIR_QUALITY)
        composeRule.onNodeWithTag(UiTestTags.TILE_AIR_QUALITY).performClick()

        assertEquals(1, airQualityClicks)
    }
}
