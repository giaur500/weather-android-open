package emsoft.weather.feature.map.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RadarTimeline
import emsoft.weather.core.domain.model.RadarTimelineOutcome
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.repository.RadarMapRepository
import emsoft.weather.core.domain.repository.SettingsRepository
import emsoft.weather.core.domain.usecase.ObserveLocationUseCase
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.DeviceFormatProvider
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.toErrorKind
import emsoft.weather.core.ui.presentation.STATE_STOP_TIMEOUT_MILLIS
import emsoft.weather.feature.map.PrecipitationMapKey
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Stan pełnoekranowej mapy pogody: obserwuje lokalizację i jednostki, zarządza wybraną warstwą
 * ([WeatherMapLayer], domyślnie [WeatherMapLayer.PRECIPITATION]), pobiera 15-minutową serię
 * klatek z [RadarMapRepository] oraz steruje animacją osi czasu i legendą.
 */
@HiltViewModel(assistedFactory = PrecipitationMapViewModel.Factory::class)
class PrecipitationMapViewModel @AssistedInject constructor(
    @Assisted private val key: PrecipitationMapKey,
    observeLocation: ObserveLocationUseCase,
    settingsRepository: SettingsRepository,
    private val deviceFormatProvider: DeviceFormatProvider,
    private val radarMapRepository: RadarMapRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(key: PrecipitationMapKey): PrecipitationMapViewModel
    }

    private data class RadarState(
        val selectedLayer: WeatherMapLayer = WeatherMapLayer.PRECIPITATION,
        val timeline: RadarTimeline? = null,
        val selectedIndex: Int = 0,
        val isPlaying: Boolean = false,
        val isLoading: Boolean = true,
        val error: ErrorKind? = null,
        val isLegendExpanded: Boolean = false,
    )

    private val radarState = MutableStateFlow(RadarState())
    private var playbackJob: Job? = null
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            radarMapRepository.observeSupportedLayers().collect { layers ->
                if (layers.isEmpty()) {
                    loadJob?.cancel()
                    stopPlayback()
                    radarState.update {
                        it.copy(
                            timeline = null,
                            isPlaying = false,
                            isLoading = false,
                            error = ErrorKind.LOCATION_NOT_SUPPORTED,
                        )
                    }
                } else {
                    val current = radarState.value
                    val target = if (current.selectedLayer in layers) current.selectedLayer else layers.first()
                    if (current.selectedLayer != target) {
                        stopPlayback()
                        radarState.update { it.copy(selectedLayer = target, isPlaying = false, error = null) }
                    }
                    loadTimeline(layer = target, forceRefresh = false, preferredTimestamp = null)
                }
            }
        }
    }

    val uiState: StateFlow<PrecipitationMapUiState> = combine(
        observeLocation(LocationId(key.locationId)),
        settingsRepository.settings,
        radarMapRepository.observeSupportedLayers(),
        radarState,
    ) { location, settings, supportedLayers, radar ->
        if (location == null) {
            PrecipitationMapUiState.Missing(key.night)
        } else {
            val device = deviceFormatProvider.current()
            val zone = location.timeZone
                ?.let { tz -> runCatching { ZoneId.of(tz) }.getOrNull() }
                ?: ZoneId.systemDefault()
            val selected = if (supportedLayers.isEmpty() || radar.selectedLayer in supportedLayers) {
                radar.selectedLayer
            } else {
                supportedLayers.first()
            }
            val overlay = mapOverlay(radar, zone, device)
            PrecipitationMapUiState.Content(
                locationName = location.name,
                geocode = location.geocode,
                isNight = key.night,
                unitSystem = settings.unitSystem ?: device.regionUnits,
                availableLayers = supportedLayers,
                selectedLayer = selected,
                legend = if (supportedLayers.isEmpty()) null else radarMapRepository.legend(selected),
                overlay = overlay,
                isLegendExpanded = radar.isLegendExpanded,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STATE_STOP_TIMEOUT_MILLIS),
        initialValue = PrecipitationMapUiState.Loading(key.night),
    )

    fun onSelectLayer(layer: WeatherMapLayer) {
        val current = radarState.value
        if (current.selectedLayer == layer && current.timeline != null) return
        stopPlayback()
        val preferredTimestamp = current.timeline?.frames?.getOrNull(current.selectedIndex)?.timestamp
        radarState.update { it.copy(selectedLayer = layer, isPlaying = false, error = null) }
        loadTimeline(layer = layer, forceRefresh = false, preferredTimestamp = preferredTimestamp)
    }

    fun onRetryRadar() {
        val current = radarState.value
        val preferredTimestamp = current.timeline?.frames?.getOrNull(current.selectedIndex)?.timestamp
        loadTimeline(layer = current.selectedLayer, forceRefresh = true, preferredTimestamp = preferredTimestamp)
    }

    fun onToggleLegend() {
        radarState.update { it.copy(isLegendExpanded = !it.isLegendExpanded) }
    }

    fun onSelectFrame(index: Int) {
        stopPlayback()
        radarState.update { current ->
            val frames = current.timeline?.frames ?: return@update current
            current.copy(
                selectedIndex = index.coerceIn(0, frames.lastIndex),
                isPlaying = false,
            )
        }
    }

    fun onTogglePlayback() {
        val current = radarState.value
        val frameCount = current.timeline?.frames?.size ?: return
        if (frameCount <= 1) return

        if (current.isPlaying) {
            stopPlayback()
            radarState.update { it.copy(isPlaying = false) }
        } else {
            radarState.update { it.copy(isPlaying = true) }
            startPlayback()
        }
    }

    private fun startPlayback() {
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            while (true) {
                delay(PLAYBACK_STEP_MILLIS)
                var keepGoing = true
                radarState.update { state ->
                    val count = state.timeline?.frames?.size ?: 0
                    if (!state.isPlaying || count <= 1) {
                        keepGoing = false
                        state.copy(isPlaying = false)
                    } else {
                        state.copy(selectedIndex = (state.selectedIndex + 1) % count)
                    }
                }
                if (!keepGoing) break
            }
        }
    }

    private fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
    }

    private fun loadTimeline(
        layer: WeatherMapLayer,
        forceRefresh: Boolean,
        preferredTimestamp: Instant?,
    ) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            radarState.update { it.copy(isLoading = true) }
            when (val outcome = radarMapRepository.loadPrecipitationTimeline(layer = layer, forceRefresh = forceRefresh)) {
                is RadarTimelineOutcome.Ready -> {
                    val timeline = outcome.timeline
                    val targetIndex = preferredTimestamp?.let { wanted ->
                        timeline.frames.indices.minByOrNull { idx ->
                            abs(timeline.frames[idx].timestamp.epochSecond - wanted.epochSecond)
                        }
                    } ?: timeline.initialFrameIndex
                    radarState.update { state ->
                        if (state.selectedLayer != layer) {
                            state
                        } else {
                            state.copy(
                                timeline = timeline,
                                selectedIndex = targetIndex.coerceIn(0, timeline.frames.lastIndex),
                                isLoading = false,
                                error = null,
                            )
                        }
                    }
                }
                RadarTimelineOutcome.Unavailable -> {
                    radarState.update { state ->
                        if (state.selectedLayer != layer) {
                            state
                        } else {
                            state.copy(
                                timeline = null,
                                isPlaying = false,
                                isLoading = false,
                                error = ErrorKind.LOCATION_NOT_SUPPORTED,
                            )
                        }
                    }
                }
                is RadarTimelineOutcome.Failed -> {
                    radarState.update { state ->
                        if (state.selectedLayer != layer) {
                            state
                        } else {
                            state.copy(
                                timeline = null,
                                isPlaying = false,
                                isLoading = false,
                                error = outcome.error.toErrorKind(),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun mapOverlay(state: RadarState, zone: ZoneId, device: DeviceFormat): RadarOverlayUi {
        val timeline = state.timeline
        if (timeline != null) {
            val zoned = timeline.frames.map { it.timestamp.atZone(zone) }
            val stepSeconds = timeline.frames
                .zipWithNext { a, b -> b.timestamp.epochSecond - a.timestamp.epochSecond }
                .minOrNull() ?: QUARTER_HOUR_SECONDS
            val isHourly = stepSeconds >= HOUR_SECONDS
            val spansMultipleDays = zoned.first().toLocalDate() != zoned.last().toLocalDate()

            val timeFormatter = when {
                isHourly && spansMultipleDays && device.is24Hour -> DAY_TIME_FORMAT_24H.withLocale(device.locale)
                isHourly && spansMultipleDays -> DAY_TIME_FORMAT_12H.withLocale(device.locale)
                device.is24Hour -> TIME_FORMAT_24H
                else -> TIME_FORMAT_12H.withLocale(device.locale)
            }
            val hour12Formatter = HOUR_FORMAT_12H.withLocale(device.locale)
            val dayTickFormatter = DAY_TICK_FORMAT.withLocale(device.locale)

            // Dla serii 15-min wybieramy jedną etykietę na godzinę (preferując :00, a dla serii :05/:20/:35/:50 — :05).
            val quarterHourTickIndices: Set<Int> = if (!isHourly) {
                zoned.withIndex()
                    .filter { it.value.minute < 15 }
                    .groupBy { it.value.toLocalDate() to it.value.hour }
                    .values
                    .map { group -> (group.firstOrNull { it.value.minute == 0 } ?: group.first()).index }
                    .toSet()
            } else {
                emptySet()
            }

            val frames = timeline.frames.mapIndexed { idx, frame ->
                val local = zoned[idx]
                val hourTick = if (isHourly) {
                    when {
                        local.hour == 0 && spansMultipleDays -> dayTickFormatter.format(local)
                        local.hour % HOURLY_MAJOR_TICK_STEP == 0 ->
                            if (device.is24Hour) local.hour.toString() else hour12Formatter.format(local)
                        else -> null
                    }
                } else if (idx in quarterHourTickIndices) {
                    if (device.is24Hour) local.hour.toString() else hour12Formatter.format(local)
                } else {
                    null
                }
                RadarFrameUi(
                    frame = frame,
                    timeLabel = timeFormatter.format(local),
                    hourTickLabel = hourTick,
                )
            }
            return RadarOverlayUi.Ready(
                frames = frames,
                selectedIndex = state.selectedIndex.coerceIn(0, frames.lastIndex),
                isPlaying = state.isPlaying,
            )
        }
        val error = state.error
        return if (error != null) {
            RadarOverlayUi.Error(kind = error, isRetrying = state.isLoading)
        } else {
            RadarOverlayUi.Loading
        }
    }

    internal companion object {
        const val PLAYBACK_STEP_MILLIS = 700L
        private const val QUARTER_HOUR_SECONDS = 900L
        private const val HOUR_SECONDS = 3600L
        private const val HOURLY_MAJOR_TICK_STEP = 3
        private val TIME_FORMAT_24H: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        private val TIME_FORMAT_12H: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
        private val DAY_TIME_FORMAT_24H: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, HH:mm")
        private val DAY_TIME_FORMAT_12H: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, h:mm a")
        private val HOUR_FORMAT_12H: DateTimeFormatter = DateTimeFormatter.ofPattern("h a")
        private val DAY_TICK_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE")
    }
}
