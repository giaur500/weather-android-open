package emsoft.weather.feature.settings.presentation

import emsoft.weather.core.data.fake.FakeBackendRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.BackendOrigin
import emsoft.weather.core.domain.model.BackendSummary
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.CustomBackendIds
import emsoft.weather.core.domain.model.CustomBackendImportConflict
import emsoft.weather.core.domain.model.CustomBackendImportError
import emsoft.weather.core.domain.model.CustomBackendImportOutcome
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.ThemeMode
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.testing.MainDispatcherRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val configurable = BackendDescriptor(
        id = BackendId("alpha"),
        displayName = "Alpha",
        description = LocalizedText.of("Full provider", "Pełny dostawca"),
        attribution = BackendAttribution("Alpha"),
        capabilities = BackendCapabilities(),
        configSchema = BackendConfigSchema(
            fields = listOf(ConfigField.Text("api_key", LocalizedText("Key"), defaultValue = "default-key", required = true)),
        ),
    )

    private val offline = BackendDescriptor(
        id = BackendId("demo"),
        displayName = "Demo",
        attribution = BackendAttribution("Demo"),
        capabilities = BackendCapabilities(),
        configSchema = BackendConfigSchema.Empty,
    )

    private fun customDescriptor(manifestId: String, version: String, name: String) = BackendDescriptor(
        id = CustomBackendIds.create(manifestId, version),
        displayName = name,
        attribution = BackendAttribution(name),
        capabilities = BackendCapabilities(),
        configSchema = BackendConfigSchema.Empty,
    )

    private fun TestScope.observe(viewModel: SettingsViewModel) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

    @Test
    fun `defaults follow the device and include registered built-in backends`() = runTest {
        val backends = FakeBackendRepository(descriptors = listOf(configurable, offline))
        val viewModel = SettingsViewModel(FakeSettingsRepository(), backends)
        observe(viewModel)

        val state = viewModel.uiState.value
        assertEquals(UnitsOption.AUTO, state.units)
        assertEquals(ThemeOption.SYSTEM, state.theme)
        assertEquals(1.0f, state.uiScale)
        assertEquals(2, state.builtInBackends.size)
        assertTrue(state.customBackends.isEmpty())
        assertEquals("alpha", state.builtInBackends[0].id)
        assertEquals(BackendConfigStatus.CONFIGURED, state.builtInBackends[0].status)
        assertTrue(state.builtInBackends[0].isActive)
        assertTrue(state.builtInBackends[0].canConfigure)
        assertEquals("demo", state.builtInBackends[1].id)
        assertEquals(BackendConfigStatus.NOT_REQUIRED, state.builtInBackends[1].status)
        assertFalse(state.builtInBackends[1].isActive)
        assertFalse(state.builtInBackends[1].canConfigure)
    }

    @Test
    fun `stored choices are shown`() = runTest {
        val viewModel = SettingsViewModel(
            FakeSettingsRepository(UserSettings(unitSystem = UnitSystem.IMPERIAL, themeMode = ThemeMode.DARK, uiScale = 1.2f)),
            FakeBackendRepository(descriptors = listOf(offline)),
        )
        observe(viewModel)

        assertEquals(UnitsOption.IMPERIAL, viewModel.uiState.value.units)
        assertEquals(ThemeOption.DARK, viewModel.uiState.value.theme)
        assertEquals(1.2f, viewModel.uiState.value.uiScale)
    }

    @Test
    fun `choosing units saves them at once`() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeBackendRepository())
        observe(viewModel)

        viewModel.onUnitsSelected(UnitsOption.IMPERIAL)
        assertEquals(UnitSystem.IMPERIAL, repository.settings.first().unitSystem)
        assertEquals(UnitsOption.IMPERIAL, viewModel.uiState.value.units)

        viewModel.onUnitsSelected(UnitsOption.METRIC)
        assertEquals(UnitSystem.METRIC, repository.settings.first().unitSystem)

        viewModel.onUnitsSelected(UnitsOption.AUTO)
        assertNull(repository.settings.first().unitSystem)
    }

    @Test
    fun `choosing a theme saves it and leaves the rest alone`() = runTest {
        val repository = FakeSettingsRepository(UserSettings(unitSystem = UnitSystem.METRIC))
        val viewModel = SettingsViewModel(repository, FakeBackendRepository())
        observe(viewModel)

        viewModel.onThemeSelected(ThemeOption.DARK)
        assertEquals(UserSettings(unitSystem = UnitSystem.METRIC, themeMode = ThemeMode.DARK), repository.settings.first())
        assertEquals(ThemeOption.DARK, viewModel.uiState.value.theme)

        viewModel.onThemeSelected(ThemeOption.LIGHT)
        assertEquals(ThemeMode.LIGHT, repository.settings.first().themeMode)
        viewModel.onThemeSelected(ThemeOption.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, repository.settings.first().themeMode)
    }

    @Test
    fun `scale is saved on a five percent step and can go back to one hundred percent`() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeBackendRepository())
        observe(viewModel)

        viewModel.onScaleSelected(1.13f)
        assertEquals(1.15f, repository.settings.first().uiScale)
        assertEquals(1.15f, viewModel.uiState.value.uiScale)

        viewModel.onScaleSelected(1.0f)
        assertEquals(1.0f, repository.settings.first().uiScale)
    }

    @Test
    fun `selecting a backend delegates to backend repository and updates active marker`() = runTest {
        val backends = FakeBackendRepository(descriptors = listOf(configurable, offline))
        val viewModel = SettingsViewModel(FakeSettingsRepository(), backends)
        observe(viewModel)

        viewModel.onBackendSelected("demo")

        assertEquals(listOf(BackendId("demo")), backends.selectRequests)
        assertFalse(viewModel.uiState.value.builtInBackends[0].isActive)
        assertTrue(viewModel.uiState.value.builtInBackends[1].isActive)
    }

    @Test
    fun `disabling user config hides status and configure controls on every backend row`() = runTest {
        val locked = configurable.copy(
            configSchema = configurable.configSchema.copy(allowUserEdit = false),
        )
        val backends = FakeBackendRepository(descriptors = listOf(locked, offline))
        val viewModel = SettingsViewModel(FakeSettingsRepository(), backends)
        observe(viewModel)

        val rows = viewModel.uiState.value.builtInBackends
        assertEquals(listOf(false, false), rows.map { it.showConfiguration })
        assertEquals(listOf(false, false), rows.map { it.canConfigure })

        val globalLocked = FakeBackendRepository(
            descriptors = listOf(configurable, offline),
            allowUserConfigEdit = false,
        )
        val globalVm = SettingsViewModel(FakeSettingsRepository(), globalLocked)
        observe(globalVm)
        assertEquals(listOf(false, false), globalVm.uiState.value.builtInBackends.map { it.showConfiguration })
        assertEquals(listOf(false, false), globalVm.uiState.value.builtInBackends.map { it.canConfigure })
    }

    @Test
    fun `mixed editable and locked backends hide controls only on the locked plugin`() = runTest {
        val locked = BackendDescriptor(
            id = BackendId("locked"),
            displayName = "Locked",
            attribution = BackendAttribution("Locked"),
            capabilities = BackendCapabilities(),
            configSchema = BackendConfigSchema(
                fields = listOf(ConfigField.Text("api_key", LocalizedText("Key"), defaultValue = "baked", required = true)),
                allowUserEdit = false,
            ),
        )
        val backends = FakeBackendRepository(descriptors = listOf(configurable, locked, offline))
        val viewModel = SettingsViewModel(FakeSettingsRepository(), backends)
        observe(viewModel)

        val rows = viewModel.uiState.value.builtInBackends
        assertEquals(listOf(true, false, true), rows.map { it.showConfiguration })
        assertEquals(listOf(true, false, false), rows.map { it.canConfigure })
    }

    @Test
    fun `importing new custom backend asks to switch and switches on confirmation`() = runTest {
        val backends = FakeBackendRepository(descriptors = listOf(configurable), supportsCustomBackends = true)
        val newDesc = customDescriptor("openmeteo", "1.0.0", "Open-Meteo")
        backends.importHandler = { _, _, _ ->
            backends.putCustomBackend(newDesc, BackendOrigin.Custom("openmeteo", "1.0.0"))
            CustomBackendImportOutcome.Imported(
                summary = BackendSummary(
                    descriptor = newDesc,
                    status = BackendConfigStatus.NOT_REQUIRED,
                    isActive = false,
                    origin = BackendOrigin.Custom("openmeteo", "1.0.0"),
                ),
                overwritten = false,
            )
        }
        val viewModel = SettingsViewModel(FakeSettingsRepository(), backends)
        observe(viewModel)

        viewModel.onImportFileSelected(byteArrayOf(1, 2, 3), "openmeteo.wplug")

        val dialog = viewModel.uiState.value.switchAfterImportDialog
        assertNotNull(dialog)
        assertEquals("custom:openmeteo@1.0.0", dialog.backendId)
        assertEquals("1.0.0", dialog.version)
        assertFalse(dialog.overwritten)
        assertEquals(1, viewModel.uiState.value.customBackends.size)

        viewModel.onConfirmSwitchAfterImport()
        assertNull(viewModel.uiState.value.switchAfterImportDialog)
        assertEquals(listOf(BackendId("custom:openmeteo@1.0.0")), backends.selectRequests)
        assertTrue(viewModel.uiState.value.customBackends.single().isActive)
    }

    @Test
    fun `importing same version shows overwrite dialog and confirming overwrites active without switch prompt`() = runTest {
        val existingDesc = customDescriptor("openmeteo", "1.0.0", "Open-Meteo")
        val backends = FakeBackendRepository(descriptors = listOf(configurable), supportsCustomBackends = true)
        backends.putCustomBackend(existingDesc, BackendOrigin.Custom("openmeteo", "1.0.0"))
        backends.selectBackend(existingDesc.id)

        var overwriteCalls = 0
        backends.importHandler = { _, _, overwrite ->
            if (!overwrite) {
                CustomBackendImportOutcome.ConflictSameVersion(
                    CustomBackendImportConflict(
                        backendId = existingDesc.id,
                        manifestId = "openmeteo",
                        version = "1.0.0",
                        existingDisplayName = "Open-Meteo",
                        incomingDisplayName = "Open-Meteo Updated",
                    ),
                )
            } else {
                overwriteCalls++
                CustomBackendImportOutcome.Imported(
                    summary = BackendSummary(
                        descriptor = existingDesc.copy(displayName = "Open-Meteo Updated"),
                        status = BackendConfigStatus.CONFIGURED,
                        isActive = true,
                        origin = BackendOrigin.Custom("openmeteo", "1.0.0"),
                    ),
                    overwritten = true,
                )
            }
        }

        val viewModel = SettingsViewModel(FakeSettingsRepository(), backends)
        observe(viewModel)

        viewModel.onImportFileSelected(byteArrayOf(9, 9), "om.wplug")
        assertNotNull(viewModel.uiState.value.overwriteDialog)

        viewModel.onConfirmOverwrite()
        assertEquals(1, overwriteCalls)
        assertNull(viewModel.uiState.value.overwriteDialog)
        assertNull(viewModel.uiState.value.switchAfterImportDialog)
        assertIs<SettingsNotice.UpdatedActive>(viewModel.uiState.value.notice)
    }

    @Test
    fun `deleting active custom backend is blocked with notice while inactive opens confirmation and deletes`() = runTest {
        val customDesc = customDescriptor("openmeteo", "1.0.0", "Open-Meteo")
        val backends = FakeBackendRepository(descriptors = listOf(configurable), supportsCustomBackends = true)
        backends.putCustomBackend(customDesc, BackendOrigin.Custom("openmeteo", "1.0.0"))
        backends.selectBackend(customDesc.id)

        val viewModel = SettingsViewModel(FakeSettingsRepository(), backends)
        observe(viewModel)

        // Aktywny dostawca -> zablokowane, brak dialogu usunięcia, jest komunikat „w użyciu”
        viewModel.onRequestDeleteCustomBackend(customDesc.id.value)
        assertNull(viewModel.uiState.value.deleteDialog)
        assertEquals(SettingsNotice.CannotRemoveActive("Open-Meteo"), viewModel.uiState.value.notice)

        viewModel.onNoticeShown()
        assertNull(viewModel.uiState.value.notice)

        // Po przełączeniu na wbudowany -> otwiera dialog i usuwa po potwierdzeniu
        viewModel.onBackendSelected("alpha")
        viewModel.onRequestDeleteCustomBackend(customDesc.id.value)
        assertNotNull(viewModel.uiState.value.deleteDialog)

        viewModel.onConfirmDeleteCustomBackend()
        assertNull(viewModel.uiState.value.deleteDialog)
        assertTrue(viewModel.uiState.value.customBackends.isEmpty())
        assertEquals(SettingsNotice.Removed("Open-Meteo", "1.0.0"), viewModel.uiState.value.notice)
    }

    @Test
    fun `failed import reports localized error notice`() = runTest {
        val backends = FakeBackendRepository(descriptors = listOf(configurable), supportsCustomBackends = true)
        backends.importHandler = { _, _, _ ->
            CustomBackendImportOutcome.Failed(CustomBackendImportError.INVALID_ARCHIVE, "Bad zip")
        }
        val viewModel = SettingsViewModel(FakeSettingsRepository(), backends)
        observe(viewModel)

        viewModel.onImportFileSelected(byteArrayOf(0), "bad.txt")
        assertEquals(
            SettingsNotice.ImportFailed(CustomBackendImportError.INVALID_ARCHIVE, "Bad zip"),
            viewModel.uiState.value.notice,
        )
    }
}
