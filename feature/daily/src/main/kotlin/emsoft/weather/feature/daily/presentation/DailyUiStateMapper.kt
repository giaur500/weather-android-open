package emsoft.weather.feature.daily.presentation

import emsoft.weather.core.domain.model.DailyForecast
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.mapper.WeatherIcons
import emsoft.weather.core.ui.mapper.WeatherUiMapper
import emsoft.weather.core.ui.presentation.ForecastSnapshot
import emsoft.weather.core.ui.presentation.RefreshUi
import java.time.LocalDate
import javax.inject.Inject

/** Składa stan ekranu prognozy wielodniowej dla zaznaczonego dnia. */
class DailyUiStateMapper @Inject constructor() {

    /**
     * @param selectedDate zaznaczony dzień w zapisie ISO; nieznany albo spoza prognozy = dzień bieżący
     * @param nightHint motyw przekazany z poprzedniego ekranu — obowiązuje, dopóki nie ma danych
     */
    fun map(snapshot: ForecastSnapshot, selectedDate: String?, nightHint: Boolean?): DailyUiState {
        val refresh = snapshot.refresh
        return when (val state = snapshot.state) {
            ForecastState.NoLocation -> DailyUiState.Missing(nightHint)
            is ForecastState.Available -> {
                val forecast = state.forecast
                val failure = refresh.failure
                when {
                    forecast != null && forecast.days.isNotEmpty() ->
                        content(state.location, forecast, selectedDate, snapshot.mapper, refresh)
                    failure != null -> DailyUiState.Error(failure, refresh.isRefreshing, nightHint)
                    else -> DailyUiState.Loading(nightHint)
                }
            }
        }
    }

    private fun content(
        location: Location,
        forecast: Forecast,
        selectedDate: String?,
        mapper: WeatherUiMapper,
        refresh: RefreshUi,
    ): DailyUiState.Content {
        val today = mapper.today(forecast)
        val shown = mapper.upcomingDays(forecast)
        val day = shown.firstOrNull { it.date.toString() == selectedDate } ?: shown.first()
        return DailyUiState.Content(
            locationName = location.name,
            asOf = mapper.asOf(forecast),
            isNight = mapper.isNight(forecast),
            days = mapper.days(shown, today),
            selected = selectedDay(forecast, day, today, mapper),
            isRefreshing = refresh.isRefreshing,
            refreshError = refresh.pendingMessage,
        )
    }

    private fun selectedDay(
        forecast: Forecast,
        day: DailyForecast,
        today: LocalDate?,
        mapper: WeatherUiMapper,
    ): SelectedDayUi {
        val format = mapper.format
        val isToday = day.date == today
        val dayHours = forecast.hours.filter { it.time.toLocalDate() == day.date }
        return SelectedDayUi(
            id = day.date.toString(),
            date = format.longDate(day.date),
            high = format.temperature(day.highTemp),
            low = format.temperature(day.lowTemp),
            glyph = WeatherIcons.glyph(day.effectiveConditionKind),
            condition = day.effectiveConditionText,
            hours = when {
                forecast.hours.isEmpty() -> emptyList()
                isToday -> mapper.nowAndHours(forecast)
                else -> mapper.hoursOf(dayHours)
            },
            hoursStartIndex = if (isToday) 0 else dayHours.indexOfFirst { it.time.hour >= MORNING_HOUR }.coerceAtLeast(0),
            tiles = mapper.dayTiles(forecast, day, dayHours),
        )
    }

    private companion object {
        /** Pasek godzin kolejnych dni otwiera się na poranku — noc jest o przewinięcie w lewo. */
        const val MORNING_HOUR = 6
    }
}
