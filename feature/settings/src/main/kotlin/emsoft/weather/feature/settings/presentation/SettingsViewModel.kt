package emsoft.weather.feature.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.BackendOrigin
import emsoft.weather.core.domain.model.BackendSummary
import emsoft.weather.core.domain.model.CustomBackendImportOutcome
import emsoft.weather.core.domain.model.RemoveCustomBackendOutcome
import emsoft.weather.core.domain.model.ThemeMode
import emsoft.weather.core.domain.model.UiScale
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.repository.BackendRepository
import emsoft.weather.core.domain.repository.SettingsRepository
import emsoft.weather.core.ui.presentation.STATE_STOP_TIMEOUT_MILLIS
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Stan ekranu ustawień; każdy wybór zapisuje się od razu, a wtyczki z pliku mają pełny przepływ importu i usuwania. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val backendRepository: BackendRepository,
) : ViewModel() {

    private data class PendingImport(
        val bytes: ByteArray,
        val fileName: String?,
    )

    private data class InteractionState(
        val isImporting: Boolean = false,
        val overwriteDialog: OverwriteCustomBackendDialogUi? = null,
        val switchAfterImportDialog: SwitchAfterImportDialogUi? = null,
        val deleteDialog: DeleteCustomBackendDialogUi? = null,
        val notice: SettingsNotice? = null,
    )

    private val interaction = MutableStateFlow(InteractionState())
    private var pendingImport: PendingImport? = null

    val uiState: StateFlow<SettingsUiState> =
        combine(
            settingsRepository.settings,
            backendRepository.observeBackends(),
            interaction,
            ::toUiState,
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STATE_STOP_TIMEOUT_MILLIS), SettingsUiState())

    fun onUnitsSelected(option: UnitsOption) {
        val units = when (option) {
            UnitsOption.AUTO -> null
            UnitsOption.METRIC -> UnitSystem.METRIC
            UnitsOption.IMPERIAL -> UnitSystem.IMPERIAL
        }
        viewModelScope.launch { settingsRepository.update { it.copy(unitSystem = units) } }
    }

    fun onThemeSelected(option: ThemeOption) {
        val mode = when (option) {
            ThemeOption.SYSTEM -> ThemeMode.SYSTEM
            ThemeOption.LIGHT -> ThemeMode.LIGHT
            ThemeOption.DARK -> ThemeMode.DARK
        }
        viewModelScope.launch { settingsRepository.update { it.copy(themeMode = mode) } }
    }

    /** Nowa skala interfejsu (po puszczeniu suwaka albo „Przywróć 100%"). */
    fun onScaleSelected(scale: Float) {
        viewModelScope.launch { settingsRepository.update { it.copy(uiScale = UiScale.sanitize(scale)) } }
    }

    /** Przełącza aktywnego dostawcę danych pogodowych. */
    fun onBackendSelected(backendId: String) {
        if (backendId.isBlank()) return
        val broken = uiState.value.customBackends.firstOrNull { it.id == backendId }?.loadError != null
        if (broken) return
        viewModelScope.launch { backendRepository.selectBackend(BackendId(backendId)) }
    }

    /** Uruchamia import paczki dostawcy wczytanej przez użytkownika z pliku. */
    fun onImportFileSelected(bytes: ByteArray, fileName: String?) {
        if (interaction.value.isImporting) return
        interaction.update { it.copy(isImporting = true, notice = null) }
        viewModelScope.launch {
            handleImportOutcome(
                bytes = bytes,
                fileName = fileName,
                outcome = backendRepository.importCustomBackend(
                    bytes = bytes,
                    fileName = fileName,
                    overwriteSameVersion = false,
                ),
            )
        }
    }

    /** Sygnalizuje błąd odczytu pliku z systemowego selektora dokumentów (SAF). */
    fun onImportFileReadFailed() {
        interaction.update { it.copy(isImporting = false, notice = SettingsNotice.FileReadFailed) }
    }

    /** Potwierdza nadpisanie istniejącej tej samej wersji dostawcy (z zachowaniem konfiguracji). */
    fun onConfirmOverwrite() {
        val pending = pendingImport ?: run {
            interaction.update { it.copy(overwriteDialog = null) }
            return
        }
        pendingImport = null
        interaction.update { it.copy(overwriteDialog = null, isImporting = true, notice = null) }
        viewModelScope.launch {
            handleImportOutcome(
                bytes = pending.bytes,
                fileName = pending.fileName,
                outcome = backendRepository.importCustomBackend(
                    bytes = pending.bytes,
                    fileName = pending.fileName,
                    overwriteSameVersion = true,
                ),
            )
        }
    }

    fun onDismissOverwrite() {
        pendingImport = null
        interaction.update { it.copy(overwriteDialog = null) }
    }

    /** Przełącza źródło danych na świeżo zaimportowanego dostawcę po zatwierdzeniu pytania. */
    fun onConfirmSwitchAfterImport() {
        val target = interaction.value.switchAfterImportDialog ?: return
        interaction.update { it.copy(switchAfterImportDialog = null) }
        viewModelScope.launch { backendRepository.selectBackend(BackendId(target.backendId)) }
    }

    fun onDismissSwitchAfterImport() {
        interaction.update { it.copy(switchAfterImportDialog = null) }
    }

    /**
     * Obsługa kliknięcia ikony kosza przy niestandardowym dostawcy:
     * - jeśli dostawca jest aktualnie aktywny — blokuje usunięcie i pokazuje komunikat „w użyciu”,
     * - jeśli jest nieaktywny — otwiera dialog potwierdzenia usunięcia.
     */
    fun onRequestDeleteCustomBackend(backendId: String) {
        val target = uiState.value.customBackends.firstOrNull { it.id == backendId } ?: return
        if (target.isActive) {
            interaction.update { it.copy(notice = SettingsNotice.CannotRemoveActive(target.name)) }
            return
        }
        interaction.update {
            it.copy(
                deleteDialog = DeleteCustomBackendDialogUi(
                    backendId = target.id,
                    displayName = target.name,
                    version = target.version,
                ),
            )
        }
    }

    fun onConfirmDeleteCustomBackend() {
        val target = interaction.value.deleteDialog ?: return
        interaction.update { it.copy(deleteDialog = null) }
        viewModelScope.launch {
            val outcome = backendRepository.removeCustomBackend(BackendId(target.backendId))
            val notice = when (outcome) {
                RemoveCustomBackendOutcome.REMOVED -> SettingsNotice.Removed(target.displayName, target.version)
                RemoveCustomBackendOutcome.IN_USE -> SettingsNotice.CannotRemoveActive(target.displayName)
                RemoveCustomBackendOutcome.NOT_REMOVABLE -> null
            }
            if (notice != null) {
                interaction.update { it.copy(notice = notice) }
            }
        }
    }

    fun onDismissDeleteDialog() {
        interaction.update { it.copy(deleteDialog = null) }
    }

    fun onNoticeShown() {
        interaction.update { it.copy(notice = null) }
    }

    private fun handleImportOutcome(
        bytes: ByteArray,
        fileName: String?,
        outcome: CustomBackendImportOutcome,
    ) {
        when (outcome) {
            is CustomBackendImportOutcome.Imported -> {
                pendingImport = null
                val version = (outcome.summary.origin as? BackendOrigin.Custom)?.version.orEmpty()
                if (outcome.summary.isActive) {
                    interaction.update {
                        it.copy(
                            isImporting = false,
                            notice = SettingsNotice.UpdatedActive(
                                displayName = outcome.summary.descriptor.displayName,
                                version = version,
                            ),
                        )
                    }
                } else {
                    interaction.update {
                        it.copy(
                            isImporting = false,
                            switchAfterImportDialog = SwitchAfterImportDialogUi(
                                backendId = outcome.summary.descriptor.id.value,
                                displayName = outcome.summary.descriptor.displayName,
                                version = version,
                                overwritten = outcome.overwritten,
                            ),
                        )
                    }
                }
            }
            is CustomBackendImportOutcome.ConflictSameVersion -> {
                pendingImport = PendingImport(bytes = bytes, fileName = fileName)
                val conflict = outcome.conflict
                interaction.update {
                    it.copy(
                        isImporting = false,
                        overwriteDialog = OverwriteCustomBackendDialogUi(
                            existingDisplayName = conflict.existingDisplayName,
                            incomingDisplayName = conflict.incomingDisplayName,
                            version = conflict.version,
                        ),
                    )
                }
            }
            is CustomBackendImportOutcome.Failed -> {
                pendingImport = null
                interaction.update {
                    it.copy(
                        isImporting = false,
                        notice = SettingsNotice.ImportFailed(outcome.error, outcome.detail),
                    )
                }
            }
        }
    }

    private fun toUiState(
        settings: UserSettings,
        backends: List<BackendSummary>,
        ui: InteractionState,
    ): SettingsUiState {
        val anyEditable = backends.any { it.isUserEditable }
        val builtIn = mutableListOf<BackendOptionUi>()
        val custom = mutableListOf<CustomBackendOptionUi>()

        backends.forEach { summary ->
            val showConfiguration = when {
                summary.isUserEditable -> true
                summary.status == BackendConfigStatus.NOT_REQUIRED -> anyEditable
                else -> false
            }
            when (val origin = summary.origin) {
                BackendOrigin.BuiltIn -> builtIn += BackendOptionUi(
                    id = summary.descriptor.id.value,
                    name = summary.descriptor.displayName,
                    description = summary.descriptor.description,
                    status = summary.status,
                    isActive = summary.isActive,
                    showConfiguration = showConfiguration,
                    canConfigure = summary.isUserEditable,
                )
                is BackendOrigin.Custom -> custom += CustomBackendOptionUi(
                    id = summary.descriptor.id.value,
                    manifestId = origin.manifestId,
                    version = origin.version,
                    name = summary.descriptor.displayName,
                    description = summary.descriptor.description,
                    status = summary.status,
                    isActive = summary.isActive,
                    showConfiguration = origin.loadError == null && showConfiguration,
                    canConfigure = origin.loadError == null && summary.isUserEditable,
                    loadError = origin.loadError,
                )
            }
        }

        return SettingsUiState(
            units = when (settings.unitSystem) {
                null -> UnitsOption.AUTO
                UnitSystem.METRIC -> UnitsOption.METRIC
                UnitSystem.IMPERIAL -> UnitsOption.IMPERIAL
            },
            theme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> ThemeOption.SYSTEM
                ThemeMode.LIGHT -> ThemeOption.LIGHT
                ThemeMode.DARK -> ThemeOption.DARK
            },
            uiScale = settings.uiScale,
            builtInBackends = builtIn,
            customBackends = custom,
            supportsCustomBackends = backendRepository.supportsCustomBackends,
            isImportingCustomBackend = ui.isImporting,
            overwriteDialog = ui.overwriteDialog,
            switchAfterImportDialog = ui.switchAfterImportDialog,
            deleteDialog = ui.deleteDialog,
            notice = ui.notice,
        )
    }
}
