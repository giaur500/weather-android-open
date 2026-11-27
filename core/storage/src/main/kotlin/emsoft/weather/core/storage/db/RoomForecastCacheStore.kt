package emsoft.weather.core.storage.db

import emsoft.weather.core.backend.BackendCacheStore
import emsoft.weather.core.backend.CacheKey
import emsoft.weather.core.backend.CachedEntry
import emsoft.weather.core.domain.model.BackendId
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Cache surowych odpowiedzi wtyczek backendu w bazie Room, partycjonowany po [BackendId]. */
internal class RoomForecastCacheStore @Inject constructor(
    private val dao: EndpointCacheDao,
    private val clock: Clock,
) : BackendCacheStore {

    @Volatile
    private var lastPrunedAt: Instant? = null

    override fun observe(backendId: BackendId, key: CacheKey): Flow<List<CachedEntry>> =
        dao.observe(backendId.value, key.locationKey, key.languageTag, key.units)
            .map { rows -> rows.map { it.toCached() } }
            .distinctUntilChanged()

    override fun observe(
        backendId: BackendId,
        key: CacheKey,
        entryIds: Collection<String>,
    ): Flow<List<CachedEntry>> {
        val ids = entryIds.distinct()
        if (ids.isEmpty()) return flowOf(emptyList())
        return dao.observe(backendId.value, key.locationKey, key.languageTag, key.units, ids)
            .map { rows -> rows.map { it.toCached() } }
            .distinctUntilChanged()
    }

    override suspend fun read(backendId: BackendId, key: CacheKey): List<CachedEntry> =
        dao.read(backendId.value, key.locationKey, key.languageTag, key.units).map { it.toCached() }

    override suspend fun read(
        backendId: BackendId,
        key: CacheKey,
        entryIds: Collection<String>,
    ): List<CachedEntry> {
        val ids = entryIds.distinct()
        if (ids.isEmpty()) return emptyList()
        return dao.read(backendId.value, key.locationKey, key.languageTag, key.units, ids).map { it.toCached() }
    }

    override suspend fun upsert(backendId: BackendId, key: CacheKey, entries: List<CachedEntry>) {
        val entities = entries.map { it.toEntity(backendId, key) }
        val now = clock.instant()
        if (shouldPrune(now)) {
            dao.upsertAndPrune(entities, now.minus(RETENTION).toEpochMilli())
            lastPrunedAt = now
        } else {
            dao.upsert(entities)
        }
    }

    override suspend fun clear(backendId: BackendId) {
        dao.deleteForBackend(backendId.value)
    }

    private fun shouldPrune(now: Instant): Boolean {
        val previous = lastPrunedAt ?: return true
        return now.isBefore(previous) || Duration.between(previous, now) >= PRUNE_INTERVAL
    }

    private fun EndpointCacheEntity.toCached() = CachedEntry(
        entryId = endpoint,
        payload = payload,
        expiresAt = Instant.ofEpochMilli(expiresAtEpochMilli),
        validTimeUtc = validTimeUtc,
        firstValidTimeUtc = firstValidTimeUtc,
        observationValidTimeUtc = observationValidTimeUtc,
        fetchedAt = Instant.ofEpochMilli(fetchedAtEpochMilli),
    )

    private fun CachedEntry.toEntity(backendId: BackendId, key: CacheKey) = EndpointCacheEntity(
        backendId = backendId.value,
        locationKey = key.locationKey,
        language = key.languageTag,
        units = key.units,
        endpoint = entryId,
        payload = payload,
        expiresAtEpochMilli = expiresAt.toEpochMilli(),
        validTimeUtc = validTimeUtc,
        firstValidTimeUtc = firstValidTimeUtc,
        observationValidTimeUtc = observationValidTimeUtc,
        fetchedAtEpochMilli = fetchedAt.toEpochMilli(),
    )

    internal companion object {
        val RETENTION: Duration = Duration.ofDays(30)
        val PRUNE_INTERVAL: Duration = Duration.ofHours(24)
    }
}
