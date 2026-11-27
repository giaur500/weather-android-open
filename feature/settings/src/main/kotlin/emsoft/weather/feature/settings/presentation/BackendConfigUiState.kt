package emsoft.weather.feature.settings.presentation

import androidx.compose.runtime.Immutable
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.ui.model.ErrorKind

/** Stan opcjonalnego testu połączenia w formularzu konfiguracji dostawcy. */
@Immutable
sealed interface ConnectionTestUi {
    data object Idle : ConnectionTestUi
    data object Testing : ConnectionTestUi
    data object Success : ConnectionTestUi

    @Immutable
    data class Failed(val error: ErrorKind) : ConnectionTestUi
}

/** Stan ekranu konfiguracji pojedynczego dostawcy danych pogodowych. */
@Immutable
sealed interface BackendConfigUiState {
    data object Loading : BackendConfigUiState
    data object NotFound : BackendConfigUiState

    @Immutable
    data class Content(
        val backendId: String,
        val displayName: String,
        val description: LocalizedText? = null,
        val status: BackendConfigStatus = BackendConfigStatus.CONFIGURED,
        val schema: BackendConfigSchema,
        val values: Map<String, String>,
        val fieldErrors: Map<String, LocalizedText> = emptyMap(),
        val supportsConnectionTest: Boolean = false,
        val connectionTest: ConnectionTestUi = ConnectionTestUi.Idle,
        val isSaving: Boolean = false,
        val saved: Boolean = false,
    ) : BackendConfigUiState {
        /** Czy bieżące wartości formularza różnią się od domyślnych ze schematu wtyczki. */
        val canReset: Boolean get() = values != schema.defaultValues()
    }
}
