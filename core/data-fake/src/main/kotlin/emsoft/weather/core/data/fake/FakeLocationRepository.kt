package emsoft.weather.core.data.fake

import emsoft.weather.core.domain.model.CurrentLocationOutcome
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.orderedBy
import emsoft.weather.core.domain.repository.CurrentLocationRepository
import emsoft.weather.core.domain.repository.LocationRepository
import java.text.Normalizer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Atrapa lokalizacji: lista w pamięci i wyszukiwarka po przykładowych miejscowościach. */
class FakeLocationRepository(
    saved: List<Location> = emptyList(),
    private val searchable: List<Location> = SampleLocations.all,
) : LocationRepository {

    private val saved = MutableStateFlow(saved)
    private val viewed = MutableStateFlow<Location?>(null)

    /** Ustawione — każde wyszukiwanie kończy się tym błędem. */
    var searchError: WeatherError? = null

    /** Gdy `true`, wyszukiwanie zgłasza brak obsługi przez aktywny backend. */
    var searchUnsupported: Boolean = false

    /** Ustawione — wyszukiwanie czeka na zakończenie tej bramki (testy stanu „szukam"). */
    var searchGate: CompletableDeferred<Unit>? = null

    val searchRequests = mutableListOf<Pair<String, String>>()

    override fun observeSavedLocations(): Flow<List<Location>> = saved

    override suspend fun search(query: String, languageTag: String): SearchOutcome {
        searchRequests += query to languageTag
        searchGate?.await()
        if (searchUnsupported) return SearchOutcome.Unsupported
        searchError?.let { return SearchOutcome.Failed(it) }
        val needle = fold(query)
        return SearchOutcome.Found(
            searchable.filter { needle in fold(it.name) || needle in fold(it.address.orEmpty()) },
        )
    }

    override suspend fun save(location: Location, position: Int?) {
        saved.update { current ->
            when {
                current.any { it.id == location.id } -> current.map { if (it.id == location.id) location else it }
                position != null -> current.toMutableList().apply { add(position.coerceIn(0, size), location) }
                else -> current + location
            }
        }
    }

    override fun observeViewedLocation(): Flow<Location?> = viewed

    override suspend fun view(location: Location) {
        viewed.value = location
    }

    override suspend fun remove(id: LocationId) {
        saved.update { current -> current.filterNot { it.id == id } }
    }

    override suspend fun reorder(order: List<LocationId>) {
        saved.update { current -> current.orderedBy(order) }
    }

    /** „Augustów" i „augustow" mają się znajdować nawzajem. */
    private fun fold(text: String): String =
        Normalizer.normalize(text.lowercase().replace('ł', 'l'), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
}

/**
 * Atrapa aktualnej lokalizacji: [nextOutcome] mówi, czym skończy się następne ustalanie pozycji,
 * a [remembered] to lokalizacja zapamiętana z poprzedniego ustalania (testy ustawiają ją przed
 * startem aplikacji).
 */
class FakeCurrentLocationRepository(
    initial: Location? = null,
    var nextOutcome: CurrentLocationOutcome = CurrentLocationOutcome.Located(SampleLocations.current),
) : CurrentLocationRepository {

    private val current = MutableStateFlow(initial)

    var remembered: Location?
        get() = current.value
        set(value) {
            current.value = value
        }

    val refreshRequests = mutableListOf<String>()
    val forceRequests = mutableListOf<Boolean>()

    override fun observeCurrentLocation(): Flow<Location?> = current

    override suspend fun refresh(languageTag: String, force: Boolean): CurrentLocationOutcome {
        refreshRequests += languageTag
        forceRequests += force
        val outcome = nextOutcome
        if (outcome is CurrentLocationOutcome.Located) current.value = outcome.location
        return outcome
    }

    /** Uprawnienia brak wtedy, gdy ustalanie pozycji by się na nim zatrzymało. */
    override fun hasPermission(): Boolean = nextOutcome != CurrentLocationOutcome.PermissionMissing
}
