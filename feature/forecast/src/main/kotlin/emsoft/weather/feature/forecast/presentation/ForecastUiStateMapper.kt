package emsoft.weather.feature.forecast.presentation

import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.mapper.WeatherIcons
import emsoft.weather.core.ui.mapper.WeatherUiMapper
import emsoft.weather.core.ui.presentation.ForecastSnapshot
import emsoft.weather.core.ui.presentation.RefreshUi
import java.time.Clock
import javax.inject.Inject

/**
 * Składa stan ekranu szczegółów z prognozy, stanu odświeżania i mapowania na modele UI.
 * [clock] wskazuje, które ostrzeżenia obowiązują w chwili składania stanu.
 */
class ForecastUiStateMapper @Inject constructor(private val clock: Clock) {

    /**
     * @param nightHint motyw przekazany z poprzedniego ekranu — obowiązuje, dopóki nie ma danych
     * @param sourceName nazwa aktywnego źródła danych (atrybucja z wtyczki)
     * @param sourceUrl opcjonalny adres WWW prognozy z aktywnej wtyczki (`null` = bez linku)
     * @param supportsMap czy aktywna wtyczka udostępnia warstwy mapy pogodowej
     */
    fun map(
        snapshot: ForecastSnapshot,
        nightHint: Boolean?,
        sourceName: String = "",
        sourceUrl: String? = null,
        supportsMap: Boolean = true,
    ): ForecastUiState {
        val refresh = snapshot.refresh
        return when (val state = snapshot.state) {
            ForecastState.NoLocation -> ForecastUiState.Missing(nightHint)
            is ForecastState.Available -> {
                val forecast = state.forecast
                val failure = refresh.failure
                when {
                    forecast != null -> content(
                        location = state.location,
                        forecast = forecast,
                        timeline = state.timeline,
                        mapper = snapshot.mapper,
                        refresh = refresh,
                        sourceName = sourceName,
                        sourceUrl = sourceUrl,
                        supportsMap = supportsMap,
                    )
                    failure != null -> ForecastUiState.Error(
                        locationName = state.location.name,
                        error = failure,
                        isRefreshing = refresh.isRefreshing,
                        isNight = nightHint,
                    )
                    else -> ForecastUiState.Loading(nightHint, state.location.name)
                }
            }
        }
    }

    private fun content(
        location: Location,
        forecast: Forecast,
        timeline: List<HourlyEntry>,
        mapper: WeatherUiMapper,
        refresh: RefreshUi,
        sourceName: String,
        sourceUrl: String?,
        supportsMap: Boolean,
    ): ForecastUiState.Content {
        val format = mapper.format
        val current = forecast.current
        val today = mapper.todayForecast(forecast)
        val highLow = mapper.highLow(today)
        return ForecastUiState.Content(
            locationName = location.name,
            asOf = mapper.asOf(forecast),
            isNight = mapper.isNight(forecast),
            sky = mapper.sky(forecast),
            now = NowUi(
                condition = current?.condition,
                glyph = WeatherIcons.glyph(current?.conditionKind),
                temperature = format.temperature(current?.temperature),
                feelsLike = current?.feelsLike?.let(format::temperature),
                high = highLow?.first,
                low = highLow?.second,
            ),
            // Najpierw kwadranse, dopóki serwis je podaje, potem pełne godziny.
            hours = if (forecast.hours.isEmpty()) emptyList() else mapper.nowAndTimeline(forecast, timeline),
            days = mapper.days(forecast),
            tiles = mapper.currentTiles(forecast),
            alerts = mapper.alerts(forecast, clock.instant()),
            synopticCommentary = mapper.synopticCommentary(forecast),
            trends = mapper.trends(forecast),
            mapPreview = if (supportsMap) MapPreviewUi(geocode = location.geocode) else null,
            sourceName = sourceName,
            sourceUrl = sourceUrl,
            isRefreshing = refresh.isRefreshing,
            refreshError = refresh.pendingMessage,
        )
    }
}
