package emsoft.weather.feature.locations.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.ActiveBackendSnapshot
import emsoft.weather.core.domain.model.CurrentLocationOutcome
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.listLabels
import emsoft.weather.core.domain.repository.BackendRepository
import emsoft.weather.core.domain.repository.LocationRepository
import emsoft.weather.core.domain.repository.SettingsRepository
import emsoft.weather.core.domain.usecase.LocationOverview
import emsoft.weather.core.domain.usecase.LocationOverviews
import emsoft.weather.core.domain.usecase.ObserveLocationOverviewsUseCase
import emsoft.weather.core.domain.usecase.RefreshCurrentLocationUseCase
import emsoft.weather.core.domain.usecase.RefreshOverviewsUseCase
import emsoft.weather.core.ui.mapper.WeatherIcons
import emsoft.weather.core.ui.mapper.WeatherUiMapper
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.toErrorKind
import emsoft.weather.core.ui.presentation.STATE_STOP_TIMEOUT_MILLIS
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Stan listy lokalizacji. Skróty prognoz płyną z domeny (cache), a ViewModel dokłada odświeżanie
 * i ustalanie aktualnej lokalizacji: oszczędnie za każdym razem, gdy lista zaczyna być
 * obserwowana (start, powrót z innego ekranu), po zmianie aktywnego backendu lub jego konfiguracji,
 * i w całości na życzenie.
 */
@HiltViewModel
class LocationsViewModel @Inject constructor(
    observeOverviews: ObserveLocationOverviewsUseCase,
    private val refreshOverviews: RefreshOverviewsUseCase,
    private val refreshCurrentLocation: RefreshCurrentLocationUseCase,
    private val locationRepository: LocationRepository,
    private val backendRepository: BackendRepository,
    settingsRepository: SettingsRepository,
    mapperFactory: WeatherUiMapperFactory,
    /** Które ostrzeżenia obowiązują w chwili składania kart. */
    private val clock: Clock,
) : ViewModel() {

    private data class Status(
        val isRefreshing: Boolean = false,
        /** Wynik ostatniego ustalania pozycji; `null`, dopóki żadne się nie zakończyło. */
        val location: CurrentLocationOutcome? = null,
        val message: LocationsMessage? = null,
        /** Lokalizacje nieobsługiwane przez aktywny backend w rewizji [unsupportedForRevision]. */
        val unsupportedLocations: Set<LocationId> = emptySet(),
        val unsupportedForRevision: Long? = null,
    )

    private val status = MutableStateFlow(Status())
    private var refreshJob: Job? = null
    private var refreshGeneration = 0L

    /** Aktualna lokalizacja widziana ostatnio na liście — żeby rozpoznać, że się zmieniła. */
    private var lastCurrent: Location? = null

    /** Ostatnio widziana rewizja aktywnego backendu (zmiana wyzwala ponowne odświeżenie AUTO). */
    private var lastBackendRevision: Long? = null

    private data class Removal(val location: Location, val position: Int)

    /** Ostatnio usunięta lokalizacja — do cofnięcia. */
    private var lastRemoved: Removal? = null
    private var removals = 0

    val uiState: StateFlow<LocationsUiState> =
        combine(
            observeOverviews()
                .onStart {
                    lastBackendRevision = null
                    refresh(RefreshMode.AUTO)
                }
                .onEach { lastCurrent = it.current?.location },
            backendRepository.observeActiveBackend()
                .onEach { snapshot ->
                    val previous = lastBackendRevision
                    lastBackendRevision = snapshot.revision
                    if (previous != null && previous != snapshot.revision) {
                        status.update { it.copy(unsupportedLocations = emptySet(), unsupportedForRevision = null) }
                        refresh(RefreshMode.AUTO, restart = true)
                    }
                },
            settingsRepository.settings
                .map { it.unitSystem }
                .distinctUntilChanged()
                .map(mapperFactory::create),
            status,
            ::toUiState,
        ).stateIn(
            scope = viewModelScope,
            // Po 5 s bez obserwatora (inny ekran, aplikacja w tle) strumień się zatrzymuje,
            // a po powrocie startuje od nowa — i wtedy lista znów oszczędnie się odświeża.
            started = SharingStarted.WhileSubscribed(STATE_STOP_TIMEOUT_MILLIS),
            initialValue = LocationsUiState(),
        )

    /** Pociągnięcie w dół albo „Spróbuj ponownie": komplet z sieci i ponowne ustalenie pozycji. */
    fun onRefresh() = refresh(RefreshMode.FORCE)

    /** Odpowiedź użytkownika na prośbę o uprawnienie do lokalizacji. */
    fun onPermissionResult(granted: Boolean) {
        if (granted) {
            refresh(RefreshMode.AUTO, restart = true)
        } else {
            status.update { it.copy(message = LocationsMessage.PermissionDenied) }
        }
    }

    /** Usuwa zapisaną lokalizację (przesunięcie karty) i zostawia możliwość cofnięcia. */
    fun onRemove(locationId: String) {
        viewModelScope.launch {
            val saved = locationRepository.observeSavedLocations().first()
            val index = saved.indexOfFirst { it.id.value == locationId }
            if (index < 0) return@launch
            val location = saved[index]
            lastRemoved = Removal(location, index)
            locationRepository.remove(location.id)
            status.update { it.copy(message = LocationsMessage.Removed(location.name, token = ++removals)) }
        }
    }

    /** Przywraca ostatnio usuniętą lokalizację na jej dawne miejsce na liście. */
    fun onUndoRemove() {
        val removal = lastRemoved ?: return
        lastRemoved = null
        viewModelScope.launch { locationRepository.save(removal.location, removal.position) }
    }

    /** Nowa kolejność zapisanych lokalizacji (przeciągnięta karta albo czynność czytnika ekranu). */
    fun onReorder(order: List<String>) {
        viewModelScope.launch { locationRepository.reorder(order.map(::LocationId)) }
    }

    fun onMessageShown() {
        status.update { it.copy(message = null) }
    }

    private fun refresh(mode: RefreshMode, restart: Boolean = false) {
        if (refreshJob?.isActive == true) {
            if (!restart) return
            refreshGeneration++
            refreshJob?.cancel()
        }
        val generation = ++refreshGeneration
        refreshJob = viewModelScope.launch {
            status.update { it.copy(isRefreshing = true) }
            var completed = false
            try {
                val activeSnapshot = backendRepository.observeActiveBackend().first()
                val supportsGps = activeSnapshot.descriptor.capabilities.supportsCoordinatesForecast
                val (error, unsupported) = coroutineScope {
                    // Ustalanie pozycji bywa wolne, więc zapisane lokalizacje odświeżają się równolegle.
                    val moved = async { if (supportsGps) locate(force = mode == RefreshMode.FORCE) else false }
                    val first = refreshOverviews(mode)
                    // Nowa aktualna lokalizacja nie ma jeszcze prognozy; pozostałe są już świeże,
                    // więc druga, oszczędna runda pobiera tylko ją.
                    val second = if (moved.await()) refreshOverviews(RefreshMode.AUTO) else null
                    val allErrors = first.errors + second?.errors.orEmpty()
                    // Brak obsługi lokalizacji pokazujemy bezpośrednio na wyszarzonych kartach, bez wyskakującego paska.
                    val popupError = allErrors.firstOrNull { it !is WeatherError.LocationNotSupported }
                    val allUnsupported = second?.unsupportedLocations ?: first.unsupportedLocations
                    popupError to allUnsupported
                }
                status.update {
                    it.copy(
                        isRefreshing = false,
                        unsupportedLocations = unsupported,
                        unsupportedForRevision = activeSnapshot.revision,
                        message = error?.let { failure -> LocationsMessage.RefreshFailed(failure.toErrorKind()) } ?: it.message,
                    )
                }
                completed = true
            } finally {
                if (!completed && refreshGeneration == generation) {
                    status.update { it.copy(isRefreshing = false) }
                }
            }
        }
    }

    /** Ustala aktualną lokalizację; zwraca `true`, gdy jest inna niż dotąd pokazywana. */
    private suspend fun locate(force: Boolean): Boolean {
        val before = lastCurrent
        val outcome = refreshCurrentLocation(force = force)
        status.update { it.copy(location = outcome) }
        return outcome is CurrentLocationOutcome.Located && outcome.location != before
    }

    private fun toUiState(
        overviews: LocationOverviews,
        activeBackend: ActiveBackendSnapshot,
        mapper: WeatherUiMapper,
        status: Status,
    ): LocationsUiState {
        val supportsGps = activeBackend.descriptor.capabilities.supportsCoordinatesForecast
        val unsupported = if (status.unsupportedForRevision == activeBackend.revision) {
            status.unsupportedLocations
        } else {
            emptySet()
        }
        val current = overviews.current
        // Miejscowości o tej samej nazwie odróżnia na liście region (tak samo podpisane są skróty ikony).
        val labels = overviews.saved.map { it.location }.listLabels()
        return LocationsUiState(
            isLoading = false,
            current = if (!supportsGps) {
                null
            } else {
                when {
                    // Bez uprawnienia nie pokazujemy dawnej pozycji jako aktualnej.
                    status.location == CurrentLocationOutcome.PermissionMissing -> CurrentLocationUi.PermissionNeeded
                    current != null -> CurrentLocationUi.Available(
                        card(current, mapper, unsupported = unsupported),
                        approximate = (status.location as? CurrentLocationOutcome.Located)?.approximate == true,
                    )
                    status.location == null || status.location is CurrentLocationOutcome.Located -> CurrentLocationUi.Locating
                    else -> CurrentLocationUi.Unavailable
                }
            },
            saved = overviews.saved.mapIndexed { index, overview ->
                card(overview, mapper, name = labels[index], unsupported = unsupported)
            },
            isRefreshing = status.isRefreshing,
            message = status.message,
        )
    }

    private fun card(
        overview: LocationOverview,
        mapper: WeatherUiMapper,
        name: String = overview.location.name,
        unsupported: Set<LocationId> = emptySet(),
    ): LocationCardUi {
        val location = overview.location
        val forecast = overview.forecast
        val isUnavailable = location.id in unsupported && forecast == null
        val current = forecast?.current
        val today = forecast?.let(mapper::todayForecast)
        val highLow = mapper.highLow(today)
        val format = mapper.format
        return LocationCardUi(
            id = location.id.value,
            name = name,
            condition = current?.condition,
            high = highLow?.first,
            low = highLow?.second,
            temperature = current?.temperature?.let(format::temperature),
            glyph = current?.let { WeatherIcons.glyph(it.conditionKind) },
            isNight = forecast?.let(mapper::isNight),
            alert = forecast?.let { mapper.alertBadge(it, clock.instant()) },
            isUnavailable = isUnavailable,
        )
    }
}
