package emsoft.weather.feature.airquality.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.ui.presentation.ForecastFeed
import emsoft.weather.core.ui.presentation.STATE_STOP_TIMEOUT_MILLIS
import emsoft.weather.feature.airquality.AirQualityKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Stan ekranu „Jakość powietrza” dla lokalizacji z klucza nawigacji. */
@HiltViewModel(assistedFactory = AirQualityViewModel.Factory::class)
class AirQualityViewModel @AssistedInject constructor(
    @Assisted private val key: AirQualityKey,
    feed: ForecastFeed,
    private val mapper: AirQualityUiStateMapper,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(key: AirQualityKey): AirQualityViewModel
    }

    private val session = feed.open(LocationId(key.locationId), viewModelScope)

    val uiState: StateFlow<AirQualityUiState> =
        session.snapshots
            .map { mapper.map(it, key.night) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_STOP_TIMEOUT_MILLIS),
                initialValue = AirQualityUiState.Loading(key.night),
            )

    fun onRefresh() = session.refresh()

    fun onMessageShown() = session.messageShown()
}
