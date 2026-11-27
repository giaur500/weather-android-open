package emsoft.weather.feature.settings.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import emsoft.weather.feature.settings.presentation.SettingsViewModel
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Twardy limit odczytu z SAF (2 MB + 1 B): chroni RAM przed przypadkowym wyborem ogromnego pliku. */
private const val MAX_PICKED_PLUGIN_BYTES = 2 * 1024 * 1024 + 1

/** Część stanowa ekranu: pobiera ViewModel, uruchamia selektor plików SAF i przekazuje stan do [SettingsScreen]. */
@Composable
internal fun SettingsRoute(
    onBack: () -> Unit,
    onConfigureBackend: (backendId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { readPickedPluginFile(context, uri) }
            if (loaded == null) {
                viewModel.onImportFileReadFailed()
            } else {
                viewModel.onImportFileSelected(bytes = loaded.first, fileName = loaded.second)
            }
        }
    }

    SettingsScreen(
        uiState = uiState,
        onBack = onBack,
        onUnitsSelected = viewModel::onUnitsSelected,
        onBackendSelected = viewModel::onBackendSelected,
        onConfigureBackend = onConfigureBackend,
        onAddCustomBackendClick = {
            openDocumentLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
        },
        onDeleteCustomBackendClick = viewModel::onRequestDeleteCustomBackend,
        onConfirmOverwrite = viewModel::onConfirmOverwrite,
        onDismissOverwrite = viewModel::onDismissOverwrite,
        onConfirmSwitchAfterImport = viewModel::onConfirmSwitchAfterImport,
        onDismissSwitchAfterImport = viewModel::onDismissSwitchAfterImport,
        onConfirmDeleteCustomBackend = viewModel::onConfirmDeleteCustomBackend,
        onDismissDeleteDialog = viewModel::onDismissDeleteDialog,
        onNoticeShown = viewModel::onNoticeShown,
        onThemeSelected = viewModel::onThemeSelected,
        onScaleSelected = viewModel::onScaleSelected,
        modifier = modifier,
    )
}

private fun readPickedPluginFile(context: Context, uri: Uri): Pair<ByteArray, String?>? = runCatching {
    val resolver = context.contentResolver
    val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
    }
    val bytes = resolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (total < MAX_PICKED_PLUGIN_BYTES) {
            val remaining = MAX_PICKED_PLUGIN_BYTES - total
            val read = input.read(buffer, 0, minOf(buffer.size, remaining))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        out.toByteArray()
    } ?: return null
    bytes to displayName
}.getOrNull()
