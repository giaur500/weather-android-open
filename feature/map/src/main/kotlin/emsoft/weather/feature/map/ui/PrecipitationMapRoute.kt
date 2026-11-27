package emsoft.weather.feature.map.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import emsoft.weather.feature.map.PrecipitationMapKey
import emsoft.weather.feature.map.presentation.PrecipitationMapViewModel

/** Część stanowa ekranu „Opady”: wiąże [PrecipitationMapViewModel] z bezstanowym [PrecipitationMapScreen]. */
@Composable
internal fun PrecipitationMapRoute(
    key: PrecipitationMapKey,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PrecipitationMapViewModel = hiltViewModel<PrecipitationMapViewModel, PrecipitationMapViewModel.Factory>(
        creationCallback = { factory -> factory.create(key) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PrecipitationMapScreen(
        uiState = uiState,
        onBack = onBack,
        onSelectLayer = viewModel::onSelectLayer,
        onToggleLegend = viewModel::onToggleLegend,
        onSelectFrame = viewModel::onSelectFrame,
        onTogglePlayback = viewModel::onTogglePlayback,
        onRetryRadar = viewModel::onRetryRadar,
        modifier = modifier,
    )
}
