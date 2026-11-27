package emsoft.weather

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.domain.model.CurrentLocationOutcome
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.feature.forecast.ui.ForecastTestTags
import emsoft.weather.feature.locations.ui.LocationsTestTags
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Start aplikacji: przy znanej aktualnej lokalizacji od jej szczegółów (z listą pod spodem),
 * w przeciwnym razie od listy. Aktywność rusza dopiero po przygotowaniu atrapy pozycji.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "pl-w450dp-h990dp")
class StartDestinationTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    @Inject
    lateinit var currentLocation: FakeCurrentLocationRepository

    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun closeActivity() {
        scenario?.close()
    }

    /** Uruchamia aplikację od zera po przygotowaniu zapamiętanej pozycji i wyniku jej ustalania. */
    private fun start(prepare: FakeCurrentLocationRepository.() -> Unit = {}): ActivityScenario<MainActivity> {
        hiltRule.inject()
        currentLocation.prepare()
        return ActivityScenario.launch(MainActivity::class.java).also { scenario = it }
    }

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Systemowe „wstecz" (przycisk albo gest). */
    private fun ActivityScenario<MainActivity>.pressBack() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    @Test
    fun `known current location opens its details and back leads to the list`() {
        val app = start { remembered = SampleLocations.current }

        waitForTag(ForecastTestTags.TEMPERATURE)
        composeRule.onNodeWithText("Białystok").assertExists()
        composeRule.onNodeWithTag(LocationsTestTags.SEARCH).assertDoesNotExist()

        app.pressBack()

        waitForTag(LocationsTestTags.SEARCH)
        composeRule.onNode(hasTestTag(LocationsTestTags.CURRENT_CARD) and hasText("Białystok")).assertExists()
        composeRule.onNode(hasTestTag(LocationsTestTags.SAVED_CARD) and hasText("Augustów")).assertExists()
    }

    @Test
    fun `without a current location the app starts on the list and stays there`() {
        start()

        // Lista sama ustala pozycję i pokazuje kartę aktualnej lokalizacji — start już jednak zapadł.
        waitForTag(LocationsTestTags.CURRENT_CARD)
        composeRule.onNodeWithTag(ForecastTestTags.TEMPERATURE).assertDoesNotExist()
    }

    @Test
    fun `without the location permission the remembered place does not open`() {
        start {
            remembered = SampleLocations.current
            nextOutcome = CurrentLocationOutcome.PermissionMissing
        }

        waitForTag(LocationsTestTags.ENABLE_LOCATION)
        composeRule.onNodeWithTag(ForecastTestTags.TEMPERATURE).assertDoesNotExist()
    }

    @Test
    fun `recreated activity keeps the screen the user is on`() {
        val app = start { remembered = SampleLocations.current }
        waitForTag(ForecastTestTags.TEMPERATURE)
        app.pressBack()
        waitForTag(LocationsTestTags.SEARCH)

        app.recreate()

        waitForTag(LocationsTestTags.SEARCH)
        composeRule.onNodeWithTag(ForecastTestTags.TEMPERATURE).assertDoesNotExist()
    }

    @Test
    fun `details follow the device when it is somewhere else than last time`() {
        val moved = SampleLocations.augustow.copy(id = LocationId.CURRENT)
        start {
            remembered = SampleLocations.current
            nextOutcome = CurrentLocationOutcome.Located(moved)
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Augustów").fetchSemanticsNodes().isNotEmpty()
        }
        waitForTag(ForecastTestTags.TEMPERATURE)
        composeRule.onNodeWithText("Białystok").assertDoesNotExist()
        // Pozycję ustalił start — lista się nie pokazała.
        assertEquals(1, currentLocation.refreshRequests.size)
    }
}
