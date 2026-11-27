package emsoft.weather.core.map

import emsoft.weather.core.domain.model.RadarFrame
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Pobiera i buforuje w pamięci surowe pliki stylów MapLibre GL JSON (ok. 20–25 KB),
 * a następnie zwraca wersję dostosowaną do języka urządzenia i (opcjonalnie) klatki radaru.
 */
@Singleton
internal class MapStyleRepository @Inject constructor(
    @MapHttpClient private val httpClient: OkHttpClient,
    val config: MapStyleConfig,
) {
    private val rawCache = ConcurrentHashMap<String, String>()
    private val fetchMutex = Mutex()

    suspend fun loadPatchedStyle(
        darkTheme: Boolean,
        languageCode: String,
        embeddedRadarFrame: RadarFrame? = null,
    ): PatchedStyle? {
        val styleUrl = config.styleUrl(darkTheme)
        val raw = loadRawStyle(styleUrl) ?: return null
        return withContext(Dispatchers.Default) {
            runCatching {
                MapStylePatcher.patch(
                    rawStyleJson = raw,
                    languageCode = languageCode,
                    embeddedRadarFrame = embeddedRadarFrame,
                )
            }.getOrNull()
        }
    }

    private suspend fun loadRawStyle(url: String): String? {
        rawCache[url]?.let { return it }
        return fetchMutex.withLock {
            rawCache[url]?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                try {
                    val request = Request.Builder().url(url).get().build()
                    httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@withContext null
                        val body = response.body.string()
                        if (body.isNotBlank()) {
                            rawCache[url] = body
                            body
                        } else {
                            null
                        }
                    }
                } catch (_: IOException) {
                    null
                }
            }
        }
    }
}
