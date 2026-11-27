package emsoft.weather.feature.locations.ui

import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.theme.AlertLevel
import emsoft.weather.core.ui.model.AlertBadgeUi
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.feature.locations.presentation.CurrentLocationUi
import emsoft.weather.feature.locations.presentation.LocationCardUi
import emsoft.weather.feature.locations.presentation.LocationsMessage
import emsoft.weather.feature.locations.presentation.LocationsUiState
import emsoft.weather.feature.locations.presentation.SearchResultUi
import emsoft.weather.feature.locations.presentation.SearchResultsUi
import emsoft.weather.feature.locations.presentation.SearchUiState

/** Przykładowe stany ekranów z makiety — wspólne dla podglądów i testów. */
internal object LocationsSampleStates {
    private fun card(
        id: String,
        name: String,
        condition: String,
        high: String,
        low: String,
        temperature: String,
        glyph: WeatherGlyph,
        night: Boolean = true,
    ) = LocationCardUi(id, name, condition, high, low, temperature, glyph, night)

    val saved = listOf(
        card("augustow", "Augustów", "Pochmurno", "6°", "0°", "6°", WeatherGlyph.CLOUDY),
        card("bialystok", "Białystok", "Mżawka", "6°", "0°", "6°", WeatherGlyph.DRIZZLE),
        card("biala", "Biała Podlaska", "Mżawka", "9°", "-1°", "6°", WeatherGlyph.DRIZZLE),
        card("ojmiakon", "Ojmiakon", "Duże zachmurzenie", "-41°", "-45°", "-44°", WeatherGlyph.MOSTLY_CLOUDY_NIGHT),
        card("alain", "Al Ain", "Bezchmurnie", "30°", "20°", "23°", WeatherGlyph.CLEAR_NIGHT),
        card("wierchojansk", "Wierchojańsk", "Duże zachmurzenie", "-37°", "-41°", "-38°", WeatherGlyph.MOSTLY_CLOUDY_NIGHT),
        card(
            "sanantonio", "San Antonio de los Cobres", "Częściowe zachmurzenie", "19°", "4°", "17°",
            WeatherGlyph.PARTLY_CLOUDY_DAY, night = false,
        ),
    )

    private val currentCard = card("@current", "Piasta II", "Mżawka", "6°", "0°", "6°", WeatherGlyph.DRIZZLE)

    /** Lista z makiety. */
    val list = LocationsUiState(
        isLoading = false,
        current = CurrentLocationUi.Available(currentCard),
        saved = saved,
    )

    val permissionNeeded = list.copy(current = CurrentLocationUi.PermissionNeeded)

    /** Pozycja tylko przybliżona: pod kartą informacja i propozycja dokładnej. */
    val approximate = list.copy(current = CurrentLocationUi.Available(currentCard, approximate = true))

    val locating = list.copy(current = CurrentLocationUi.Locating, isRefreshing = true)

    val locationUnavailable = list.copy(current = CurrentLocationUi.Unavailable)

    /** Świeżo zapisana lokalizacja, dla której nic jeszcze nie pobrano. */
    val withoutForecast = list.copy(saved = listOf(LocationCardUi(id = "nowa", name = "Zakopane")))

    /** Lista z miejscowością nieobsługiwaną przez aktywny backend (wyszarzona, nieklikalna). */
    val withUnavailable = list.copy(
        saved = listOf(
            saved.first(),
            LocationCardUi(id = "ojmiakon", name = "Ojmiakon", isUnavailable = true),
        ),
    )

    val empty = LocationsUiState(isLoading = false, current = CurrentLocationUi.PermissionNeeded, saved = emptyList())

    val refreshFailed = list.copy(message = LocationsMessage.RefreshFailed(ErrorKind.NO_CONNECTION))

    val permissionDenied = permissionNeeded.copy(message = LocationsMessage.PermissionDenied)

    /** Jak na makiecie: miejscowość z obowiązującymi ostrzeżeniami — karta w kolorze najwyższego. */
    val withAlert = list.copy(
        saved = saved.take(2) + card(
            "valdarno", "San Giovanni Valdarno", "Częściowe zachmurzenie", "18°", "11°", "12°",
            WeatherGlyph.PARTLY_CLOUDY_NIGHT,
        ).copy(alert = AlertBadgeUi("Ostrzeżenie przed silnym wiatrem", AlertLevel.ORANGE, more = 2)) + saved.drop(2),
    )

    val removed = list.copy(saved = saved.drop(1), message = LocationsMessage.Removed("Augustów", token = 1))

    val searchIdle = SearchUiState()

    /** Wyniki z makiety: miejscowości krajowe samą nazwą, zagraniczne z regionem i krajem. */
    val searchFound = SearchUiState(
        query = "Suwa",
        results = SearchResultsUi.Found(
            listOf(
                SearchResultUi("suwalki", "Suwałki", isSaved = true),
                SearchResultUi("suwaki", "Suwaki"),
                SearchResultUi("suwanee", "Suwanee, Georgia, Stany Zjednoczone"),
                SearchResultUi("suwala", "Suwała"),
                SearchResultUi("suwasra", "Suwasra, Madhya Pradesh, Indie"),
            ),
        ),
    )

    val searching = SearchUiState(query = "Suwa", results = SearchResultsUi.Searching)

    val searchEmpty = SearchUiState(query = "qwerty", results = SearchResultsUi.Empty("qwerty"))

    val searchFailed = SearchUiState(query = "Suwa", results = SearchResultsUi.Failed(ErrorKind.NO_CONNECTION))
}
