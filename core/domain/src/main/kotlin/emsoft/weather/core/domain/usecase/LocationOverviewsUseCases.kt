package emsoft.weather.core.domain.usecase

import emsoft.weather.core.domain.model.CurrentLocationOutcome
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.repository.BackendRepository
import emsoft.weather.core.domain.repository.CurrentLocationRepository
import emsoft.weather.core.domain.repository.ForecastRepository
import emsoft.weather.core.domain.repository.ForecastScope
import emsoft.weather.core.domain.repository.LocationRepository
import emsoft.weather.core.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Lokalizacja ze skrótem prognozy (`null`, gdy jeszcze nic nie pobrano). */
data class LocationOverview(val location: Location, val forecast: Forecast?)

/** Zawartość listy lokalizacji: aktualna (jeśli znana) i zapisane. */
data class LocationOverviews(
    val current: LocationOverview? = null,
    val saved: List<LocationOverview> = emptyList(),
)

/** Lista lokalizacji ze skrótami prognoz z cache — bieżące warunki i maks./min. doby. */
class ObserveLocationOverviewsUseCase @Inject constructor(
    private val locationRepository: LocationRepository,
    private val currentLocationRepository: CurrentLocationRepository,
    private val settingsRepository: SettingsRepository,
    private val forecastRepository: ForecastRepository,
    private val queryFactory: ForecastQueryFactory,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<LocationOverviews> {
        val layoutFlow = combine(
            currentLocationRepository.observeCurrentLocation(),
            locationRepository.observeSavedLocations(),
        ) { current, saved -> current to saved }.distinctUntilChanged()

        val hourlyRangeFlow = settingsRepository.settings
            .map { it.hourlyRange }
            .distinctUntilChanged()

        // Subskrypcje repozytorium zależą od zbioru lokalizacji, a nie od ich kolejności na liście —
        // przeciąganie kart oraz zmiany motywu/skali/jednostek nie restartują zapytań Room.
        val forecastsFlow = combine(
            layoutFlow.map { (current, saved) -> (listOfNotNull(current) + saved).toSet() }.distinctUntilChanged(),
            hourlyRangeFlow,
        ) { locations, hourlyRange -> locations to hourlyRange }
            .flatMapLatest { (locations, hourlyRange) ->
                if (locations.isEmpty()) {
                    flowOf(emptySet<Location>() to emptyMap<Location, Forecast?>())
                } else {
                    val ordered = locations.toList()
                    combine(
                        ordered.map { location ->
                            forecastRepository
                                .observeForecast(queryFactory.create(location, hourlyRange, ForecastScope.SUMMARY))
                                .map { location to it }
                        },
                    ) { pairs -> locations to pairs.toMap() }
                }
            }

        return combine(layoutFlow, forecastsFlow) { (current, saved), (subscribed, byLocation) ->
            val expected = (listOfNotNull(current) + saved).toSet()
            if (expected != subscribed) {
                null
            } else {
                LocationOverviews(
                    current = current?.let { LocationOverview(it, byLocation[it]) },
                    saved = saved.map { LocationOverview(it, byLocation[it]) },
                )
            }
        }
            .filterNotNull()
            .distinctUntilChanged()
    }
}

/**
 * Ile lokalizacji odświeżono, jakie błędy przy tym wystąpiły i które lokalizacje nie są obsługiwane
 * przez aktywny backend ([WeatherError.LocationNotSupported]).
 */
data class OverviewsRefreshOutcome(
    val locations: Int,
    val errors: List<WeatherError>,
    val unsupportedLocations: Set<LocationId> = emptySet(),
) {
    val firstError: WeatherError? get() = errors.firstOrNull()
}

/** Odświeża skróty prognoz wszystkich lokalizacji z listy — równolegle, ale z umiarem. */
class RefreshOverviewsUseCase @Inject constructor(
    private val locationRepository: LocationRepository,
    private val currentLocationRepository: CurrentLocationRepository,
    private val settingsRepository: SettingsRepository,
    private val forecastRepository: ForecastRepository,
    private val backendRepository: BackendRepository,
    private val queryFactory: ForecastQueryFactory,
) {
    suspend operator fun invoke(mode: RefreshMode): OverviewsRefreshOutcome = coroutineScope {
        val settings = settingsRepository.settings.first()
        val supportsGps = backendRepository.observeActiveBackend().first().descriptor.capabilities.supportsCoordinatesForecast
        val current = if (supportsGps) currentLocationRepository.observeCurrentLocation().first() else null
        val locations = listOfNotNull(current) + locationRepository.observeSavedLocations().first()
        val limit = Semaphore(MAX_PARALLEL)
        val outcomes = locations.map { location ->
            async {
                limit.withPermit {
                    location.id to forecastRepository.refresh(queryFactory.create(location, settings, ForecastScope.SUMMARY), mode)
                }
            }
        }.awaitAll()
        val unsupported = outcomes.mapNotNull { (id, outcome) ->
            id.takeIf { outcome is RefreshOutcome.Failed && outcome.error is WeatherError.LocationNotSupported }
        }.toSet()
        OverviewsRefreshOutcome(
            locations = locations.size,
            errors = outcomes.mapNotNull { (_, outcome) -> (outcome as? RefreshOutcome.Failed)?.error },
            unsupportedLocations = unsupported,
        )
    }

    private companion object {
        const val MAX_PARALLEL = 4
    }
}

/** Ustala aktualną lokalizację z pozycji urządzenia (nazwa w języku systemu). */
class RefreshCurrentLocationUseCase @Inject constructor(
    private val currentLocationRepository: CurrentLocationRepository,
    private val queryFactory: ForecastQueryFactory,
) {
    suspend operator fun invoke(force: Boolean = false): CurrentLocationOutcome =
        currentLocationRepository.refresh(queryFactory.languageTag(), force)
}

/**
 * Lokalizacja, od której zaczyna się aplikacja: aktualna — o ile lista oznaczyłaby ją jako
 * aktualną, czyli aktywny backend obsługuje GPS, pozycja jest zapamiętana, a aplikacja wciąż ma
 * uprawnienie — razem ze skrótem prognozy z cache. `null`: aplikacja zaczyna od listy.
 *
 * Nic tu nie pyta odbiornika ani sieci, więc odpowiedź przychodzi od ręki.
 */
class GetStartLocationUseCase @Inject constructor(
    private val currentLocationRepository: CurrentLocationRepository,
    private val settingsRepository: SettingsRepository,
    private val forecastRepository: ForecastRepository,
    private val backendRepository: BackendRepository,
    private val queryFactory: ForecastQueryFactory,
) {
    suspend operator fun invoke(): LocationOverview? {
        if (!backendRepository.observeActiveBackend().first().descriptor.capabilities.supportsCoordinatesForecast) {
            return null
        }
        // Bez uprawnienia lista pokazuje prośbę o nie zamiast dawnej pozycji — start też jej nie otwiera.
        if (!currentLocationRepository.hasPermission()) return null
        val location = currentLocationRepository.observeCurrentLocation().first() ?: return null
        val settings = settingsRepository.settings.first()
        val forecast = forecastRepository
            .observeForecast(queryFactory.create(location, settings, ForecastScope.SUMMARY))
            .first()
        return LocationOverview(location, forecast)
    }
}

/**
 * Zapisana lokalizacja o danym identyfikatorze razem ze skrótem prognozy z cache — dla skrótu ikony
 * aplikacji. `null`, gdy takiej lokalizacji nie ma już na liście. Bez sieci, więc odpowiedź od ręki.
 */
class GetSavedLocationUseCase @Inject constructor(
    private val locationRepository: LocationRepository,
    private val settingsRepository: SettingsRepository,
    private val forecastRepository: ForecastRepository,
    private val queryFactory: ForecastQueryFactory,
) {
    suspend operator fun invoke(id: LocationId): LocationOverview? {
        val location = locationRepository.observeSavedLocations().first().find { it.id == id } ?: return null
        val settings = settingsRepository.settings.first()
        val forecast = forecastRepository
            .observeForecast(queryFactory.create(location, settings, ForecastScope.SUMMARY))
            .first()
        return LocationOverview(location, forecast)
    }
}
