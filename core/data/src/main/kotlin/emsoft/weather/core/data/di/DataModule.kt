package emsoft.weather.core.data.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import emsoft.weather.core.backend.TileHttpRulesProvider
import emsoft.weather.core.data.backend.WeatherBackendRegistry
import emsoft.weather.core.data.language.SystemLanguageProvider
import emsoft.weather.core.data.repository.DefaultBackendRepository
import emsoft.weather.core.data.repository.DefaultCurrentLocationRepository
import emsoft.weather.core.data.repository.DefaultLocationRepository
import emsoft.weather.core.data.repository.DelegatingForecastRepository
import emsoft.weather.core.data.repository.DelegatingRadarMapRepository
import emsoft.weather.core.domain.repository.BackendRepository
import emsoft.weather.core.domain.repository.CurrentLocationRepository
import emsoft.weather.core.domain.repository.ForecastRepository
import emsoft.weather.core.domain.repository.LanguageProvider
import emsoft.weather.core.domain.repository.LocationRepository
import emsoft.weather.core.domain.repository.RadarMapRepository
import java.time.Clock
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Dyspozytor do pracy procesora (parsowanie i mapowanie odpowiedzi). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

/** Dyspozytor do blokujących operacji wejścia/wyjścia (odczyt strumieni sieciowych). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/**
 * Wiązania portów domeny z orkiestracją backendów.
 * Publiczne, żeby testy dymne aplikacji mogły podmienić cały moduł przez `@TestInstallIn`.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindingsModule {
    @Binds
    @Singleton
    internal abstract fun forecastRepository(impl: DelegatingForecastRepository): ForecastRepository

    @Binds
    @Singleton
    internal abstract fun locationRepository(impl: DefaultLocationRepository): LocationRepository

    @Binds
    @Singleton
    internal abstract fun currentLocationRepository(impl: DefaultCurrentLocationRepository): CurrentLocationRepository

    @Binds
    @Singleton
    internal abstract fun radarMapRepository(impl: DelegatingRadarMapRepository): RadarMapRepository

    @Binds
    @Singleton
    internal abstract fun backendRepository(impl: DefaultBackendRepository): BackendRepository

    @Binds
    @Singleton
    internal abstract fun tileHttpRulesProvider(impl: WeatherBackendRegistry): TileHttpRulesProvider

    @Binds
    internal abstract fun languageProvider(impl: SystemLanguageProvider): LanguageProvider
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    fun clock(): Clock = Clock.systemUTC()

    @Provides
    @DefaultDispatcher
    fun defaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @IoDispatcher
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO
}
