package emsoft.weather.core.domain.repository

import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import kotlinx.coroutines.flow.Flow

/** Ile danych potrzeba dla lokalizacji. */
enum class ForecastScope {
    /** Obserwacja bieżąca i prognoza dzienna — wystarcza liście lokalizacji. */
    SUMMARY,

    /** Dodatkowo prognoza godzinowa (z kwadransami, jeśli włączone) i jakość powietrza. */
    FULL,
}

/** O co pytamy źródło prognoz: miejsce, język tekstów i zakres danych. */
data class ForecastQuery(
    val location: Location,
    val languageTag: String,
    val hourlyRange: HourlyRange,
    val includeQuarters: Boolean,
    val scope: ForecastScope = ForecastScope.FULL,
)

/**
 * Źródło prognoz w modelu offline-first: [observeForecast] czyta wyłącznie lokalny cache,
 * a [refresh] uzupełnia go z sieci. Błąd sieci nie usuwa wcześniej pobranych danych.
 */
interface ForecastRepository {
    /** Prognoza z cache; `null`, gdy dla zapytania nic jeszcze nie pobrano. */
    fun observeForecast(query: ForecastQuery): Flow<Forecast?>

    suspend fun refresh(query: ForecastQuery, mode: RefreshMode): RefreshOutcome
}
