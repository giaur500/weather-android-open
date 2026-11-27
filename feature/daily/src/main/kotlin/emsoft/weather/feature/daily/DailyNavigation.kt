package emsoft.weather.feature.daily

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.daily.ui.DailyRoute
import kotlinx.serialization.Serializable

/**
 * Klucz nawigacji ekranu prognozy wielodniowej.
 *
 * @param date dzień zaznaczony po otwarciu, w zapisie ISO (`2026-11-20`); `null` = dzień bieżący
 * @param night czy w miejscu prognozy jest noc — wskazówka dla motywu, zanim wczytają się dane
 */
@Serializable
data class DailyKey(val locationId: String, val date: String? = null, val night: Boolean? = null) : NavKey

/** Rejestruje ekran prognozy wielodniowej; przejścia do ekranów godzinowego i słońca dostarcza aplikacja. */
fun EntryProviderScope<NavKey>.dailyEntry(
    onBack: () -> Unit,
    onOpenMetric: (locationId: String, metric: MetricKind, date: String, night: Boolean?) -> Unit,
    onOpenSun: (locationId: String, date: String, night: Boolean?) -> Unit,
) {
    entry<DailyKey> { key ->
        DailyRoute(
            key = key,
            onBack = onBack,
            onOpenMetric = { metric, date, night -> onOpenMetric(key.locationId, metric, date, night) },
            onOpenSun = { date, night -> onOpenSun(key.locationId, date, night) },
        )
    }
}
