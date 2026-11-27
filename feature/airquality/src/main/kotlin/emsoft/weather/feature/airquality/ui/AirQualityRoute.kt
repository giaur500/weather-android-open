package emsoft.weather.feature.airquality.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import emsoft.weather.feature.airquality.AirQualityKey
import emsoft.weather.feature.airquality.presentation.AirQualityViewModel

/** Część stanowa ekranu: pobiera ViewModel dla klucza i przekazuje stan do bezstanowego [AirQualityScreen]. */
@Composable
internal fun AirQualityRoute(
    key: AirQualityKey,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AirQualityViewModel = hiltViewModel<AirQualityViewModel, AirQualityViewModel.Factory>(
        creationCallback = { factory -> factory.create(key) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AirQualityScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier,
    )
}
