package emsoft.weather.feature.daily.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.ui.presentation.ForecastFeed
import emsoft.weather.core.ui.presentation.STATE_STOP_TIMEOUT_MILLIS
import emsoft.weather.feature.daily.DailyKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Stan ekranu prognozy wielodniowej: prognoza lokalizacji z klucza i zaznaczony dzień. */
@HiltViewModel(assistedFactory = DailyViewModel.Factory::class)
class DailyViewModel @AssistedInject constructor(
    @Assisted private val key: DailyKey,
    private val savedStateHandle: SavedStateHandle,
    feed: ForecastFeed,
    private val mapper: DailyUiStateMapper,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(key: DailyKey): DailyViewModel
    }

    private val session = feed.open(LocationId(key.locationId), viewModelScope)
    private val selectedDate = savedStateHandle.getStateFlow(KEY_SELECTED_DATE, key.date)

    val uiState: StateFlow<DailyUiState> =
        combine(session.snapshots, selectedDate) { snapshot, date -> mapper.map(snapshot, date, key.night) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_STOP_TIMEOUT_MILLIS),
                initialValue = DailyUiState.Loading(key.night),
            )

    fun onDaySelected(date: String) {
        savedStateHandle[KEY_SELECTED_DATE] = date
    }

    fun onRefresh() = session.refresh()

    fun onMessageShown() = session.messageShown()

    private companion object {
        const val KEY_SELECTED_DATE = "selected_date"
    }
}
