package emsoft.weather.core.domain.usecase

import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.repository.CurrentLocationRepository
import emsoft.weather.core.domain.repository.LocationRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Lokalizacja o danym identyfikatorze: aktualna (z urządzenia), jedna z zapisanych albo ta,
 * którą użytkownik ogląda bez zapisywania.
 */
class ObserveLocationUseCase @Inject constructor(
    private val locationRepository: LocationRepository,
    private val currentLocationRepository: CurrentLocationRepository,
) {
    operator fun invoke(id: LocationId): Flow<Location?> =
        if (id == LocationId.CURRENT) {
            currentLocationRepository.observeCurrentLocation()
        } else {
            combine(
                locationRepository.observeSavedLocations(),
                locationRepository.observeViewedLocation(),
            ) { saved, viewed -> saved.firstOrNull { it.id == id } ?: viewed?.takeIf { it.id == id } }
                .distinctUntilChanged()
        }
}
