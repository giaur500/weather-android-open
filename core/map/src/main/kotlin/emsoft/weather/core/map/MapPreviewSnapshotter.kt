package emsoft.weather.core.map

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.RadarFrame
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter

/**
 * Renderuje w tle statyczne miniatury mapy wektorowej (+ bieżącej klatki opadów) za pomocą
 * MapLibre [MapSnapshotter] i buforuje je w pamięci podręcznej LRU.
 *
 * Dzięki temu kafelek „Mapa pogody” wewnątrz `LazyColumn` na ekranie szczegółów nie osadza ciężkiego
 * natywnego `MapView` i nie wpływa na płynność przewijania ani czas otwarcia ekranu.
 */
@Singleton
internal class MapPreviewSnapshotter @Inject constructor(
    @ApplicationContext private val appContext: Context,
    @MapHttpClient private val httpClient: OkHttpClient,
    private val styleRepository: MapStyleRepository,
) {
    private data class SnapshotKey(
        val latBucket: Int,
        val lonBucket: Int,
        val darkTheme: Boolean,
        val languageCode: String,
        val radarEpochSec: Long?,
        val widthPx: Int,
        val heightPx: Int,
    )

    // Limit ok. 12 MB na miniatury w pamięci (typowo 6–12 ostatnio odwiedzonych lokalizacji).
    private val cache = object : LruCache<SnapshotKey, Bitmap>(CACHE_MAX_KIB) {
        override fun sizeOf(key: SnapshotKey, value: Bitmap): Int = (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    // MapSnapshotter korzysta z offscreenowego kontekstu OpenGL — sekwencjonowanie wywołań
    // eliminuje wyścigi na sterownikach GPU (zwłaszcza w emulatorach).
    private val renderMutex = Mutex()

    fun cachedOrNull(
        geocode: Geocode,
        darkTheme: Boolean,
        languageCode: String,
        radarFrame: RadarFrame?,
        widthPx: Int,
        heightPx: Int,
    ): Bitmap? {
        val key = buildKey(geocode, darkTheme, languageCode, radarFrame, widthPx, heightPx)
        return cache.get(key)
            ?: radarFrame?.let {
                // Jeśli snapshot z radarem jeszcze się renderuje, oddajemy tymczasowo bazowy bez radaru.
                cache.get(key.copy(radarEpochSec = null))
            }
    }

    suspend fun render(
        geocode: Geocode,
        darkTheme: Boolean,
        languageCode: String,
        radarFrame: RadarFrame?,
        widthPx: Int,
        heightPx: Int,
        pixelRatio: Float,
    ): Bitmap? {
        if (!MapLibreRuntime.isNativeSupported()) return null
        val safeWidth = widthPx.coerceIn(MIN_DIMENSION_PX, MAX_DIMENSION_PX)
        val safeHeight = heightPx.coerceIn(MIN_DIMENSION_PX, MAX_DIMENSION_PX)
        val key = buildKey(geocode, darkTheme, languageCode, radarFrame, safeWidth, safeHeight)
        cache.get(key)?.let { return it }

        val patched = styleRepository.loadPatchedStyle(
            darkTheme = darkTheme,
            languageCode = languageCode,
            embeddedRadarFrame = radarFrame,
        ) ?: return null

        return renderMutex.withLock {
            cache.get(key)?.let { return@withLock it }
            val bitmap = withContext(Dispatchers.Main) {
                MapLibreRuntime.ensureInitialized(appContext, httpClient)
                renderSnapshotOnMain(
                    styleJson = patched.json,
                    geocode = geocode,
                    widthDp = (safeWidth / pixelRatio.coerceAtLeast(1f)).roundToInt().coerceAtLeast(MIN_DP),
                    heightDp = (safeHeight / pixelRatio.coerceAtLeast(1f)).roundToInt().coerceAtLeast(MIN_DP),
                    pixelRatio = pixelRatio.coerceIn(1f, MAX_PIXEL_RATIO),
                )
            }
            if (bitmap != null) {
                cache.put(key, bitmap)
            }
            bitmap
        }
    }

    private suspend fun renderSnapshotOnMain(
        styleJson: String,
        geocode: Geocode,
        widthDp: Int,
        heightDp: Int,
        pixelRatio: Float,
    ): Bitmap? = suspendCancellableCoroutine { continuation ->
        val options = MapSnapshotter.Options(widthDp, heightDp)
            .withPixelRatio(pixelRatio)
            .withLogo(false)
            .withAttribution(false)
            .withStyleBuilder(Style.Builder().fromJson(styleJson))
            .withCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(geocode.latitude, geocode.longitude))
                    .zoom(PREVIEW_ZOOM)
                    .build(),
            )
        val snapshotter = MapSnapshotter(appContext, options)
        continuation.invokeOnCancellation {
            snapshotter.cancel()
        }
        snapshotter.start(
            { snapshot ->
                if (continuation.isActive) {
                    continuation.resume(snapshot.bitmap)
                }
            },
            { _ ->
                if (continuation.isActive) {
                    continuation.resume(null)
                }
            },
        )
    }

    private fun buildKey(
        geocode: Geocode,
        darkTheme: Boolean,
        languageCode: String,
        radarFrame: RadarFrame?,
        widthPx: Int,
        heightPx: Int,
    ): SnapshotKey = SnapshotKey(
        latBucket = (geocode.latitude * COORD_PRECISION).roundToInt(),
        lonBucket = (geocode.longitude * COORD_PRECISION).roundToInt(),
        darkTheme = darkTheme,
        languageCode = languageCode.lowercase(),
        radarEpochSec = radarFrame?.timestamp?.epochSecond,
        // Zaokrąglamy rozmiar do wielokrotności 32 px, aby drobne wahania layoutu nie unieważniały cache.
        widthPx = (widthPx / SIZE_BUCKET_PX) * SIZE_BUCKET_PX,
        heightPx = (heightPx / SIZE_BUCKET_PX) * SIZE_BUCKET_PX,
    )

    private companion object {
        const val CACHE_MAX_KIB = 12 * 1024
        const val MIN_DIMENSION_PX = 256
        const val MAX_DIMENSION_PX = 1280
        const val MIN_DP = 160
        const val MAX_PIXEL_RATIO = 2f
        const val SIZE_BUCKET_PX = 32
        const val COORD_PRECISION = 100.0
        const val PREVIEW_ZOOM = 7.4
    }
}
