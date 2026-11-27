package emsoft.weather.feature.locations.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.feature.locations.presentation.LocationsUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ekran dostaje gotowy stan — test nie potrzebuje ViewModelu, domeny ani backendu. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w450dp-h990dp")
class LocationsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<Pair<String, Boolean?>>()
    private val removed = mutableListOf<String>()
    private var searchClicks = 0
    private var settingsClicks = 0
    private var refreshClicks = 0
    private var permissionRequests = 0
    private var messagesShown = 0
    private var undoClicks = 0
    private val reordered = mutableListOf<List<String>>()

    private fun show(state: LocationsUiState) {
        composeRule.setContent {
            WeatherTheme(darkTheme = false) {
                LocationsScreen(
                    uiState = state,
                    onOpenLocation = { id, night -> opened += id to night },
                    onOpenSearch = { searchClicks++ },
                    onOpenSettings = { settingsClicks++ },
                    onRefresh = { refreshClicks++ },
                    onRequestLocationPermission = { permissionRequests++ },
                    onRemove = { removed += it },
                    onUndoRemove = { undoClicks++ },
                    onReorder = { reordered += it },
                    onMessageShown = { messagesShown++ },
                )
            }
        }
    }

    private fun savedCard(name: String) = composeRule.onNode(hasTestTag(LocationsTestTags.SAVED_CARD) and hasText(name))

    @Test
    fun `list from the mockup`() {
        show(LocationsSampleStates.list)

        composeRule.onNodeWithText("Pogoda").assertExists()
        composeRule.onNodeWithText("Aktualna lokalizacja").assertExists()
        composeRule.onNodeWithText("Zapisane lokalizacje").assertExists()
        composeRule.onNodeWithTag(LocationsTestTags.CURRENT_CARD).assertTextContains("Piasta II")
        composeRule.onNodeWithTag(LocationsTestTags.CURRENT_CARD).assertTextContains("Mżawka")
        val ojmiakon = composeRule.onNode(hasTestTag(LocationsTestTags.SAVED_CARD) and hasText("Ojmiakon"))
        ojmiakon.assertTextContains("Duże zachmurzenie")
        ojmiakon.assertTextContains("-41° -45°")
        ojmiakon.assertTextContains("-44°")
        composeRule.onNodeWithContentDescription("Maksimum -41°, minimum -45°").assertExists()
    }

    @Test
    fun `alert takes the place of the conditions on the card`() {
        show(LocationsSampleStates.withAlert)

        val card = savedCard("San Giovanni Valdarno")
        card.assert(hasText("Ostrzeżenie przed silnym wiatrem", substring = true))
        card.assert(hasText("+2", substring = true))
        card.assert(hasText("Częściowe zachmurzenie").not())
        // pozostałe karty bez zmian
        savedCard("Augustów").assert(hasText("Pochmurno"))
    }

    @Test
    fun `card opens the location and passes its day or night`() {
        show(LocationsSampleStates.list)

        composeRule.onNode(hasTestTag(LocationsTestTags.SAVED_CARD) and hasText("Augustów")).performClick()
        composeRule.onNodeWithTag(LocationsTestTags.CURRENT_CARD).performClick()

        assertEquals(listOf<Pair<String, Boolean?>>("augustow" to true, "@current" to true), opened)
    }

    @Test
    fun `search and settings buttons`() {
        show(LocationsSampleStates.list)

        composeRule.onNodeWithTag(LocationsTestTags.SEARCH).performClick()
        composeRule.onNodeWithTag(LocationsTestTags.SETTINGS).performClick()

        assertEquals(1 to 1, searchClicks to settingsClicks)
        composeRule.onNodeWithContentDescription("Szukaj miejscowości").assertExists()
        composeRule.onNodeWithContentDescription("Ustawienia").assertExists()
    }

    @Test
    fun `swiping a saved card away removes it in either direction`() {
        show(LocationsSampleStates.list)

        savedCard("Białystok").performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        savedCard("Augustów").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        assertEquals(listOf("bialystok", "augustow"), removed)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `while a card is dragged the trash appears under it`() {
        show(LocationsSampleStates.list)
        composeRule.onNodeWithTag(LocationsTestTags.REMOVE_BACKGROUND).assertDoesNotExist()

        savedCard("Białystok").performTouchInput {
            down(center)
            moveBy(Offset(120f, 0f))
        }

        composeRule.onNodeWithTag(LocationsTestTags.REMOVE_BACKGROUND).assertExists()
        assertTrue(removed.isEmpty())
    }

    @Test
    fun `short drag does not remove the card`() {
        show(LocationsSampleStates.list)

        savedCard("Białystok").performTouchInput {
            down(center)
            moveBy(Offset(60f, 0f))
            up()
        }
        composeRule.waitForIdle()

        assertTrue(removed.isEmpty())
        savedCard("Białystok").assertExists()
    }

    @Test
    fun `removal is also offered to screen readers`() {
        show(LocationsSampleStates.list)

        val actions = savedCard("Białystok").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        composeRule.runOnUiThread { actions.single { it.label == "Usuń" }.action() }

        assertEquals(listOf("bialystok"), removed)
    }

    /** Przytrzymanie karty (podniesienie), a potem przesunięcie palca po kawałku. */
    private fun dragAfterHolding(name: String, by: (cardHeight: Float) -> Offset) {
        val cardHeight = savedCard(name).fetchSemanticsNode().size.height.toFloat()
        savedCard(name).performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            val step = by(cardHeight) / 12f
            repeat(12) { moveBy(step) }
        }
        composeRule.waitForIdle()
        savedCard(name).performTouchInput { up() }
        composeRule.waitForIdle()
    }

    @Test
    fun `holding a card and dragging it down moves it past its neighbour`() {
        show(LocationsSampleStates.list)

        dragAfterHolding("Augustów") { cardHeight -> Offset(0f, cardHeight * 1.2f) }

        val newOrder = listOf("bialystok", "augustow", "biala", "ojmiakon", "alain", "wierchojansk", "sanantonio")
        assertEquals(listOf(newOrder), reordered)
        // karty od razu w nowej kolejności, bez czekania na zapis
        val augustow = savedCard("Augustów").fetchSemanticsNode().boundsInRoot
        val bialystok = savedCard("Białystok").fetchSemanticsNode().boundsInRoot
        assertTrue(bialystok.top < augustow.top)
        assertTrue(opened.isEmpty())
        assertTrue(removed.isEmpty())
    }

    @Test
    fun `holding a card without moving it neither opens nor moves it`() {
        show(LocationsSampleStates.list)

        savedCard("Augustów").performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertTrue(opened.isEmpty())
        assertTrue(reordered.isEmpty())
    }

    @Test
    fun `lifted card cannot be swiped to the trash`() {
        show(LocationsSampleStates.list)

        dragAfterHolding("Białystok") { cardHeight -> Offset(cardHeight * 2.5f, 0f) }

        assertTrue(removed.isEmpty())
        savedCard("Białystok").assertExists()
    }

    @Test
    fun `screen readers can move a card one place up or down`() {
        show(LocationsSampleStates.list.copy(saved = LocationsSampleStates.saved.take(3)))
        fun actions(name: String) = savedCard(name).fetchSemanticsNode().config[SemanticsActions.CustomActions]

        assertEquals(listOf("Przenieś niżej", "Usuń"), actions("Augustów").map { it.label })
        assertEquals(listOf("Przenieś wyżej", "Przenieś niżej", "Usuń"), actions("Białystok").map { it.label })
        assertEquals(listOf("Przenieś wyżej", "Usuń"), actions("Biała Podlaska").map { it.label })

        composeRule.runOnUiThread { actions("Białystok").first { it.label == "Przenieś wyżej" }.action() }
        composeRule.runOnUiThread { actions("Augustów").first { it.label == "Przenieś niżej" }.action() }

        assertEquals(
            listOf(listOf("bialystok", "augustow", "biala"), listOf("bialystok", "augustow", "biala")),
            reordered,
        )
    }

    @Test
    fun `current location cannot be removed`() {
        show(LocationsSampleStates.list)

        composeRule.onNodeWithTag(LocationsTestTags.CURRENT_CARD).performTouchInput { swipeRight() }
        composeRule.waitForIdle()

        assertTrue(removed.isEmpty())
        composeRule.onNodeWithTag(LocationsTestTags.CURRENT_CARD).assertExists()
        val config = composeRule.onNodeWithTag(LocationsTestTags.CURRENT_CARD).fetchSemanticsNode().config
        assertTrue(SemanticsActions.CustomActions !in config)
    }

    @Test
    fun `removal is announced with a way back`() {
        show(LocationsSampleStates.removed)

        composeRule.onNodeWithText("Usunięto: Augustów").assertExists()
        composeRule.onNodeWithText("Cofnij").performClick()
        composeRule.waitForIdle()

        assertEquals(1, undoClicks)
        assertEquals(1, messagesShown)
    }

    @Test
    fun `removal message goes away by itself after four seconds without undoing`() {
        show(LocationsSampleStates.removed)

        composeRule.mainClock.advanceTimeBy(3_500)
        composeRule.onNodeWithText("Cofnij").assertExists()
        assertEquals(0, messagesShown)

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Cofnij").assertDoesNotExist()
        assertEquals(0, undoClicks)
        assertEquals(1, messagesShown)
    }

    @Test
    fun `missing permission offers to turn location on`() {
        show(LocationsSampleStates.permissionNeeded)

        composeRule.onNodeWithText("Zobacz pogodę tam, gdzie jesteś.").assertExists()
        composeRule.onNodeWithTag(LocationsTestTags.ENABLE_LOCATION).performClick()

        assertEquals(1, permissionRequests)
        composeRule.onNodeWithTag(LocationsTestTags.CURRENT_CARD).assertDoesNotExist()
    }

    @Test
    fun `approximate position is shown with a way to use the precise one`() {
        show(LocationsSampleStates.approximate)

        composeRule.onNodeWithTag(LocationsTestTags.CURRENT_CARD).assertExists()
        composeRule.onNodeWithText("Pozycja przybliżona — prognoza może dotyczyć punktu oddalonego o ok. 2 km.").assertExists()
        composeRule.onNodeWithTag(LocationsTestTags.USE_PRECISE).performClick()

        assertEquals(1, permissionRequests)
    }

    @Test
    fun `precise position has no approximation notice`() {
        show(LocationsSampleStates.list)

        composeRule.onNodeWithTag(LocationsTestTags.CURRENT_CARD).assertExists()
        composeRule.onNodeWithTag(LocationsTestTags.APPROXIMATE).assertDoesNotExist()
    }

    @Test
    fun `finding the position and failing to find it`() {
        show(LocationsSampleStates.locating)
        composeRule.onNodeWithTag(LocationsTestTags.LOCATING).assertExists()
        composeRule.onNodeWithText("Ustalam lokalizację…").assertExists()
    }

    @Test
    fun `position that cannot be found can be retried`() {
        show(LocationsSampleStates.locationUnavailable)

        composeRule.onNodeWithText("Nie udało się ustalić lokalizacji. Sprawdź, czy jest włączona w urządzeniu.").assertExists()
        composeRule.onNodeWithTag(LocationsTestTags.RETRY_LOCATION).performClick()

        assertEquals(1, refreshClicks)
    }

    @Test
    fun `location without a forecast shows only its name`() {
        show(LocationsSampleStates.withoutForecast)

        composeRule.onNodeWithTag(LocationsTestTags.SAVED_CARD).assertTextContains("Zakopane")
        composeRule.onNodeWithTag(LocationsTestTags.SAVED_CARD).assertTextContains("—")
        composeRule.onAllNodesWithTag(LocationsTestTags.SAVED_CARD).assertCountEquals(1)
    }

    @Test
    fun `empty list explains how to add a place`() {
        show(LocationsSampleStates.empty)

        composeRule.onNodeWithText("Dodaj miejscowość przyciskiem szukania.").assertExists()
        composeRule.onAllNodesWithTag(LocationsTestTags.SAVED_CARD).assertCountEquals(0)
    }

    @Test
    fun `hint for the empty list waits for the list to load`() {
        show(LocationsUiState())

        composeRule.onNodeWithText("Dodaj miejscowość przyciskiem szukania.").assertDoesNotExist()
        composeRule.onNodeWithText("Pogoda").assertExists()
    }

    @Test
    fun `failed refresh is announced once`() {
        show(LocationsSampleStates.refreshFailed)

        composeRule.onNodeWithText("Brak połączenia z siecią. Pokazuję wcześniej pobrane dane.").assertExists()
        composeRule.mainClock.advanceTimeBy(15_000)
        composeRule.waitForIdle()

        assertEquals(1, messagesShown)
    }

    @Test
    fun `denied permission is explained`() {
        show(LocationsSampleStates.permissionDenied)

        composeRule.onNodeWithText("Bez dostępu do lokalizacji nie da się pokazać pogody dla miejsca, w którym jesteś.").assertExists()
    }

    @Test
    fun `unavailable location card is disabled, shows no data, and cannot be opened`() {
        show(LocationsSampleStates.withUnavailable)

        val unavailable = savedCard("Ojmiakon")
        unavailable.assertIsNotEnabled()
        unavailable.assertTextContains("Brak danych")
        unavailable.assertTextContains("—")
        unavailable.performClick()
        assertTrue(opened.isEmpty())

        // Wspierana lokalizacja obok pozostaje klikalna.
        val supported = savedCard("Augustów")
        supported.assertIsEnabled()
        supported.performClick()
        assertEquals(listOf<Pair<String, Boolean?>>("augustow" to true), opened)

        // Nieobsługiwaną zapisaną lokalizację nadal można usunąć przesunięciem.
        unavailable.performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertEquals(listOf("ojmiakon"), removed)
    }
}
