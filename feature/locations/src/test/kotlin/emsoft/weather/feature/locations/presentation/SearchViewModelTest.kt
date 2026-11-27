package emsoft.weather.feature.locations.presentation

import emsoft.weather.core.data.fake.FakeLanguageProvider
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.usecase.ForecastQueryFactory
import emsoft.weather.core.domain.usecase.SearchLocationsUseCase
import emsoft.weather.core.testing.MainDispatcherRule
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.model.ErrorKind
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** Wyszukiwarka na atrapie repozytorium lokalizacji — bez sieci, z wirtualnym czasem. */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var locations = FakeLocationRepository()

    private fun viewModel(deviceLocale: String = "pl-PL") = SearchViewModel(
        searchLocations = SearchLocationsUseCase(locations, ForecastQueryFactory(FakeLanguageProvider())),
        locationRepository = locations,
        deviceFormat = { DeviceFormat(Locale.forLanguageTag(deviceLocale), is24Hour = true) },
    )

    private val queries get() = locations.searchRequests.map { it.first }

    private fun SearchViewModel.found() = assertIs<SearchResultsUi.Found>(uiState.value.results).items

    @Test
    fun `starts idle`() {
        assertEquals(SearchUiState(), viewModel().uiState.value)
    }

    @Test
    fun `searches after a pause in typing`() = runTest {
        val viewModel = viewModel()

        viewModel.onQueryChange("zakop")
        assertEquals("zakop", viewModel.uiState.value.query)
        assertEquals(SearchResultsUi.Idle, viewModel.uiState.value.results)
        advanceTimeBy(399)
        assertTrue(queries.isEmpty())

        advanceTimeBy(2)

        assertEquals(listOf("zakop"), queries)
        assertEquals(listOf(SearchResultUi(SampleLocations.zakopane.id.value, "Zakopane")), viewModel.found())
    }

    @Test
    fun `places at home are named plainly and foreign ones with region and country`() = runTest {
        val viewModel = viewModel()

        viewModel.onQueryChange("ojmiakon")
        advanceTimeBy(401)
        assertEquals(listOf("Ojmiakon, Jakucja, Rosja"), viewModel.found().map { it.title })

        // to samo miejsce widziane z urządzenia ustawionego na inny kraj
        val abroad = viewModel(deviceLocale = "en-US")
        abroad.onQueryChange("zakop")
        advanceTimeBy(401)
        assertEquals(listOf("Zakopane, województwo małopolskie, Polska"), abroad.found().map { it.title })
    }

    @Test
    fun `places with the same name are told apart by region`() = runTest {
        val viewModel = viewModel()

        viewModel.onQueryChange("augus")
        advanceTimeBy(401)

        assertEquals(
            listOf("Augustów, województwo podlaskie", "Augustów, województwo łódzkie"),
            viewModel.found().map { it.title },
        )
    }

    @Test
    fun `when region does not tell places apart the full address does`() = runTest {
        fun village(id: String, county: String) = Location(
            id = LocationId(id),
            name = "Nowa Wieś",
            geocode = Geocode(53.0, 22.0),
            address = "Nowa Wieś, $county, województwo podlaskie, Polska",
            adminDistrict = "województwo podlaskie",
            country = "Polska",
            countryCode = "PL",
        )
        locations = FakeLocationRepository(searchable = listOf(village("a", "Powiat Suwalski"), village("b", "Powiat Ełcki")))
        val viewModel = viewModel()

        viewModel.onQueryChange("nowa")
        advanceTimeBy(401)

        assertEquals(
            listOf(
                "Nowa Wieś, Powiat Suwalski, województwo podlaskie, Polska",
                "Nowa Wieś, Powiat Ełcki, województwo podlaskie, Polska",
            ),
            viewModel.found().map { it.title },
        )
    }

    @Test
    fun `only the last text of quick typing is searched`() = runTest {
        val viewModel = viewModel()

        "zakop".forEachIndexed { index, _ ->
            viewModel.onQueryChange("zakop".take(index + 1))
            advanceTimeBy(100)
        }
        advanceTimeBy(400)

        assertEquals(listOf("zakop"), queries)
    }

    @Test
    fun `too short text is not searched`() = runTest {
        val viewModel = viewModel()

        viewModel.onQueryChange("a")
        viewModel.onQueryChange("  a ")
        advanceTimeBy(1_000)

        assertTrue(queries.isEmpty())
        assertEquals(SearchResultsUi.Idle, viewModel.uiState.value.results)
    }

    @Test
    fun `search key does not wait`() = runTest {
        val viewModel = viewModel()
        viewModel.onQueryChange("warsz")

        viewModel.onSearch()
        advanceTimeBy(1)

        assertEquals(listOf("warsz"), queries)
        advanceTimeBy(1_000)
        assertEquals(1, queries.size)
    }

    @Test
    fun `searching is visible while the service answers`() = runTest {
        val gate = CompletableDeferred<Unit>()
        locations.searchGate = gate
        val viewModel = viewModel()
        viewModel.onQueryChange("augus")
        advanceTimeBy(401)
        assertEquals(SearchResultsUi.Searching, viewModel.uiState.value.results)

        gate.complete(Unit)
        advanceTimeBy(1)

        assertIs<SearchResultsUi.Found>(viewModel.uiState.value.results)
    }

    @Test
    fun `unknown place is said plainly`() = runTest {
        val viewModel = viewModel()

        viewModel.onQueryChange(" qwerty ")
        advanceTimeBy(401)

        assertEquals(SearchResultsUi.Empty("qwerty"), viewModel.uiState.value.results)
    }

    @Test
    fun `failure can be retried`() = runTest {
        locations.searchError = WeatherError.NoConnection
        val viewModel = viewModel()
        viewModel.onQueryChange("augus")
        advanceTimeBy(401)
        assertEquals(SearchResultsUi.Failed(ErrorKind.NO_CONNECTION), viewModel.uiState.value.results)

        locations.searchError = null
        viewModel.onSearch()
        advanceTimeBy(1)

        assertIs<SearchResultsUi.Found>(viewModel.uiState.value.results)
    }

    @Test
    fun `clearing the text clears the results and cancels the search`() = runTest {
        val viewModel = viewModel()
        viewModel.onQueryChange("augus")
        advanceTimeBy(401)

        viewModel.onQueryChange("zakop")
        viewModel.onQueryChange("")
        advanceTimeBy(1_000)

        assertEquals(SearchUiState(), viewModel.uiState.value)
        assertEquals(listOf("augus"), queries)
    }

    @Test
    fun `choosing a result opens its forecast without saving it`() = runTest {
        val viewModel = viewModel()
        viewModel.onQueryChange("zakop")
        advanceTimeBy(401)

        viewModel.onResultClick(SampleLocations.zakopane.id.value)
        advanceTimeBy(1)

        // prognoza ma skąd wziąć miejsce, ale lista zapisanych się nie zmienia
        assertEquals(SampleLocations.zakopane, locations.observeViewedLocation().first())
        assertTrue(locations.observeSavedLocations().first().isEmpty())
        assertEquals(SampleLocations.zakopane.id.value, viewModel.uiState.value.openLocationId)
        assertEquals(false, viewModel.found().single().isSaved)

        viewModel.onOpenHandled()
        assertNull(viewModel.uiState.value.openLocationId)
    }

    @Test
    fun `plus adds the place to the saved ones and marks the result`() = runTest {
        val viewModel = viewModel()
        viewModel.onQueryChange("augus")
        advanceTimeBy(401)

        viewModel.onAddClick(SampleLocations.augustowLodzkie.id.value)
        advanceTimeBy(1)

        assertEquals(listOf(SampleLocations.augustowLodzkie), locations.observeSavedLocations().first())
        assertEquals(listOf(false, true), viewModel.found().map { it.isSaved })
        // dodanie nie otwiera prognozy i nie zmienia oglądanej lokalizacji
        assertNull(viewModel.uiState.value.openLocationId)
        assertNull(locations.observeViewedLocation().first())
    }

    @Test
    fun `results already on the list are marked from the start and follow the list`() = runTest {
        locations = FakeLocationRepository(saved = listOf(SampleLocations.augustow))
        val viewModel = viewModel()
        viewModel.onQueryChange("augus")
        advanceTimeBy(401)
        assertEquals(listOf(true, false), viewModel.found().map { it.isSaved })

        locations.remove(SampleLocations.augustow.id)
        advanceTimeBy(1)

        assertEquals(listOf(false, false), viewModel.found().map { it.isSaved })
    }

    @Test
    fun `click on something that is not a result does nothing`() = runTest {
        val viewModel = viewModel()

        viewModel.onResultClick("nieznane")
        viewModel.onAddClick("nieznane")
        advanceTimeBy(1)

        assertTrue(locations.observeSavedLocations().first().isEmpty())
        assertNull(locations.observeViewedLocation().first())
        assertNull(viewModel.uiState.value.openLocationId)
    }

    @Test
    fun `trailing whitespace does not re-run an already completed search`() = runTest {
        val viewModel = viewModel()
        viewModel.onQueryChange("zakop")
        advanceTimeBy(401)
        assertEquals(listOf("zakop"), queries)

        viewModel.onQueryChange("zakop ")
        advanceTimeBy(1_000)

        assertEquals(listOf("zakop"), queries)
    }

    @Test
    fun `duplicate location ids in results are deduplicated`() = runTest {
        locations = FakeLocationRepository(searchable = listOf(SampleLocations.zakopane, SampleLocations.zakopane))
        val viewModel = viewModel()

        viewModel.onQueryChange("zakop")
        advanceTimeBy(401)

        assertEquals(listOf(SampleLocations.zakopane.id.value), viewModel.found().map { it.id })
    }

    @Test
    fun `query updates synchronously on every keystroke`() = runTest {
        val viewModel = viewModel()

        listOf("z", "za", "zak", "zako", "zakop", "").forEach { typed ->
            viewModel.onQueryChange(typed)
            assertEquals(typed, viewModel.uiState.value.query)
        }
    }

    @Test
    fun `saved location changes while a search is in flight are reflected once results arrive`() = runTest {
        val gate = CompletableDeferred<Unit>()
        locations.searchGate = gate
        val viewModel = viewModel()
        viewModel.onQueryChange("augus")
        advanceTimeBy(401)
        assertEquals(SearchResultsUi.Searching, viewModel.uiState.value.results)

        locations.save(SampleLocations.augustow)
        gate.complete(Unit)
        advanceTimeBy(1)

        assertEquals(listOf(true, false), viewModel.found().map { it.isSaved })
    }
}
