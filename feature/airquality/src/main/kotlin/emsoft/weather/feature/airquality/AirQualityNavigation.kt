package emsoft.weather.feature.airquality

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import emsoft.weather.feature.airquality.ui.AirQualityRoute
import kotlinx.serialization.Serializable

/**
 * Klucz nawigacji ekranu „Jakość powietrza”.
 *
 * @param night czy w miejscu prognozy jest noc — wskazówka dla motywu, zanim wczytają się dane
 */
@Serializable
data class AirQualityKey(val locationId: String, val night: Boolean? = null) : NavKey

/** Rejestruje ekran jakości powietrza. */
fun EntryProviderScope<NavKey>.airQualityEntry(onBack: () -> Unit) {
    entry<AirQualityKey> { key -> AirQualityRoute(key = key, onBack = onBack) }
}
