package emsoft.weather.core.domain.usecase

import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.repository.ForecastRepository
import emsoft.weather.core.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

sealed interface ForecastState {
    /** Nie ma lokalizacji o podanym identyfikatorze (usunięta albo jeszcze nieustalona). */
    data object NoLocation : ForecastState

    data class Available(
        val location: Location,
        /** `null`, gdy dla tej lokalizacji nic jeszcze nie pobrano. */
        val forecast: Forecast?,
        /** Oś godzinowa: najpierw wszystkie kwadranse, potem pełne godziny po ostatnim z nich. */
        val timeline: List<HourlyEntry>,
    ) : ForecastState
}

/** Pełna prognoza lokalizacji, przeliczana po każdej zmianie lokalizacji, ustawień i cache. */
class ObserveForecastUseCase @Inject constructor(
    private val observeLocation: ObserveLocationUseCase,
    private val settingsRepository: SettingsRepository,
    private val forecastRepository: ForecastRepository,
    private val queryFactory: ForecastQueryFactory,
    private val buildHourlyTimeline: BuildHourlyTimelineUseCase,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(locationId: LocationId): Flow<ForecastState> =
        combine(
            observeLocation(locationId),
            settingsRepository.settings.map { it.hourlyRange }.distinctUntilChanged(),
        ) { location, hourlyRange -> location to hourlyRange }
            .distinctUntilChanged()
            .flatMapLatest { (location, hourlyRange) ->
                if (location == null) {
                    flowOf(ForecastState.NoLocation)
                } else {
                    forecastRepository.observeForecast(queryFactory.create(location, hourlyRange))
                        .map { forecast ->
                            ForecastState.Available(
                                location = location,
                                forecast = forecast,
                                timeline = forecast
                                    ?.let { buildHourlyTimeline(it.quarters, it.hours) }
                                    .orEmpty(),
                            )
                        }
                }
            }
}
