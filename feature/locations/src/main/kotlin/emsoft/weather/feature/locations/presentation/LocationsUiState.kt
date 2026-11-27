package emsoft.weather.feature.locations.presentation

import androidx.compose.runtime.Immutable
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.ui.model.AlertBadgeUi
import emsoft.weather.core.ui.model.ErrorKind

/* Stan listy lokalizacji jako model prezentacji — bez typów domeny. */

/** Karta lokalizacji ze skrótem prognozy; pola pogody są puste, dopóki nic nie pobrano. */
@Immutable
data class LocationCardUi(
    val id: String,
    val name: String,
    val condition: String? = null,
    val high: String? = null,
    val low: String? = null,
    val temperature: String? = null,
    val glyph: WeatherGlyph? = null,
    /** Czy w miejscu jest noc — wskazówka dla motywu ekranu szczegółów. */
    val isNight: Boolean? = null,
    /** Najwyższe obowiązujące ostrzeżenie — karta w jego kolorze, a w miejscu warunków jego tytuł. */
    val alert: AlertBadgeUi? = null,
    /** Aktywny dostawca nie udostępnia danych dla tej lokalizacji — karta wyszarzona i nieklikalna. */
    val isUnavailable: Boolean = false,
)

/** Co pokazuje sekcja „Aktualna lokalizacja". */
@Immutable
sealed interface CurrentLocationUi {
    /** Trwa ustalanie pozycji. */
    data object Locating : CurrentLocationUi

    /** Aplikacja nie ma uprawnienia do lokalizacji — karta z prośbą o nie. */
    data object PermissionNeeded : CurrentLocationUi

    /** Lokalizacja w urządzeniu jest wyłączona albo pozycji nie udało się ustalić. */
    data object Unavailable : CurrentLocationUi

    /**
     * Pogoda dla pozycji urządzenia. [approximate]: pozycja jest tylko przybliżona (bez uprawnienia
     * do dokładnej) — karta pokazuje to i proponuje przyznanie dokładnej.
     */
    @Immutable
    data class Available(val card: LocationCardUi, val approximate: Boolean = false) : CurrentLocationUi
}

/** Jednorazowy komunikat dla użytkownika. */
@Immutable
sealed interface LocationsMessage {
    /** Odświeżenie się nie powiodło; lista pokazuje wcześniej pobrane dane. */
    @Immutable
    data class RefreshFailed(val error: ErrorKind) : LocationsMessage

    data object PermissionDenied : LocationsMessage

    /**
     * Lokalizacja została usunięta z listy; komunikat pozwala to cofnąć.
     *
     * @param token kolejny numer usunięcia — dwa usunięcia miejsc o tej samej nazwie to dwa komunikaty
     */
    @Immutable
    data class Removed(val name: String, val token: Int) : LocationsMessage
}

@Immutable
data class LocationsUiState(
    /** Zanim przyjdzie pierwsza lista zapisanych lokalizacji. */
    val isLoading: Boolean = true,
    /** Sekcja aktualnej lokalizacji; `null`, gdy aktywny dostawca nie obsługuje prognoz dla GPS. */
    val current: CurrentLocationUi? = CurrentLocationUi.Locating,
    val saved: List<LocationCardUi> = emptyList(),
    val isRefreshing: Boolean = false,
    val message: LocationsMessage? = null,
)
