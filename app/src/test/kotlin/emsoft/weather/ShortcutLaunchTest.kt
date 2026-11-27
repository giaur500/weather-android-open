package emsoft.weather

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.feature.daily.ui.DailyTestTags
import emsoft.weather.feature.forecast.ui.ForecastTestTags
import emsoft.weather.feature.locations.ui.LocationsTestTags
import emsoft.weather.shortcuts.LocationShortcuts
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertSame
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Skrót ikony aplikacji otwiera szczegóły wybranej lokalizacji z listą pod spodem — na zimno i gdy
 * aplikacja już działa (ta sama aktywność, cały stos zastąpiony). Aktualna lokalizacja jest znana,
 * żeby było widać, że skrót ją pomija.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "pl-w450dp-h990dp")
class ShortcutLaunchTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    @Inject
    lateinit var currentLocation: FakeCurrentLocationRepository

    @Inject
    lateinit var shortcuts: LocationShortcuts

    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun closeActivity() {
        scenario?.close()
    }

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun shortcutTo(id: LocationId): Intent = LocationShortcuts.intentFor(context, id)

    /**
     * Uruchamia aplikację od zera intencją [intent] przy zapamiętanej aktualnej lokalizacji;
     * [prepare] działa po wstrzyknięciu zależności, a przed startem aktywności.
     */
    private fun launch(intent: Intent? = null, prepare: () -> Unit = {}): ActivityScenario<MainActivity> {
        hiltRule.inject()
        currentLocation.remembered = SampleLocations.current
        prepare()
        val app = if (intent == null) {
            ActivityScenario.launch(MainActivity::class.java)
        } else {
            ActivityScenario.launch<MainActivity>(intent)
        }
        return app.also { scenario = it }
    }

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun ActivityScenario<MainActivity>.pressBack() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    private fun ActivityScenario<MainActivity>.activity(): Activity {
        var activity: Activity? = null
        onActivity { activity = it }
        return checkNotNull(activity)
    }

    private fun assertOnList() {
        waitForTag(LocationsTestTags.SEARCH)
        composeRule.onNode(hasTestTag(LocationsTestTags.SAVED_CARD) and hasText("Augustów")).assertExists()
        composeRule.onNodeWithTag(ForecastTestTags.TEMPERATURE).assertDoesNotExist()
    }

    @Test
    fun `a shortcut opens the chosen place, not the current one, and back leads to the list`() {
        val app = launch(shortcutTo(SampleLocations.augustow.id))

        waitForTag(ForecastTestTags.TEMPERATURE)
        composeRule.onNodeWithText("Augustów").assertExists()
        composeRule.onNodeWithText("Białystok").assertDoesNotExist()
        composeRule.onNodeWithTag(LocationsTestTags.SEARCH).assertDoesNotExist()

        app.pressBack()
        assertOnList()
    }

    @Test
    fun `a shortcut to a place no longer on the list opens the list and disappears`() {
        launch(shortcutTo(SampleLocations.warszawa.id)) {
            shortcuts.sync(listOf(SampleLocations.augustow, SampleLocations.warszawa))
        }

        assertOnList()
        val left = ShortcutManagerCompat.getDynamicShortcuts(context).map { it.id }
        assertFalse("location:" + SampleLocations.warszawa.id.value in left, "skrót do lokalizacji spoza listy znika")
    }

    @Test
    fun `reopening a shortcut task from recents is an ordinary start`() {
        launch(shortcutTo(SampleLocations.augustow.id).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))

        waitForTag(ForecastTestTags.TEMPERATURE)
        waitForText("Białystok")
    }

    @Test
    fun `a shortcut tapped while the app runs replaces the whole stack in the same activity`() {
        val app = launch()
        waitForText("Białystok")
        waitForTag(ForecastTestTags.TEMPERATURE)
        composeRule.onNode(hasTestTag(UiTestTags.DAY) and hasText("17.09")).performScrollTo().performClick()
        waitForTag(DailyTestTags.DATE)
        val before = app.activity()

        app.onActivity {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, shortcutTo(SampleLocations.augustow.id))
        }

        waitForText("Augustów")
        waitForTag(ForecastTestTags.TEMPERATURE)
        composeRule.onNodeWithTag(DailyTestTags.DATE).assertDoesNotExist()
        composeRule.onNodeWithText("Białystok").assertDoesNotExist()
        assertSame(before, app.activity(), "ta sama aktywność — bez nowej instancji")

        app.pressBack()
        assertOnList()

        // Obrót ekranu nie podmienia stosu drugi raz: lista zostaje listą. (Obrót na lista, bo
        // animowane niebo szczegółów nie pozwala Robolectricowi doczekać się bezczynności).
        app.recreate()
        assertOnList()
    }
}
