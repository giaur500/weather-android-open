package emsoft.weather.feature.locations.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.feature.locations.presentation.SearchUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ekran dostaje gotowy stan — test nie potrzebuje ViewModelu, domeny ani backendu. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w450dp-h990dp")
class SearchScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val typed = mutableListOf<String>()
    private val opened = mutableListOf<String>()
    private val added = mutableListOf<String>()
    private var searches = 0
    private var backClicks = 0

    private fun show(state: SearchUiState) {
        composeRule.setContent {
            WeatherTheme(darkTheme = false) {
                SearchScreen(
                    uiState = state,
                    onBack = { backClicks++ },
                    onQueryChange = { typed += it },
                    onSearch = { searches++ },
                    onResultClick = { opened += it },
                    onAddClick = { added += it },
                )
            }
        }
    }

    @Test
    fun `opens ready for typing`() {
        show(LocationsSampleStates.searchIdle)

        composeRule.onNodeWithTag(SearchTestTags.QUERY).assertIsFocused()
        composeRule.onNodeWithText("Szukaj miejscowości").assertExists()
        composeRule.onNodeWithTag(SearchTestTags.HINT).assertTextContains("Wpisz nazwę miejscowości, żeby dodać ją do listy.")
        composeRule.onNodeWithTag(SearchTestTags.CLEAR).assertDoesNotExist()
    }

    @Test
    fun `typing and the search key are reported`() {
        show(LocationsSampleStates.searchIdle)

        composeRule.onNodeWithTag(SearchTestTags.QUERY).performTextInput("zak")
        composeRule.onNodeWithTag(SearchTestTags.QUERY).performImeAction()

        assertEquals(listOf("zak"), typed)
        assertEquals(1, searches)
    }

    @Test
    fun `results from the mockup`() {
        show(LocationsSampleStates.searchFound)

        composeRule.onAllNodesWithTag(SearchTestTags.RESULT).assertCountEquals(5)
        composeRule.onNodeWithText("Suwaki").assertExists()
        composeRule.onNodeWithText("Suwanee, Georgia, Stany Zjednoczone").assertExists()
        // cztery miejscowości do dodania, jedna już zapisana
        composeRule.onAllNodesWithTag(SearchTestTags.ADD).assertCountEquals(4)
        composeRule.onAllNodesWithTag(SearchTestTags.ADDED).assertCountEquals(1)
    }

    @Test
    fun `tapping a result only opens its forecast`() {
        show(LocationsSampleStates.searchFound)

        composeRule.onNodeWithText("Suwaki").performClick()

        assertEquals(listOf("suwaki"), opened)
        assertTrue(added.isEmpty())
    }

    @Test
    fun `plus adds the place without opening it`() {
        show(LocationsSampleStates.searchFound)

        composeRule.onNodeWithContentDescription("Dodaj do zapisanych: Suwanee, Georgia, Stany Zjednoczone").performClick()

        assertEquals(listOf("suwanee"), added)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `saved place has a mark instead of the plus and can still be opened`() {
        show(LocationsSampleStates.searchFound)

        composeRule.onNodeWithContentDescription("Suwałki jest na liście zapisanych").assertExists()
        composeRule.onNodeWithContentDescription("Dodaj do zapisanych: Suwałki").assertDoesNotExist()
        composeRule.onNodeWithTag(SearchTestTags.ADDED).performClick()
        assertTrue(added.isEmpty())

        composeRule.onNodeWithText("Suwałki").performClick()
        assertEquals("suwalki", opened.last())
    }

    @Test
    fun `clear button empties the field`() {
        show(LocationsSampleStates.searchFound)

        composeRule.onNodeWithTag(SearchTestTags.CLEAR).performClick()

        assertEquals(listOf(""), typed)
    }

    @Test
    fun `searching shows progress`() {
        show(LocationsSampleStates.searching)

        composeRule.onNodeWithTag(UiTestTags.LOADING).assertExists()
    }

    @Test
    fun `unknown place is named in the message`() {
        show(LocationsSampleStates.searchEmpty)

        composeRule.onNodeWithText("Nie znaleziono miejscowości „qwerty”.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).assertDoesNotExist()
    }

    @Test
    fun `failure can be retried and back goes back`() {
        show(LocationsSampleStates.searchFailed)

        composeRule.onNodeWithText("Brak połączenia z siecią.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).performClick()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()

        assertEquals(1 to 1, searches to backClicks)
    }
}
