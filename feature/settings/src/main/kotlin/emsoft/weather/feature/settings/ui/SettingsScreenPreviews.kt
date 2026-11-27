package emsoft.weather.feature.settings.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.feature.settings.presentation.BackendOptionUi
import emsoft.weather.feature.settings.presentation.CustomBackendOptionUi
import emsoft.weather.feature.settings.presentation.SettingsUiState
import emsoft.weather.feature.settings.presentation.ThemeOption
import emsoft.weather.feature.settings.presentation.UnitsOption

/** Przykładowy stan ekranu — wspólny dla podglądów i testów. */
internal object SettingsSampleStates {
    val sampleBuiltInBackends = listOf(
        BackendOptionUi(
            id = "primary",
            name = "Primary Weather",
            description = LocalizedText.of("15-day forecast and radar.", "Prognoza 15-dniowa i radar."),
            status = BackendConfigStatus.CONFIGURED,
            isActive = true,
        ),
        BackendOptionUi(
            id = "openweather",
            name = "OpenWeather",
            description = LocalizedText.of("Requires an API key.", "Wymaga własnego klucza API."),
            status = BackendConfigStatus.REQUIRED_MISSING,
            isActive = false,
        ),
        BackendOptionUi(
            id = "demo",
            name = "Demo (offline)",
            description = LocalizedText.of("Offline sample forecasts.", "Przykładowe prognozy offline."),
            status = BackendConfigStatus.NOT_REQUIRED,
            isActive = false,
        ),
    )

    val sampleCustomBackends = listOf(
        CustomBackendOptionUi(
            id = "custom:openmeteo@1.0.0",
            manifestId = "openmeteo",
            version = "1.0.0",
            name = "Open-Meteo",
            description = LocalizedText.of("Free weather forecasts.", "Darmowe prognozy pogody."),
            status = BackendConfigStatus.NOT_REQUIRED,
            isActive = false,
        ),
        CustomBackendOptionUi(
            id = "custom:openmeteo@1.1.0",
            manifestId = "openmeteo",
            version = "1.1.0",
            name = "Open-Meteo",
            description = LocalizedText.of("Updated plugin with custom URL.", "Zaktualizowana wtyczka z własnym adresem."),
            status = BackendConfigStatus.CONFIGURED,
            isActive = false,
        ),
    )

    val default = SettingsUiState(
        units = UnitsOption.AUTO,
        theme = ThemeOption.SYSTEM,
        uiScale = 1.0f,
        builtInBackends = sampleBuiltInBackends,
    )

    val withCustomBackends = SettingsUiState(
        units = UnitsOption.AUTO,
        theme = ThemeOption.SYSTEM,
        uiScale = 1.0f,
        builtInBackends = sampleBuiltInBackends,
        customBackends = sampleCustomBackends,
        supportsCustomBackends = true,
    )

    val customized = SettingsUiState(
        units = UnitsOption.IMPERIAL,
        theme = ThemeOption.DARK,
        uiScale = 1.2f,
        builtInBackends = sampleBuiltInBackends,
        customBackends = sampleCustomBackends,
        supportsCustomBackends = true,
    )
}

@Composable
private fun Screen(state: SettingsUiState, dark: Boolean) {
    WeatherTheme(darkTheme = dark) {
        SettingsScreen(
            uiState = state,
            onBack = {},
            onUnitsSelected = {},
            onBackendSelected = {},
            onConfigureBackend = {},
            onThemeSelected = {},
            onScaleSelected = {},
        )
    }
}

@Preview(name = "Ustawienia — jasne", widthDp = 450, heightDp = 900, locale = "pl")
@Composable
private fun SettingsLightPreview() = Screen(SettingsSampleStates.withCustomBackends, dark = false)

@Preview(name = "Ustawienia — ciemne", widthDp = 450, heightDp = 900, locale = "pl")
@Composable
private fun SettingsDarkPreview() = Screen(SettingsSampleStates.customized, dark = true)
