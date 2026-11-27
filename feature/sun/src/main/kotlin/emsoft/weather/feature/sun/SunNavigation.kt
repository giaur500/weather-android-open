package emsoft.weather.feature.sun

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import emsoft.weather.feature.sun.ui.SunRoute
import kotlinx.serialization.Serializable

/**
 * Klucz nawigacji ekranu „Wschód i zachód słońca".
 *
 * @param date dzień w zapisie ISO; `null` = dzień bieżący w miejscu prognozy
 * @param night czy w miejscu prognozy jest noc — wskazówka dla motywu, zanim wczytają się dane
 */
@Serializable
data class SunKey(val locationId: String, val date: String? = null, val night: Boolean? = null) : NavKey

/** Rejestruje ekran wschodu i zachodu słońca. */
fun EntryProviderScope<NavKey>.sunEntry(onBack: () -> Unit) {
    entry<SunKey> { key -> SunRoute(key = key, onBack = onBack) }
}
