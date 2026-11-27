package emsoft.weather.feature.sun.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.ui.presentation.ForecastFeed
import emsoft.weather.core.ui.presentation.STATE_STOP_TIMEOUT_MILLIS
import emsoft.weather.feature.sun.SunKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Stan ekranu „Wschód i zachód słońca" dla lokalizacji i dnia z klucza nawigacji. */
@HiltViewModel(assistedFactory = SunViewModel.Factory::class)
class SunViewModel @AssistedInject constructor(
    @Assisted private val key: SunKey,
    feed: ForecastFeed,
    private val mapper: SunUiStateMapper,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(key: SunKey): SunViewModel
    }

    private val session = feed.open(LocationId(key.locationId), viewModelScope)

    val uiState: StateFlow<SunUiState> =
        session.snapshots
            .map { mapper.map(it, key.date, key.night) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_STOP_TIMEOUT_MILLIS),
                initialValue = SunUiState.Loading(key.night),
            )

    fun onRefresh() = session.refresh()

    fun onMessageShown() = session.messageShown()
}
