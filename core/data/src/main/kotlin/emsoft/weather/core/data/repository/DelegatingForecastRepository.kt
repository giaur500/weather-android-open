package emsoft.weather.core.data.repository

import emsoft.weather.core.backend.WeatherBackendPlugin
import emsoft.weather.core.data.backend.WeatherBackendRegistry
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.repository.ForecastQuery
import emsoft.weather.core.domain.repository.ForecastRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Repozytorium prognoz delegujące do aktywnej wtyczki z [WeatherBackendRegistry].
 * Przy zmianie aktywnego dostawcy [observeForecast] automatycznie przełącza obserwację na cache
 * nowej wtyczki, dopasowuje [ForecastQuery.hourlyRange] do wspieranego zakresu wtyczki, a [refresh]
 * egzekwuje wymagania konfiguracji i obsługi współrzędnych.
 */
@Singleton
internal class DelegatingForecastRepository @Inject constructor(
    private val registry: WeatherBackendRegistry,
) : ForecastRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeForecast(query: ForecastQuery): Flow<Forecast?> =
        registry.observeActivePlugin()
            .flatMapLatest { plugin -> plugin.forecast.observeForecast(clampQuery(query, plugin)) }
            .distinctUntilChanged()

    override suspend fun refresh(query: ForecastQuery, mode: RefreshMode): RefreshOutcome {
        val active = registry.currentActiveState()
        val effectiveQuery = clampQuery(query, active.plugin)
        if (effectiveQuery.location.id == LocationId.CURRENT && !active.plugin.descriptor.capabilities.supportsCoordinatesForecast) {
            return RefreshOutcome.Failed(WeatherError.LocationNotSupported, hasCachedData = false)
        }
        if (active.status == BackendConfigStatus.REQUIRED_MISSING) {
            val hasCached = active.plugin.forecast.observeForecast(effectiveQuery).first() != null
            return RefreshOutcome.Failed(WeatherError.ConfigurationRequired, hasCachedData = hasCached)
        }
        return active.plugin.forecast.refresh(effectiveQuery, mode)
    }

    /** Przycina żądany horyzont godzinowy do najbliższego zakresu obsługiwanego przez wtyczkę. */
    private fun clampQuery(query: ForecastQuery, plugin: WeatherBackendPlugin): ForecastQuery {
        val supported = plugin.descriptor.capabilities.supportedHourlyRanges
        if (supported.isEmpty() || query.hourlyRange in supported) return query
        val clamped: HourlyRange = supported
            .filter { it.hours <= query.hourlyRange.hours }
            .maxByOrNull { it.hours }
            ?: supported.minBy { it.hours }
        return query.copy(hourlyRange = clamped)
    }
}
