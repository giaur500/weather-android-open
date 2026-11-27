package emsoft.weather.feature.map.presentation

import androidx.compose.runtime.Immutable
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.MapLegendSpec
import emsoft.weather.core.domain.model.RadarFrame
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.ui.model.ErrorKind

/** Pojedynczy punkt na 15-minutowej osi czasu mapy opadów. */
@Immutable
data class RadarFrameUi(
    val frame: RadarFrame,
    /** Godzina sformatowana w strefie lokalizacji (np. `14:45`). */
    val timeLabel: String,
    /** Etykieta pełnej godziny pod kreską podziałki (np. `15`, `16`), albo `null` dla kwadransów. */
    val hourTickLabel: String?,
)

/** Stan warstwy opadów nakładanej na mapę wektorową. */
@Immutable
sealed interface RadarOverlayUi {
    data object Loading : RadarOverlayUi

    @Immutable
    data class Ready(
        val frames: List<RadarFrameUi>,
        val selectedIndex: Int,
        val isPlaying: Boolean,
    ) : RadarOverlayUi {
        val current: RadarFrameUi get() = frames[selectedIndex]
    }

    @Immutable
    data class Error(val kind: ErrorKind, val isRetrying: Boolean) : RadarOverlayUi
}

/** Stan ekranu pełnoekranowej mapy opadów. */
@Immutable
sealed interface PrecipitationMapUiState {
    val isNight: Boolean?

    @Immutable
    data class Loading(override val isNight: Boolean? = null) : PrecipitationMapUiState

    @Immutable
    data class Missing(override val isNight: Boolean? = null) : PrecipitationMapUiState

    @Immutable
    data class Content(
        val locationName: String,
        val geocode: Geocode,
        override val isNight: Boolean?,
        val unitSystem: UnitSystem,
        val availableLayers: List<WeatherMapLayer> = WeatherMapLayer.entries,
        val selectedLayer: WeatherMapLayer = WeatherMapLayer.PRECIPITATION,
        val legend: MapLegendSpec? = null,
        val overlay: RadarOverlayUi,
        val isLegendExpanded: Boolean = false,
    ) : PrecipitationMapUiState
}
