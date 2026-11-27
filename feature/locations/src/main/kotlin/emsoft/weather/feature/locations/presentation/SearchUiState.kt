package emsoft.weather.feature.locations.presentation

import androidx.compose.runtime.Immutable
import emsoft.weather.core.ui.model.ErrorKind

/**
 * Trafienie wyszukiwarki.
 *
 * @param title nazwa miejscowości, w razie potrzeby z regionem i krajem (`Suwanee, Georgia, Stany Zjednoczone`)
 * @param isSaved czy miejscowość jest już na liście zapisanych — wtedy zamiast „+" jest znaczek
 */
@Immutable
data class SearchResultUi(val id: String, val title: String, val isSaved: Boolean = false)

@Immutable
sealed interface SearchResultsUi {
    /** Nic jeszcze nie wpisano (albo za mało, żeby szukać). */
    data object Idle : SearchResultsUi

    data object Searching : SearchResultsUi

    @Immutable
    data class Found(val items: List<SearchResultUi>) : SearchResultsUi

    /** Serwis nie zna takiej miejscowości. */
    @Immutable
    data class Empty(val query: String) : SearchResultsUi

    /** Aktywny backend nie udostępnia wyszukiwarki miejscowości. */
    data object Unsupported : SearchResultsUi

    @Immutable
    data class Failed(val error: ErrorKind) : SearchResultsUi
}

@Immutable
data class SearchUiState(
    val query: String = "",
    val results: SearchResultsUi = SearchResultsUi.Idle,
    /** Identyfikator miejscowości, której prognozę trzeba otworzyć — sygnał do przejścia na jej ekran. */
    val openLocationId: String? = null,
)
