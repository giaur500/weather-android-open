package emsoft.weather.core.data.store

import emsoft.weather.core.domain.model.Location
import kotlinx.coroutines.flow.Flow

data class SavedLocations(
    /** Lokalizacje zapisane przez użytkownika, w kolejności dodania. */
    val locations: List<Location> = emptyList(),
    /** Ostatnio ustalona lokalizacja z pozycji urządzenia. */
    val current: Location? = null,
    /** Język, w którym serwis podał nazwę [current] — po zmianie języka danych nazwę trzeba pobrać od nowa. */
    val currentLanguageTag: String? = null,
    /** Ostatnia lokalizacja oglądana bez zapisywania na liście. */
    val viewed: Location? = null,
)

/** Zapisane lokalizacje użytkownika i ostatnia znana lokalizacja urządzenia. */
interface SavedLocationsStore {
    val state: Flow<SavedLocations>

    suspend fun update(transform: (SavedLocations) -> SavedLocations)
}
