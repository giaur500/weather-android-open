package emsoft.weather.feature.daily.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.daily.DailyKey
import emsoft.weather.feature.daily.presentation.DailyUiState
import emsoft.weather.feature.daily.presentation.DailyViewModel

/** Część stanowa ekranu: pobiera ViewModel dla klucza i przekazuje stan do bezstanowego [DailyScreen]. */
@Composable
internal fun DailyRoute(
    key: DailyKey,
    onBack: () -> Unit,
    onOpenMetric: (metric: MetricKind, date: String, night: Boolean?) -> Unit,
    onOpenSun: (date: String, night: Boolean?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DailyViewModel = hiltViewModel<DailyViewModel, DailyViewModel.Factory>(
        creationCallback = { factory -> factory.create(key) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DailyScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onDaySelected = viewModel::onDaySelected,
        onMetricClick = { metric ->
            (uiState as? DailyUiState.Content)?.let { onOpenMetric(metric, it.selected.id, it.isNight) }
        },
        onSunClick = {
            (uiState as? DailyUiState.Content)?.let { onOpenSun(it.selected.id, it.isNight) }
        },
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier,
    )
}
