package emsoft.weather.core.map

import emsoft.weather.core.backend.TileHttpRule
import emsoft.weather.core.backend.TileHttpRulesProvider
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer

/** Testy generycznego [MapTileInterceptor]: short-circuit, nagłówki z reguły, domyślny UA i zwijanie pustych PNG. */
class MapTileInterceptorTest {
    private val server = MockWebServer()

    @BeforeTest
    fun setUp() {
        server.start()
    }

    @AfterTest
    fun tearDown() {
        server.close()
    }

    private fun client(vararg rules: TileHttpRule): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(MapTileInterceptor(TileHttpRulesProvider { rules.toList() }))
            .build()

    @Test
    fun `short-circuit rule returns 204 without contacting network`() {
        val http = client(TileHttpRule(hostSuffixes = setOf("offline.invalid"), shortCircuitNoContent = true))

        http.newCall(Request.Builder().url("https://offline.invalid/tiles/1.png").build()).execute().use { response ->
            assertEquals(204, response.code)
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `unmatched host receives default app user agent`() {
        server.enqueue(MockResponse.Builder().code(200).body("ok").build())
        val http = client(TileHttpRule(hostSuffixes = setOf("other.example"), headers = mapOf("Origin" to "https://other.example")))

        http.newCall(Request.Builder().url(server.url("/style.json")).build()).execute().use { response ->
            assertEquals(200, response.code)
        }
        val recorded = server.takeRequest()
        assertEquals(MapTileInterceptor.DEFAULT_APP_USER_AGENT, recorded.headers["User-Agent"])
        assertEquals(null, recorded.headers["Origin"])
    }

    @Test
    fun `matched rule applies custom headers and collapses tiny empty PNG under matching path`() {
        val tinyPng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01)
        val bigPng = tinyPng + ByteArray(256) { 0x42 }
        server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(tinyPng)).build())
        server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(bigPng)).build())
        server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(tinyPng)).build())

        val rule = TileHttpRule(
            hostSuffixes = setOf(server.hostName),
            headers = mapOf(
                "User-Agent" to "CustomTileAgent/1.0",
                "Origin" to "https://tiles.example",
            ),
            collapseEmptyPngPathSegment = "/radar/tile/",
            emptyPngMaxBytes = 160,
        )
        val http = client(rule)

        // Mały PNG na ścieżce /radar/tile/ -> 204
        http.newCall(Request.Builder().url(server.url("/radar/tile/1.png")).build()).execute().use { response ->
            assertEquals(204, response.code)
        }
        // Większy PNG na tej samej ścieżce -> 200
        http.newCall(Request.Builder().url(server.url("/radar/tile/2.png")).build()).execute().use { response ->
            assertEquals(200, response.code)
            assertEquals(bigPng.size, response.body.bytes().size)
        }
        // Mały PNG poza ścieżką /radar/tile/ -> 200
        http.newCall(Request.Builder().url(server.url("/other/1.png")).build()).execute().use { response ->
            assertEquals(200, response.code)
        }

        val first = server.takeRequest()
        assertEquals("CustomTileAgent/1.0", first.headers["User-Agent"])
        assertEquals("https://tiles.example", first.headers["Origin"])
    }
}
