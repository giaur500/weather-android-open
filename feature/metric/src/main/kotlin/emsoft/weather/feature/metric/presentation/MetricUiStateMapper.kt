package emsoft.weather.feature.metric.presentation

import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.core.ui.presentation.ForecastSnapshot
import emsoft.weather.core.ui.presentation.parseIsoDate
import javax.inject.Inject

/** Składa stan ekranu szczegółów miary dla miary i dnia z klucza nawigacji. */
class MetricUiStateMapper @Inject constructor() {

    /**
     * @param date dzień w zapisie ISO; `null` albo nieczytelny = najbliższa doba
     * @param nightHint motyw przekazany z poprzedniego ekranu — obowiązuje, dopóki nie ma danych
     */
    fun map(snapshot: ForecastSnapshot, kind: MetricKind, date: String?, nightHint: Boolean?): MetricUiState {
        val refresh = snapshot.refresh
        return when (val state = snapshot.state) {
            ForecastState.NoLocation -> MetricUiState.Missing(kind, nightHint)
            is ForecastState.Available -> {
                val forecast = state.forecast
                val failure = refresh.failure
                when {
                    forecast != null -> MetricUiState.Content(
                        kind = kind,
                        asOf = snapshot.mapper.asOf(forecast),
                        isNight = snapshot.mapper.isNight(forecast),
                        details = snapshot.mapper.metricDetails(forecast, kind, parseIsoDate(date)),
                        isRefreshing = refresh.isRefreshing,
                        refreshError = refresh.pendingMessage,
                    )
                    failure != null -> MetricUiState.Error(kind, failure, refresh.isRefreshing, nightHint)
                    else -> MetricUiState.Loading(kind, nightHint)
                }
            }
        }
    }
}
