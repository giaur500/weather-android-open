package emsoft.weather.core.map

import emsoft.weather.core.backend.TileHttpRule
import emsoft.weather.core.backend.TileHttpRulesProvider
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Generyczny interceptor warstwy sieciowej MapLibre sterowany regułami [TileHttpRule] z wtyczek
 * backendu (zero zaszytych hostów ani nagłówków dostawców w `:core:map`):
 * 1. Dla reguły z [TileHttpRule.shortCircuitNoContent] zwraca od razu `HTTP 204` bez wyjścia w sieć.
 * 2. Dla dopasowanego hosta dokłada nagłówki z [TileHttpRule.headers]; dla pozostałych (np. OSM /
 *    OpenFreeMap) wysyła czysty, identyfikowalny `User-Agent`.
 * 3. Dla reguły z [TileHttpRule.collapseEmptyPngPathSegment] zamienia puste kafelki PNG na
 *    `HTTP 204 No Content`, aby MapLibre nie wysyłało pustych tekstur na GPU.
 */
internal class MapTileInterceptor(
    private val rulesProvider: TileHttpRulesProvider = TileHttpRulesProvider.Empty,
    private val appUserAgent: String = DEFAULT_APP_USER_AGENT,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val host = original.url.host.lowercase()
        val rule = rulesProvider.rules().firstOrNull { it.matchesHost(host) }

        if (rule?.shortCircuitNoContent == true) {
            return Response.Builder()
                .request(original)
                .protocol(Protocol.HTTP_1_1)
                .code(HTTP_NO_CONTENT)
                .message("No Content")
                .body(ByteArray(0).toResponseBody(null))
                .build()
        }

        val styledRequest = original.newBuilder().apply {
            if (rule != null && rule.headers.isNotEmpty()) {
                rule.headers.forEach { (name, value) -> header(name, value) }
                if (rule.headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                    header("User-Agent", appUserAgent)
                }
            } else {
                header("User-Agent", appUserAgent)
            }
        }.build()

        val response = chain.proceed(styledRequest)
        val segment = rule?.collapseEmptyPngPathSegment
        if (segment != null && shouldCollapseEmptyPng(styledRequest.url.encodedPath, response, segment, rule.emptyPngMaxBytes)) {
            response.close()
            return Response.Builder()
                .request(styledRequest)
                .protocol(response.protocol)
                .code(HTTP_NO_CONTENT)
                .message("No Content")
                .headers(response.headers)
                .body(ByteArray(0).toResponseBody(null))
                .build()
        }
        return response
    }

    private fun shouldCollapseEmptyPng(path: String, response: Response, segment: String, maxBytes: Int): Boolean {
        if (response.code != HTTP_OK) return false
        if (!path.contains(segment)) return false
        val body = response.body
        val length = body.contentLength()
        if (length > maxBytes) return false
        val peek = response.peekBody(maxBytes + 1L).bytes()
        if (peek.isEmpty() || peek.size > maxBytes) return false
        return isPng(peek)
    }

    private fun isPng(bytes: ByteArray): Boolean =
        bytes.size >= PNG_MAGIC.size && PNG_MAGIC.indices.all { bytes[it] == PNG_MAGIC[it] }

    internal companion object {
        const val DEFAULT_APP_USER_AGENT = "WeatherAndroid/0.1 (MapLibre)"
        private const val HTTP_OK = 200
        private const val HTTP_NO_CONTENT = 204
        private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
