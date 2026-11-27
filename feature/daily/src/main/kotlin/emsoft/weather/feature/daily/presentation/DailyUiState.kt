package emsoft.weather.feature.daily.presentation

import androidx.compose.runtime.Immutable
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.ui.model.DayUi
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.HourUi
import emsoft.weather.core.ui.model.TilesUi

/* Stan ekranu prognozy wielodniowej jako model prezentacji — bez typów domeny. */

@Immutable
sealed interface DailyUiState {
    /** Czy ekran ma motyw nocny; `null` = jeszcze nie wiadomo (wtedy według systemu). */
    val isNight: Boolean?

    @Immutable
    data class Loading(override val isNight: Boolean? = null) : DailyUiState

    /** Lokalizacji nie ma (została usunięta z listy). */
    @Immutable
    data class Missing(override val isNight: Boolean? = null) : DailyUiState

    /** Nie ma żadnych danych, a pobranie się nie powiodło. */
    @Immutable
    data class Error(
        val error: ErrorKind,
        val isRefreshing: Boolean,
        override val isNight: Boolean? = null,
    ) : DailyUiState

    @Immutable
    data class Content(
        val locationName: String,
        /** Godzina stanu prognozy podana przez serwis („stan na…"); `null`, gdy obserwacji nie ma. */
        val asOf: String?,
        override val isNight: Boolean,
        val days: List<DayUi>,
        val selected: SelectedDayUi,
        val isRefreshing: Boolean,
        val refreshError: ErrorKind? = null,
    ) : DailyUiState
}

/** Szczegóły zaznaczonego dnia. */
@Immutable
data class SelectedDayUi(
    /** Data w zapisie ISO — ta sama co identyfikator kapsuły dnia. */
    val id: String,
    /** `20 listopada` */
    val date: String,
    val high: String,
    val low: String,
    val glyph: WeatherGlyph,
    val condition: String?,
    /**
     * Godziny dnia; dla dnia bieżącego najbliższa doba zaczynająca się od `Teraz`. Pusta, gdy
     * prognoza godzinowa nie sięga do tego dnia — ekran nie pokazuje wtedy sekcji godzinowych.
     */
    val hours: List<HourUi>,
    /** Od której godziny pasek jest widoczny po zaznaczeniu dnia (rano, nie o północy). */
    val hoursStartIndex: Int,
    val tiles: TilesUi,
)
