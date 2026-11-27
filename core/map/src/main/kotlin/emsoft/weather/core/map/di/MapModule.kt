package emsoft.weather.core.map

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import emsoft.weather.core.backend.TileHttpRulesProvider
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton
import okhttp3.Cache
import okhttp3.OkHttpClient

/** Kwalifikator klienta OkHttp z dyskowym cache'em kafelków wektorowych i radarowych. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class MapHttpClient

/** Punkt wejścia Hilt pozwalający kompozycjom z `:core:map` sięgać po singletony bez wyciekania ich w API ekranów. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface MapEntryPoint {
    @MapHttpClient
    fun mapHttpClient(): OkHttpClient
    fun styleRepository(): MapStyleRepository
    fun previewSnapshotter(): MapPreviewSnapshotter
    fun styleConfig(): MapStyleConfig
}

@Module
@InstallIn(SingletonComponent::class)
internal object MapModule {
    private const val TILE_CACHE_BYTES = 50L * 1024L * 1024L // 50 MB na kafelki OSM i radaru
    private const val TIMEOUT_SECONDS = 15L

    @Provides
    @Singleton
    fun mapStyleConfig(): MapStyleConfig = MapStyleConfig()

    @Provides
    @Singleton
    @MapHttpClient
    fun mapOkHttpClient(
        @ApplicationContext context: Context,
        rulesProvider: TileHttpRulesProvider,
    ): OkHttpClient {
        val cacheDir = File(context.cacheDir, "map_tiles")
        return OkHttpClient.Builder()
            .cache(Cache(cacheDir, TILE_CACHE_BYTES))
            .addInterceptor(MapTileInterceptor(rulesProvider))
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }
}
