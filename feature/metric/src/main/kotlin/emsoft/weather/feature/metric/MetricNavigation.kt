package emsoft.weather.feature.metric

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.metric.ui.MetricRoute
import kotlinx.serialization.Serializable

/**
 * Klucz nawigacji ekranu „godzina po godzinie".
 *
 * @param date dzień w zapisie ISO; `null` albo dzień bieżący = najbliższa doba
 * @param night czy w miejscu prognozy jest noc — wskazówka dla motywu, zanim wczytają się dane
 */
@Serializable
data class MetricKey(
    val locationId: String,
    val metric: MetricKind,
    val date: String? = null,
    val night: Boolean? = null,
) : NavKey

/** Rejestruje ekran godzinowy miary. */
fun EntryProviderScope<NavKey>.metricEntry(onBack: () -> Unit) {
    entry<MetricKey> { key -> MetricRoute(key = key, onBack = onBack) }
}
