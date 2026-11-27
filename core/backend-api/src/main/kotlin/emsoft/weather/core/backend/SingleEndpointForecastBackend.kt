package emsoft.weather.core.backend

import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.repository.ForecastQuery
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Gotowa baza dla prostych wtyczek opartych o pojedynczy endpoint HTTP:
 * zapewnia cache offline-first w [ScopedCacheStore], serializację odświeżania per klucz lokalizacji
 * oraz odświeżanie według prostego TTL. Wtyczka dostarcza jedynie [fetchRaw] i [parse].
 */
abstract class SingleEndpointForecastBackend(
    private val env: BackendEnvironment,
    private val ttl: Duration = DEFAULT_TTL,
    private val entryId: String = DEFAULT_ENTRY_ID,
    private val unitsKey: String = DEFAULT_UNITS,
) : ForecastBackend {

    /** Wynik pobrania surowej odpowiedzi dla [query]. */
    protected sealed interface RawFetchResult {
        data class Success(val payload: String, val expiresAt: Instant? = null) : RawFetchResult
        data class Failed(val error: WeatherError) : RawFetchResult
    }

    private val mutexes = KeyedMutex<CacheKey>()

    protected open fun locationKey(query: ForecastQuery): String = query.location.geocode.asQuery()

    protected abstract suspend fun fetchRaw(query: ForecastQuery): RawFetchResult

    protected abstract fun parse(payload: String, fetchedAt: Instant, expiresAt: Instant): Forecast?

    override fun observeForecast(query: ForecastQuery): Flow<Forecast?> =
        env.cache.observe(cacheKey(query), listOf(entryId))
            .distinctUntilChanged()
            .map { entries ->
                val entry = entries.firstOrNull { it.entryId == entryId }
                val payload = entry?.payload ?: return@map null
                parse(payload, entry.fetchedAt, entry.expiresAt)
            }
            .distinctUntilChanged()
            .flowOn(env.defaultDispatcher)

    override suspend fun refresh(query: ForecastQuery, mode: RefreshMode): RefreshOutcome =
        withContext(env.defaultDispatcher) {
            val key = cacheKey(query)
            mutexes.withLock(key) {
                val existing = env.cache.read(key, listOf(entryId)).firstOrNull { it.entryId == entryId }
                val now = env.clock.instant()
                val hasCached = existing?.payload != null
                if (mode == RefreshMode.AUTO && hasCached && now.isBefore(existing.expiresAt)) {
                    return@withLock RefreshOutcome.Success(fromNetwork = false)
                }
                when (val result = fetchRaw(query)) {
                    is RawFetchResult.Success -> {
                        val fetchedAt = env.clock.instant()
                        val expiresAt = result.expiresAt ?: fetchedAt.plus(ttl)
                        env.cache.upsert(
                            key,
                            listOf(
                                CachedEntry(
                                    entryId = entryId,
                                    payload = result.payload,
                                    expiresAt = expiresAt,
                                    fetchedAt = fetchedAt,
                                ),
                            ),
                        )
                        RefreshOutcome.Success(fromNetwork = true)
                    }
                    is RawFetchResult.Failed -> RefreshOutcome.Failed(result.error, hasCachedData = hasCached)
                }
            }
        }

    private fun cacheKey(query: ForecastQuery) = CacheKey(
        locationKey = locationKey(query),
        languageTag = query.languageTag,
        units = unitsKey,
    )

    companion object {
        val DEFAULT_TTL: Duration = Duration.ofMinutes(15)
        const val DEFAULT_ENTRY_ID = "bundle"
        const val DEFAULT_UNITS = "m"
    }
}

/** Osobny [Mutex] dla każdego klucza — różne lokalizacje odświeżają się równolegle, ta sama kolejno. */
private class KeyedMutex<K : Any> {
    private val guard = Mutex()
    private val locks = mutableMapOf<K, Entry>()

    private class Entry(val mutex: Mutex = Mutex(), var waiters: Int = 0)

    suspend fun <T> withLock(key: K, block: suspend () -> T): T {
        val entry = guard.withLock {
            locks.getOrPut(key) { Entry() }.also { it.waiters++ }
        }
        try {
            return entry.mutex.withLock { block() }
        } finally {
            guard.withLock {
                entry.waiters--
                if (entry.waiters == 0) locks.remove(key, entry)
            }
        }
    }
}
