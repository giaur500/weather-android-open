package emsoft.weather.core.data.repository

import emsoft.weather.core.backend.ReverseGeocodeOutcome
import emsoft.weather.core.data.backend.ActiveBackendState
import emsoft.weather.core.data.backend.WeatherBackendRegistry
import emsoft.weather.core.data.device.DeviceFix
import emsoft.weather.core.data.device.DeviceLocationSource
import emsoft.weather.core.data.di.DefaultDispatcher
import emsoft.weather.core.data.store.SavedLocationsStore
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.CurrentLocationOutcome
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.orderedBy
import emsoft.weather.core.domain.repository.CurrentLocationRepository
import emsoft.weather.core.domain.repository.LocationRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Zapisane lokalizacje (wspólne dla wszystkich wtyczek przez [SavedLocationsStore]) oraz
 * wyszukiwarka delegująca do składnika [emsoft.weather.core.backend.GeocodingBackend] aktywnej wtyczki.
 */
@Singleton
internal class DefaultLocationRepository @Inject constructor(
    private val registry: WeatherBackendRegistry,
    private val store: SavedLocationsStore,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : LocationRepository {

    override fun observeSavedLocations(): Flow<List<Location>> =
        store.state.map { it.locations }.distinctUntilChanged()

    override suspend fun search(query: String, languageTag: String): SearchOutcome =
        withContext(defaultDispatcher) {
            val active = registry.currentActiveState()
            val geocoding = active.plugin.geocoding ?: return@withContext SearchOutcome.Unsupported
            if (active.status == BackendConfigStatus.REQUIRED_MISSING) {
                return@withContext SearchOutcome.Failed(WeatherError.ConfigurationRequired)
            }
            geocoding.search(query, languageTag)
        }

    override suspend fun save(location: Location, position: Int?) {
        store.update { saved ->
            val existingById = saved.locations.indexOfFirst { it.id == location.id }
            val existingIndex = if (existingById >= 0) {
                existingById
            } else {
                saved.locations.indexOfFirst { existing ->
                    existing.name.equals(location.name, ignoreCase = true) &&
                        haversineKm(existing.geocode, location.geocode) <= DEDUPE_DISTANCE_KM
                }
            }
            val locations = when {
                existingIndex >= 0 -> saved.locations.mapIndexed { index, existing ->
                    if (index != existingIndex) {
                        existing
                    } else if (existing.id == location.id) {
                        location.copy(providerKeys = existing.providerKeys + location.providerKeys)
                    } else {
                        // Ta sama miejscowość dodana z innego dostawcy: zachowujemy dotychczasowy
                        // identyfikator (skróty, nawigacja) i scalamy klucze dostawców.
                        existing.copy(
                            address = existing.address ?: location.address,
                            adminDistrict = existing.adminDistrict ?: location.adminDistrict,
                            country = existing.country ?: location.country,
                            countryCode = existing.countryCode ?: location.countryCode,
                            timeZone = existing.timeZone ?: location.timeZone,
                            providerKeys = existing.providerKeys + location.providerKeys,
                        )
                    }
                }
                position != null ->
                    saved.locations.toMutableList().apply { add(position.coerceIn(0, size), location) }
                else -> saved.locations + location
            }
            saved.copy(locations = locations)
        }
    }

    override suspend fun remove(id: LocationId) {
        store.update { saved -> saved.copy(locations = saved.locations.filterNot { it.id == id }) }
    }

    override suspend fun reorder(order: List<LocationId>) {
        store.update { saved -> saved.copy(locations = saved.locations.orderedBy(order)) }
    }

    override fun observeViewedLocation(): Flow<Location?> =
        store.state.map { it.viewed }.distinctUntilChanged()

    override suspend fun view(location: Location) {
        store.update { it.copy(viewed = location) }
    }

    private companion object {
        /** Próg deduplikacji tej samej miejscowości wyszukanej w różnych backendach. */
        const val DEDUPE_DISTANCE_KM = 1.0
    }
}

/**
 * Aktualna lokalizacja: pozycja z urządzenia, nazwa miejsca i strefa z aktywnej wtyczki. Pozycja
 * jest zaokrąglana do 0,01° (ok. 1 km) — to wystarcza pogodzie, a klucz cache prognoz nie zmienia
 * się przy każdym drgnięciu odbiornika. Dopóki urządzenie zostaje w tej samej „kratce", sieć nie jest pytana.
 */
@Singleton
internal class DefaultCurrentLocationRepository @Inject constructor(
    private val device: DeviceLocationSource,
    private val registry: WeatherBackendRegistry,
    private val store: SavedLocationsStore,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : CurrentLocationRepository {

    override fun observeCurrentLocation(): Flow<Location?> =
        store.state.map { it.current }.distinctUntilChanged()

    override suspend fun refresh(languageTag: String, force: Boolean): CurrentLocationOutcome {
        val active = registry.currentActiveState()
        if (!active.plugin.descriptor.capabilities.supportsCoordinatesForecast) {
            return CurrentLocationOutcome.Unavailable
        }
        return when (val fix = device.currentPosition(force = force)) {
            DeviceFix.PermissionMissing -> CurrentLocationOutcome.PermissionMissing
            DeviceFix.Unavailable -> CurrentLocationOutcome.Unavailable
            is DeviceFix.Position -> resolve(
                active = active,
                geocode = Geocode(roundToGrid(fix.latitude), roundToGrid(fix.longitude)),
                languageTag = languageTag,
                approximate = !fix.precise,
            )
        }
    }

    override fun hasPermission(): Boolean = device.hasPermission()

    private suspend fun resolve(
        active: ActiveBackendState,
        geocode: Geocode,
        languageTag: String,
        approximate: Boolean,
    ): CurrentLocationOutcome = withContext(defaultDispatcher) {
        val state = store.state.first()
        val known = state.current
        // To samo miejsce i ten sam język nazwy: nie ma o co pytać serwisu. Przy pozycji
        // przybliżonej (COARSE) system celowo przesuwa odczyt o ~2 km — trzymamy znane miejsce
        // w obrębie histerezy, żeby uniknąć skakania między dwoma kluczami cache.
        val samePlace = known != null &&
            state.currentLanguageTag == languageTag &&
            (known.geocode == geocode || (approximate && haversineKm(known.geocode, geocode) <= APPROXIMATE_STABILITY_KM))
        if (samePlace) {
            return@withContext CurrentLocationOutcome.Located(known, approximate)
        }

        val geocoding = active.plugin.geocoding
        if (geocoding == null) {
            val fallback = coordinateLocation(geocode)
            store.update { it.copy(current = fallback, currentLanguageTag = languageTag) }
            return@withContext CurrentLocationOutcome.Located(fallback, approximate)
        }
        if (active.status == BackendConfigStatus.REQUIRED_MISSING) {
            return@withContext CurrentLocationOutcome.Failed(WeatherError.ConfigurationRequired)
        }

        when (val result = geocoding.reverseGeocode(geocode, languageTag)) {
            is ReverseGeocodeOutcome.Found -> {
                val location = result.location.copy(id = LocationId.CURRENT, geocode = geocode)
                store.update { it.copy(current = location, currentLanguageTag = languageTag) }
                CurrentLocationOutcome.Located(location, approximate)
            }
            ReverseGeocodeOutcome.NotFound -> {
                val fallback = coordinateLocation(geocode)
                store.update { it.copy(current = fallback, currentLanguageTag = languageTag) }
                CurrentLocationOutcome.Located(fallback, approximate)
            }
            is ReverseGeocodeOutcome.Failed -> CurrentLocationOutcome.Failed(result.error)
        }
    }

    private fun coordinateLocation(geocode: Geocode): Location = Location(
        id = LocationId.CURRENT,
        name = geocode.asQuery(),
        geocode = geocode,
    )

    /**
     * Siatka 0,01° (ok. 1,1 × 0,7 km): przy dokładnej pozycji nie zmienia prognozy (komórki siatki
     * serwisu są większe), a stabilizuje klucz cache i nie wysyła do serwisu pozycji co do metra.
     */
    private fun roundToGrid(degrees: Double): Double = round(degrees * GRID) / GRID

    private companion object {
        const val GRID = 100.0
        /** Maksymalny rozrzut dwóch przybliżonych odczytów Androida (promień ~2 km → średnica ~4 km). */
        const val APPROXIMATE_STABILITY_KM = 4.0
    }
}

/** Odległość po łuku wielkiego koła w kilometrach (wzór haversine). */
private fun haversineKm(a: Geocode, b: Geocode): Double {
    val dLat = Math.toRadians(b.latitude - a.latitude)
    val dLon = Math.toRadians(b.longitude - a.longitude)
    val sinLat = sin(dLat / 2)
    val sinLon = sin(dLon / 2)
    val h = sinLat * sinLat + cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sinLon * sinLon
    return 2.0 * EARTH_RADIUS_KM * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

private const val EARTH_RADIUS_KM = 6_371.0
