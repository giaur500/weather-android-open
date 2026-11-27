package emsoft.weather.feature.airquality.presentation

import androidx.compose.runtime.Immutable
import emsoft.weather.core.ui.model.AirQualityDetailsUi
import emsoft.weather.core.ui.model.ErrorKind

/* Stan ekranu „Jakość powietrza” jako model prezentacji — bez typów domeny. */

@Immutable
sealed interface AirQualityUiState {
    /** Czy ekran ma motyw nocny; `null` = jeszcze nie wiadomo (wtedy według systemu). */
    val isNight: Boolean?

    @Immutable
    data class Loading(override val isNight: Boolean? = null) : AirQualityUiState

    /** Lokalizacji nie ma (została usunięta z listy). */
    @Immutable
    data class Missing(override val isNight: Boolean? = null) : AirQualityUiState

    /** Nie ma żadnych danych, a pobranie się nie powiodło. */
    @Immutable
    data class Error(
        val error: ErrorKind,
        val isRefreshing: Boolean,
        override val isNight: Boolean? = null,
    ) : AirQualityUiState

    @Immutable
    data class Content(
        override val isNight: Boolean,
        /** `null`, gdy serwis nie podaje jakości powietrza dla miejsca. */
        val details: AirQualityDetailsUi?,
        val isRefreshing: Boolean,
        val refreshError: ErrorKind? = null,
    ) : AirQualityUiState
}
