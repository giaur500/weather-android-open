package emsoft.weather.core.data.fake

import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.ForecastPart
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.repository.ForecastQuery
import emsoft.weather.core.domain.repository.ForecastRepository
import emsoft.weather.core.domain.repository.ForecastScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Atrapa źródła prognoz zachowująca się jak prawdziwe repozytorium offline-first:
 * obserwacja czyta „cache" w pamięci, a odświeżenie dopisuje do niego to, co „przyszło z sieci".
 */
class FakeForecastRepository(
    initial: Map<LocationId, Forecast> = emptyMap(),
    /** Udawany czas trwania żądania (wariant demo); w testach 0. */
    private val simulatedDelayMillis: Long = 0,
) : ForecastRepository {

    private val cache = MutableStateFlow(initial)

    /** Co zwróci „sieć" przy odświeżeniu. */
    var remoteForecast: (ForecastQuery) -> Forecast = { SampleForecasts.forecast() }

    /** Ustawione — każde odświeżenie kończy się tym błędem. */
    var refreshError: WeatherError? = null

    /** Opcjonalny błąd zależny od zapytania (np. [WeatherError.LocationNotSupported] dla wybranych miejsc). */
    var refreshErrorFor: ((ForecastQuery) -> WeatherError?)? = null

    /** Ustawione — odświeżenie czeka na zakończenie tej bramki (testy stanu „odświeżam"). */
    var refreshGate: CompletableDeferred<Unit>? = null

    val observeRequests = mutableListOf<ForecastQuery>()
    val refreshRequests = mutableListOf<Pair<ForecastQuery, RefreshMode>>()

    override fun observeForecast(query: ForecastQuery): Flow<Forecast?> {
        observeRequests += query
        return cache.map { it[query.location.id] }.distinctUntilChanged()
    }

    override suspend fun refresh(query: ForecastQuery, mode: RefreshMode): RefreshOutcome {
        refreshRequests += query to mode
        if (simulatedDelayMillis > 0) delay(simulatedDelayMillis)
        refreshGate?.await()

        val cached = cache.value[query.location.id]
        (refreshErrorFor?.invoke(query) ?: refreshError)?.let {
            return RefreshOutcome.Failed(it, hasCachedData = cached != null)
        }

        val fresh = remoteForecast(query)
        if (mode == RefreshMode.AUTO && cached == fresh) return RefreshOutcome.Success(emptySet())
        cache.update { it + (query.location.id to fresh) }
        return RefreshOutcome.Success(partsOf(query))
    }

    fun setForecast(id: LocationId, forecast: Forecast?) {
        cache.update { if (forecast == null) it - id else it + (id to forecast) }
    }

    private fun partsOf(query: ForecastQuery): Set<ForecastPart> = buildSet {
        add(ForecastPart.OBSERVATIONS)
        add(ForecastPart.DAILY)
        if (query.scope == ForecastScope.FULL) {
            add(ForecastPart.HOURLY)
            add(ForecastPart.AIR_QUALITY)
            add(ForecastPart.ASTRONOMY)
            if (query.includeQuarters) add(ForecastPart.QUARTER_HOURLY)
        }
    }
}
