package emsoft.weather.feature.sun.presentation

import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.presentation.ForecastSnapshot
import emsoft.weather.core.ui.presentation.parseIsoDate
import javax.inject.Inject

/** Składa stan ekranu słońca dla dnia z klucza nawigacji. */
class SunUiStateMapper @Inject constructor() {

    /**
     * @param date dzień w zapisie ISO; `null` albo nieczytelny = dzień bieżący
     * @param nightHint motyw przekazany z poprzedniego ekranu — obowiązuje, dopóki nie ma danych
     */
    fun map(snapshot: ForecastSnapshot, date: String?, nightHint: Boolean?): SunUiState {
        val refresh = snapshot.refresh
        return when (val state = snapshot.state) {
            ForecastState.NoLocation -> SunUiState.Missing(nightHint)
            is ForecastState.Available -> {
                val forecast = state.forecast
                val failure = refresh.failure
                when {
                    forecast != null -> {
                        val mapper = snapshot.mapper
                        val day = parseIsoDate(date)
                        SunUiState.Content(
                            isNight = mapper.isNight(forecast),
                            // Dla dnia bieżącego nagłówek nie potrzebuje daty.
                            date = day?.takeIf { it != mapper.today(forecast) }?.let(mapper.format::longDate),
                            // Współrzędne miejsca: z nich kąt słońca przy znaczniku.
                            sun = mapper.sunDetails(forecast, day, state.location.geocode),
                            isRefreshing = refresh.isRefreshing,
                            refreshError = refresh.pendingMessage,
                        )
                    }
                    failure != null -> SunUiState.Error(failure, refresh.isRefreshing, nightHint)
                    else -> SunUiState.Loading(nightHint)
                }
            }
        }
    }
}
