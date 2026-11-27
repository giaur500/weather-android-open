package emsoft.weather

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.Module
import dagger.Provides
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import emsoft.weather.core.backend.TileHttpRule
import emsoft.weather.core.backend.TileHttpRulesProvider
import emsoft.weather.core.data.di.DataBindingsModule
import emsoft.weather.core.data.di.DataModule
import emsoft.weather.core.data.fake.FakeBackendRepository
import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.FakeForecastRepository
import emsoft.weather.core.data.fake.FakeLanguageProvider
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.FakeRadarMapRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.data.fake.SampleScenes
import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.repository.BackendRepository
import emsoft.weather.core.domain.repository.CurrentLocationRepository
import emsoft.weather.core.domain.repository.ForecastRepository
import emsoft.weather.core.domain.repository.LanguageProvider
import emsoft.weather.core.domain.repository.LocationRepository
import emsoft.weather.core.domain.repository.RadarMapRepository
import emsoft.weather.core.domain.repository.SettingsRepository
import emsoft.weather.core.location.LocationModule
import emsoft.weather.core.storage.di.StorageBindingsModule
import emsoft.weather.core.storage.di.StorageModule
import emsoft.weather.di.AppBackendsModule
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.feature.airquality.ui.AirQualityTestTags
import emsoft.weather.feature.daily.ui.DailyTestTags
import emsoft.weather.feature.forecast.ui.ForecastTestTags
import emsoft.weather.feature.locations.ui.LocationsTestTags
import emsoft.weather.feature.locations.ui.SearchTestTags
import emsoft.weather.feature.map.ui.MapTestTags
import emsoft.weather.feature.settings.ui.BackendConfigTestTags
import emsoft.weather.feature.settings.ui.SettingsTestTags
import emsoft.weather.feature.sun.ui.SunTestTags
import java.time.Clock
import java.time.Instant
import javax.inject.Singleton
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Test dymny całej aplikacji na atrapach: graf Hilt, nawigacja między wszystkimi ekranami
 * i przekazywanie argumentów (lokalizacja, dzień, miara). Bez sieci i bez emulatora.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "pl-w450dp-h990dp")
class NavigationSmokeTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun savedCard(text: String) = composeRule.onNode(hasTestTag(LocationsTestTags.SAVED_CARD) and hasText(text))

    /** Wpisuje zapytanie i zatwierdza je klawiszem „Szukaj" (bez czekania na przerwę w pisaniu). */
    private fun search(text: String) {
        waitForTag(SearchTestTags.QUERY)
        composeRule.onNodeWithTag(SearchTestTags.QUERY).performTextInput(text)
        composeRule.onNodeWithTag(SearchTestTags.QUERY).performImeAction()
        waitForTag(SearchTestTags.RESULT)
    }

    private fun waitForSavedCard(text: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag(LocationsTestTags.SAVED_CARD) and hasText(text))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `list shows the current and the saved locations with their weather`() {
        waitForTag(LocationsTestTags.CURRENT_CARD)

        composeRule.onNodeWithText("Pogoda").assertExists()
        composeRule.onNode(hasTestTag(LocationsTestTags.CURRENT_CARD) and hasText("Białystok")).assertExists()
        savedCard("Augustów").assertExists()
    }

    @Test
    fun `from the list through the details and a day down to a measure and back`() {
        waitForTag(LocationsTestTags.SAVED_CARD)
        savedCard("Augustów").performClick()

        // szczegóły wybranej lokalizacji
        waitForTag(ForecastTestTags.TEMPERATURE)
        composeRule.onNodeWithText("Augustów").assertExists()
        composeRule.onNodeWithText("Prognoza 15-dniowa").assertExists()

        // prognoza wielodniowa otwiera się na dniu z klikniętej kapsuły
        composeRule.onNode(hasTestTag(UiTestTags.DAY) and hasText("17.09")).performScrollTo().performClick()
        waitForTag(DailyTestTags.DATE)
        composeRule.onNodeWithTag(DailyTestTags.DATE).assertTextEquals("17 września")
        composeRule.onNodeWithTag(DailyTestTags.LOCATION).assertTextEquals("Augustów")
        composeRule.onNode(hasTestTag(UiTestTags.DAY) and hasText("17.09")).assertIsSelected()

        // ekran godzinowy miary z kafelka tego dnia
        composeRule.onNodeWithTag(UiTestTags.TILE_WIND).performScrollTo().performClick()
        waitForTag(UiTestTags.METRIC_SUMMARY)
        composeRule.onNodeWithText("Wiatr").assertExists()
        composeRule.onNodeWithText("Najwyższa wartość · czw., 17 wrz").assertExists()

        // powrót po kolei: dzień, szczegóły, lista
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForTag(DailyTestTags.DATE)
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForTag(ForecastTestTags.TEMPERATURE)
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForTag(LocationsTestTags.SEARCH)
    }

    @Test
    fun `alerts colour the list card and share one card with a pager on the details`() {
        waitForSavedCard("Trzy ostrzeżenia")
        savedCard("Trzy ostrzeżenia")
            .assert(hasText("Ostrzeżenie przed silnym wiatrem", substring = true))
            .assert(hasText("+2", substring = true))

        savedCard("Trzy ostrzeżenia").performClick()

        waitForTag(UiTestTags.ALERT_CARD)
        composeRule.onNodeWithTag(UiTestTags.ALERT_COUNTER).assertTextEquals("1/3")
        composeRule.onNodeWithTag(UiTestTags.ALERT_VALIDITY)
            .assert(hasText("Od: ", substring = true))
            .assert(hasText("Do: ", substring = true))
        // treść dopiero po „Więcej”; tylko po angielsku i włosku — telefon po polsku pokazuje angielską
        composeRule.onNodeWithText("Strong winds expected", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.ALERT_PAGE).performClick()
        composeRule.onNodeWithText("Strong winds expected", substring = true).assertExists()
        composeRule.onNodeWithText("Previsti venti forti", substring = true).assertDoesNotExist()

        composeRule.onNodeWithTag(UiTestTags.ALERT_NEXT).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(UiTestTags.ALERT_COUNTER).assertTextEquals("2/3")
    }

    @Test
    fun `air quality tile opens the current conditions and back returns to the details`() {
        waitForTag(LocationsTestTags.SAVED_CARD)
        savedCard("Augustów").performClick()
        waitForTag(ForecastTestTags.TEMPERATURE)

        composeRule.onNodeWithTag(UiTestTags.CONTENT).performScrollToNode(hasTestTag(UiTestTags.TILE_AIR_QUALITY))
        composeRule.onNodeWithTag(UiTestTags.TILE_AIR_QUALITY).performClick()

        waitForTag(AirQualityTestTags.CARD)
        composeRule.onNodeWithText("Obecne warunki").assertExists()
        composeRule.onNodeWithTag(AirQualityTestTags.HEADLINE).assertTextEquals("Dobra jakość powietrza")
        composeRule.onNodeWithTag(AirQualityTestTags.POLLUTANT).assertTextEquals("Główne zanieczyszczenie: O3")
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForTag(UiTestTags.TILE_AIR_QUALITY)
    }

    @Test
    fun `weather map card opens the full precipitation map and back returns to the details`() {
        waitForTag(LocationsTestTags.SAVED_CARD)
        savedCard("Augustów").performClick()
        waitForTag(ForecastTestTags.TEMPERATURE)

        composeRule.onNodeWithTag(UiTestTags.CONTENT).performScrollToNode(hasTestTag(ForecastTestTags.MAP_CARD))
        composeRule.onNodeWithText("Mapa pogody").assertExists()
        composeRule.onNodeWithTag(ForecastTestTags.MAP_CARD).performClick()

        waitForTag(MapTestTags.TIMELINE_TIME)
        composeRule.onNodeWithTag(MapTestTags.layerChip(WeatherMapLayer.PRECIPITATION)).assertIsSelected()
        composeRule.onNodeWithTag(MapTestTags.SURFACE).assertExists()
        composeRule.onNodeWithTag(MapTestTags.LEGEND_PILL).performClick()
        composeRule.onNodeWithText("Deszcz (mm/godz.)").assertExists()

        // Przełączenie na warstwę temperatury aktualizuje legendę w tym samym panelu
        composeRule.onNodeWithTag(MapTestTags.LAYER_SWITCHER)
            .performScrollToNode(hasTestTag(MapTestTags.layerChip(WeatherMapLayer.TEMPERATURE)))
        composeRule.onNodeWithTag(MapTestTags.layerChip(WeatherMapLayer.TEMPERATURE)).performClick()
        composeRule.onNodeWithText("Temperatura (°C)").assertExists()

        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForTag(ForecastTestTags.MAP_CARD)
    }

    @Test
    fun `tile on the details opens the measure for the coming day`() {
        waitForTag(LocationsTestTags.SAVED_CARD)
        savedCard("Augustów").performClick()
        waitForTag(ForecastTestTags.TEMPERATURE)

        composeRule.onNodeWithTag(UiTestTags.CONTENT).performScrollToNode(hasTestTag(UiTestTags.TILE_PRESSURE))
        composeRule.onNodeWithTag(UiTestTags.TILE_PRESSURE).performClick()

        waitForTag(UiTestTags.METRIC_SUMMARY)
        composeRule.onNodeWithText("Ciśnienie").assertExists()
        composeRule.onNodeWithText("Obecne warunki").assertExists()
        composeRule.onAllNodesWithTag(UiTestTags.METRIC_HOUR).onFirst().assertExists()
    }

    @Test
    fun `sun tile opens the sunrise and sunset screen for today and for a chosen day`() {
        waitForTag(LocationsTestTags.SAVED_CARD)
        savedCard("Augustów").performClick()
        waitForTag(ForecastTestTags.TEMPERATURE)

        // z ekranu szczegółów: dzień bieżący, bez daty w nagłówku
        composeRule.onNodeWithTag(UiTestTags.CONTENT).performScrollToNode(hasTestTag(UiTestTags.TILE_SUN))
        composeRule.onNodeWithTag(UiTestTags.TILE_SUN).performClick()
        waitForTag(SunTestTags.CARD)
        composeRule.onNodeWithText("Wschód i zachód słońca").assertExists()
        composeRule.onAllNodesWithTag(SunTestTags.TIME).assertCountEquals(5)
        composeRule.onNode(hasTestTag(SunTestTags.TIME) and hasText("Świt")).assertTextContains("06:26")
        composeRule.onNode(hasTestTag(SunTestTags.TIME) and hasText("Zmierzch")).assertTextContains("17:59")
        composeRule.onNodeWithText("17 września").assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForTag(UiTestTags.TILE_SUN)

        // z prognozy wielodniowej: wybrany dzień
        composeRule.onNodeWithTag(UiTestTags.CONTENT).performScrollToNode(hasTestTag(ForecastTestTags.DAYS_CARD))
        composeRule.onNode(hasTestTag(UiTestTags.DAY) and hasText("17.09")).performScrollTo().performClick()
        waitForTag(DailyTestTags.DATE)
        composeRule.onNodeWithTag(UiTestTags.TILE_SUN).performScrollTo().performClick()
        waitForTag(SunTestTags.CARD)
        composeRule.onNodeWithText("17 września").assertExists()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForTag(DailyTestTags.DATE)
    }

    @Test
    fun `tapping a found place shows its forecast without adding it to the list`() {
        waitForTag(LocationsTestTags.SEARCH)
        composeRule.onNodeWithTag(LocationsTestTags.SEARCH).performClick()
        search("zakopane")

        composeRule.onNodeWithTag(SearchTestTags.RESULT).performClick()

        // prognoza zastępuje wyszukiwarkę; „wstecz" wraca prosto do listy
        waitForTag(ForecastTestTags.TEMPERATURE)
        composeRule.onNodeWithText("Zakopane").assertExists()
        composeRule.onNodeWithTag(ForecastTestTags.SAVE).assertExists()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()

        waitForTag(LocationsTestTags.SEARCH)
        composeRule.onNodeWithTag(SearchTestTags.QUERY).assertDoesNotExist()
        savedCard("Augustów").assertExists()
        savedCard("Zakopane").assertDoesNotExist()
    }

    @Test
    fun `system back from a found place goes to the list as well`() {
        waitForTag(LocationsTestTags.SEARCH)
        composeRule.onNodeWithTag(LocationsTestTags.SEARCH).performClick()
        search("zakopane")
        composeRule.onNodeWithTag(SearchTestTags.RESULT).performClick()
        waitForTag(ForecastTestTags.TEMPERATURE)

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

        waitForTag(LocationsTestTags.SEARCH)
        composeRule.onNodeWithTag(SearchTestTags.QUERY).assertDoesNotExist()
        savedCard("Augustów").assertExists()
    }

    @Test
    fun `save on the details of a found place adds it to the list like the plus`() {
        waitForTag(LocationsTestTags.SEARCH)
        composeRule.onNodeWithTag(LocationsTestTags.SEARCH).performClick()
        search("zakopane")
        composeRule.onNodeWithTag(SearchTestTags.RESULT).performClick()
        waitForTag(ForecastTestTags.SAVE)

        composeRule.onNodeWithTag(ForecastTestTags.SAVE).performClick()

        // przycisk zamienia się w znaczek; „wstecz" prowadzi na listę, już z tą miejscowością
        waitForTag(ForecastTestTags.SAVED)
        composeRule.onNodeWithTag(ForecastTestTags.SAVE).assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForSavedCard("Zakopane")
        assertTrue(top("Augustów") < top("Zakopane"))

        // otwarte z listy — nie ma czego zapisywać
        savedCard("Zakopane").performClick()
        waitForTag(ForecastTestTags.TEMPERATURE)
        composeRule.onNodeWithTag(ForecastTestTags.SAVE).assertDoesNotExist()
        composeRule.onNodeWithTag(ForecastTestTags.SAVED).assertDoesNotExist()
    }

    @Test
    fun `plus next to a found place adds it to the list`() {
        waitForTag(LocationsTestTags.SEARCH)
        composeRule.onNodeWithTag(LocationsTestTags.SEARCH).performClick()
        search("zakopane")

        composeRule.onNodeWithTag(SearchTestTags.ADD).performClick()

        // zostajemy w wyszukiwarce, a przycisk zamienia się w znaczek
        waitForTag(SearchTestTags.ADDED)
        composeRule.onNodeWithTag(SearchTestTags.ADD).assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()

        waitForTag(LocationsTestTags.SEARCH)
        waitForSavedCard("Zakopane")
        savedCard("Augustów").assertExists()
    }

    @Test
    fun `swiping a saved place away removes it and undo brings it back`() {
        waitForTag(LocationsTestTags.SAVED_CARD)

        savedCard("Augustów").performTouchInput { swipeRight() }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText("Usunięto: Augustów")).fetchSemanticsNodes().isNotEmpty()
        }
        savedCard("Augustów").assertDoesNotExist()

        composeRule.onNodeWithText("Cofnij").performClick()
        waitForSavedCard("Augustów")
    }

    @Test
    fun `saved places can be put in a different order`() {
        waitForTag(LocationsTestTags.SEARCH)
        composeRule.onNodeWithTag(LocationsTestTags.SEARCH).performClick()
        search("zakopane")
        composeRule.onNodeWithTag(SearchTestTags.ADD).performClick()
        waitForTag(SearchTestTags.ADDED)
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForSavedCard("Zakopane")
        // nowa na końcu, pod wzornikiem ostrzeżeń
        val above = "Trzy ostrzeżenia"
        assertTrue(top(above) < top("Zakopane"))

        // czynność czytnika ekranu — odpowiednik przeciągnięcia karty o jedno miejsce
        val actions = savedCard("Zakopane").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        composeRule.runOnUiThread { actions.first { it.label == "Przenieś wyżej" }.action() }
        composeRule.waitUntil(timeoutMillis = 5_000) { top("Zakopane") < top(above) }

        // kolejność zostaje zapisana, a nie tylko pokazana
        composeRule.onNodeWithTag(LocationsTestTags.SETTINGS).performClick()
        waitForTag(SettingsTestTags.UNITS_IMPERIAL)
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForSavedCard("Augustów")
        assertTrue(top("Augustów") < top("Zakopane") && top("Zakopane") < top(above))
    }

    private fun top(name: String) = savedCard(name).fetchSemanticsNode().boundsInRoot.top

    @Test
    fun `theme and scale chosen in settings apply to the whole app and are kept`() {
        waitForTag(LocationsTestTags.SEARCH)
        val searchWidth = composeRule.onNodeWithTag(LocationsTestTags.SEARCH).fetchSemanticsNode().size.width
        composeRule.onNodeWithTag(LocationsTestTags.SETTINGS).performClick()

        waitForTag(SettingsTestTags.THEME_DARK)
        composeRule.onNodeWithTag(SettingsTestTags.THEME_DARK).performScrollTo().performClick()
        composeRule.onNodeWithTag(SettingsTestTags.SCALE).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.5f) }
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()

        // cały interfejs jest półtora raza większy — także przycisk szukania na liście
        waitForTag(LocationsTestTags.SEARCH)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            val width = composeRule.onNodeWithTag(LocationsTestTags.SEARCH).fetchSemanticsNode().size.width
            kotlin.math.abs(width - searchWidth * 1.5f) <= 2f
        }

        // wybory zostają po powrocie do ustawień
        composeRule.onNodeWithTag(LocationsTestTags.SETTINGS).performClick()
        waitForTag(SettingsTestTags.THEME_DARK)
        composeRule.onNodeWithTag(SettingsTestTags.THEME_DARK).performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.SCALE_VALUE).performScrollTo().assertTextEquals("150%")
    }

    @Test
    fun `settings open from the list and remember the choice`() {
        waitForTag(LocationsTestTags.SETTINGS)
        composeRule.onNodeWithTag(LocationsTestTags.SETTINGS).performClick()

        waitForTag(SettingsTestTags.UNITS_IMPERIAL)
        composeRule.onNodeWithText("Ustawienia").assertExists()
        composeRule.onNodeWithTag(SettingsTestTags.UNITS_IMPERIAL).performClick()
        composeRule.onNodeWithTag(SettingsTestTags.UNITS_IMPERIAL).assertIsSelected()

        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        waitForTag(LocationsTestTags.SAVED_CARD)
        // przykładowe 22 °C z obserwacji to 72 °F
        waitForSavedCard("72°")
    }

    @Test
    fun `settings lists data sources and configure opens the provider form`() {
        waitForTag(LocationsTestTags.SETTINGS)
        composeRule.onNodeWithTag(LocationsTestTags.SETTINGS).performClick()

        waitForTag(SettingsTestTags.backendRow("demo"))
        composeRule.onNodeWithTag(SettingsTestTags.backendRow("demo")).assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.backendConfigure("demo")).assertIsNotEnabled()
        composeRule.onNodeWithTag(SettingsTestTags.backendConfigure("custom")).performScrollTo().assertIsEnabled().performClick()

        // Osobny ekran konfiguracji dostawcy z domyślnym kluczem i zapisem wracającym do Ustawień
        waitForTag(BackendConfigTestTags.SAVE)
        composeRule.onNodeWithText("Custom Provider").assertExists()
        composeRule.onNodeWithTag(BackendConfigTestTags.field("api_key")).performTextReplacement("user-own-key")
        composeRule.onNodeWithTag(BackendConfigTestTags.SAVE).performScrollTo().performClick()

        waitForTag(SettingsTestTags.backendRow("custom"))
        composeRule.onNodeWithTag(SettingsTestTags.backendRow("custom")).performScrollTo().performClick()
        composeRule.onNodeWithTag(SettingsTestTags.backendRow("custom")).assertIsSelected()
    }
}

/**
 * Wiązania testowe zamiast demonstracyjnych: bez udawanego opóźnienia, jedna zapisana lokalizacja
 * i stała przykładowa prognoza (wtorek 15 września 2026, 13:31). Aktualna lokalizacja nie jest
 * zapamiętana (aplikacja startuje od listy, a ta ustala pozycję); atrapa jest dostępna pod własnym
 * typem, żeby testy startu mogły ją przygotować przed uruchomieniem aktywności.
 */
@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [
        DataBindingsModule::class,
        DataModule::class,
        StorageBindingsModule::class,
        StorageModule::class,
        LocationModule::class,
        AppBackendsModule::class,
    ],
)
object SmokeTestDataModule {
    @Provides
    @Singleton
    fun forecastRepository(): ForecastRepository = FakeForecastRepository().apply {
        // Wzorniki demo (np. ostrzeżenia) „na teraz” — ich ostrzeżenia liczą czas od obserwacji;
        // reszta jak dotąd: prognoza ze stałą datą.
        remoteForecast = { query ->
            if (SampleScenes.profileFor(query.location.id) != null) {
                SampleForecasts.forLocation(query.location, Instant.now())
            } else {
                SampleForecasts.forecast()
            }
        }
    }

    @Provides
    @Singleton
    fun locationRepository(): LocationRepository = FakeLocationRepository(saved = listOf(SampleLocations.augustow, THREE_ALERTS))

    /** Wzornik z trzema obowiązującymi ostrzeżeniami (jak w Toskanii 19.11.2026). */
    val THREE_ALERTS = SampleScenes.extras.first { it.location.id.value == "demo-alerts-three" }.location

    @Provides
    @Singleton
    fun fakeCurrentLocationRepository(): FakeCurrentLocationRepository = FakeCurrentLocationRepository()

    @Provides
    fun currentLocationRepository(fake: FakeCurrentLocationRepository): CurrentLocationRepository = fake

    @Provides
    @Singleton
    fun settingsRepository(): SettingsRepository = FakeSettingsRepository()

    @Provides
    @Singleton
    fun languageProvider(): LanguageProvider = FakeLanguageProvider()

    @Provides
    @Singleton
    fun radarMapRepository(clock: Clock): RadarMapRepository = FakeRadarMapRepository(clock = clock)

    @Provides
    @Singleton
    fun backendRepository(): BackendRepository = FakeBackendRepository(
        descriptors = listOf(
            FakeBackendRepository.DEFAULT_DESCRIPTOR,
            BackendDescriptor(
                id = BackendId("custom"),
                displayName = "Custom Provider",
                attribution = BackendAttribution("Custom Provider", "https://custom.example"),
                capabilities = FakeBackendRepository.DEFAULT_DESCRIPTOR.capabilities,
                configSchema = BackendConfigSchema(
                    fields = listOf(
                        ConfigField.Text(
                            key = "api_key",
                            label = LocalizedText.of("API key", "Klucz API"),
                            defaultValue = "default-smoke-key",
                            required = true,
                            secret = true,
                        ),
                    ),
                ),
            ),
        ),
        connectionTestSupported = setOf(BackendId("custom")),
    )

    @Provides
    @Singleton
    fun tileHttpRulesProvider(): TileHttpRulesProvider = TileHttpRulesProvider {
        listOf(TileHttpRule(hostSuffixes = setOf("demo.invalid"), shortCircuitNoContent = true))
    }

    @Provides
    fun clock(): Clock = Clock.systemUTC()
}
