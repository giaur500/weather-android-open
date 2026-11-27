package emsoft.weather.feature.sun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import emsoft.weather.feature.sun.SunKey
import emsoft.weather.feature.sun.presentation.SunViewModel

/** Część stanowa ekranu: pobiera ViewModel dla klucza i przekazuje stan do bezstanowego [SunScreen]. */
@Composable
internal fun SunRoute(
    key: SunKey,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SunViewModel = hiltViewModel<SunViewModel, SunViewModel.Factory>(
        creationCallback = { factory -> factory.create(key) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SunScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier,
    )
}
