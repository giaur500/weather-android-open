package emsoft.weather.core.backend

import emsoft.weather.core.domain.model.BackendId
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Klucz partycji cache w obrębie jednej wtyczki backendu. [locationKey] to domyślnie geokod
 * (`53.843,22.982`), ale dostawca katalogowy może użyć własnego klucza stacji albo `LocationId`.
 */
data class CacheKey(
    val locationKey: String,
    val languageTag: String,
    val units: String,
)

/** Zapamiętana odpowiedź jednego wpisu/endpointu razem z metadanymi świeżości. */
data class CachedEntry(
    /** Nazwa wpisu w obrębie klucza, np. `observations`, `daily`, `hourly/15day`, `bundle`. */
    val entryId: String,
    /** Surowa treść (zwykle JSON); `null`, gdy backend odpowiedział bez treści (np. 204 / brak alertów). */
    val payload: String?,
    val expiresAt: Instant,
    /** Opcjonalny znacznik czasu obserwacji lub serii z odpowiedzi dostawcy (do polityk świeżości wtyczki). */
    val validTimeUtc: Long? = null,
    val firstValidTimeUtc: Long? = null,
    val observationValidTimeUtc: Long? = null,
    val fetchedAt: Instant,
)

/** Cache surowych odpowiedzi podzielony między wtyczki po [BackendId] (implementuje `:core:storage`). */
interface BackendCacheStore {
    fun observe(backendId: BackendId, key: CacheKey): Flow<List<CachedEntry>>

    fun observe(backendId: BackendId, key: CacheKey, entryIds: Collection<String>): Flow<List<CachedEntry>> {
        val allowed = entryIds.toSet()
        return observe(backendId, key).map { entries -> entries.filter { it.entryId in allowed } }
    }

    suspend fun read(backendId: BackendId, key: CacheKey): List<CachedEntry>

    suspend fun read(backendId: BackendId, key: CacheKey, entryIds: Collection<String>): List<CachedEntry> {
        val allowed = entryIds.toSet()
        return read(backendId, key).filter { it.entryId in allowed }
    }

    suspend fun upsert(backendId: BackendId, key: CacheKey, entries: List<CachedEntry>)

    /** Usuwa wszystkie wpisy cache należące do wskazanej wtyczki (np. przy odinstalowaniu lub nadpisaniu). */
    suspend fun clear(backendId: BackendId) = Unit

    /** Widok cache ograniczony wyłącznie do wskazanej wtyczki — wtyczka nie widzi wpisów innych wtyczek. */
    fun scoped(backendId: BackendId): ScopedCacheStore = object : ScopedCacheStore {
        override fun observe(key: CacheKey): Flow<List<CachedEntry>> =
            this@BackendCacheStore.observe(backendId, key)

        override fun observe(key: CacheKey, entryIds: Collection<String>): Flow<List<CachedEntry>> =
            this@BackendCacheStore.observe(backendId, key, entryIds)

        override suspend fun read(key: CacheKey): List<CachedEntry> =
            this@BackendCacheStore.read(backendId, key)

        override suspend fun read(key: CacheKey, entryIds: Collection<String>): List<CachedEntry> =
            this@BackendCacheStore.read(backendId, key, entryIds)

        override suspend fun upsert(key: CacheKey, entries: List<CachedEntry>) =
            this@BackendCacheStore.upsert(backendId, key, entries)
    }
}

/** Cache ograniczony do jednej wtyczki backendu. */
interface ScopedCacheStore {
    fun observe(key: CacheKey): Flow<List<CachedEntry>>

    fun observe(key: CacheKey, entryIds: Collection<String>): Flow<List<CachedEntry>> {
        val allowed = entryIds.toSet()
        return observe(key).map { entries -> entries.filter { it.entryId in allowed } }
    }

    suspend fun read(key: CacheKey): List<CachedEntry>

    suspend fun read(key: CacheKey, entryIds: Collection<String>): List<CachedEntry> {
        val allowed = entryIds.toSet()
        return read(key).filter { it.entryId in allowed }
    }

    suspend fun upsert(key: CacheKey, entries: List<CachedEntry>)
}

/**
 * Trwały magazyn konfiguracji użytkownika per wtyczka (wartości pól formularza z Ustawień).
 * Osobny od [BackendStateStore], żeby stan roboczy wtyczki nie zaśmiecał formularza użytkownika.
 */
interface BackendConfigStore {
    /** Mapa `backendId -> (fieldKey -> value)` ze wszystkimi nadpisaniami użytkownika. */
    val allConfigs: Flow<Map<String, Map<String, String>>>

    suspend fun read(backendId: BackendId): Map<String, String>

    suspend fun write(backendId: BackendId, values: Map<String, String>)

    suspend fun clear(backendId: BackendId)

    fun scoped(backendId: BackendId): ScopedConfigStore = object : ScopedConfigStore {
        override val values: Flow<Map<String, String>> =
            allConfigs.map { it[backendId.value].orEmpty() }

        override suspend fun read(): Map<String, String> = this@BackendConfigStore.read(backendId)
    }
}

/** Tylko-do-odczytu widok konfiguracji użytkownika dla jednej wtyczki. */
interface ScopedConfigStore {
    val values: Flow<Map<String, String>>

    suspend fun read(): Map<String, String>

    companion object {
        /** Pusty widok przekazywany wtyczce, gdy edycja konfiguracji przez użytkownika jest wyłączona. */
        val Empty: ScopedConfigStore = object : ScopedConfigStore {
            override val values: Flow<Map<String, String>> = flowOf(emptyMap())
            override suspend fun read(): Map<String, String> = emptyMap()
        }
    }
}

/**
 * Trwały magazyn wewnętrznego stanu roboczego wtyczek (niewidoczny w formularzu użytkownika),
 * np. automatycznie odzyskany klucz API albo leniwie rozwiązane tokeny stacji.
 */
interface BackendStateStore {
    suspend fun read(backendId: BackendId, key: String): String?

    suspend fun write(backendId: BackendId, key: String, value: String)

    suspend fun remove(backendId: BackendId, key: String)

    /** Usuwa cały wewnętrzny stan roboczy wskazanej wtyczki (np. przy jej usunięciu). */
    suspend fun clearAll(backendId: BackendId) = Unit

    fun scoped(backendId: BackendId): ScopedStateStore = object : ScopedStateStore {
        override suspend fun read(key: String): String? = this@BackendStateStore.read(backendId, key)

        override suspend fun write(key: String, value: String) = this@BackendStateStore.write(backendId, key, value)

        override suspend fun remove(key: String) = this@BackendStateStore.remove(backendId, key)
    }
}

/** Wewnętrzny magazyn klucz-wartość ograniczony do jednej wtyczki. */
interface ScopedStateStore {
    suspend fun read(key: String): String?

    suspend fun write(key: String, value: String)

    suspend fun remove(key: String)
}

/**
 * Środowisko przekazywane wtyczce przy tworzeniu przez fabrykę (`Plugin.create(env)`). Izoluje
 * wtyczkę od Room, DataStore, Android `Context` i frameworków DI.
 */
data class BackendEnvironment(
    val backendId: BackendId,
    val cache: ScopedCacheStore,
    val config: ScopedConfigStore,
    val state: ScopedStateStore,
    val clock: Clock,
    val ioDispatcher: CoroutineDispatcher,
    val defaultDispatcher: CoroutineDispatcher,
)
