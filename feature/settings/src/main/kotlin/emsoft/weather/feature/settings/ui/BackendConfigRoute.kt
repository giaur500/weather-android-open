package emsoft.weather.feature.settings.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import emsoft.weather.feature.settings.BackendConfigKey
import emsoft.weather.feature.settings.presentation.BackendConfigUiState
import emsoft.weather.feature.settings.presentation.BackendConfigViewModel

/** Część stanowa ekranu konfiguracji dostawcy danych. */
@Composable
internal fun BackendConfigRoute(
    key: BackendConfigKey,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BackendConfigViewModel = hiltViewModel<BackendConfigViewModel, BackendConfigViewModel.Factory>(
        creationCallback = { factory -> factory.create(key) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val saved = (uiState as? BackendConfigUiState.Content)?.saved == true
    LaunchedEffect(saved) {
        if (saved) onBack()
    }
    BackendConfigScreen(
        uiState = uiState,
        onBack = onBack,
        onFieldChanged = viewModel::onFieldChanged,
        onSave = viewModel::onSave,
        onResetDefaults = viewModel::onResetDefaults,
        onTestConnection = viewModel::onTestConnection,
        modifier = modifier,
    )
}
