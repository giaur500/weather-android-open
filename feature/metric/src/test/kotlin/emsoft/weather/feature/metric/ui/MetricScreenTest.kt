package emsoft.weather.feature.metric.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.metric.presentation.MetricUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ekran dostaje gotowy stan — test nie potrzebuje ViewModelu, domeny ani backendu. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w450dp-h990dp")
class MetricScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var backClicks = 0
    private var refreshClicks = 0

    private fun show(state: MetricUiState) {
        composeRule.setContent {
            MetricScreen(
                uiState = state,
                onBack = { backClicks++ },
                onRefresh = { refreshClicks++ },
                onMessageShown = {},
            )
        }
    }

    @Test
    fun `wind screen from the mockup`() {
        show(MetricSampleStates.wind)

        composeRule.onNodeWithText("Wiatr").assertExists()
        composeRule.onNodeWithText("Stan na: 08:40").assertExists()
        composeRule.onNodeWithText("Dzisiejsza najwyższa wartość").assertExists()
        composeRule.onNodeWithText("16 km/godz.").assertExists()
        composeRule.onAllNodesWithTag(UiTestTags.METRIC_HOUR).onFirst().assertTextContains("płd.-wsch.")
        composeRule.onAllNodesWithTag(UiTestTags.METRIC_HOUR).onFirst().assertTextContains("Teraz")
        composeRule.onNode(hasTestTag(MetricTestTags.ABOUT) and hasText("Prędkość wiatru", substring = true)).assertExists()
        composeRule.onNode(hasTestTag(MetricTestTags.ABOUT) and hasText("Porywy", substring = true)).assertExists()
    }

    @Test
    fun `general information comes first, then the hours, then the explanation`() {
        show(MetricSampleStates.visibility)

        val summary = composeRule.onNodeWithTag(UiTestTags.METRIC_SUMMARY).fetchSemanticsNode().boundsInRoot
        val hours = composeRule.onNodeWithTag(UiTestTags.METRIC_HOURS).fetchSemanticsNode().boundsInRoot
        val about = composeRule.onAllNodesWithTag(MetricTestTags.ABOUT).onFirst().fetchSemanticsNode().boundsInRoot
        assertTrue(summary.bottom <= hours.top)
        assertTrue(hours.bottom <= about.top)
        composeRule.onNode(hasTestTag(UiTestTags.METRIC_SUMMARY) and hasAnyDescendant(hasText("Obecne warunki"))).assertExists()
        composeRule.onNode(hasTestTag(MetricTestTags.ABOUT) and hasText("16 km", substring = true)).assertDoesNotExist()
    }

    @Test
    fun `uv explanation names the three categories in bold`() {
        show(MetricSampleStates.wind.copy(kind = MetricKind.UV))

        listOf("0–2: niski.", "3–7: umiarkowany do wysokiego.", "8 i więcej: bardzo wysoki do ekstremalnego.").forEach {
            composeRule.onNode(hasTestTag(MetricTestTags.ABOUT) and hasText(it, substring = true)).assertExists()
        }
    }

    @Test
    fun `every measure has its title and explanation`() {
        val titles = mapOf(
            MetricKind.PRECIPITATION to "Opady",
            MetricKind.WIND to "Wiatr",
            MetricKind.UV to "Indeks UV",
            MetricKind.HUMIDITY to "Wilgotność",
            MetricKind.PRESSURE to "Ciśnienie",
            MetricKind.VISIBILITY to "Widoczność",
        )
        assertEquals(MetricKind.entries.toSet(), titles.keys)
        var kind by mutableStateOf(MetricKind.PRECIPITATION)
        composeRule.setContent {
            MetricScreen(MetricSampleStates.wind.copy(kind = kind), onBack = {}, onRefresh = {}, onMessageShown = {})
        }

        val explanations = titles.map { (current, title) ->
            kind = current
            composeRule.onNodeWithText(title).assertExists()
            composeRule.onAllNodesWithTag(MetricTestTags.ABOUT).onFirst()
                .fetchSemanticsNode().config[SemanticsProperties.Text].first().text
        }

        assertEquals(titles.size, explanations.distinct().size)
        assertTrue(explanations.all { it.length > 40 })
    }

    @Test
    fun `no hourly data is said plainly`() {
        show(MetricSampleStates.noData)

        composeRule.onNodeWithText("Widoczność").assertExists()
        composeRule.onAllNodesWithTag(MetricTestTags.ABOUT).onFirst().assertExists()
        composeRule.onNodeWithTag(MetricTestTags.NO_DATA).assertExists()
        composeRule.onNodeWithTag(UiTestTags.METRIC_SUMMARY).assertDoesNotExist()
    }

    @Test
    fun `back and stale data`() {
        show(MetricSampleStates.staleData)

        composeRule.onNodeWithText("Brak połączenia z siecią. Pokazuję wcześniej pobrane dane.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()

        assertEquals(1, backClicks)
    }

    @Test
    fun `error can be retried under the title of the measure`() {
        show(MetricSampleStates.error)

        composeRule.onNodeWithText("Indeks UV").assertExists()
        composeRule.onNodeWithText("Serwis pogodowy odpowiedział błędem.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).performClick()

        assertEquals(1, refreshClicks)
    }

    @Test
    fun `loading and missing location`() {
        show(MetricSampleStates.loading)

        composeRule.onNodeWithText("Ciśnienie").assertExists()
        composeRule.onNodeWithTag(UiTestTags.LOADING).assertExists()
    }

    @Test
    fun `missing location only lets the user go back`() {
        show(MetricSampleStates.missing)

        composeRule.onNodeWithText("Tej lokalizacji nie ma już na liście.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).assertDoesNotExist()
    }
}
