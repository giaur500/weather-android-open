package emsoft.weather.feature.metric.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import emsoft.weather.feature.metric.MetricKey
import emsoft.weather.feature.metric.presentation.MetricViewModel

/** Część stanowa ekranu: pobiera ViewModel dla klucza i przekazuje stan do bezstanowego [MetricScreen]. */
@Composable
internal fun MetricRoute(
    key: MetricKey,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MetricViewModel = hiltViewModel<MetricViewModel, MetricViewModel.Factory>(
        creationCallback = { factory -> factory.create(key) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MetricScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier,
    )
}
