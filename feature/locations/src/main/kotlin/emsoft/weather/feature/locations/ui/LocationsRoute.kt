package emsoft.weather.feature.locations.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import emsoft.weather.feature.locations.presentation.LocationsViewModel
import emsoft.weather.feature.locations.presentation.SearchViewModel

/**
 * Część stanowa listy lokalizacji: pobiera ViewModel, przekazuje stan do bezstanowego
 * [LocationsScreen] i obsługuje systemową prośbę o uprawnienie do lokalizacji (dokładną
 * i przybliżoną naraz — Android 12+ pozwala użytkownikowi wybrać).
 */
@Composable
internal fun LocationsRoute(
    onOpenLocation: (locationId: String, night: Boolean?) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LocationsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Dokładna i przybliżona naraz: Android 12+ pokazuje wybór, a przy już przyznanej przybliżonej —
    // prośbę o podniesienie do dokładnej. Wystarczy którakolwiek.
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { results -> viewModel.onPermissionResult(results.values.any { it }) },
    )
    LocationsScreen(
        uiState = uiState,
        onOpenLocation = onOpenLocation,
        onOpenSearch = onOpenSearch,
        onOpenSettings = onOpenSettings,
        onRefresh = viewModel::onRefresh,
        onRequestLocationPermission = { permissionLauncher.launch(LOCATION_PERMISSIONS) },
        onRemove = viewModel::onRemove,
        onUndoRemove = viewModel::onUndoRemove,
        onReorder = viewModel::onReorder,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier,
    )
}

/** Część stanowa wyszukiwarki: gdy wybrana miejscowość jest gotowa do pokazania, zgłasza przejście na jej ekran. */
@Composable
internal fun SearchRoute(
    onBack: () -> Unit,
    onOpenLocation: (locationId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val toOpen = uiState.openLocationId
    if (toOpen != null) {
        LaunchedEffect(toOpen) {
            viewModel.onOpenHandled()
            onOpenLocation(toOpen)
        }
    }
    SearchScreen(
        uiState = uiState,
        onBack = onBack,
        onQueryChange = viewModel::onQueryChange,
        onSearch = viewModel::onSearch,
        onResultClick = viewModel::onResultClick,
        onAddClick = viewModel::onAddClick,
        modifier = modifier,
    )
}

private val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)
