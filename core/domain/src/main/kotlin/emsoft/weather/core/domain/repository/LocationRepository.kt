package emsoft.weather.core.domain.repository

import emsoft.weather.core.domain.model.CurrentLocationOutcome
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.SearchOutcome
import kotlinx.coroutines.flow.Flow

/** Zapisane lokalizacje użytkownika i wyszukiwarka miejscowości. */
interface LocationRepository {
    /** Zapisane lokalizacje w kolejności listy: nowe na końcu, przestawione tam, gdzie je przeciągnięto. */
    fun observeSavedLocations(): Flow<List<Location>>

    suspend fun search(query: String, languageTag: String): SearchOutcome

    /**
     * Dodaje lokalizację albo aktualizuje zapisaną o tym samym identyfikatorze.
     *
     * @param position miejsce nowej lokalizacji na liście (przy cofaniu usunięcia); `null` = na końcu
     */
    suspend fun save(location: Location, position: Int? = null)

    suspend fun remove(id: LocationId)

    /**
     * Ustawia kolejność zapisanych lokalizacji (przeciągnięcie karty na liście). Zapisane, których
     * nie ma w [order], zostają na końcu w dotychczasowej kolejności; nieznane identyfikatory są pomijane.
     */
    suspend fun reorder(order: List<LocationId>)

    /**
     * Lokalizacja oglądana bez zapisywania na liście (np. wynik wyszukiwania). Pamiętana jest
     * tylko ostatnia — także po ponownym uruchomieniu aplikacji, żeby otwarty ekran miał do czego wrócić.
     */
    fun observeViewedLocation(): Flow<Location?>

    suspend fun view(location: Location)
}

/** Lokalizacja ustalana z pozycji urządzenia; ma identyfikator [LocationId.CURRENT]. */
interface CurrentLocationRepository {
    /** Ostatnio ustalona lokalizacja (zapamiętana między uruchomieniami); `null`, gdy nieznana. */
    fun observeCurrentLocation(): Flow<Location?>

    /**
     * Odczytuje pozycję urządzenia i — jeśli się zmieniła — pobiera nazwę miejsca w danym języku.
     *
     * @param force `true` przy ręcznym odświeżaniu — pomija świeżą ostatnią znaną pozycję
     */
    suspend fun refresh(languageTag: String, force: Boolean = false): CurrentLocationOutcome

    /**
     * Czy aplikacja ma uprawnienie do pozycji urządzenia. Sprawdzane od ręki, bez ustalania
     * pozycji — gdy go nie ma, [refresh] kończy się [CurrentLocationOutcome.PermissionMissing].
     */
    fun hasPermission(): Boolean
}
