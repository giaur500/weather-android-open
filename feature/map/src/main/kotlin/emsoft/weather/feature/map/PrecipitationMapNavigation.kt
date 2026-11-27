package emsoft.weather.feature.map

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import emsoft.weather.feature.map.ui.PrecipitationMapRoute
import kotlinx.serialization.Serializable

/**
 * Klucz nawigacji pełnoekranowej mapy „Opady”.
 *
 * @param locationId identyfikator lokalizacji (zapisanej albo aktualnej)
 * @param night czy w miejscu prognozy jest noc — wskazówka dla stylu mapy i motywu ekranu
 */
@Serializable
data class PrecipitationMapKey(val locationId: String, val night: Boolean? = null) : NavKey

/** Rejestruje pełnoekranową mapę opadów w nawigacji aplikacji. */
fun EntryProviderScope<NavKey>.precipitationMapEntry(onBack: () -> Unit) {
    entry<PrecipitationMapKey> { key -> PrecipitationMapRoute(key = key, onBack = onBack) }
}
