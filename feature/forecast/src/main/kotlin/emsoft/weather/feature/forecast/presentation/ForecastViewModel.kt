package emsoft.weather.feature.forecast.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RadarFrame
import emsoft.weather.core.domain.model.RadarTimelineOutcome
import emsoft.weather.core.domain.repository.BackendRepository
import emsoft.weather.core.domain.repository.LanguageProvider
import emsoft.weather.core.domain.repository.LocationRepository
import emsoft.weather.core.domain.repository.RadarMapRepository
import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.presentation.ForecastFeed
import emsoft.weather.core.ui.presentation.STATE_STOP_TIMEOUT_MILLIS
import emsoft.weather.feature.forecast.ForecastKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Stan ekranu szczegółów lokalizacji wskazanej kluczem nawigacji. Dane i odświeżanie dostarcza
 * wspólne [ForecastFeed]; tu powstaje z nich model ekranu, razem z przyciskiem „Zapisz" dla
 * miejscowości oglądanej bez zapisania (stuknięty wynik wyszukiwania) oraz dynamiczną atrybucją
 * i dostępnością mapy z aktywnej wtyczki ([BackendRepository]).
 */
@HiltViewModel(assistedFactory = ForecastViewModel.Factory::class)
class ForecastViewModel @AssistedInject constructor(
    @Assisted private val key: ForecastKey,
    private val savedStateHandle: SavedStateHandle,
    feed: ForecastFeed,
    private val mapper: ForecastUiStateMapper,
    private val locationRepository: LocationRepository,
    private val radarMapRepository: RadarMapRepository,
    private val backendRepository: BackendRepository,
    private val languageProvider: LanguageProvider,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(key: ForecastKey): ForecastViewModel
    }

    private val locationId = LocationId(key.locationId)
    private val session = feed.open(locationId, viewModelScope)

    /** Pokazywana miejscowość — ta trafia na listę po „Zapisz". */
    private var shownLocation: Location? = null

    /** Przycisk „Zapisz" był na tym ekranie, więc po zapisaniu pokazujemy „Zapisano", a nie nic. */
    private var saveOffered: Boolean
        get() = savedStateHandle[KEY_SAVE_OFFERED] ?: false
        set(value) {
            savedStateHandle[KEY_SAVE_OFFERED] = value
        }

    private val isSavedFlow = locationRepository.observeSavedLocations()
        .map { saved -> saved.any { it.id == locationId } }
        .distinctUntilChanged()

    private val radarRefreshToken = MutableStateFlow(0)

    /**
     * Bieżąca klatka radaru dla kafelka „Mapa pogody”: dla backendu bez map od razu emituje `null`
     * i nie wykonuje żadnych żądań; dla backendu z mapą dokłada pierwszą wspieraną warstwę.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val currentRadarFrameFlow = combine(
        radarRefreshToken,
        backendRepository.observeActiveBackend()
            .map { it.revision to it.descriptor.capabilities.mapLayers.firstOrNull() }
            .distinctUntilChanged(),
        ::Pair,
    ).flatMapLatest { (token, backendRadar) ->
        val (_, defaultLayer) = backendRadar
        flow<RadarFrame?> {
            if (defaultLayer == null) {
                emit(null)
                return@flow
            }
            if (token == 0) emit(null)
            val outcome = radarMapRepository.loadPrecipitationTimeline(
                layer = defaultLayer,
                forceRefresh = token > 0,
            )
            if (outcome is RadarTimelineOutcome.Ready) {
                emit(outcome.timeline.currentFrame)
            }
        }
    }

    val uiState: StateFlow<ForecastUiState> =
        combine(
            session.snapshots,
            isSavedFlow,
            currentRadarFrameFlow,
            backendRepository.observeActiveBackend(),
        ) { snapshot, isSaved, radarFrame, activeBackend ->
            val location = (snapshot.state as? ForecastState.Available)?.location
            shownLocation = location
            val attribution = activeBackend.descriptor.attribution
            val sourceUrl = location?.let { backendRepository.forecastUrl(it, languageProvider.systemLanguageTag()) }
            val supportsMap = activeBackend.descriptor.capabilities.mapLayers.isNotEmpty()
            val state = mapper.map(
                snapshot = snapshot,
                nightHint = key.night,
                sourceName = attribution.displayName,
                sourceUrl = sourceUrl,
                supportsMap = supportsMap,
            )
            if (state is ForecastUiState.Content) {
                state.copy(
                    save = saveState(isSaved = isSaved),
                    mapPreview = state.mapPreview?.copy(radarFrame = radarFrame),
                )
            } else {
                state
            }
        }
            .stateIn(
                scope = viewModelScope,
                // Po 5 s bez obserwatora (ekran zasłonięty, aplikacja w tle) strumień się zatrzymuje,
                // a po powrocie startuje od nowa — i wtedy znów oszczędnie odświeża.
                started = SharingStarted.WhileSubscribed(STATE_STOP_TIMEOUT_MILLIS),
                initialValue = ForecastUiState.Loading(key.night),
            )

    /** Pociągnięcie w dół albo „Spróbuj ponownie": komplet z sieci. */
    fun onRefresh() {
        session.refresh()
        radarRefreshToken.update { it + 1 }
    }

    fun onMessageShown() = session.messageShown()

    /** „Zapisz" w pasku tytułu — to samo co „+" przy wyniku wyszukiwania (na koniec listy). */
    fun onSaveClick() {
        // Tylko gdy przycisk był pokazany — aktualnej lokalizacji (z GPS) nie zapisujemy.
        val location = shownLocation?.takeIf { saveOffered } ?: return
        viewModelScope.launch { locationRepository.save(location) }
    }

    private fun saveState(isSaved: Boolean): SaveUi = when {
        locationId == LocationId.CURRENT -> SaveUi.NONE
        !isSaved -> SaveUi.OFFERED.also { saveOffered = true }
        saveOffered -> SaveUi.SAVED
        else -> SaveUi.NONE
    }

    private companion object {
        const val KEY_SAVE_OFFERED = "save_offered"
    }
}
