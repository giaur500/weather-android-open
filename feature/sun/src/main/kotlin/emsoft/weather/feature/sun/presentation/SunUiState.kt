package emsoft.weather.feature.sun.presentation

import androidx.compose.runtime.Immutable
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.SunDetailsUi

/* Stan ekranu „Wschód i zachód słońca" jako model prezentacji — bez typów domeny. */

@Immutable
sealed interface SunUiState {
    /** Czy ekran ma motyw nocny; `null` = jeszcze nie wiadomo (wtedy według systemu). */
    val isNight: Boolean?

    @Immutable
    data class Loading(override val isNight: Boolean? = null) : SunUiState

    /** Lokalizacji nie ma (została usunięta z listy). */
    @Immutable
    data class Missing(override val isNight: Boolean? = null) : SunUiState

    /** Nie ma żadnych danych, a pobranie się nie powiodło. */
    @Immutable
    data class Error(
        val error: ErrorKind,
        val isRefreshing: Boolean,
        override val isNight: Boolean? = null,
    ) : SunUiState

    @Immutable
    data class Content(
        override val isNight: Boolean,
        /** Data w nagłówku, gdy ekran dotyczy innego dnia niż bieżący (`20 listopada`). */
        val date: String?,
        /** `null`, gdy o słońcu tego dnia nic nie wiadomo. */
        val sun: SunDetailsUi?,
        val isRefreshing: Boolean,
        val refreshError: ErrorKind? = null,
    ) : SunUiState
}
