package emsoft.weather.feature.locations.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.repository.LocationRepository
import emsoft.weather.core.domain.usecase.SearchLocationsUseCase
import emsoft.weather.core.ui.format.DeviceFormatProvider
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.toErrorKind
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Wyszukiwarka miejscowości: szuka w trakcie pisania (po krótkiej przerwie). Wybranie trafienia
 * tylko otwiera jego prognozę; na listę zapisanych dodaje dopiero przycisk „+" przy trafieniu.
 *
 * Pole `query` w stanie ekranu aktualizowane jest synchronicznie, żeby kursor w polu wyszukiwania
 * nadążał za pisaniem; wyniki łączone są reaktywnie ze zbiorem zapisanych lokalizacji.
 */
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchLocations: SearchLocationsUseCase,
    private val locationRepository: LocationRepository,
    private val deviceFormat: DeviceFormatProvider,
) : ViewModel() {

    /** Wynik wyszukiwania w postaci domeny; tytuły i znaczniki „zapisana" powstają przy składaniu stanu ekranu. */
    private sealed interface Search {
        data object Idle : Search

        data object Running : Search

        data class Found(val locations: List<Location>) : Search

        data class Empty(val query: String) : Search

        data object Unsupported : Search

        data class Failed(val error: ErrorKind) : Search
    }

    private val state = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = state.asStateFlow()

    private val searchState = MutableStateFlow<Search>(Search.Idle)
    private var searchJob: Job? = null
    private var openJob: Job? = null
    private var lastSearchedQuery: String? = null

    init {
        val savedIdsFlow = locationRepository.observeSavedLocations()
            .map { saved -> saved.map { it.id }.toSet() }
            .distinctUntilChanged()
        // Znaczek „zapisana" przy trafieniu podąża za listą — także po dodaniu przyciskiem „+".
        viewModelScope.launch {
            combine(searchState, savedIdsFlow, ::toResultsUi).collect { results ->
                state.update { it.copy(results = results) }
            }
        }
    }

    fun onQueryChange(text: String) {
        state.update { it.copy(query = text) }
        val trimmed = text.trim()
        if (trimmed.length >= MIN_QUERY_LENGTH && trimmed == lastSearchedQuery && searchState.value !is Search.Failed) {
            return
        }
        search(delayMillis = TYPING_PAUSE_MILLIS)
    }

    /** Klawisz „Szukaj" albo ponowienie po błędzie: bez czekania na przerwę w pisaniu. */
    fun onSearch() = search(delayMillis = 0)

    /** Wybranie trafienia: prognoza tej miejscowości, bez dodawania jej do listy. */
    fun onResultClick(locationId: String) {
        if (openJob?.isActive == true) return
        val location = found(locationId) ?: return
        openJob = viewModelScope.launch {
            locationRepository.view(location)
            state.update { it.copy(openLocationId = locationId) }
        }
    }

    /** Przycisk „+": miejscowość trafia na listę zapisanych. */
    fun onAddClick(locationId: String) {
        val location = found(locationId) ?: return
        viewModelScope.launch { locationRepository.save(location) }
    }

    /** Ekran przeszedł już do prognozy wybranej miejscowości. */
    fun onOpenHandled() {
        state.update { it.copy(openLocationId = null) }
    }

    private fun found(locationId: String): Location? =
        (searchState.value as? Search.Found)?.locations?.firstOrNull { it.id.value == locationId }

    private fun search(delayMillis: Long) {
        searchJob?.cancel()
        val text = state.value.query.trim()
        if (text.length < MIN_QUERY_LENGTH) {
            lastSearchedQuery = null
            searchState.value = Search.Idle
            return
        }
        lastSearchedQuery = text
        searchJob = viewModelScope.launch {
            delay(delayMillis)
            searchState.value = Search.Running
            searchState.value = when (val outcome = searchLocations(text)) {
                is SearchOutcome.Found ->
                    if (outcome.locations.isEmpty()) Search.Empty(text) else Search.Found(outcome.locations)
                SearchOutcome.Unsupported -> Search.Unsupported
                is SearchOutcome.Failed -> Search.Failed(outcome.error.toErrorKind())
            }
        }
    }

    private fun toResultsUi(current: Search, savedIds: Set<LocationId>): SearchResultsUi = when (current) {
        Search.Idle -> SearchResultsUi.Idle
        Search.Running -> SearchResultsUi.Searching
        is Search.Empty -> SearchResultsUi.Empty(current.query)
        Search.Unsupported -> SearchResultsUi.Unsupported
        is Search.Failed -> SearchResultsUi.Failed(current.error)
        is Search.Found -> {
            val unique = current.locations.distinctBy { it.id }
            val titles = titles(unique)
            SearchResultsUi.Found(
                unique.mapIndexed { index, location ->
                    SearchResultUi(location.id.value, titles[index], isSaved = location.id in savedIds)
                },
            )
        }
    }

    /**
     * Tytuły trafień. Miejscowość z kraju urządzenia wystarczy nazwać; zagraniczna dostaje region
     * i kraj. Gdy nazwy się powtarzają, dochodzi region, a gdy i to nie rozróżnia — pełny adres.
     */
    private fun titles(locations: List<Location>): List<String> {
        val homeCountry = deviceFormat.current().locale.country
        val repeatedNames = locations.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
        val titles = locations.map { location ->
            val domestic = homeCountry.isNotEmpty() && location.countryCode.equals(homeCountry, ignoreCase = true)
            listOfNotNull(
                location.name,
                location.adminDistrict?.takeIf { it.isNotBlank() && (!domestic || location.name in repeatedNames) },
                location.country?.takeIf { it.isNotBlank() && !domestic },
            ).joinToString()
        }
        val repeatedTitles = titles.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        return titles.mapIndexed { index, title ->
            if (title in repeatedTitles) locations[index].address?.takeIf { it.isNotBlank() } ?: title else title
        }
    }

    private companion object {
        const val TYPING_PAUSE_MILLIS = 400L
        const val MIN_QUERY_LENGTH = 2
    }
}
