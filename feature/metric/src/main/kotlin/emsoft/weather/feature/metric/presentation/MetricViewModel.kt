package emsoft.weather.feature.metric.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.ui.presentation.ForecastFeed
import emsoft.weather.core.ui.presentation.STATE_STOP_TIMEOUT_MILLIS
import emsoft.weather.feature.metric.MetricKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Stan ekranu „godzina po godzinie" dla miary, lokalizacji i dnia z klucza nawigacji. */
@HiltViewModel(assistedFactory = MetricViewModel.Factory::class)
class MetricViewModel @AssistedInject constructor(
    @Assisted private val key: MetricKey,
    feed: ForecastFeed,
    private val mapper: MetricUiStateMapper,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(key: MetricKey): MetricViewModel
    }

    private val session = feed.open(LocationId(key.locationId), viewModelScope)

    val uiState: StateFlow<MetricUiState> =
        session.snapshots
            .map { mapper.map(it, key.metric, key.date, key.night) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_STOP_TIMEOUT_MILLIS),
                initialValue = MetricUiState.Loading(key.metric, key.night),
            )

    fun onRefresh() = session.refresh()

    fun onMessageShown() = session.messageShown()
}
