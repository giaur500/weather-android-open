package emsoft.weather.feature.daily.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.daily.presentation.DailyUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ekran dostaje gotowy stan — test nie potrzebuje ViewModelu, domeny ani backendu. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w450dp-h990dp")
class DailyScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var backClicks = 0
    private var refreshClicks = 0
    private val days = mutableListOf<String>()
    private val metrics = mutableListOf<MetricKind>()
    private var sunClicks = 0

    private fun show(state: DailyUiState) {
        composeRule.setContent {
            DailyScreen(
                uiState = state,
                onBack = { backClicks++ },
                onRefresh = { refreshClicks++ },
                onDaySelected = { days += it },
                onMetricClick = { metrics += it },
                onSunClick = { sunClicks++ },
                onMessageShown = {},
            )
        }
    }

    @Test
    fun `header describes the chosen day`() {
        show(DailySampleStates.friday)

        composeRule.onNodeWithText("Prognoza 15-dniowa").assertExists()
        composeRule.onNodeWithText("Stan na: 21:20").assertExists()
        composeRule.onNodeWithTag(DailyTestTags.DATE).assertTextEquals("20 listopada")
        composeRule.onNodeWithTag(DailyTestTags.LOCATION).assertTextEquals("Augustów")
        composeRule.onNodeWithTag(DailyTestTags.HIGH).assertTextEquals("6°")
        composeRule.onNodeWithTag(DailyTestTags.LOW).assertTextEquals("2°")
        composeRule.onNodeWithTag(DailyTestTags.CONDITION).assertTextEquals("Duże zachmurzenie")
    }

    @Test
    fun `chosen day is marked among the pills`() {
        show(DailySampleStates.friday)

        composeRule.onNode(hasTestTag(UiTestTags.DAY) and hasText("20.11")).assertIsSelected()
    }

    @Test
    fun `clicking a pill reports that day`() {
        show(DailySampleStates.friday)

        composeRule.onNode(hasTestTag(UiTestTags.DAY) and hasText("22.11")).performClick()

        assertEquals(listOf("2026-11-22"), days)
    }

    @Test
    fun `hours of a later day open in the morning`() {
        show(DailySampleStates.friday)

        composeRule.onNodeWithText("Prognoza godzinowa").assertExists()
        composeRule.onNodeWithText("06:00").assertExists()
        composeRule.onNodeWithText("00:00").assertDoesNotExist()
    }

    @Test
    fun `today starts with now`() {
        show(DailySampleStates.today)

        composeRule.onNodeWithText("Teraz").assertExists()
        composeRule.onNodeWithTag(DailyTestTags.DATE).assertTextEquals("16 listopada")
    }

    @Test
    fun `tiles of the day open hourly screens`() {
        show(DailySampleStates.friday)

        composeRule.onNodeWithTag(UiTestTags.TILE_WIND).performScrollTo().performClick()
        composeRule.onNodeWithTag(UiTestTags.TILE_HUMIDITY).performScrollTo().performClick()

        assertEquals(listOf(MetricKind.WIND, MetricKind.HUMIDITY), metrics)
        composeRule.onNodeWithTag(UiTestTags.TILE_PRESSURE).assertDoesNotExist()
    }

    @Test
    fun `back and stale data`() {
        show(DailySampleStates.staleData)

        composeRule.onNodeWithText("Serwis pogodowy odpowiedział błędem. Pokazuję wcześniej pobrane dane.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()

        assertEquals(1, backClicks)
    }

    @Test
    fun `states without data`() {
        show(DailySampleStates.error)

        composeRule.onNodeWithText("Brak połączenia z siecią.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).performClick()
        assertEquals(1, refreshClicks)
        // bez danych tytuł nie zgaduje liczby dni
        composeRule.onNodeWithText("Prognoza dzienna").assertExists()
    }

    @Test
    fun `day without hourly data shows only what is known`() {
        show(DailySampleStates.withoutHours)

        composeRule.onNodeWithTag(DailyTestTags.DATE).assertTextEquals("30 listopada")
        composeRule.onNodeWithTag(DailyTestTags.HIGH).assertTextEquals("2°")
        composeRule.onNodeWithText("Prognoza godzinowa").assertDoesNotExist()
        composeRule.onAllNodesWithTag(UiTestTags.HOUR).assertCountEquals(0)
        // kafelki z prognozy dziennej zostają, ale nie prowadzą do ekranów godzinowych
        composeRule.onNodeWithTag(UiTestTags.TILE_WIND).performScrollTo().assertHasNoClickAction()
        composeRule.onNodeWithTag(UiTestTags.TILE_PRECIPITATION).assertExists()
        composeRule.onNodeWithTag(UiTestTags.TILE_HUMIDITY).performScrollTo().assertExists()
        assertTrue(metrics.isEmpty())
        // wschód i zachód słońca nie zależą od prognozy godzinowej
        composeRule.onNodeWithTag(UiTestTags.TILE_SUN).performScrollTo().performClick()
        assertEquals(1, sunClicks)
    }

    @Test
    fun `last of the fifteen days can be reached`() {
        show(DailySampleStates.withoutHours)

        composeRule.onNode(hasTestTag(UiTestTags.DAY) and hasText("30.11")).assertIsSelected()
    }

    @Test
    fun `loading and missing location`() {
        show(DailySampleStates.loading)
        composeRule.onNodeWithTag(UiTestTags.LOADING).assertExists()
    }

    @Test
    fun `missing location only lets the user go back`() {
        show(DailySampleStates.missing)

        composeRule.onNodeWithText("Tej lokalizacji nie ma już na liście.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).assertDoesNotExist()
    }
}
