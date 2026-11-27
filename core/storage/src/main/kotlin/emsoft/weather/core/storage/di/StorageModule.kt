package emsoft.weather.core.storage.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import emsoft.weather.core.backend.BackendCacheStore
import emsoft.weather.core.backend.BackendConfigStore
import emsoft.weather.core.backend.BackendStateStore
import emsoft.weather.core.backend.CustomBackendPackageStore
import emsoft.weather.core.data.store.SavedLocationsStore
import emsoft.weather.core.domain.repository.SettingsRepository
import emsoft.weather.core.storage.datastore.AndroidCustomBackendPackageStore
import emsoft.weather.core.storage.datastore.DataStoreBackendConfigStore
import emsoft.weather.core.storage.datastore.DataStoreBackendStateStore
import emsoft.weather.core.storage.datastore.DataStoreSavedLocationsStore
import emsoft.weather.core.storage.datastore.DataStoreSettingsRepository
import emsoft.weather.core.storage.datastore.StoredState
import emsoft.weather.core.storage.datastore.StoredStateSerializer
import emsoft.weather.core.storage.db.EndpointCacheDao
import emsoft.weather.core.storage.db.RoomForecastCacheStore
import emsoft.weather.core.storage.db.WeatherDatabase
import javax.inject.Singleton

/**
 * Adaptery trwałości dla portów backendu i domeny.
 * Publiczne, żeby testy dymne aplikacji mogły podmienić cały moduł przez `@TestInstallIn`.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class StorageBindingsModule {
    @Binds
    @Singleton
    internal abstract fun backendCacheStore(impl: RoomForecastCacheStore): BackendCacheStore

    @Binds
    internal abstract fun savedLocationsStore(impl: DataStoreSavedLocationsStore): SavedLocationsStore

    @Binds
    internal abstract fun backendConfigStore(impl: DataStoreBackendConfigStore): BackendConfigStore

    @Binds
    internal abstract fun backendStateStore(impl: DataStoreBackendStateStore): BackendStateStore

    @Binds
    @Singleton
    internal abstract fun customBackendPackageStore(impl: AndroidCustomBackendPackageStore): CustomBackendPackageStore

    @Binds
    internal abstract fun settingsRepository(impl: DataStoreSettingsRepository): SettingsRepository
}

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {
    private const val DATABASE_NAME = "weather-cache.db"
    private const val STATE_FILE = "weather_state.json"

    @Provides
    @Singleton
    internal fun database(@ApplicationContext context: Context): WeatherDatabase =
        Room.databaseBuilder(context, WeatherDatabase::class.java, DATABASE_NAME)
            // Baza trzyma tylko cache — po zmianie schematu wystarczy pobrać dane ponownie.
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    internal fun endpointCacheDao(database: WeatherDatabase): EndpointCacheDao = database.endpointCacheDao()

    @Provides
    @Singleton
    internal fun stateStore(@ApplicationContext context: Context): DataStore<StoredState> =
        DataStoreFactory.create(
            serializer = StoredStateSerializer,
            corruptionHandler = ReplaceFileCorruptionHandler { StoredState() },
            produceFile = { context.dataStoreFile(STATE_FILE) },
        )
}
