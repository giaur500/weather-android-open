package emsoft.weather.feature.forecast

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.forecast.ui.ForecastRoute
import kotlinx.serialization.Serializable

/**
 * Klucz nawigacji ekranu szczegółów prognozy.
 *
 * @param locationId identyfikator lokalizacji (zapisanej albo aktualnej)
 * @param night czy w miejscu prognozy jest noc — wskazówka dla motywu, zanim wczytają się dane
 */
@Serializable
data class ForecastKey(val locationId: String, val night: Boolean? = null) : NavKey

/** Rejestruje ekran szczegółów; przejścia dalej dostarcza aplikacja (ekrany nie znają się nawzajem). */
fun EntryProviderScope<NavKey>.forecastEntry(
    onBack: () -> Unit,
    onOpenDay: (locationId: String, date: String, night: Boolean?) -> Unit,
    onOpenMetric: (locationId: String, metric: MetricKind, night: Boolean?) -> Unit,
    onOpenSun: (locationId: String, night: Boolean?) -> Unit,
    onOpenAirQuality: (locationId: String, night: Boolean?) -> Unit,
    onOpenMap: (locationId: String, night: Boolean?) -> Unit,
) {
    entry<ForecastKey> { key ->
        ForecastRoute(
            key = key,
            onBack = onBack,
            onOpenDay = { date, night -> onOpenDay(key.locationId, date, night) },
            onOpenMetric = { metric, night -> onOpenMetric(key.locationId, metric, night) },
            onOpenSun = { night -> onOpenSun(key.locationId, night) },
            onOpenAirQuality = { night -> onOpenAirQuality(key.locationId, night) },
            onOpenMap = { night -> onOpenMap(key.locationId, night) },
        )
    }
}
