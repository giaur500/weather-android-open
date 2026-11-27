package emsoft.weather.core.map

import android.content.Context
import android.os.Build
import dagger.hilt.android.EntryPointAccessors
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

/**
 * Leniwa, jednorazowa inicjalizacja natywnego silnika MapLibre oraz wykrywanie środowiska JVM
 * (Robolectric / podgląd Compose), w którym natywna biblioteka `libmaplibre.so` jest niedostępna.
 */
internal object MapLibreRuntime {
    @Volatile
    private var initialized = false

    /** Czy bieżące środowisko obsługuje natywny silnik OpenGL MapLibre. */
    fun isNativeSupported(): Boolean =
        !Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    /**
     * Inicjalizuje MapLibre i podpina współdzielony [OkHttpClient] z cache'em kafelków.
     * Musi być wywołane na wątku głównym przed utworzeniem `MapView` lub `MapSnapshotter`.
     */
    fun ensureInitialized(context: Context, httpClient: OkHttpClient) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            MapLibre.getInstance(context.applicationContext)
            HttpRequestUtil.setOkHttpClient(httpClient)
            initialized = true
        }
    }

    /** Pobiera punkt wejścia Hilt z kontekstu aplikacji albo `null` poza pełnym grafem (np. testy). */
    fun entryPointOrNull(context: Context): MapEntryPoint? = runCatching {
        EntryPointAccessors.fromApplication(context.applicationContext, MapEntryPoint::class.java)
    }.getOrNull()
}
