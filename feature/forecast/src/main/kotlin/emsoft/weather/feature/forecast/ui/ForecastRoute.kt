package emsoft.weather.feature.forecast.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.forecast.ForecastKey
import emsoft.weather.feature.forecast.presentation.ForecastViewModel

/** Część stanowa ekranu: pobiera ViewModel dla klucza i przekazuje stan do bezstanowego [ForecastScreen]. */
@Composable
internal fun ForecastRoute(
    key: ForecastKey,
    onBack: () -> Unit,
    onOpenDay: (date: String, night: Boolean?) -> Unit,
    onOpenMetric: (metric: MetricKind, night: Boolean?) -> Unit,
    onOpenSun: (night: Boolean?) -> Unit,
    onOpenAirQuality: (night: Boolean?) -> Unit,
    onOpenMap: (night: Boolean?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ForecastViewModel = hiltViewModel<ForecastViewModel, ForecastViewModel.Factory>(
        creationCallback = { factory -> factory.create(key) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ForecastScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onDayClick = { date -> onOpenDay(date, uiState.isNight) },
        onMetricClick = { metric -> onOpenMetric(metric, uiState.isNight) },
        onSunClick = { onOpenSun(uiState.isNight) },
        onAirQualityClick = { onOpenAirQuality(uiState.isNight) },
        onMapClick = { onOpenMap(uiState.isNight) },
        onMessageShown = viewModel::onMessageShown,
        onSave = viewModel::onSaveClick,
        modifier = modifier,
    )
}
