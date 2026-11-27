package emsoft.weather.feature.settings

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import emsoft.weather.feature.settings.ui.BackendConfigRoute
import emsoft.weather.feature.settings.ui.SettingsRoute
import kotlinx.serialization.Serializable

/** Klucz nawigacji ekranu ustawień. */
@Serializable
data object SettingsKey : NavKey

/** Klucz nawigacji ekranu konfiguracji wybranego dostawcy danych pogodowych. */
@Serializable
data class BackendConfigKey(val backendId: String) : NavKey

/** Rejestruje ekran ustawień. */
fun EntryProviderScope<NavKey>.settingsEntry(
    onBack: () -> Unit,
    onConfigureBackend: (backendId: String) -> Unit,
) {
    entry<SettingsKey> {
        SettingsRoute(
            onBack = onBack,
            onConfigureBackend = onConfigureBackend,
        )
    }
}

/** Rejestruje ekran formularza konfiguracji pojedynczej wtyczki backendu. */
fun EntryProviderScope<NavKey>.backendConfigEntry(onBack: () -> Unit) {
    entry<BackendConfigKey> { key ->
        BackendConfigRoute(
            key = key,
            onBack = onBack,
        )
    }
}
