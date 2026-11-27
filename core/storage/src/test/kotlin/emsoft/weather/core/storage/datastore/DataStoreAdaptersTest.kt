package emsoft.weather.core.storage.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import emsoft.weather.core.data.store.SavedLocations
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.ThemeMode
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.UserSettings
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** Adaptery DataStore na prawdziwym pliku w katalogu tymczasowym (czysty JVM, bez Androida). */
class DataStoreAdaptersTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val file: File by lazy { File(temporaryFolder.root, "weather_state.json") }

    private val augustow = Location(
        id = LocationId("a"),
        name = "Augustów",
        geocode = Geocode(53.843, 22.982),
        address = "Augustów, Powiat Augustowski, województwo podlaskie, Polska",
        adminDistrict = "województwo podlaskie",
        country = "Polska",
        countryCode = "PL",
        timeZone = "Europe/Warsaw",
        providerKeys = mapOf("custom:demo@1.0.0" to "pl-augustow"),
    )
    private val warszawa = Location(LocationId("w"), "Warszawa", Geocode(52.23, 21.01))
    private val openMeteo = BackendId("openmeteo")
    private val demo = BackendId("custom:demo@1.0.0")

    private fun open(scope: CoroutineScope): DataStore<StoredState> = DataStoreFactory.create(
        serializer = StoredStateSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler { StoredState() },
        scope = scope,
        produceFile = { file },
    )

    /** Otwiera magazyn, wykonuje [block] i zamyka go — jak jedno uruchomienie aplikacji. */
    private suspend fun TestScope.session(block: suspend (DataStore<StoredState>) -> Unit) {
        val scope = CoroutineScope(backgroundScope.coroutineContext + Job())
        try {
            block(open(scope))
        } finally {
            scope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test
    fun `settings start with defaults and survive a restart`() = runTest {
        val changed = UserSettings(
            hourlyRange = HourlyRange.DAYS_3,
            unitSystem = UnitSystem.IMPERIAL,
            themeMode = ThemeMode.DARK,
            uiScale = 1.2f,
            activeBackendId = "demo",
        )

        session { store ->
            val settings = DataStoreSettingsRepository(store)
            assertEquals(UserSettings(), settings.settings.first())
            settings.update { changed }
            assertEquals(changed, settings.settings.first())
        }
        session { store ->
            assertEquals(changed, DataStoreSettingsRepository(store).settings.first())
        }
    }

    @Test
    fun `unknown stored values fall back to defaults`() = runTest {
        file.writeText(
            """{"settings":{"hourlyRange":"99day","unitSystem":"KELVIN","quarterLeadHours":-3,"languageTag":"de-DE",
               "themeMode":"PURPLE","uiScale":9.5},"future":1}""",
        )

        session { store ->
            assertEquals(
                UserSettings(hourlyRange = HourlyRange.DAYS_15, unitSystem = null, themeMode = ThemeMode.SYSTEM, uiScale = 1.5f),
                DataStoreSettingsRepository(store).settings.first(),
            )
        }
    }

    @Test
    fun `saved current and viewed locations with providerKeys survive a restart`() = runTest {
        val current = warszawa.copy(id = LocationId.CURRENT)

        session { store ->
            val locations = DataStoreSavedLocationsStore(store)
            assertEquals(SavedLocations(), locations.state.first())
            locations.update {
                SavedLocations(listOf(augustow), current = current, currentLanguageTag = "pl-PL", viewed = warszawa)
            }
        }
        session { store ->
            assertEquals(
                SavedLocations(listOf(augustow), current = current, currentLanguageTag = "pl-PL", viewed = warszawa),
                DataStoreSavedLocationsStore(store).state.first(),
            )
        }
    }

    @Test
    fun `file written by an older version migrates hourlyRange and ignores unknown keys`() = runTest {
        file.writeText(
            """{"settings":{"hourlyRange":"2day","quarterLeadHours":1},"locations":[{"id":"a","name":"Augustów",
               "latitude":53.843,"longitude":22.982}],"selectedLocationId":"a"}""",
        )

        session { store ->
            assertEquals(listOf("Augustów"), DataStoreSavedLocationsStore(store).state.first().locations.map { it.name })
            assertEquals(HourlyRange.DAYS_2, DataStoreSettingsRepository(store).settings.first().hourlyRange)
        }
    }

    @Test
    fun `backend configs and runtime states are isolated per backend and survive restart`() = runTest {
        session { store ->
            val configs = DataStoreBackendConfigStore(store)
            val states = DataStoreBackendStateStore(store)
            DataStoreSavedLocationsStore(store).update { SavedLocations(listOf(augustow)) }

            configs.write(openMeteo, mapOf("model" to "best_match", "timeout" to "15"))
            configs.write(demo, mapOf("mode" to "fast"))
            states.write(openMeteo, "session_token", "0123456789abcdef")
            states.write(demo, "token:a", "demo-token")

            assertEquals(mapOf("model" to "best_match", "timeout" to "15"), configs.read(openMeteo))
            assertEquals(mapOf("mode" to "fast"), configs.read(demo))
            assertEquals("0123456789abcdef", states.read(openMeteo, "session_token"))
            assertEquals("demo-token", states.read(demo, "token:a"))
        }
        session { store ->
            val configs = DataStoreBackendConfigStore(store)
            val states = DataStoreBackendStateStore(store)
            assertEquals(mapOf("model" to "best_match", "timeout" to "15"), configs.read(openMeteo))
            assertEquals(mapOf("mode" to "fast"), configs.read(demo))
            assertEquals("0123456789abcdef", states.read(openMeteo, "session_token"))
            assertEquals("demo-token", states.read(demo, "token:a"))
            assertEquals(listOf(augustow), DataStoreSavedLocationsStore(store).state.first().locations)

            configs.clear(openMeteo)
            assertEquals(emptyMap(), configs.read(openMeteo))
            assertEquals(mapOf("mode" to "fast"), configs.read(demo))

            states.clearAll(demo)
            assertNull(states.read(demo, "token:a"))
            assertEquals("0123456789abcdef", states.read(openMeteo, "session_token"))
        }
    }

    @Test
    fun `corrupted file is replaced with defaults`() = runTest {
        file.writeText("to nie jest JSON {{{")

        session { store ->
            assertEquals(UserSettings(), DataStoreSettingsRepository(store).settings.first())
            assertEquals(SavedLocations(), DataStoreSavedLocationsStore(store).state.first())
        }
    }
}
