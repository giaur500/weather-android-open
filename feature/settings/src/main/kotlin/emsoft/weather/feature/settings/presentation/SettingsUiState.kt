package emsoft.weather.feature.settings.presentation

import androidx.compose.runtime.Immutable
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.CustomBackendImportError
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.UiScale

/** Wybór jednostek na ekranie ustawień. */
enum class UnitsOption { AUTO, METRIC, IMPERIAL }

/** Wybór motywu na ekranie ustawień. */
enum class ThemeOption { SYSTEM, LIGHT, DARK }

/** Pozycja na liście wbudowanych dostawców danych pogodowych (nieusuwalnych). */
@Immutable
data class BackendOptionUi(
    val id: String,
    val name: String,
    val description: LocalizedText? = null,
    val status: BackendConfigStatus,
    val isActive: Boolean,
    /**
     * Czy wiersz pokazuje status konfiguracji oraz przycisk „Konfiguruj”. Gdy `false` (edycja
     * wyłączona dla wtyczki albo globalnie w aplikacji), wiersz pozwala wyłącznie przełączać źródło.
     */
    val showConfiguration: Boolean = true,
    /** Przycisk „Konfiguruj” jest aktywny wyłącznie wtedy, gdy konfiguracja jest widoczna i edytowalna. */
    val canConfigure: Boolean = showConfiguration && status != BackendConfigStatus.NOT_REQUIRED,
)

/** Pozycja na liście niestandardowych dostawców wczytanych z pliku (z wersją i możliwością usunięcia). */
@Immutable
data class CustomBackendOptionUi(
    val id: String,
    val manifestId: String,
    val version: String,
    val name: String,
    val description: LocalizedText? = null,
    val status: BackendConfigStatus,
    val isActive: Boolean,
    val showConfiguration: Boolean = true,
    val canConfigure: Boolean = showConfiguration && status != BackendConfigStatus.NOT_REQUIRED,
    /** Komunikat błędu, gdy zapisana wtyczka nie uruchomiła się przy starcie (crash-guard). */
    val loadError: LocalizedText? = null,
)

/** Dialog potwierdzenia nadpisania tej samej wersji niestandardowego dostawcy. */
@Immutable
data class OverwriteCustomBackendDialogUi(
    val existingDisplayName: String,
    val incomingDisplayName: String,
    val version: String,
)

/** Dialog pytania o przełączenie źródła danych tuż po imporcie niestandardowego dostawcy. */
@Immutable
data class SwitchAfterImportDialogUi(
    val backendId: String,
    val displayName: String,
    val version: String,
    val overwritten: Boolean,
)

/** Dialog potwierdzenia usunięcia nieaktywnego niestandardowego dostawcy. */
@Immutable
data class DeleteCustomBackendDialogUi(
    val backendId: String,
    val displayName: String,
    val version: String,
)

/** Jednorazowy komunikat pokazywany użytkownikowi (Snackbar) na ekranie ustawień. */
@Immutable
sealed interface SettingsNotice {
    data class CannotRemoveActive(val displayName: String) : SettingsNotice
    data class Removed(val displayName: String, val version: String) : SettingsNotice
    data class UpdatedActive(val displayName: String, val version: String) : SettingsNotice
    data class ImportFailed(val error: CustomBackendImportError, val detail: String? = null) : SettingsNotice
    data object FileReadFailed : SettingsNotice
}

@Immutable
data class SettingsUiState(
    val units: UnitsOption = UnitsOption.AUTO,
    val theme: ThemeOption = ThemeOption.SYSTEM,
    /** Skala interfejsu jako mnożnik gęstości ekranu (1,0 = 100%). */
    val uiScale: Float = DEFAULT_SCALE,
    /** Wbudowane wtyczki backendu pogodowego w kolejności rejestracji (nieusuwalne). */
    val builtInBackends: List<BackendOptionUi> = emptyList(),
    /** Niestandardowe wtyczki zaimportowane z pliku (z wersją i akcją usunięcia). */
    val customBackends: List<CustomBackendOptionUi> = emptyList(),
    /** Czy bieżący wariant aplikacji wspiera import niestandardowych dostawców z pliku. */
    val supportsCustomBackends: Boolean = false,
    /** Czy trwa importowanie wybranego pliku wtyczki. */
    val isImportingCustomBackend: Boolean = false,
    val overwriteDialog: OverwriteCustomBackendDialogUi? = null,
    val switchAfterImportDialog: SwitchAfterImportDialogUi? = null,
    val deleteDialog: DeleteCustomBackendDialogUi? = null,
    val notice: SettingsNotice? = null,
) {
    val hasAnyBackends: Boolean
        get() = builtInBackends.isNotEmpty() || customBackends.isNotEmpty() || supportsCustomBackends

    companion object {
        const val DEFAULT_SCALE = UiScale.DEFAULT
        const val MIN_SCALE = UiScale.MIN
        const val MAX_SCALE = UiScale.MAX
        const val SCALE_STEP = UiScale.STEP
    }
}
