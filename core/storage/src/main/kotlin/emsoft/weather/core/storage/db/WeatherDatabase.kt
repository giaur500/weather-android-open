package emsoft.weather.core.storage.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Zapamiętana odpowiedź jednego wpisu/endpointu wtyczki backendu. Klucz: identyfikator backendu +
 * klucz miejsca (zwykle geokod albo ID stacji) + język + jednostki + nazwa wpisu.
 * [payload] to surowy JSON — modele domeny powstają przy odczycie, więc ich zmiana nie wymaga migracji.
 */
@Entity(
    tableName = "endpoint_cache",
    primaryKeys = ["backend_id", "location_key", "language", "units", "endpoint"],
    indices = [Index(value = ["fetched_at"])],
)
internal data class EndpointCacheEntity(
    @ColumnInfo(name = "backend_id") val backendId: String,
    @ColumnInfo(name = "location_key") val locationKey: String,
    val language: String,
    val units: String,
    val endpoint: String,
    val payload: String?,
    @ColumnInfo(name = "expires_at") val expiresAtEpochMilli: Long,
    @ColumnInfo(name = "valid_time_utc") val validTimeUtc: Long?,
    @ColumnInfo(name = "first_valid_time_utc") val firstValidTimeUtc: Long?,
    @ColumnInfo(name = "observation_valid_time_utc") val observationValidTimeUtc: Long?,
    @ColumnInfo(name = "fetched_at") val fetchedAtEpochMilli: Long,
)

@Dao
internal interface EndpointCacheDao {
    @Query(
        "SELECT * FROM endpoint_cache WHERE backend_id = :backendId AND location_key = :locationKey " +
            "AND language = :language AND units = :units ORDER BY endpoint",
    )
    fun observe(
        backendId: String,
        locationKey: String,
        language: String,
        units: String,
    ): Flow<List<EndpointCacheEntity>>

    @Query(
        "SELECT * FROM endpoint_cache WHERE backend_id = :backendId AND location_key = :locationKey " +
            "AND language = :language AND units = :units AND endpoint IN (:endpoints) ORDER BY endpoint",
    )
    fun observe(
        backendId: String,
        locationKey: String,
        language: String,
        units: String,
        endpoints: List<String>,
    ): Flow<List<EndpointCacheEntity>>

    @Query(
        "SELECT * FROM endpoint_cache WHERE backend_id = :backendId AND location_key = :locationKey " +
            "AND language = :language AND units = :units ORDER BY endpoint",
    )
    suspend fun read(
        backendId: String,
        locationKey: String,
        language: String,
        units: String,
    ): List<EndpointCacheEntity>

    @Query(
        "SELECT * FROM endpoint_cache WHERE backend_id = :backendId AND location_key = :locationKey " +
            "AND language = :language AND units = :units AND endpoint IN (:endpoints) ORDER BY endpoint",
    )
    suspend fun read(
        backendId: String,
        locationKey: String,
        language: String,
        units: String,
        endpoints: List<String>,
    ): List<EndpointCacheEntity>

    /** Wstawia albo zastępuje wpisy — cała lista w jednej transakcji. */
    @Upsert
    suspend fun upsert(entries: List<EndpointCacheEntity>)

    @Query("DELETE FROM endpoint_cache WHERE fetched_at < :thresholdEpochMilli")
    suspend fun deleteFetchedBefore(thresholdEpochMilli: Long): Int

    @Query("DELETE FROM endpoint_cache WHERE backend_id = :backendId")
    suspend fun deleteForBackend(backendId: String): Int

    /** Zapis i okresowe czyszczenie starych wpisów w jednej transakcji (jedna inwalidacja Room). */
    @Transaction
    suspend fun upsertAndPrune(entries: List<EndpointCacheEntity>, thresholdEpochMilli: Long) {
        upsert(entries)
        deleteFetchedBefore(thresholdEpochMilli)
    }
}

/** Baza jest wyłącznie cache — przy zmianie schematu można ją bezpiecznie odtworzyć od zera. */
@Database(entities = [EndpointCacheEntity::class], version = 4, exportSchema = true)
internal abstract class WeatherDatabase : RoomDatabase() {
    abstract fun endpointCacheDao(): EndpointCacheDao
}
