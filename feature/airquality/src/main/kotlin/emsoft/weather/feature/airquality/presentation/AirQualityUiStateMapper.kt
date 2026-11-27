package emsoft.weather.feature.airquality.presentation

import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.presentation.ForecastSnapshot
import javax.inject.Inject

/** Składa stan ekranu jakości powietrza z prognozy i stanu odświeżania. */
class AirQualityUiStateMapper @Inject constructor() {

    /** @param nightHint motyw przekazany z poprzedniego ekranu — obowiązuje, dopóki nie ma danych */
    fun map(snapshot: ForecastSnapshot, nightHint: Boolean?): AirQualityUiState {
        val refresh = snapshot.refresh
        return when (val state = snapshot.state) {
            ForecastState.NoLocation -> AirQualityUiState.Missing(nightHint)
            is ForecastState.Available -> {
                val forecast = state.forecast
                val failure = refresh.failure
                when {
                    forecast != null -> AirQualityUiState.Content(
                        isNight = snapshot.mapper.isNight(forecast),
                        details = snapshot.mapper.airQualityDetails(forecast),
                        isRefreshing = refresh.isRefreshing,
                        refreshError = refresh.pendingMessage,
                    )
                    failure != null -> AirQualityUiState.Error(failure, refresh.isRefreshing, nightHint)
                    else -> AirQualityUiState.Loading(nightHint)
                }
            }
        }
    }
}
