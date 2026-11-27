package emsoft.weather.feature.sun.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.feature.sun.presentation.SunUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ekran dostaje gotowy stan — test nie potrzebuje ViewModelu, domeny ani backendu. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w450dp-h990dp")
class SunScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var backClicks = 0
    private var refreshClicks = 0

    private fun show(state: SunUiState) {
        composeRule.setContent {
            SunScreen(
                uiState = state,
                onBack = { backClicks++ },
                onRefresh = { refreshClicks++ },
                onMessageShown = {},
            )
        }
    }

    private fun times(): List<List<String>> =
        composeRule.onAllNodesWithTag(SunTestTags.TIME).fetchSemanticsNodes().map { node ->
            node.config[SemanticsProperties.Text].map { it.text }
        }

    private fun explanations(): List<String> =
        composeRule.onAllNodesWithTag(SunTestTags.ABOUT).fetchSemanticsNodes().map { node ->
            node.config[SemanticsProperties.Text].first().text
        }

    @Test
    fun `screen shows the times in the order of the day with the solar noon`() {
        show(SunSampleStates.night)

        composeRule.onNodeWithText("Wschód i zachód słońca").assertExists()
        assertEquals(
            listOf(
                listOf("Świt", "06:39"),
                listOf("Wschód słońca", "07:10"),
                listOf("Południe", "11:58"),
                listOf("Zachód słońca", "16:47"),
                listOf("Zmierzch", "17:18"),
            ),
            times(),
        )
    }

    @Test
    fun `graphic tells screen readers how high the sun is and its noon maximum`() {
        show(SunSampleStates.day)
        composeRule.onNodeWithTag(SunTestTags.GRAPHIC)
            .assertContentDescriptionEquals("Słońce 13° nad horyzontem. Maksymalna wysokość w południe: 16°")
    }

    @Test
    fun `at night the graphic says how far below the horizon the sun is and the noon maximum`() {
        show(SunSampleStates.night)
        composeRule.onNodeWithTag(SunTestTags.GRAPHIC)
            .assertContentDescriptionEquals("Słońce 23° pod horyzontem. Maksymalna wysokość w południe: 16°")
    }

    @Test
    fun `another day describes the solar noon maximum`() {
        show(SunSampleStates.otherDay)
        composeRule.onNodeWithTag(SunTestTags.GRAPHIC)
            .assertContentDescriptionEquals("Maksymalna wysokość w południe: 16°")
    }

    @Test
    fun `polar night without noon has no angle description`() {
        show(SunSampleStates.polarNight)
        composeRule.onNodeWithTag(SunTestTags.GRAPHIC)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
    }

    @Test
    fun `day and night length come between the card and the explanations`() {
        show(SunSampleStates.night)

        val lengths = composeRule.onNodeWithTag(SunTestTags.LENGTHS)
        lengths.assertTextContains("Długość dnia: 9 godz. 37 min")
        lengths.assertTextContains("Długość nocy: 14 godz. 25 min")
        val card = composeRule.onNodeWithTag(SunTestTags.CARD).fetchSemanticsNode().boundsInRoot
        val box = lengths.fetchSemanticsNode().boundsInRoot
        val firstExplanation = composeRule.onAllNodesWithTag(SunTestTags.ABOUT).fetchSemanticsNodes().first().boundsInRoot
        assertTrue(card.bottom <= box.top)
        assertTrue(box.bottom <= firstExplanation.top)
    }

    @Test
    fun `every shown time is explained`() {
        show(SunSampleStates.night)

        val texts = explanations()

        assertEquals(5, texts.size)
        // każde objaśnienie zaczyna się od nazwy pory
        assertEquals(
            listOf("Świt", "Wschód słońca", "Południe", "Zachód słońca", "Zmierzch"),
            texts.map { it.substringBefore(":") },
        )
        assertTrue(texts.all { it.length > 30 })
    }

    @Test
    fun `times that are not known are neither shown nor explained`() {
        show(SunSampleStates.withoutTwilight)

        assertEquals(
            listOf(listOf("Wschód słońca", "07:10"), listOf("Południe", "11:58"), listOf("Zachód słońca", "16:47")),
            times(),
        )
        assertEquals(3, explanations().size)
        composeRule.onNodeWithText("Świt").assertDoesNotExist()
        composeRule.onNodeWithText("Zmierzch").assertDoesNotExist()
    }

    @Test
    fun `polar night keeps dawn and dusk`() {
        show(SunSampleStates.polarNight)

        assertEquals(listOf(listOf("Świt", "09:25"), listOf("Zmierzch", "13:55")), times())
        // bez wschodu i zachodu nie ma długości dnia i nocy
        composeRule.onNodeWithTag(SunTestTags.LENGTHS).assertDoesNotExist()
    }

    @Test
    fun `another day is named under the title`() {
        show(SunSampleStates.otherDay)

        composeRule.onNodeWithText("20 listopada").assertExists()
        composeRule.onAllNodesWithTag(SunTestTags.TIME).assertCountEquals(5)
    }

    @Test
    fun `day without any data says so`() {
        show(SunSampleStates.noData)

        composeRule.onNodeWithTag(SunTestTags.NO_DATA)
            .assertTextContains("Brak danych o wschodzie i zachodzie słońca dla tego dnia.")
        composeRule.onNodeWithTag(SunTestTags.CARD).assertDoesNotExist()
    }

    @Test
    fun `back and stale data`() {
        show(SunSampleStates.staleData)

        composeRule.onNodeWithText("Brak połączenia z siecią. Pokazuję wcześniej pobrane dane.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()

        assertEquals(1, backClicks)
    }

    @Test
    fun `error can be retried`() {
        show(SunSampleStates.error)

        composeRule.onNodeWithText("Serwis pogodowy odpowiedział błędem.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).performClick()

        assertEquals(1, refreshClicks)
        composeRule.onNodeWithText("Wschód i zachód słońca").assertExists()
    }

    @Test
    fun `loading shows progress`() {
        show(SunSampleStates.loading)

        composeRule.onNodeWithTag(UiTestTags.LOADING).assertExists()
    }

    @Test
    fun `missing location only lets the user go back`() {
        show(SunSampleStates.missing)

        composeRule.onNodeWithText("Tej lokalizacji nie ma już na liście.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).assertDoesNotExist()
    }
}
