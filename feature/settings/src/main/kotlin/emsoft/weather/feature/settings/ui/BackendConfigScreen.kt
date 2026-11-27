package emsoft.weather.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.ui.component.CardShape
import emsoft.weather.core.ui.component.LoadingPane
import emsoft.weather.core.ui.component.MessagePane
import emsoft.weather.core.ui.component.SCREEN_PADDING
import emsoft.weather.core.ui.component.ScreenScaffold
import emsoft.weather.core.ui.component.SystemBarIcons
import emsoft.weather.core.ui.component.errorMessage
import emsoft.weather.feature.settings.R
import emsoft.weather.feature.settings.presentation.BackendConfigUiState
import emsoft.weather.feature.settings.presentation.ConnectionTestUi

/** Znaczniki testowe ekranu konfiguracji dostawcy. */
object BackendConfigTestTags {
    const val SAVE = "backend_config_save"
    const val RESET = "backend_config_reset"
    const val TEST_CONNECTION = "backend_config_test"
    const val TEST_RESULT = "backend_config_test_result"

    fun field(key: String): String = "backend_config_field_$key"
    fun fieldError(key: String): String = "backend_config_error_$key"
    fun secretToggle(key: String): String = "backend_config_secret_$key"
    fun selectOption(key: String, value: String): String = "backend_config_select_${key}_$value"
}

/**
 * Generyczny ekran konfiguracji pojedynczej wtyczki backendu. Renderuje dowolny formularz z
 * [emsoft.weather.core.domain.model.BackendConfigSchema] (pola tekstowe z maskowaniem sekretów,
 * przełączniki, listy wyboru i karty informacyjne) bez wiedzy o konkretnym dostawcy.
 */
@Composable
internal fun BackendConfigScreen(
    uiState: BackendConfigUiState,
    onBack: () -> Unit,
    onFieldChanged: (key: String, value: String) -> Unit,
    onSave: () -> Unit,
    onResetDefaults: () -> Unit,
    onTestConnection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SystemBarIcons(dark = !WeatherThemeTokens.colors.isDark)
    val title = (uiState as? BackendConfigUiState.Content)?.displayName
        ?: stringResource(R.string.backend_config_title)

    ScreenScaffold(title = title, onBack = onBack, modifier = modifier) {
        when (uiState) {
            BackendConfigUiState.Loading -> LoadingPane()
            BackendConfigUiState.NotFound -> MessagePane(stringResource(R.string.backend_config_not_found))
            is BackendConfigUiState.Content -> BackendConfigContent(
                state = uiState,
                onFieldChanged = onFieldChanged,
                onSave = onSave,
                onResetDefaults = onResetDefaults,
                onTestConnection = onTestConnection,
            )
        }
    }
}

@Composable
private fun BackendConfigContent(
    state: BackendConfigUiState.Content,
    onFieldChanged: (key: String, value: String) -> Unit,
    onSave: () -> Unit,
    onResetDefaults: () -> Unit,
    onTestConnection: () -> Unit,
) {
    val languageTag = LocalLocale.current.toLanguageTag()
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(horizontal = SCREEN_PADDING, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            state.description?.let { desc ->
                Text(
                    text = desc.resolve(languageTag),
                    style = MaterialTheme.typography.bodyMedium,
                    color = WeatherThemeTokens.colors.textSecondary,
                )
            }

            state.schema.fields.forEach { field ->
                val value = state.values[field.key].orEmpty()
                val error = state.fieldErrors[field.key]
                when (field) {
                    is ConfigField.Text -> TextConfigField(
                        field = field,
                        value = value,
                        error = error,
                        languageTag = languageTag,
                        onValueChange = { onFieldChanged(field.key, it) },
                        onOpenLink = { url -> runCatching { uriHandler.openUri(url) } },
                    )
                    is ConfigField.Toggle -> ToggleConfigField(
                        field = field,
                        checked = value.toBooleanStrictOrNull() ?: field.defaultValue,
                        languageTag = languageTag,
                        onCheckedChange = { onFieldChanged(field.key, it.toString()) },
                    )
                    is ConfigField.Select -> SelectConfigField(
                        field = field,
                        selectedValue = value.ifEmpty { field.defaultValue },
                        languageTag = languageTag,
                        onSelect = { onFieldChanged(field.key, it) },
                    )
                    is ConfigField.Notice -> NoticeConfigField(
                        field = field,
                        languageTag = languageTag,
                        onOpenLink = { url -> runCatching { uriHandler.openUri(url) } },
                    )
                }
            }

            if (state.supportsConnectionTest) {
                ConnectionTestSection(
                    connectionTest = state.connectionTest,
                    onTestConnection = onTestConnection,
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onSave,
                    enabled = !state.isSaving,
                    modifier = Modifier.weight(1f).testTag(BackendConfigTestTags.SAVE),
                ) {
                    Text(stringResource(R.string.backend_config_save))
                }
                TextButton(
                    onClick = onResetDefaults,
                    enabled = state.canReset && !state.isSaving,
                    modifier = Modifier.testTag(BackendConfigTestTags.RESET),
                ) {
                    Text(stringResource(R.string.backend_config_reset))
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TextConfigField(
    field: ConfigField.Text,
    value: String,
    error: LocalizedText?,
    languageTag: String,
    onValueChange: (String) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    var revealed by rememberSaveable(field.key) { mutableStateOf(false) }
    val errorText = error?.resolve(languageTag)
    val descriptionText = field.description?.resolve(languageTag)

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(field.label.resolve(languageTag)) },
            placeholder = field.placeholder?.let { { Text(it.resolve(languageTag)) } },
            singleLine = true,
            isError = errorText != null,
            visualTransformation = if (field.secret && !revealed) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            trailingIcon = if (field.secret) {
                {
                    TextButton(
                        onClick = { revealed = !revealed },
                        modifier = Modifier.testTag(BackendConfigTestTags.secretToggle(field.key)),
                    ) {
                        Text(
                            stringResource(
                                if (revealed) R.string.backend_config_hide else R.string.backend_config_show,
                            ),
                        )
                    }
                }
            } else {
                null
            },
            supportingText = when {
                errorText != null -> {
                    {
                        Text(
                            text = errorText,
                            modifier = Modifier.testTag(BackendConfigTestTags.fieldError(field.key)),
                        )
                    }
                }
                descriptionText != null -> {
                    { Text(descriptionText) }
                }
                else -> null
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(BackendConfigTestTags.field(field.key)),
        )
        field.helpUrl?.let { url ->
            TextButton(onClick = { onOpenLink(url) }) {
                Text(field.helpLinkLabel?.resolve(languageTag) ?: stringResource(R.string.backend_config_open_link))
            }
        }
    }
}

@Composable
private fun ToggleConfigField(
    field: ConfigField.Toggle,
    checked: Boolean,
    languageTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(field.label.resolve(languageTag), style = MaterialTheme.typography.bodyLarge)
            field.description?.let { desc ->
                Text(
                    text = desc.resolve(languageTag),
                    style = MaterialTheme.typography.bodySmall,
                    color = WeatherThemeTokens.colors.textSecondary,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(BackendConfigTestTags.field(field.key)),
        )
    }
}

@Composable
private fun SelectConfigField(
    field: ConfigField.Select,
    selectedValue: String,
    languageTag: String,
    onSelect: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = field.label.resolve(languageTag),
            style = MaterialTheme.typography.titleSmall,
        )
        field.description?.let { desc ->
            Text(
                text = desc.resolve(languageTag),
                style = MaterialTheme.typography.bodySmall,
                color = WeatherThemeTokens.colors.textSecondary,
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
            )
        }
        Column(Modifier.selectableGroup()) {
            field.options.forEach { option ->
                val isSelected = option.value == selectedValue
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(option.value) },
                        )
                        .testTag(BackendConfigTestTags.selectOption(field.key, option.value))
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = isSelected, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text(option.label.resolve(languageTag), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun NoticeConfigField(
    field: ConfigField.Notice,
    languageTag: String,
    onOpenLink: (String) -> Unit,
) {
    val colors = WeatherThemeTokens.colors
    Surface(
        shape = CardShape,
        color = colors.card,
        contentColor = colors.onCard,
        modifier = Modifier.fillMaxWidth().testTag(BackendConfigTestTags.field(field.key)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = field.label.resolve(languageTag),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            )
            field.description?.let { desc ->
                Text(
                    text = desc.resolve(languageTag),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            field.linkUrl?.let { url ->
                TextButton(onClick = { onOpenLink(url) }) {
                    Text(field.linkLabel?.resolve(languageTag) ?: stringResource(R.string.backend_config_open_link))
                }
            }
        }
    }
}

@Composable
private fun ConnectionTestSection(
    connectionTest: ConnectionTestUi,
    onTestConnection: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onTestConnection,
            enabled = connectionTest != ConnectionTestUi.Testing,
            modifier = Modifier.testTag(BackendConfigTestTags.TEST_CONNECTION),
        ) {
            if (connectionTest == ConnectionTestUi.Testing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.backend_config_testing))
            } else {
                Text(stringResource(R.string.backend_config_test))
            }
        }
        when (connectionTest) {
            ConnectionTestUi.Success -> Text(
                text = stringResource(R.string.backend_config_test_ok),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag(BackendConfigTestTags.TEST_RESULT),
            )
            is ConnectionTestUi.Failed -> Text(
                text = errorMessage(connectionTest.error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(BackendConfigTestTags.TEST_RESULT),
            )
            ConnectionTestUi.Idle, ConnectionTestUi.Testing -> Unit
        }
    }
}
