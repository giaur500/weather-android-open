package emsoft.weather.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.CustomBackendImportError
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.ui.component.SCREEN_PADDING
import emsoft.weather.core.ui.component.ScreenScaffold
import emsoft.weather.core.ui.component.SystemBarIcons
import emsoft.weather.feature.settings.R
import emsoft.weather.feature.settings.presentation.BackendOptionUi
import emsoft.weather.feature.settings.presentation.CustomBackendOptionUi
import emsoft.weather.feature.settings.presentation.SettingsNotice
import emsoft.weather.feature.settings.presentation.SettingsUiState
import emsoft.weather.feature.settings.presentation.ThemeOption
import emsoft.weather.feature.settings.presentation.UnitsOption
import kotlin.math.roundToInt

/** Znaczniki testowe ekranu ustawień. */
object SettingsTestTags {
    const val UNITS_AUTO = "settings_units_auto"
    const val UNITS_METRIC = "settings_units_metric"
    const val UNITS_IMPERIAL = "settings_units_imperial"
    const val THEME_SYSTEM = "settings_theme_system"
    const val THEME_LIGHT = "settings_theme_light"
    const val THEME_DARK = "settings_theme_dark"
    const val SCALE = "settings_scale"
    const val SCALE_VALUE = "settings_scale_value"
    const val SCALE_RESET = "settings_scale_reset"

    const val SECTION_BUILTIN = "settings_backend_section_builtin"
    const val SECTION_CUSTOM = "settings_backend_section_custom"
    const val CUSTOM_EMPTY = "settings_backend_custom_empty"
    const val ADD_CUSTOM_BACKEND = "settings_backend_add_from_file"

    const val OVERWRITE_CONFIRM = "settings_backend_overwrite_confirm"
    const val OVERWRITE_DISMISS = "settings_backend_overwrite_dismiss"
    const val SWITCH_IMPORT_CONFIRM = "settings_backend_switch_confirm"
    const val SWITCH_IMPORT_DISMISS = "settings_backend_switch_dismiss"
    const val DELETE_CONFIRM = "settings_backend_delete_confirm"
    const val DELETE_DISMISS = "settings_backend_delete_dismiss"

    fun backendRow(id: String): String = "settings_backend_$id"
    fun backendStatus(id: String): String = "settings_backend_status_$id"
    fun backendConfigure(id: String): String = "settings_backend_configure_$id"
    fun backendVersion(id: String): String = "settings_backend_version_$id"
    fun backendDelete(id: String): String = "settings_backend_delete_$id"
}

/**
 * Ekran ustawień: jednostki, wybór i konfiguracja źródła danych pogodowych (wbudowane i niestandardowe
 * wczytane z pliku), motyw i skalowanie interfejsu. Bezstanowy — dostaje [SettingsUiState] i zgłasza wybory.
 */
@Composable
internal fun SettingsScreen(
    uiState: SettingsUiState,
    onBack: () -> Unit,
    onUnitsSelected: (UnitsOption) -> Unit,
    onBackendSelected: (backendId: String) -> Unit,
    onConfigureBackend: (backendId: String) -> Unit,
    onThemeSelected: (ThemeOption) -> Unit,
    onScaleSelected: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onAddCustomBackendClick: () -> Unit = {},
    onDeleteCustomBackendClick: (backendId: String) -> Unit = {},
    onConfirmOverwrite: () -> Unit = {},
    onDismissOverwrite: () -> Unit = {},
    onConfirmSwitchAfterImport: () -> Unit = {},
    onDismissSwitchAfterImport: () -> Unit = {},
    onConfirmDeleteCustomBackend: () -> Unit = {},
    onDismissDeleteDialog: () -> Unit = {},
    onNoticeShown: () -> Unit = {},
) {
    SystemBarIcons(dark = !WeatherThemeTokens.colors.isDark)
    val noticeMessage = uiState.notice?.let { resolveNoticeMessage(it) }

    ScreenScaffold(
        title = stringResource(R.string.settings_title),
        onBack = onBack,
        message = noticeMessage,
        onMessageShown = onNoticeShown,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = SCREEN_PADDING)) {
                SectionTitle(stringResource(R.string.settings_units))
                Column(Modifier.selectableGroup()) {
                    Option(
                        title = stringResource(R.string.settings_units_auto),
                        hint = stringResource(R.string.settings_units_auto_hint),
                        selected = uiState.units == UnitsOption.AUTO,
                        onClick = { onUnitsSelected(UnitsOption.AUTO) },
                        tag = SettingsTestTags.UNITS_AUTO,
                    )
                    Option(
                        title = stringResource(R.string.settings_units_metric),
                        hint = stringResource(R.string.settings_units_metric_hint),
                        selected = uiState.units == UnitsOption.METRIC,
                        onClick = { onUnitsSelected(UnitsOption.METRIC) },
                        tag = SettingsTestTags.UNITS_METRIC,
                    )
                    Option(
                        title = stringResource(R.string.settings_units_imperial),
                        hint = stringResource(R.string.settings_units_imperial_hint),
                        selected = uiState.units == UnitsOption.IMPERIAL,
                        onClick = { onUnitsSelected(UnitsOption.IMPERIAL) },
                        tag = SettingsTestTags.UNITS_IMPERIAL,
                    )
                }

                if (uiState.hasAnyBackends) {
                    SectionTitle(stringResource(R.string.settings_backend))
                    val languageTag = LocalLocale.current.toLanguageTag()
                    val showCustomSection = uiState.supportsCustomBackends || uiState.customBackends.isNotEmpty()

                    Column(
                        modifier = Modifier.selectableGroup(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (showCustomSection && uiState.builtInBackends.isNotEmpty()) {
                            SubsectionTitle(
                                text = stringResource(R.string.settings_backend_builtin),
                                modifier = Modifier.testTag(SettingsTestTags.SECTION_BUILTIN),
                            )
                        }
                        uiState.builtInBackends.forEach { backend ->
                            BackendOptionRow(
                                id = backend.id,
                                name = backend.name,
                                version = null,
                                description = backend.description,
                                status = backend.status,
                                isActive = backend.isActive,
                                showConfiguration = backend.showConfiguration,
                                canConfigure = backend.canConfigure,
                                loadError = null,
                                languageTag = languageTag,
                                onSelect = { onBackendSelected(backend.id) },
                                onConfigure = { onConfigureBackend(backend.id) },
                                onDelete = null,
                            )
                        }

                        if (showCustomSection) {
                            SubsectionTitle(
                                text = stringResource(R.string.settings_backend_custom),
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .testTag(SettingsTestTags.SECTION_CUSTOM),
                            )
                            if (uiState.customBackends.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.settings_backend_custom_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WeatherThemeTokens.colors.textSecondary,
                                    modifier = Modifier
                                        .padding(start = 12.dp, top = 2.dp, bottom = 6.dp)
                                        .testTag(SettingsTestTags.CUSTOM_EMPTY),
                                )
                            } else {
                                uiState.customBackends.forEach { custom ->
                                    BackendOptionRow(
                                        id = custom.id,
                                        name = custom.name,
                                        version = custom.version,
                                        description = custom.description,
                                        status = custom.status,
                                        isActive = custom.isActive,
                                        showConfiguration = custom.showConfiguration,
                                        canConfigure = custom.canConfigure,
                                        loadError = custom.loadError,
                                        languageTag = languageTag,
                                        onSelect = { onBackendSelected(custom.id) },
                                        onConfigure = { onConfigureBackend(custom.id) },
                                        onDelete = { onDeleteCustomBackendClick(custom.id) },
                                    )
                                }
                            }
                            if (uiState.supportsCustomBackends) {
                                OutlinedButton(
                                    onClick = onAddCustomBackendClick,
                                    enabled = !uiState.isImportingCustomBackend,
                                    modifier = Modifier
                                        .padding(start = 12.dp, top = 6.dp, bottom = 4.dp)
                                        .testTag(SettingsTestTags.ADD_CUSTOM_BACKEND),
                                ) {
                                    if (uiState.isImportingCustomBackend) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.settings_backend_importing))
                                    } else {
                                        UiIcon(UiGlyph.ADD, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.settings_backend_add_from_file))
                                    }
                                }
                            }
                        }
                    }
                }

                SectionTitle(stringResource(R.string.settings_theme))
                Column(Modifier.selectableGroup()) {
                    Option(
                        title = stringResource(R.string.settings_theme_system),
                        hint = stringResource(R.string.settings_theme_system_hint),
                        selected = uiState.theme == ThemeOption.SYSTEM,
                        onClick = { onThemeSelected(ThemeOption.SYSTEM) },
                        tag = SettingsTestTags.THEME_SYSTEM,
                    )
                    Option(
                        title = stringResource(R.string.settings_theme_light),
                        hint = stringResource(R.string.settings_theme_light_hint),
                        selected = uiState.theme == ThemeOption.LIGHT,
                        onClick = { onThemeSelected(ThemeOption.LIGHT) },
                        tag = SettingsTestTags.THEME_LIGHT,
                    )
                    Option(
                        title = stringResource(R.string.settings_theme_dark),
                        hint = stringResource(R.string.settings_theme_dark_hint),
                        selected = uiState.theme == ThemeOption.DARK,
                        onClick = { onThemeSelected(ThemeOption.DARK) },
                        tag = SettingsTestTags.THEME_DARK,
                    )
                }

                SectionTitle(stringResource(R.string.settings_scale))
                ScaleSetting(uiState.uiScale, onScaleSelected)
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    uiState.overwriteDialog?.let { dialog ->
        AlertDialog(
            onDismissRequest = onDismissOverwrite,
            title = { Text(stringResource(R.string.settings_backend_overwrite_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_backend_overwrite_body,
                        dialog.existingDisplayName,
                        dialog.version,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmOverwrite,
                    modifier = Modifier.testTag(SettingsTestTags.OVERWRITE_CONFIRM),
                ) {
                    Text(stringResource(R.string.settings_backend_overwrite_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissOverwrite,
                    modifier = Modifier.testTag(SettingsTestTags.OVERWRITE_DISMISS),
                ) {
                    Text(stringResource(R.string.settings_backend_cancel))
                }
            },
        )
    }

    uiState.switchAfterImportDialog?.let { dialog ->
        AlertDialog(
            onDismissRequest = onDismissSwitchAfterImport,
            title = { Text(stringResource(R.string.settings_backend_switch_title)) },
            text = {
                val resId = if (dialog.overwritten) {
                    R.string.settings_backend_switch_body_updated
                } else {
                    R.string.settings_backend_switch_body_added
                }
                Text(stringResource(resId, dialog.displayName, dialog.version))
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmSwitchAfterImport,
                    modifier = Modifier.testTag(SettingsTestTags.SWITCH_IMPORT_CONFIRM),
                ) {
                    Text(stringResource(R.string.settings_backend_switch_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissSwitchAfterImport,
                    modifier = Modifier.testTag(SettingsTestTags.SWITCH_IMPORT_DISMISS),
                ) {
                    Text(stringResource(R.string.settings_backend_switch_later))
                }
            },
        )
    }

    uiState.deleteDialog?.let { dialog ->
        AlertDialog(
            onDismissRequest = onDismissDeleteDialog,
            title = { Text(stringResource(R.string.settings_backend_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_backend_delete_body,
                        dialog.displayName,
                        dialog.version,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDeleteCustomBackend,
                    modifier = Modifier.testTag(SettingsTestTags.DELETE_CONFIRM),
                ) {
                    Text(
                        text = stringResource(R.string.settings_backend_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDeleteDialog,
                    modifier = Modifier.testTag(SettingsTestTags.DELETE_DISMISS),
                ) {
                    Text(stringResource(R.string.settings_backend_cancel))
                }
            },
        )
    }
}

@Composable
private fun resolveNoticeMessage(notice: SettingsNotice): String = when (notice) {
    is SettingsNotice.CannotRemoveActive ->
        stringResource(R.string.settings_backend_cannot_delete_active, notice.displayName)
    is SettingsNotice.Removed ->
        stringResource(R.string.settings_backend_removed, notice.displayName, notice.version)
    is SettingsNotice.UpdatedActive ->
        stringResource(R.string.settings_backend_updated_active, notice.displayName, notice.version)
    SettingsNotice.FileReadFailed ->
        stringResource(R.string.settings_backend_import_read_failed)
    is SettingsNotice.ImportFailed -> {
        val base = when (notice.error) {
            CustomBackendImportError.UNSUPPORTED -> stringResource(R.string.settings_backend_import_err_unsupported)
            CustomBackendImportError.FILE_TOO_LARGE -> stringResource(R.string.settings_backend_import_err_too_large)
            CustomBackendImportError.INVALID_ARCHIVE -> stringResource(R.string.settings_backend_import_err_archive)
            CustomBackendImportError.MISSING_MANIFEST -> stringResource(R.string.settings_backend_import_err_missing_manifest)
            CustomBackendImportError.INVALID_MANIFEST -> stringResource(R.string.settings_backend_import_err_invalid_manifest)
            CustomBackendImportError.UNSUPPORTED_API_VERSION -> stringResource(R.string.settings_backend_import_err_api_version)
            CustomBackendImportError.MISSING_ENTRY_SCRIPT -> stringResource(R.string.settings_backend_import_err_missing_script)
            CustomBackendImportError.SCRIPT_LOAD_FAILED -> stringResource(R.string.settings_backend_import_err_script_load)
            CustomBackendImportError.STORAGE_FAILED -> stringResource(R.string.settings_backend_import_err_storage)
        }
        val detail = notice.detail?.trim()?.takeIf { it.isNotEmpty() }
        if (detail != null) "$base ($detail)" else base
    }
}

/**
 * Wiersz pojedynczej wtyczki backendu (wbudowanej albo niestandardowej): wybór aktywnego źródła,
 * opcjonalna etykieta wersji, opis, status konfiguracji, przycisk „Konfiguruj” oraz — wyłącznie
 * dla źródeł niestandardowych — ikona kosza.
 */
@Composable
private fun BackendOptionRow(
    id: String,
    name: String,
    version: String?,
    description: LocalizedText?,
    status: BackendConfigStatus,
    isActive: Boolean,
    showConfiguration: Boolean,
    canConfigure: Boolean,
    loadError: LocalizedText?,
    languageTag: String,
    onSelect: () -> Unit,
    onConfigure: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val canSelect = loadError == null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = isActive,
                enabled = canSelect,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .testTag(SettingsTestTags.backendRow(id))
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = isActive,
            onClick = null,
            enabled = canSelect,
            modifier = Modifier.padding(8.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (version != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_backend_version, version),
                            style = MaterialTheme.typography.labelSmall,
                            color = WeatherThemeTokens.colors.textSecondary,
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag(SettingsTestTags.backendVersion(id)),
                        )
                    }
                }
            }
            description?.let { desc ->
                Text(
                    text = desc.resolve(languageTag),
                    style = MaterialTheme.typography.bodySmall,
                    color = WeatherThemeTokens.colors.textSecondary,
                )
            }
            if (loadError != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.error) {
                        UiIcon(UiGlyph.ALERT, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = loadError.resolve(languageTag),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag(SettingsTestTags.backendStatus(id)),
                    )
                }
            } else if (showConfiguration) {
                val statusText = when (status) {
                    BackendConfigStatus.CONFIGURED -> stringResource(R.string.settings_backend_status_configured)
                    BackendConfigStatus.REQUIRED_MISSING -> stringResource(R.string.settings_backend_status_required_missing)
                    BackendConfigStatus.NOT_REQUIRED -> stringResource(R.string.settings_backend_status_not_required)
                }
                val statusColor = when (status) {
                    BackendConfigStatus.CONFIGURED -> MaterialTheme.colorScheme.primary
                    BackendConfigStatus.REQUIRED_MISSING -> MaterialTheme.colorScheme.error
                    BackendConfigStatus.NOT_REQUIRED -> WeatherThemeTokens.colors.textSecondary
                }
                val statusWeight = when (status) {
                    BackendConfigStatus.REQUIRED_MISSING -> FontWeight.SemiBold
                    BackendConfigStatus.CONFIGURED -> FontWeight.Medium
                    BackendConfigStatus.NOT_REQUIRED -> FontWeight.Normal
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    val statusIcon = when (status) {
                        BackendConfigStatus.REQUIRED_MISSING -> UiGlyph.ALERT
                        BackendConfigStatus.CONFIGURED -> UiGlyph.CHECK
                        BackendConfigStatus.NOT_REQUIRED -> null
                    }
                    if (statusIcon != null) {
                        CompositionLocalProvider(LocalContentColor provides statusColor) {
                            UiIcon(statusIcon, modifier = Modifier.size(14.dp))
                        }
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = statusWeight),
                        color = statusColor,
                        modifier = Modifier.testTag(SettingsTestTags.backendStatus(id)),
                    )
                }
            }
        }
        if (showConfiguration) {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onConfigure,
                enabled = canConfigure,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag(SettingsTestTags.backendConfigure(id)),
            ) {
                Text(stringResource(R.string.settings_backend_configure), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag(SettingsTestTags.backendDelete(id)),
            ) {
                UiIcon(
                    glyph = UiGlyph.DELETE,
                    contentDescription = stringResource(R.string.settings_backend_delete_cd, name),
                    tint = if (isActive) {
                        WeatherThemeTokens.colors.textSecondary.copy(alpha = 0.5f)
                    } else {
                        WeatherThemeTokens.colors.textSecondary
                    },
                )
            }
        }
    }
}

/**
 * Suwak skali interfejsu, 80–150% co 5%. Skala zmienia się dopiero po puszczeniu suwaka — w trakcie
 * przesuwania zmienia się tylko podpis, żeby suwak nie rósł i nie uciekał spod palca.
 */
@Composable
private fun ScaleSetting(scale: Float, onScaleSelected: (Float) -> Unit) {
    var position by remember(scale) { mutableFloatStateOf(scale) }
    Column(Modifier.padding(horizontal = 12.dp)) {
        Text(
            stringResource(R.string.settings_scale_hint),
            style = MaterialTheme.typography.bodySmall,
            color = WeatherThemeTokens.colors.textSecondary,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = position,
                onValueChange = { position = it },
                onValueChangeFinished = { onScaleSelected(position) },
                valueRange = SettingsUiState.MIN_SCALE..SettingsUiState.MAX_SCALE,
                steps = ((SettingsUiState.MAX_SCALE - SettingsUiState.MIN_SCALE) / SettingsUiState.SCALE_STEP).roundToInt() - 1,
                modifier = Modifier.weight(1f).testTag(SettingsTestTags.SCALE),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.settings_scale_value, (position * PERCENT).roundToInt()),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.widthIn(min = 48.dp).testTag(SettingsTestTags.SCALE_VALUE),
            )
        }
        TextButton(
            onClick = { onScaleSelected(SettingsUiState.DEFAULT_SCALE) },
            enabled = scale != SettingsUiState.DEFAULT_SCALE,
            modifier = Modifier.testTag(SettingsTestTags.SCALE_RESET),
        ) {
            Text(stringResource(R.string.settings_scale_reset))
        }
    }
}

private const val PERCENT = 100f

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun SubsectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = WeatherThemeTokens.colors.textSecondary,
        modifier = modifier.padding(start = 12.dp, top = 4.dp, bottom = 2.dp),
    )
}

/** Wiersz wyboru: cały wiersz jest klikalny, a przycisk radiowy tylko pokazuje stan. */
@Composable
private fun Option(title: String, hint: String?, selected: Boolean, onClick: () -> Unit, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(8.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = WeatherThemeTokens.colors.textSecondary)
            }
        }
    }
}
