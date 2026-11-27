package emsoft.weather.feature.metric.presentation

import androidx.compose.runtime.Immutable
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.MetricDetailsUi
import emsoft.weather.core.ui.model.MetricKind

/* Stan ekranu szczegółów miary jako model prezentacji — bez typów domeny. */

@Immutable
sealed interface MetricUiState {
    /** Miara, której dotyczy ekran — znana od początku, więc tytuł jest zawsze. */
    val kind: MetricKind

    /** Czy ekran ma motyw nocny; `null` = jeszcze nie wiadomo (wtedy według systemu). */
    val isNight: Boolean?

    @Immutable
    data class Loading(override val kind: MetricKind, override val isNight: Boolean? = null) : MetricUiState

    /** Lokalizacji nie ma (została usunięta z listy). */
    @Immutable
    data class Missing(override val kind: MetricKind, override val isNight: Boolean? = null) : MetricUiState

    /** Nie ma żadnych danych, a pobranie się nie powiodło. */
    @Immutable
    data class Error(
        override val kind: MetricKind,
        val error: ErrorKind,
        val isRefreshing: Boolean,
        override val isNight: Boolean? = null,
    ) : MetricUiState

    @Immutable
    data class Content(
        override val kind: MetricKind,
        /** Godzina stanu prognozy podana przez serwis („stan na…"); `null`, gdy obserwacji nie ma. */
        val asOf: String?,
        override val isNight: Boolean,
        /** `null`, gdy prognoza godzinowa nie sięga tego dnia albo nie zawiera tej miary. */
        val details: MetricDetailsUi?,
        val isRefreshing: Boolean,
        val refreshError: ErrorKind? = null,
    ) : MetricUiState
}
