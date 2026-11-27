package emsoft.weather.core.plugin.quickjs

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class SandboxedHttpException(
    val code: String,
    override val message: String,
) : Exception(message)

/**
 * Klient HTTP z twardą piaskownicą dla wtyczek JS:
 * - wymusza `https://` (w testach opcjonalnie `http://` wyłącznie na loopback),
 * - przepuszcza wyłącznie hosty zadeklarowane w `manifest.json` (`allowedHosts`),
 * - blokuje adresy prywatne/lokalne/loopback po rozwiązaniu DNS (ochrona przed SSRF),
 * - sprawdza przekierowania HTTP krok po kroku (max 3 skoki),
 * - limituje rozmiar odpowiedzi (2 MB).
 */
internal class SandboxedHttpClient(
    baseClient: OkHttpClient,
    private val allowedHosts: Set<String>,
    private val ioDispatcher: CoroutineDispatcher,
    private val allowInsecureLoopbackForTests: Boolean = false,
) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .dns(SafeDns(allowInsecureLoopbackForTests))
        .build()

    suspend fun execute(requestDto: HostHttpRequestDto): HostHttpResponseDto = withContext(ioDispatcher) {
        val method = requestDto.method.trim().uppercase().ifEmpty { "GET" }
        if (method !in ALLOWED_METHODS) {
            throw SandboxedHttpException("INVALID_REQUEST", "Niedozwolona metoda HTTP: $method")
        }
        var currentUrl = validateUrl(requestDto.url)
        var currentMethod = method
        var currentBody = requestDto.body

        repeat(MAX_REDIRECTS + 1) { hop ->
            val request = buildRequest(
                url = currentUrl,
                method = currentMethod,
                headers = requestDto.headers,
                body = currentBody,
                contentType = requestDto.contentType,
            )
            val response = executeCall(request)
            response.use { res ->
                val status = res.code
                if (status in REDIRECT_CODES && hop < MAX_REDIRECTS) {
                    val location = res.header("Location")
                        ?: throw SandboxedHttpException("MALFORMED", "Przekierowanie HTTP $status bez nagłówka Location")
                    val nextUrl = currentUrl.resolve(location)
                        ?: throw SandboxedHttpException("INVALID_REQUEST", "Nieprawidłowy adres przekierowania: $location")
                    currentUrl = validateUrl(nextUrl.toString())
                    if (status == 301 || status == 302 || status == 303) {
                        currentMethod = "GET"
                        currentBody = null
                    }
                    return@repeat
                }

                val bodyString = readBoundedBody(res)
                val responseHeaders = linkedMapOf<String, String>()
                for (i in 0 until res.headers.size) {
                    responseHeaders[res.headers.name(i).lowercase()] = res.headers.value(i)
                }
                return@withContext HostHttpResponseDto(
                    status = status,
                    ok = res.isSuccessful,
                    headers = responseHeaders,
                    body = bodyString,
                )
            }
        }
        throw SandboxedHttpException("NO_CONNECTION", "Zbyt wiele przekierowań HTTP")
    }

    internal fun validateUrl(rawUrl: String): HttpUrl {
        val url = rawUrl.trim().toHttpUrlOrNull()
            ?: throw SandboxedHttpException("INVALID_REQUEST", "Nieprawidłowy adres URL: $rawUrl")

        val host = url.host.lowercase()
        val isLoopbackHost = host == "localhost" || host == "127.0.0.1" || host == "::1"

        if (url.scheme != "https") {
            val allowedHttp = allowInsecureLoopbackForTests && url.scheme == "http" && isLoopbackHost
            if (!allowedHttp) {
                throw SandboxedHttpException("HOST_NOT_ALLOWED", "Dozwolony jest wyłącznie protokół HTTPS: ${url.scheme}")
            }
        }

        val hostAllowed = allowedHosts.any { allowed -> ManifestMapper.hostMatchesAllowed(host, allowed) }
        if (!hostAllowed) {
            throw SandboxedHttpException("HOST_NOT_ALLOWED", "Host '$host' nie znajduje się na liście allowedHosts")
        }

        return url
    }

    private fun buildRequest(
        url: HttpUrl,
        method: String,
        headers: Map<String, String>,
        body: String?,
        contentType: String?,
    ): Request {
        val builder = Request.Builder().url(url)
        headers.forEach { (name, value) ->
            val trimmedName = name.trim()
            if (trimmedName.isNotEmpty() && !trimmedName.equals("Host", ignoreCase = true)) {
                builder.header(trimmedName, value)
            }
        }
        val requestBody = when (method) {
            "POST" -> {
                val mediaType = (contentType ?: "application/json; charset=utf-8").toMediaTypeOrNull()
                (body ?: "").toRequestBody(mediaType)
            }
            else -> null
        }
        builder.method(method, requestBody)
        return builder.build()
    }

    private suspend fun executeCall(request: Request): Response = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isCancelled) return
                    val wrapped = if (e is BlockedAddressException) {
                        SandboxedHttpException("HOST_NOT_ALLOWED", e.message ?: "Niedozwolony adres IP")
                    } else {
                        SandboxedHttpException("NO_CONNECTION", e.message ?: "Błąd połączenia")
                    }
                    cont.resumeWithException(wrapped)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isCancelled) {
                        response.close()
                        return
                    }
                    cont.resume(response)
                }
            },
        )
    }

    private fun readBoundedBody(response: Response): String {
        val body = response.body
        val contentLength = body.contentLength()
        if (contentLength > MAX_RESPONSE_BYTES) {
            throw SandboxedHttpException("RESPONSE_TOO_LARGE", "Odpowiedź przekracza limit ${MAX_RESPONSE_BYTES} B")
        }
        body.byteStream().use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_RESPONSE_BYTES) {
                    throw SandboxedHttpException("RESPONSE_TOO_LARGE", "Odpowiedź przekracza limit ${MAX_RESPONSE_BYTES} B")
                }
                out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }

    private class BlockedAddressException(message: String) : IOException(message)

    private class SafeDns(
        private val allowLoopback: Boolean,
    ) : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val resolved = try {
                Dns.SYSTEM.lookup(hostname)
            } catch (e: UnknownHostException) {
                throw e
            }
            val safe = resolved.filter { addr ->
                if (allowLoopback && addr.isLoopbackAddress) true else !isBlockedAddress(addr)
            }
            if (safe.isEmpty()) {
                throw BlockedAddressException("Host '$hostname' wskazuje na niedozwolony adres prywatny lub lokalny")
            }
            return safe
        }
    }

    companion object {
        private val ALLOWED_METHODS = setOf("GET", "POST", "HEAD")
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private const val MAX_REDIRECTS = 3
        private const val CONNECT_TIMEOUT_SECONDS = 10L
        private const val READ_TIMEOUT_SECONDS = 15L
        private const val WRITE_TIMEOUT_SECONDS = 10L
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024

        internal fun isBlockedAddress(address: InetAddress): Boolean {
            if (address.isAnyLocalAddress ||
                address.isLoopbackAddress ||
                address.isLinkLocalAddress ||
                address.isSiteLocalAddress ||
                address.isMulticastAddress
            ) {
                return true
            }
            val raw = address.address
            if (address is Inet4Address && raw.size == 4) {
                val b0 = raw[0].toInt() and 0xFF
                val b1 = raw[1].toInt() and 0xFF
                // 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 192.0.0.0/24, 198.18.0.0/15 (benchmark)
                if (b0 == 0) return true
                if (b0 == 100 && b1 in 64..127) return true
                if (b0 == 198 && (b1 == 18 || b1 == 19)) return true
            }
            if (address is Inet6Address && raw.size == 16) {
                val b0 = raw[0].toInt() and 0xFF
                // fc00::/7 (Unique Local Address)
                if ((b0 and 0xFE) == 0xFC) return true
            }
            return false
        }
    }
}
