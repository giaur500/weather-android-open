package emsoft.weather.feature.settings.presentation

import emsoft.weather.core.data.fake.FakeBackendRepository
import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.testing.MainDispatcherRule
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.feature.settings.BackendConfigKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule

@OptIn(ExperimentalCoroutinesApi::class)
class BackendConfigViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val schema = BackendConfigSchema(
        fields = listOf(
            ConfigField.Text(
                key = "api_key",
                label = LocalizedText.of("API key", "Klucz API"),
                defaultValue = "DEFAULT-KEY",
                required = true,
                secret = true,
            ),
            ConfigField.Toggle(
                key = "auto_recover",
                label = LocalizedText.of("Auto recover", "Auto odzyskiwanie"),
                defaultValue = true,
            ),
        ),
    )

    private val descriptor = BackendDescriptor(
        id = BackendId("provider"),
        displayName = "Provider",
        attribution = BackendAttribution("Provider"),
        capabilities = BackendCapabilities(),
        configSchema = schema,
    )

    private val noConfigDescriptor = BackendDescriptor(
        id = BackendId("demo"),
        displayName = "Demo",
        attribution = BackendAttribution("Demo"),
        capabilities = BackendCapabilities(),
        configSchema = BackendConfigSchema.Empty,
    )

    @Test
    fun `loads pre-filled default values and disables reset until modified`() = runTest {
        val repo = FakeBackendRepository(
            descriptors = listOf(descriptor),
            connectionTestSupported = setOf(descriptor.id),
        )
        val vm = BackendConfigViewModel(BackendConfigKey("provider"), repo)

        val content = assertIs<BackendConfigUiState.Content>(vm.uiState.value)
        assertEquals("DEFAULT-KEY", content.values["api_key"])
        assertEquals("true", content.values["auto_recover"])
        assertFalse(content.canReset)
        assertTrue(content.supportsConnectionTest)
    }

    @Test
    fun `unknown or non-configurable backend resolves to NotFound`() = runTest {
        val repo = FakeBackendRepository(descriptors = listOf(noConfigDescriptor))

        assertEquals(BackendConfigUiState.NotFound, BackendConfigViewModel(BackendConfigKey("demo"), repo).uiState.value)
        assertEquals(BackendConfigUiState.NotFound, BackendConfigViewModel(BackendConfigKey("missing"), repo).uiState.value)
    }

    @Test
    fun `locked backend resolves to NotFound even when schema defines fields`() = runTest {
        val perPluginLocked = descriptor.copy(configSchema = schema.copy(allowUserEdit = false))
        val perPluginRepo = FakeBackendRepository(descriptors = listOf(perPluginLocked))
        assertEquals(
            BackendConfigUiState.NotFound,
            BackendConfigViewModel(BackendConfigKey("provider"), perPluginRepo).uiState.value,
        )

        val globalLockedRepo = FakeBackendRepository(
            descriptors = listOf(descriptor),
            allowUserConfigEdit = false,
        )
        assertEquals(
            BackendConfigUiState.NotFound,
            BackendConfigViewModel(BackendConfigKey("provider"), globalLockedRepo).uiState.value,
        )
    }

    @Test
    fun `invalid input shows field errors without saving and valid input saves`() = runTest {
        val repo = FakeBackendRepository(descriptors = listOf(descriptor))
        val vm = BackendConfigViewModel(BackendConfigKey("provider"), repo)

        vm.onFieldChanged("api_key", "")
        vm.onSave()

        val invalid = assertIs<BackendConfigUiState.Content>(vm.uiState.value)
        assertTrue("api_key" in invalid.fieldErrors)
        assertFalse(invalid.saved)
        assertTrue(repo.saveRequests.isEmpty())

        vm.onFieldChanged("api_key", "MY-CUSTOM-KEY")
        assertTrue((vm.uiState.value as BackendConfigUiState.Content).fieldErrors.isEmpty())

        vm.onSave()
        val saved = assertIs<BackendConfigUiState.Content>(vm.uiState.value)
        assertTrue(saved.saved)
        assertEquals("MY-CUSTOM-KEY", repo.readConfig(descriptor.id)["api_key"])
    }

    @Test
    fun `reset restores schema defaults`() = runTest {
        val repo = FakeBackendRepository(
            descriptors = listOf(descriptor),
            initialConfigs = mapOf(descriptor.id to mapOf("api_key" to "CUSTOM", "auto_recover" to "false")),
        )
        val vm = BackendConfigViewModel(BackendConfigKey("provider"), repo)
        assertTrue((vm.uiState.value as BackendConfigUiState.Content).canReset)

        vm.onResetDefaults()

        val afterReset = assertIs<BackendConfigUiState.Content>(vm.uiState.value)
        assertEquals("DEFAULT-KEY", afterReset.values["api_key"])
        assertEquals("true", afterReset.values["auto_recover"])
        assertFalse(afterReset.canReset)
        assertEquals(listOf(descriptor.id), repo.resetRequests)
    }

    @Test
    fun `connection test reports success and errors and resets on edit`() = runTest {
        val repo = FakeBackendRepository(
            descriptors = listOf(descriptor),
            connectionTestSupported = setOf(descriptor.id),
        )
        val vm = BackendConfigViewModel(BackendConfigKey("provider"), repo)

        vm.onTestConnection()
        assertEquals(ConnectionTestUi.Success, (vm.uiState.value as BackendConfigUiState.Content).connectionTest)

        repo.connectionTester = { _, _ -> ConnectionTestResult.Failed(WeatherError.ApiKeyRejected) }
        vm.onTestConnection()
        assertEquals(
            ConnectionTestUi.Failed(ErrorKind.API_KEY_REJECTED),
            (vm.uiState.value as BackendConfigUiState.Content).connectionTest,
        )

        vm.onFieldChanged("api_key", "OTHER")
        assertEquals(ConnectionTestUi.Idle, (vm.uiState.value as BackendConfigUiState.Content).connectionTest)
    }
}
