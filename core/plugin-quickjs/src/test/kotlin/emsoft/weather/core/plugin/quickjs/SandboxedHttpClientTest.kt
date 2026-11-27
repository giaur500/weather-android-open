package emsoft.weather.core.plugin.quickjs

import java.net.InetAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class SandboxedHttpClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `allows https host and subdomain in allowedHosts`() {
        val client = SandboxedHttpClient(
            baseClient = OkHttpClient(),
            allowedHosts = setOf("open-meteo.com"),
            ioDispatcher = Dispatchers.IO,
        )
        assertEquals("open-meteo.com", client.validateUrl("https://open-meteo.com/v1").host)
        assertEquals("api.open-meteo.com", client.validateUrl("https://api.open-meteo.com/v1").host)
    }

    @Test
    fun `blocks http scheme and unlisted host`() {
        val client = SandboxedHttpClient(
            baseClient = OkHttpClient(),
            allowedHosts = setOf("api.open-meteo.com"),
            ioDispatcher = Dispatchers.IO,
        )
        assertThrowsCode("HOST_NOT_ALLOWED") {
            client.validateUrl("http://api.open-meteo.com/v1")
        }
        assertThrowsCode("HOST_NOT_ALLOWED") {
            client.validateUrl("https://api.forbidden.example/v3")
        }
    }

    @Test
    fun `blocks private loopback and link-local IP addresses`() {
        val blocked = listOf(
            "127.0.0.1",
            "10.0.0.1",
            "172.16.0.1",
            "192.168.1.10",
            "169.254.169.254",
            "100.64.0.1",
            "0.0.0.0",
            "::1",
            "fc00::1",
        )
        for (ip in blocked) {
            assertTrue("Expected $ip to be blocked", SandboxedHttpClient.isBlockedAddress(InetAddress.getByName(ip)))
        }
        assertFalse(SandboxedHttpClient.isBlockedAddress(InetAddress.getByName("1.1.1.1")))
        assertFalse(SandboxedHttpClient.isBlockedAddress(InetAddress.getByName("8.8.8.8")))
    }

    @Test
    fun `blocks redirect to disallowed host`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(302)
                .addHeader("Location", "https://evil.example.org/steal")
                .build(),
        )
        val client = SandboxedHttpClient(
            baseClient = OkHttpClient(),
            allowedHosts = setOf("localhost", "127.0.0.1"),
            ioDispatcher = Dispatchers.IO,
            allowInsecureLoopbackForTests = true,
        )
        try {
            client.execute(HostHttpRequestDto(url = server.url("/start").toString()))
            fail("Expected redirect to disallowed host to fail")
        } catch (e: SandboxedHttpException) {
            assertEquals("HOST_NOT_ALLOWED", e.code)
        }
    }

    @Test
    fun `blocks response exceeding size limit`() = runTest {
        val oversized = "A".repeat(SandboxedHttpClient.MAX_RESPONSE_BYTES + 1024)
        server.enqueue(MockResponse.Builder().code(200).body(oversized).build())
        val client = SandboxedHttpClient(
            baseClient = OkHttpClient(),
            allowedHosts = setOf("localhost", "127.0.0.1"),
            ioDispatcher = Dispatchers.IO,
            allowInsecureLoopbackForTests = true,
        )
        try {
            client.execute(HostHttpRequestDto(url = server.url("/big").toString()))
            fail("Expected oversized response to fail")
        } catch (e: SandboxedHttpException) {
            assertEquals("RESPONSE_TOO_LARGE", e.code)
        }
    }

    private fun assertThrowsCode(expectedCode: String, block: () -> Unit) {
        try {
            block()
            fail("Expected SandboxedHttpException($expectedCode)")
        } catch (e: SandboxedHttpException) {
            assertEquals(expectedCode, e.code)
        }
    }
}
