package emsoft.weather.feature.settings.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.feature.settings.presentation.BackendConfigUiState
import emsoft.weather.feature.settings.presentation.ConnectionTestUi
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Testy UI generycznego formularza [BackendConfigScreen]. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w450dp-h990dp")
class BackendConfigScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val fullSchema = BackendConfigSchema(
        fields = listOf(
            ConfigField.Text(
                key = "api_key",
                label = LocalizedText.of("API key", "Klucz API"),
                description = LocalizedText.of("Default key pre-filled", "Wpisany domyślny klucz"),
                defaultValue = "secret123",
                required = true,
                secret = true,
            ),
            ConfigField.Toggle(
                key = "auto_recover",
                label = LocalizedText.of("Auto recover", "Automatyczne odzyskiwanie"),
                defaultValue = true,
            ),
            ConfigField.Select(
                key = "tier",
                label = LocalizedText.of("Plan", "Plan API"),
                options = listOf(
                    ConfigField.Select.Option("free", LocalizedText.of("Free", "Darmowy")),
                    ConfigField.Select.Option("pro", LocalizedText.of("Pro", "Płatny")),
                ),
                defaultValue = "free",
            ),
            ConfigField.Notice(
                key = "info",
                label = LocalizedText.of("Limits", "Limity zapytań"),
                description = LocalizedText.of("Up to 1000 calls/day", "Do 1000 zapytań dziennie"),
            ),
        ),
    )

    private fun contentState(
        values: Map<String, String> = fullSchema.defaultValues(),
        fieldErrors: Map<String, LocalizedText> = emptyMap(),
        supportsTest: Boolean = true,
        connectionTest: ConnectionTestUi = ConnectionTestUi.Idle,
    ) = BackendConfigUiState.Content(
        backendId = "provider",
        displayName = "Test Provider",
        description = LocalizedText.of("Provider description", "Opis dostawcy"),
        schema = fullSchema,
        values = values,
        fieldErrors = fieldErrors,
        supportsConnectionTest = supportsTest,
        connectionTest = connectionTest,
    )

    @Test
    fun `renders all config field types, secret toggle and action buttons`() {
        val changes = mutableListOf<Pair<String, String>>()
        var saves = 0
        var tests = 0
        var state by mutableStateOf(contentState())

        composeRule.setContent {
            WeatherTheme(darkTheme = false) {
                BackendConfigScreen(
                    uiState = state,
                    onBack = {},
                    onFieldChanged = { k, v ->
                        changes += k to v
                        state = state.copy(values = state.values + (k to v))
                    },
                    onSave = { saves++ },
                    onResetDefaults = {},
                    onTestConnection = { tests++ },
                )
            }
        }

        composeRule.onNodeWithText("Test Provider").assertExists()
        composeRule.onNodeWithText("Opis dostawcy").assertExists()
        composeRule.onNodeWithText("Klucz API").assertExists()
        composeRule.onNodeWithText("Pokaż").assertExists()
        composeRule.onNodeWithTag(BackendConfigTestTags.secretToggle("api_key")).performClick()
        composeRule.onNodeWithText("Ukryj").assertExists()

        composeRule.onNodeWithTag(BackendConfigTestTags.field("api_key")).performTextReplacement("custom-key")
        composeRule.onNodeWithTag(BackendConfigTestTags.field("auto_recover")).performScrollTo().performClick()
        composeRule.onNodeWithTag(BackendConfigTestTags.selectOption("tier", "free")).performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag(BackendConfigTestTags.selectOption("tier", "pro")).performScrollTo().performClick()
        composeRule.onNodeWithText("Limity zapytań").performScrollTo().assertExists()

        composeRule.onNodeWithTag(BackendConfigTestTags.TEST_CONNECTION).performScrollTo().performClick()
        composeRule.onNodeWithTag(BackendConfigTestTags.RESET).performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag(BackendConfigTestTags.SAVE).performScrollTo().performClick()

        assertEquals(listOf("api_key" to "custom-key", "auto_recover" to "false", "tier" to "pro"), changes)
        assertEquals(1, saves)
        assertEquals(1, tests)
    }

    @Test
    fun `displays field errors, connection test results and disables reset on defaults`() {
        var state by mutableStateOf(
            contentState(
                fieldErrors = mapOf("api_key" to LocalizedText.of("Required", "Klucz API jest wymagany.")),
                connectionTest = ConnectionTestUi.Failed(ErrorKind.API_KEY_REJECTED),
            ),
        )

        composeRule.setContent {
            WeatherTheme(darkTheme = false) {
                BackendConfigScreen(
                    uiState = state,
                    onBack = {},
                    onFieldChanged = { _, _ -> },
                    onSave = {},
                    onResetDefaults = {},
                    onTestConnection = {},
                )
            }
        }

        composeRule.onNodeWithTag(BackendConfigTestTags.fieldError("api_key"), useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Klucz API jest wymagany.").assertExists()
        composeRule.onNodeWithTag(BackendConfigTestTags.TEST_RESULT).performScrollTo().assertExists()
        composeRule.onNodeWithTag(BackendConfigTestTags.RESET).performScrollTo().assertIsNotEnabled()

        state = state.copy(connectionTest = ConnectionTestUi.Success)
        composeRule.onNodeWithText("Połączenie działa poprawnie.").performScrollTo().assertExists()
    }
}
