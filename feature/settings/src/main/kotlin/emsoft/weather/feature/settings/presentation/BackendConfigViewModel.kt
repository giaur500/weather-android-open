package emsoft.weather.feature.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.repository.BackendRepository
import emsoft.weather.core.ui.model.toErrorKind
import emsoft.weather.feature.settings.BackendConfigKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Stan formularza konfiguracji pojedynczej wtyczki backendu. Renderuje dowolny schemat wystawiony
 * przez wtyczkę (`BackendConfigSchema`), delegując walidację, zapis, reset i test połączenia do
 * [BackendRepository].
 */
@HiltViewModel(assistedFactory = BackendConfigViewModel.Factory::class)
class BackendConfigViewModel @AssistedInject constructor(
    @Assisted private val key: BackendConfigKey,
    private val backendRepository: BackendRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(key: BackendConfigKey): BackendConfigViewModel
    }

    private val backendId = BackendId(key.backendId)
    private val state = MutableStateFlow<BackendConfigUiState>(BackendConfigUiState.Loading)
    val uiState: StateFlow<BackendConfigUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            val summary = backendRepository.observeBackends()
                .first()
                .firstOrNull { it.descriptor.id == backendId }
            if (summary == null || !summary.isUserEditable || summary.descriptor.configSchema.isEmpty) {
                state.value = BackendConfigUiState.NotFound
                return@launch
            }
            val currentValues = backendRepository.readConfig(backendId)
            state.value = BackendConfigUiState.Content(
                backendId = backendId.value,
                displayName = summary.descriptor.displayName,
                description = summary.descriptor.description,
                status = summary.status,
                schema = summary.descriptor.configSchema,
                values = currentValues,
                supportsConnectionTest = backendRepository.supportsConnectionTest(backendId),
            )
        }
    }

    fun onFieldChanged(fieldKey: String, value: String) {
        state.update { current ->
            val content = current as? BackendConfigUiState.Content ?: return@update current
            content.copy(
                values = content.values + (fieldKey to value),
                fieldErrors = content.fieldErrors - fieldKey,
                connectionTest = ConnectionTestUi.Idle,
            )
        }
    }

    fun onSave() {
        val content = state.value as? BackendConfigUiState.Content ?: return
        if (content.isSaving) return
        viewModelScope.launch {
            state.update { current ->
                (current as? BackendConfigUiState.Content)?.copy(isSaving = true) ?: current
            }
            when (val result = backendRepository.saveConfig(backendId, content.values)) {
                ConfigValidationResult.Valid -> {
                    state.update { current ->
                        (current as? BackendConfigUiState.Content)?.copy(
                            isSaving = false,
                            fieldErrors = emptyMap(),
                            saved = true,
                        ) ?: current
                    }
                }
                is ConfigValidationResult.Invalid -> {
                    state.update { current ->
                        (current as? BackendConfigUiState.Content)?.copy(
                            isSaving = false,
                            fieldErrors = result.fieldErrors,
                        ) ?: current
                    }
                }
            }
        }
    }

    fun onResetDefaults() {
        val content = state.value as? BackendConfigUiState.Content ?: return
        if (content.isSaving) return
        viewModelScope.launch {
            backendRepository.resetConfig(backendId)
            val defaults = backendRepository.readConfig(backendId)
            state.update { current ->
                (current as? BackendConfigUiState.Content)?.copy(
                    values = defaults,
                    fieldErrors = emptyMap(),
                    connectionTest = ConnectionTestUi.Idle,
                ) ?: current
            }
        }
    }

    fun onTestConnection() {
        val content = state.value as? BackendConfigUiState.Content ?: return
        if (!content.supportsConnectionTest || content.connectionTest == ConnectionTestUi.Testing) return
        val validation = backendRepository.validateConfig(backendId, content.values)
        if (validation is ConfigValidationResult.Invalid) {
            state.update { current ->
                (current as? BackendConfigUiState.Content)?.copy(
                    fieldErrors = validation.fieldErrors,
                    connectionTest = ConnectionTestUi.Idle,
                ) ?: current
            }
            return
        }
        viewModelScope.launch {
            state.update { current ->
                (current as? BackendConfigUiState.Content)?.copy(
                    fieldErrors = emptyMap(),
                    connectionTest = ConnectionTestUi.Testing,
                ) ?: current
            }
            val outcome = backendRepository.testConnection(backendId, content.values)
            val uiOutcome = when (outcome) {
                ConnectionTestResult.Success -> ConnectionTestUi.Success
                is ConnectionTestResult.Failed -> ConnectionTestUi.Failed(outcome.error.toErrorKind())
                null -> ConnectionTestUi.Idle
            }
            state.update { current ->
                (current as? BackendConfigUiState.Content)?.copy(connectionTest = uiOutcome) ?: current
            }
        }
    }
}
