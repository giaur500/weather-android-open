package emsoft.weather.feature.airquality.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.feature.airquality.presentation.AirQualityUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ekran dostaje gotowy stan — test nie potrzebuje ViewModelu, domeny ani backendu. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w412dp-h915dp")
class AirQualityScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var backClicks = 0
    private var refreshClicks = 0

    private fun show(state: AirQualityUiState) {
        composeRule.setContent {
            AirQualityScreen(uiState = state, onBack = { backClicks++ }, onRefresh = { refreshClicks++ }, onMessageShown = {})
        }
    }

    @Test
    fun `card of the current conditions as on the mockup`() {
        show(AirQualitySampleStates.poor)

        composeRule.onNodeWithText("Jakość powietrza").assertExists()
        composeRule.onNodeWithText("Obecne warunki").assertExists()
        composeRule.onNodeWithTag(AirQualityTestTags.HEADLINE).assertTextEquals("Zła jakość powietrza")
        composeRule.onNodeWithTag(AirQualityTestTags.SCALE).assertExists()
        composeRule.onNodeWithTag(AirQualityTestTags.POLLUTANT).assertTextEquals("Główne zanieczyszczenie: PM2,5")
        // pasek nad opisami, opisy w karcie
        val scale = composeRule.onNodeWithTag(AirQualityTestTags.SCALE).getBoundsInRoot()
        val pollutant = composeRule.onNodeWithTag(AirQualityTestTags.POLLUTANT).getBoundsInRoot()
        assertTrue(scale.bottom <= pollutant.top)
    }

    @Test
    fun `different descriptions for the general population and sensitive groups`() {
        show(AirQualitySampleStates.poor)

        composeRule.onAllNodesWithTag(AirQualityTestTags.MESSAGE).assertCountEquals(2)
        composeRule.onNodeWithText("Ogólna populacja: postaraj się ograniczyć intensywną aktywność", substring = true).assertExists()
        composeRule.onNodeWithText("Populacja osób wrażliwych: postaraj się ograniczyć aktywność fizyczną", substring = true).assertExists()
    }

    @Test
    fun `the same description for everybody once without a label`() {
        show(AirQualitySampleStates.good)

        composeRule.onAllNodesWithTag(AirQualityTestTags.MESSAGE).assertCountEquals(1)
        composeRule.onNodeWithTag(AirQualityTestTags.MESSAGE)
            .assertTextEquals("Jakość powietrza jest dobra. Możesz się cieszyć swoimi ulubionymi zajęciami na wolnym powietrzu.")
        composeRule.onNodeWithText("Ogólna populacja:", substring = true).assertDoesNotExist()
    }

    @Test
    fun `explanations of the index below the card`() {
        show(AirQualitySampleStates.poor)

        composeRule.onAllNodesWithTag(AirQualityTestTags.ABOUT).assertCountEquals(3)
        composeRule.onNodeWithText("Indeks jakości powietrza to skala", substring = true).assertExists()
        composeRule.onNodeWithText("Wartość EAQI jest określana", substring = true).assertExists()
        val card = composeRule.onNodeWithTag(AirQualityTestTags.CARD).getBoundsInRoot()
        val about = composeRule.onAllNodesWithTag(AirQualityTestTags.ABOUT)[0].getBoundsInRoot()
        assertTrue(card.bottom < about.top)
    }

    @Test
    fun `place without air quality`() {
        show(AirQualitySampleStates.noData)

        composeRule.onNodeWithTag(AirQualityTestTags.NO_DATA).assertExists()
        composeRule.onNodeWithTag(AirQualityTestTags.CARD).assertDoesNotExist()
    }

    @Test
    fun `error can be retried and back goes back`() {
        show(AirQualitySampleStates.error)

        composeRule.onNodeWithTag(UiTestTags.RETRY).performClick()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()

        assertEquals(1, refreshClicks)
        assertEquals(1, backClicks)
    }
}
