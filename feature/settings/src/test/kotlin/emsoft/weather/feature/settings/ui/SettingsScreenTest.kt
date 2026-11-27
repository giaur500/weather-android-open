package emsoft.weather.feature.settings.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.feature.settings.presentation.BackendOptionUi
import emsoft.weather.feature.settings.presentation.DeleteCustomBackendDialogUi
import emsoft.weather.feature.settings.presentation.OverwriteCustomBackendDialogUi
import emsoft.weather.feature.settings.presentation.SettingsUiState
import emsoft.weather.feature.settings.presentation.SwitchAfterImportDialogUi
import emsoft.weather.feature.settings.presentation.ThemeOption
import emsoft.weather.feature.settings.presentation.UnitsOption
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ekran dostaje gotowy stan — test nie potrzebuje ViewModelu ani repozytorium. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w450dp-h990dp")
class SettingsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var backClicks = 0
    private var addCustomClicks = 0
    private var overwriteConfirms = 0
    private var switchConfirms = 0
    private var deleteConfirms = 0
    private val units = mutableListOf<UnitsOption>()
    private val selectedBackends = mutableListOf<String>()
    private val configuredBackends = mutableListOf<String>()
    private val deletedBackends = mutableListOf<String>()
    private val themes = mutableListOf<ThemeOption>()
    private val scales = mutableListOf<Float>()

    private fun show(state: SettingsUiState) {
        composeRule.setContent {
            WeatherTheme(darkTheme = false) {
                SettingsScreen(
                    uiState = state,
                    onBack = { backClicks++ },
                    onUnitsSelected = { units += it },
                    onBackendSelected = { selectedBackends += it },
                    onConfigureBackend = { configuredBackends += it },
                    onAddCustomBackendClick = { addCustomClicks++ },
                    onDeleteCustomBackendClick = { deletedBackends += it },
                    onConfirmOverwrite = { overwriteConfirms++ },
                    onConfirmSwitchAfterImport = { switchConfirms++ },
                    onConfirmDeleteCustomBackend = { deleteConfirms++ },
                    onThemeSelected = { themes += it },
                    onScaleSelected = { scales += it },
                )
            }
        }
    }

    @Test
    fun `sections and options are described`() {
        show(SettingsSampleStates.default)

        composeRule.onNodeWithText("Ustawienia").assertExists()
        composeRule.onNodeWithText("Jednostki").assertExists()
        composeRule.onNodeWithText("°C, km/godz., mm, hPa, km").assertExists()
        composeRule.onNodeWithText("Źródło danych").assertExists()
        composeRule.onNodeWithText("Motyw").performScrollTo().assertExists()
        composeRule.onNodeWithText("Zgodny z systemem").performScrollTo().assertExists()
        composeRule.onNodeWithText("Także szczegóły pogody w dzień").performScrollTo().assertExists()
        composeRule.onNodeWithText("Skalowanie interfejsu").performScrollTo()
        // język danych jest zawsze systemowy — nie ma go w ustawieniach
        composeRule.onNodeWithText("Język danych pogodowych").assertDoesNotExist()
    }

    @Test
    fun `backends show clear config status and disable configure button when not required`() {
        show(SettingsSampleStates.default)

        composeRule.onNodeWithTag(SettingsTestTags.backendRow("primary")).assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.backendStatus("primary"), useUnmergedTree = true)
            .assertTextEquals("Skonfigurowano")
        composeRule.onNodeWithTag(SettingsTestTags.backendConfigure("primary")).assertIsEnabled()

        composeRule.onNodeWithTag(SettingsTestTags.backendRow("openweather")).assertIsNotSelected()
        composeRule.onNodeWithTag(SettingsTestTags.backendStatus("openweather"), useUnmergedTree = true)
            .assertTextEquals("Wymaga konfiguracji")
        composeRule.onNodeWithTag(SettingsTestTags.backendConfigure("openweather")).assertIsEnabled()

        composeRule.onNodeWithTag(SettingsTestTags.backendRow("demo")).assertIsNotSelected()
        composeRule.onNodeWithTag(SettingsTestTags.backendStatus("demo"), useUnmergedTree = true)
            .assertTextEquals("Nie wymaga konfiguracji")
        composeRule.onNodeWithTag(SettingsTestTags.backendConfigure("demo")).assertIsNotEnabled()
    }

    @Test
    fun `custom backends show separate sections version badges trash icon only on custom and add button`() {
        show(SettingsSampleStates.withCustomBackends)

        composeRule.onNodeWithTag(SettingsTestTags.SECTION_BUILTIN).performScrollTo().assertTextEquals("Wbudowane")
        composeRule.onNodeWithTag(SettingsTestTags.SECTION_CUSTOM).performScrollTo().assertTextEquals("Niestandardowe")

        // Wbudowani dostawcy NIE mają ikony kosza
        composeRule.onNodeWithTag(SettingsTestTags.backendDelete("primary")).assertDoesNotExist()
        composeRule.onNodeWithTag(SettingsTestTags.backendDelete("demo")).assertDoesNotExist()

        // Niestandardowi mają wersję i ikonę kosza
        val v1Id = "custom:openmeteo@1.0.0"
        val v11Id = "custom:openmeteo@1.1.0"
        composeRule.onNodeWithTag(SettingsTestTags.backendVersion(v1Id), useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("v1.0.0")
        composeRule.onNodeWithTag(SettingsTestTags.backendVersion(v11Id), useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("v1.1.0")

        composeRule.onNodeWithTag(SettingsTestTags.backendDelete(v1Id)).performScrollTo().performClick()
        assertEquals(listOf(v1Id), deletedBackends)

        composeRule.onNodeWithTag(SettingsTestTags.ADD_CUSTOM_BACKEND).performScrollTo().performClick()
        assertEquals(1, addCustomClicks)
    }

    @Test
    fun `overwrite switch and delete dialogs display Polish copy and report confirmations`() {
        val state = mutableStateOf(
            SettingsSampleStates.withCustomBackends.copy(
                overwriteDialog = OverwriteCustomBackendDialogUi("Open-Meteo", "Open-Meteo", "1.0.0"),
            ),
        )
        composeRule.setContent {
            WeatherTheme(darkTheme = false) {
                SettingsScreen(
                    uiState = state.value,
                    onBack = {},
                    onUnitsSelected = {},
                    onBackendSelected = {},
                    onConfigureBackend = {},
                    onConfirmOverwrite = { overwriteConfirms++ },
                    onConfirmSwitchAfterImport = { switchConfirms++ },
                    onConfirmDeleteCustomBackend = { deleteConfirms++ },
                    onThemeSelected = {},
                    onScaleSelected = {},
                )
            }
        }
        composeRule.onNodeWithText("Nadpisać istniejącego dostawcę?").assertExists()
        composeRule.onNodeWithTag(SettingsTestTags.OVERWRITE_CONFIRM).performClick()
        assertEquals(1, overwriteConfirms)

        state.value = SettingsSampleStates.withCustomBackends.copy(
            switchAfterImportDialog = SwitchAfterImportDialogUi(
                backendId = "custom:openmeteo@1.0.0",
                displayName = "Open-Meteo",
                version = "1.0.0",
                overwritten = false,
            ),
        )
        composeRule.onNodeWithText("Przełączyć źródło danych?").assertExists()
        composeRule.onNodeWithTag(SettingsTestTags.SWITCH_IMPORT_CONFIRM).performClick()
        assertEquals(1, switchConfirms)

        state.value = SettingsSampleStates.withCustomBackends.copy(
            deleteDialog = DeleteCustomBackendDialogUi(
                backendId = "custom:openmeteo@1.0.0",
                displayName = "Open-Meteo",
                version = "1.0.0",
            ),
        )
        composeRule.onNodeWithText("Usunąć źródło danych?").assertExists()
        composeRule.onNodeWithTag(SettingsTestTags.DELETE_CONFIRM).performClick()
        assertEquals(1, deleteConfirms)
    }

    @Test
    fun `selecting backend and tapping configure reports callbacks`() {
        show(SettingsSampleStates.default)

        composeRule.onNodeWithTag(SettingsTestTags.backendRow("demo")).performScrollTo().performClick()
        composeRule.onNodeWithTag(SettingsTestTags.backendConfigure("primary")).performScrollTo().performClick()
        composeRule.onNodeWithTag(SettingsTestTags.backendConfigure("openweather")).performScrollTo().performClick()

        assertEquals(listOf("demo"), selectedBackends)
        assertEquals(listOf("primary", "openweather"), configuredBackends)
    }

    @Test
    fun `locked backends hide both status and configure button while keeping source switching`() {
        val lockedState = SettingsUiState(
            builtInBackends = listOf(
                BackendOptionUi(
                    id = "openmeteo",
                    name = "Open-Meteo",
                    description = LocalizedText("Otwarta prognoza numeryczna."),
                    status = BackendConfigStatus.CONFIGURED,
                    isActive = true,
                    showConfiguration = false,
                    canConfigure = false,
                ),
                BackendOptionUi(
                    id = "demo",
                    name = "Demo (offline)",
                    description = LocalizedText("Dane przykładowe."),
                    status = BackendConfigStatus.NOT_REQUIRED,
                    isActive = false,
                    showConfiguration = false,
                    canConfigure = false,
                ),
            ),
        )
        show(lockedState)

        composeRule.onNodeWithTag(SettingsTestTags.backendRow("openmeteo")).assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.backendRow("demo")).assertIsNotSelected()

        composeRule.onNodeWithTag(SettingsTestTags.backendStatus("openmeteo"), useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag(SettingsTestTags.backendConfigure("openmeteo")).assertDoesNotExist()
        composeRule.onNodeWithTag(SettingsTestTags.backendStatus("demo"), useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag(SettingsTestTags.backendConfigure("demo")).assertDoesNotExist()
        composeRule.onNodeWithText("Konfiguruj").assertDoesNotExist()
        composeRule.onNodeWithText("Skonfigurowano").assertDoesNotExist()
        composeRule.onNodeWithText("Nie wymaga konfiguracji").assertDoesNotExist()

        composeRule.onNodeWithTag(SettingsTestTags.backendRow("demo")).performClick()
        assertEquals(listOf("demo"), selectedBackends)
    }

    @Test
    fun `current choices are selected`() {
        show(SettingsSampleStates.customized)

        composeRule.onNodeWithTag(SettingsTestTags.UNITS_IMPERIAL).assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.UNITS_AUTO).assertIsNotSelected()
        composeRule.onNodeWithTag(SettingsTestTags.THEME_DARK).performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.THEME_SYSTEM).performScrollTo().assertIsNotSelected()
        composeRule.onNodeWithTag(SettingsTestTags.SCALE_VALUE).performScrollTo().assertTextEquals("120%")
    }

    @Test
    fun `device choices are selected by default`() {
        show(SettingsSampleStates.default)

        composeRule.onNodeWithTag(SettingsTestTags.UNITS_AUTO).assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.THEME_SYSTEM).performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag(SettingsTestTags.SCALE_VALUE).performScrollTo().assertTextEquals("100%")
        composeRule.onNodeWithTag(SettingsTestTags.SCALE_RESET).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun `choices are reported`() {
        show(SettingsSampleStates.default)

        composeRule.onNodeWithTag(SettingsTestTags.UNITS_METRIC).performClick()
        composeRule.onNodeWithTag(SettingsTestTags.THEME_DARK).performScrollTo().performClick()
        composeRule.onNodeWithTag(SettingsTestTags.THEME_LIGHT).performScrollTo().performClick()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()

        assertEquals(listOf(UnitsOption.METRIC), units)
        assertEquals(listOf(ThemeOption.DARK, ThemeOption.LIGHT), themes)
        assertEquals(1, backClicks)
    }

    @Test
    fun `scale is reported when the slider is set and reset goes back to one hundred percent`() {
        show(SettingsSampleStates.customized)

        composeRule.onNodeWithTag(SettingsTestTags.SCALE).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.3f) }
        composeRule.onNodeWithTag(SettingsTestTags.SCALE_VALUE).assertTextEquals("130%")
        composeRule.onNodeWithTag(SettingsTestTags.SCALE_RESET).performScrollTo().assertIsEnabled().performClick()

        assertEquals(listOf(1.3f, 1.0f), scales.map { Math.round(it * 100) / 100f })
    }
}
