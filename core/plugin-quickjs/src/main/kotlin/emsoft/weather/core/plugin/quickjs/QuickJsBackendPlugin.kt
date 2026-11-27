package emsoft.weather.core.plugin.quickjs

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.binding.define
import emsoft.weather.core.backend.BackendEnvironment
import emsoft.weather.core.backend.CacheKey
import emsoft.weather.core.backend.CachedEntry
import emsoft.weather.core.backend.CloseableBackendPlugin
import emsoft.weather.core.backend.ForecastBackend
import emsoft.weather.core.backend.GeocodingBackend
import emsoft.weather.core.backend.RadarMapBackend
import emsoft.weather.core.backend.ReverseGeocodeOutcome
import emsoft.weather.core.backend.TileHttpRule
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.MapLegendSpec
import emsoft.weather.core.domain.model.RadarTimelineOutcome
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.repository.ForecastQuery
import emsoft.weather.core.domain.repository.ForecastScope
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.OkHttpClient

/**
 * Adapter wtyczki JS (QuickJS) implementujący jednolity kontrakt [CloseableBackendPlugin].
 *
 * Kluczowe właściwości:
 * - Runtime QuickJS startuje leniwie dopiero przy pierwszym wywołaniu sieciowym/JS.
 * - Odczyt prognozy z cache ([ForecastBackend.observeForecast]) dekoduje znormalizowany JSON
 *   w czystym Kotlinie — zero wybudzania QuickJS podczas przeglądania ekranów offline.
 * - Wszystkie wywołania HTTP przechodzą przez [SandboxedHttpClient] ograniczony do `allowedHosts`.
 * - Limity zasobów: 16 MB pamięci sterty, 1 MB stosu, konfigurowalny timeout ewaluacji (domyślnie 15 s).
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class QuickJsBackendPlugin(
    private val pkg: UnpackedWplugPackage,
    private val env: BackendEnvironment,
    baseHttpClient: OkHttpClient,
    private val evaluationTimeoutMs: Long = DEFAULT_EVALUATION_TIMEOUT_MS,
    private val allowInsecureLoopbackForTests: Boolean = false,
) : CloseableBackendPlugin {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val httpClient = SandboxedHttpClient(
        baseClient = baseHttpClient,
        allowedHosts = pkg.manifest.allowedHosts,
        ioDispatcher = env.ioDispatcher,
        allowInsecureLoopbackForTests = allowInsecureLoopbackForTests,
    )

    private val jsDispatcher = env.defaultDispatcher.limitedParallelism(1)
    private val runtimeMutex = Mutex()

    @Volatile
    private var runtime: QuickJs? = null

    @Volatile
    private var closed: Boolean = false

    private var lastCallEnvelopeJson: String? = null

    override val descriptor: BackendDescriptor = pkg.manifest.descriptor

    override val supportsConnectionTest: Boolean = pkg.manifest.supportsConnectionTest

    override val forecast: ForecastBackend = QuickJsForecastBackend()

    override val geocoding: GeocodingBackend? =
        if (descriptor.capabilities.supportsLocationSearch || descriptor.capabilities.supportsReverseGeocoding) {
            QuickJsGeocodingBackend()
        } else {
            null
        }

    override val radar: RadarMapBackend? =
        if (descriptor.capabilities.mapLayers.isNotEmpty()) {
            QuickJsRadarMapBackend()
        } else {
            null
        }

    override fun validateConfig(values: Map<String, String>): ConfigValidationResult {
        val errors = linkedMapOf<String, LocalizedText>()
        for (field in descriptor.configSchema.fields) {
            when (field) {
                is ConfigField.Text -> {
                    val value = values[field.key].orEmpty().trim()
                    if (field.required && value.isEmpty()) {
                        errors[field.key] = REQUIRED_FIELD_ERROR
                    } else if (value.isNotEmpty()) {
                        val patternRule = pkg.manifest.fieldPatterns[field.key]
                        if (patternRule != null && !patternRule.regex.matches(value)) {
                            errors[field.key] = patternRule.error
                        }
                    }
                }
                is ConfigField.Select -> {
                    val value = values[field.key]
                    if (value != null && field.options.none { it.value == value }) {
                        errors[field.key] = INVALID_OPTION_ERROR
                    }
                }
                is ConfigField.Toggle, is ConfigField.Notice -> Unit
            }
        }
        return if (errors.isEmpty()) ConfigValidationResult.Valid else ConfigValidationResult.Invalid(errors)
    }

    override suspend fun testConnection(values: Map<String, String>): ConnectionTestResult? {
        if (!supportsConnectionTest) return null
        val effective = descriptor.configSchema.resolveValues(values)
        if (!isConfigured(effective)) {
            return ConnectionTestResult.Failed(WeatherError.ConfigurationRequired)
        }
        return when (val call = invokePluginMethod("testConnection", json.encodeToString(effective))) {
            is JsCallResult.Failed -> ConnectionTestResult.Failed(call.error)
            is JsCallResult.Ok -> {
                val payload = call.value
                if (payload == null) {
                    ConnectionTestResult.Success
                } else {
                    try {
                        val dto = json.decodeFromJsonElement<ConnectionTestResponseDto>(payload)
                        if (dto.ok) {
                            ConnectionTestResult.Success
                        } else {
                            ConnectionTestResult.Failed(dto.error?.toWeatherError() ?: WeatherError.Unknown("Test połączenia nie powiódł się"))
                        }
                    } catch (_: SerializationException) {
                        // Akceptujemy także uproszczoną odpowiedź typu `true` z JS.
                        ConnectionTestResult.Success
                    }
                }
            }
        }
    }

    override fun forecastUrl(location: Location, languageTag: String): String? {
        val template = pkg.manifest.forecastUrlTemplate ?: return descriptor.attribution.homepageUrl
        val encodedLang = URLEncoder.encode(languageTag, StandardCharsets.UTF_8.name())
        val encodedName = URLEncoder.encode(location.name, StandardCharsets.UTF_8.name())
        return template
            .replace("{lat}", location.geocode.latitude.toString())
            .replace("{lon}", location.geocode.longitude.toString())
            .replace("{lang}", encodedLang)
            .replace("{name}", encodedName)
    }

    override fun close() {
        closed = true
        val current = runtime
        current?.interruptEvaluation()
        if (runtimeMutex.tryLock()) {
            try {
                runtime?.close()
                runtime = null
            } finally {
                runtimeMutex.unlock()
            }
        }
    }

    private suspend fun effectiveConfig(): Map<String, String> =
        descriptor.configSchema.resolveValues(env.config.read())

    private suspend fun invokePluginMethod(methodName: String, argJson: String): JsCallResult {
        if (closed) {
            return JsCallResult.Failed(WeatherError.Unknown("Wtyczka została zamknięta"))
        }
        return runtimeMutex.withLock {
            if (closed) {
                return@withLock JsCallResult.Failed(WeatherError.Unknown("Wtyczka została zamknięta"))
            }
            var resetRuntime = false
            try {
                val qjs = ensureRuntimeLocked()
                lastCallEnvelopeJson = null
                val callScript = "__weatherInvoke(${jsStringLiteral(methodName)}, ${jsStringLiteral(argJson)})"
                qjs.evaluate<Any?>(code = callScript, filename = "host-invoke.js")
                val rawResult = lastCallEnvelopeJson
                    ?: return@withLock JsCallResult.Failed(WeatherError.Malformed("Wtyczka nie zwróciła wyniku dla $methodName"))
                val envelope = json.decodeFromString<JsInvokeEnvelopeDto>(rawResult)
                if (envelope.ok) {
                    JsCallResult.Ok(envelope.value)
                } else {
                    JsCallResult.Failed(envelope.error?.toWeatherError() ?: WeatherError.Unknown("Błąd wtyczki"))
                }
            } catch (e: CancellationException) {
                resetRuntime = true
                // Rozróżniamy anulowanie wywołującego (np. zmiana ekranu) od wewnętrznego przerwania.
                if (!closed) throw e
                JsCallResult.Failed(WeatherError.Unknown("Przerwano wykonanie wtyczki"))
            } catch (e: QuickJsException) {
                resetRuntime = true
                JsCallResult.Failed(WeatherError.Malformed(e.message ?: "Błąd wykonania skryptu wtyczki"))
            } catch (e: SerializationException) {
                JsCallResult.Failed(WeatherError.Malformed(e.message ?: "Nieprawidłowy JSON z wtyczki"))
            } catch (e: Throwable) {
                resetRuntime = true
                JsCallResult.Failed(WeatherError.Unknown(e.message ?: e::class.simpleName))
            } finally {
                if (resetRuntime || closed) {
                    runCatching { runtime?.close() }
                    runtime = null
                }
            }
        }
    }

    private suspend fun ensureRuntimeLocked(): QuickJs {
        runtime?.takeIf { !it.isClosed }?.let { return it }
        val qjs = QuickJs.create(
            jobDispatcher = jsDispatcher,
            moduleLoader = WplugModuleSupport.createModuleLoader(pkg.scripts),
        )
        try {
            qjs.memoryLimit = RUNTIME_MEMORY_LIMIT_BYTES
            qjs.maxStackSize = RUNTIME_MAX_STACK_BYTES
            qjs.evaluationTimeoutMillis = evaluationTimeoutMs
            bindHostBridge(qjs)
            qjs.evaluate<Any?>(code = HOST_BOOTSTRAP_JS, filename = "host-bootstrap.js")
            WplugModuleSupport.evaluateEntryPoint(qjs, pkg)
            runtime = qjs
            return qjs
        } catch (t: Throwable) {
            runCatching { qjs.close() }
            throw t
        }
    }

    private fun bindHostBridge(qjs: QuickJs) {
        qjs.define("__weatherBridge") {
            asyncFunction("httpRequest") { args ->
                val rawReq = args.firstOrNull()?.toString().orEmpty()
                try {
                    val reqDto = json.decodeFromString<HostHttpRequestDto>(rawReq)
                    val resDto = httpClient.execute(reqDto)
                    json.encodeToString(
                        JsInvokeEnvelopeDto(
                            ok = true,
                            value = json.encodeToJsonElement(HostHttpResponseDto.serializer(), resDto),
                        ),
                    )
                } catch (e: SandboxedHttpException) {
                    json.encodeToString(
                        JsInvokeEnvelopeDto(
                            ok = false,
                            error = JsErrorDto(code = e.code, message = e.message),
                        ),
                    )
                } catch (e: SerializationException) {
                    json.encodeToString(
                        JsInvokeEnvelopeDto(
                            ok = false,
                            error = JsErrorDto(code = "INVALID_REQUEST", message = e.message),
                        ),
                    )
                }
            }
            asyncFunction("readConfig") {
                json.encodeToString(effectiveConfig())
            }
            asyncFunction("stateRead") { args ->
                val key = args.firstOrNull()?.toString() ?: return@asyncFunction null
                env.state.read(key)
            }
            asyncFunction("stateWrite") { args ->
                val key = args.getOrNull(0)?.toString() ?: return@asyncFunction Unit
                val value = args.getOrNull(1)?.toString() ?: return@asyncFunction Unit
                env.state.write(key, value)
            }
            asyncFunction("stateRemove") { args ->
                val key = args.firstOrNull()?.toString() ?: return@asyncFunction Unit
                env.state.remove(key)
            }
            function("nowEpochMs") {
                env.clock.millis()
            }
            function("defaultsJson") {
                pkg.manifest.defaultsValuesJson
            }
            function("deliverResult") { args ->
                lastCallEnvelopeJson = args.firstOrNull()?.toString()
            }
        }
    }

    private inner class QuickJsForecastBackend : ForecastBackend {
        override fun observeForecast(query: ForecastQuery): Flow<Forecast?> =
            env.cache.observe(cacheKey(query), listOf(CACHE_ENTRY_FORECAST)).map { entries ->
                decodeCachedEnvelope(entries.firstOrNull())?.toDomain()
            }

        override suspend fun refresh(query: ForecastQuery, mode: RefreshMode): RefreshOutcome {
            val key = cacheKey(query)
            val existingEntry = env.cache.read(key, listOf(CACHE_ENTRY_FORECAST)).firstOrNull()
            val existingEnvelope = decodeCachedEnvelope(existingEntry)
            val hasCached = existingEnvelope != null

            val config = effectiveConfig()
            if (!isConfigured(config)) {
                return RefreshOutcome.Failed(WeatherError.ConfigurationRequired, hasCached)
            }

            val now = env.clock.instant()
            if (mode == RefreshMode.AUTO && existingEntry != null && existingEnvelope != null) {
                val scopeSatisfied = query.scope == ForecastScope.SUMMARY || existingEnvelope.fullScope
                if (scopeSatisfied && now.isBefore(existingEntry.expiresAt)) {
                    return RefreshOutcome.Success(fetched = emptySet(), fromNetwork = false)
                }
            }

            val request = RefreshForecastRequestDto(
                location = LocationDto.fromDomain(query.location, descriptor.id.value),
                languageTag = query.languageTag,
                hourlyRange = query.hourlyRange.name,
                hourlyRangeHours = query.hourlyRange.hours,
                includeQuarters = query.includeQuarters,
                scope = query.scope.name,
                mode = mode.name,
                config = config,
            )

            return when (val call = invokePluginMethod("refreshForecast", json.encodeToString(request))) {
                is JsCallResult.Failed -> RefreshOutcome.Failed(call.error, hasCached)
                is JsCallResult.Ok -> {
                    val value = call.value
                        ?: return RefreshOutcome.Failed(WeatherError.Malformed("Wtyczka zwróciła pustą prognozę"), hasCached)
                    val payload = try {
                        json.decodeFromJsonElement<ForecastPayloadDto>(value)
                    } catch (e: SerializationException) {
                        return RefreshOutcome.Failed(WeatherError.Malformed(e.message), hasCached)
                    }
                    if (payload.current == null && payload.days.isEmpty() && payload.hours.isEmpty()) {
                        return RefreshOutcome.Failed(
                            WeatherError.Malformed("Prognoza nie zawiera ani bieżących warunków, ani dni, ani godzin"),
                            hasCached,
                        )
                    }
                    val fetchedAt = env.clock.instant()
                    val ttlSeconds = (payload.ttlSeconds ?: DEFAULT_TTL_SECONDS)
                        .coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS)
                    val expiresAt = fetchedAt.plusSeconds(ttlSeconds)
                    val envelope = CachedForecastEnvelopeDto(
                        fullScope = query.scope == ForecastScope.FULL || (existingEnvelope?.fullScope == true && payload.hours.isNotEmpty()),
                        fetchedAtEpochMs = fetchedAt.toEpochMilli(),
                        expiresAtEpochMs = expiresAt.toEpochMilli(),
                        forecast = payload,
                    )
                    env.cache.upsert(
                        key = key,
                        entries = listOf(
                            CachedEntry(
                                entryId = CACHE_ENTRY_FORECAST,
                                payload = json.encodeToString(envelope),
                                expiresAt = expiresAt,
                                fetchedAt = fetchedAt,
                            ),
                        ),
                    )
                    RefreshOutcome.Success(
                        fetched = payload.resolveFetchedParts(),
                        fromNetwork = true,
                    )
                }
            }
        }

        private fun cacheKey(query: ForecastQuery): CacheKey {
            val locationKey = query.location.providerKeys[descriptor.id.value]
                ?.takeIf { it.isNotBlank() }
                ?: query.location.geocode.asQuery()
            return CacheKey(
                locationKey = locationKey,
                languageTag = query.languageTag,
                units = UNITS_METRIC,
            )
        }

        private fun decodeCachedEnvelope(entry: CachedEntry?): CachedForecastEnvelopeDto? {
            val raw = entry?.payload ?: return null
            return runCatching { json.decodeFromString<CachedForecastEnvelopeDto>(raw) }.getOrNull()
        }
    }

    private inner class QuickJsGeocodingBackend : GeocodingBackend {
        override suspend fun search(query: String, languageTag: String): SearchOutcome {
            if (!descriptor.capabilities.supportsLocationSearch) return SearchOutcome.Unsupported
            val config = effectiveConfig()
            if (!isConfigured(config)) return SearchOutcome.Failed(WeatherError.ConfigurationRequired)
            val req = SearchLocationsRequestDto(query = query, languageTag = languageTag, config = config)
            return when (val call = invokePluginMethod("searchLocations", json.encodeToString(req))) {
                is JsCallResult.Failed -> SearchOutcome.Failed(call.error)
                is JsCallResult.Ok -> {
                    val value = call.value ?: return SearchOutcome.Found(emptyList())
                    try {
                        val dto = json.decodeFromJsonElement<SearchLocationsResponseDto>(value)
                        SearchOutcome.Found(dto.locations.map { it.toDomain(descriptor.id.value) })
                    } catch (e: SerializationException) {
                        SearchOutcome.Failed(WeatherError.Malformed(e.message))
                    }
                }
            }
        }

        override suspend fun reverseGeocode(geocode: Geocode, languageTag: String): ReverseGeocodeOutcome {
            if (!descriptor.capabilities.supportsReverseGeocoding) return ReverseGeocodeOutcome.NotFound
            val config = effectiveConfig()
            if (!isConfigured(config)) return ReverseGeocodeOutcome.Failed(WeatherError.ConfigurationRequired)
            val req = ReverseGeocodeRequestDto(
                latitude = geocode.latitude,
                longitude = geocode.longitude,
                languageTag = languageTag,
                config = config,
            )
            return when (val call = invokePluginMethod("reverseGeocode", json.encodeToString(req))) {
                is JsCallResult.Failed -> ReverseGeocodeOutcome.Failed(call.error)
                is JsCallResult.Ok -> {
                    val value = call.value ?: return ReverseGeocodeOutcome.NotFound
                    try {
                        val dto = json.decodeFromJsonElement<ReverseGeocodeResponseDto>(value)
                        val loc = dto.location?.toDomain(descriptor.id.value)
                        if (loc != null) ReverseGeocodeOutcome.Found(loc) else ReverseGeocodeOutcome.NotFound
                    } catch (e: SerializationException) {
                        ReverseGeocodeOutcome.Failed(WeatherError.Malformed(e.message))
                    }
                }
            }
        }
    }

    private inner class QuickJsRadarMapBackend : RadarMapBackend {
        override val supportedLayers: List<WeatherMapLayer> = descriptor.capabilities.mapLayers

        override val tileHttpRule: TileHttpRule? = pkg.manifest.tileHttpRule

        override fun legend(layer: WeatherMapLayer): MapLegendSpec? = pkg.manifest.legends[layer]

        override suspend fun loadTimeline(layer: WeatherMapLayer, forceRefresh: Boolean): RadarTimelineOutcome {
            if (layer !in supportedLayers) return RadarTimelineOutcome.Unavailable
            val config = effectiveConfig()
            if (!isConfigured(config)) return RadarTimelineOutcome.Failed(WeatherError.ConfigurationRequired)
            val req = LoadRadarTimelineRequestDto(layer = layer.name, forceRefresh = forceRefresh, config = config)
            return when (val call = invokePluginMethod("loadRadarTimeline", json.encodeToString(req))) {
                is JsCallResult.Failed -> RadarTimelineOutcome.Failed(call.error)
                is JsCallResult.Ok -> {
                    val value = call.value ?: return RadarTimelineOutcome.Unavailable
                    val dto = try {
                        json.decodeFromJsonElement<RadarTimelineResponseDto>(value)
                    } catch (e: SerializationException) {
                        return RadarTimelineOutcome.Failed(WeatherError.Malformed(e.message))
                    }
                    val timeline = dto.toDomainOrNull(fetchedAt = env.clock.instant())
                        ?: return RadarTimelineOutcome.Unavailable
                    // Weryfikujemy, że wszystkie szablony kafelków należą do allowedHosts i HTTPS.
                    for (frame in timeline.frames) {
                        val sampleUrl = frame.tileUrlTemplate
                            .replace("{z}", "1")
                            .replace("{x}", "0")
                            .replace("{y}", "0")
                        try {
                            httpClient.validateUrl(sampleUrl)
                        } catch (e: SandboxedHttpException) {
                            return RadarTimelineOutcome.Failed(WeatherError.Malformed(e.message))
                        }
                    }
                    RadarTimelineOutcome.Ready(timeline)
                }
            }
        }
    }

    private sealed interface JsCallResult {
        data class Ok(val value: kotlinx.serialization.json.JsonElement?) : JsCallResult
        data class Failed(val error: WeatherError) : JsCallResult
    }

    companion object {
        const val DEFAULT_EVALUATION_TIMEOUT_MS = 15_000L
        const val RUNTIME_MEMORY_LIMIT_BYTES = 16L * 1024 * 1024
        const val RUNTIME_MAX_STACK_BYTES = 1L * 1024 * 1024

        private const val CACHE_ENTRY_FORECAST = "forecast"
        private const val UNITS_METRIC = "m"
        private const val DEFAULT_TTL_SECONDS = 30L * 60L
        private const val MIN_TTL_SECONDS = 60L
        private const val MAX_TTL_SECONDS = 24L * 60L * 60L

        private val REQUIRED_FIELD_ERROR = LocalizedText.of(
            en = "This field is required",
            pl = "To pole jest wymagane",
        )
        private val INVALID_OPTION_ERROR = LocalizedText.of(
            en = "Invalid option",
            pl = "Nieprawidłowa opcja",
        )

        internal fun jsStringLiteral(value: String): String =
            Json.encodeToString(value)
                .replace("\u2028", "\\u2028")
                .replace("\u2029", "\\u2029")

        internal val HOST_BOOTSTRAP_JS: String = """
            (function() {
              function createPluginError(code, message, httpCode) {
                var err = new Error(message || code || "Plugin error");
                err.code = code || "UNKNOWN";
                if (httpCode !== undefined && httpCode !== null) {
                  err.httpCode = httpCode;
                }
                return err;
              }

              function deepFreeze(obj) {
                if (obj === null || typeof obj !== "object") return obj;
                Object.freeze(obj);
                var keys = Object.keys(obj);
                for (var i = 0; i < keys.length; i++) {
                  deepFreeze(obj[keys[i]]);
                }
                return obj;
              }

              globalThis.host = {
                error: createPluginError,
                defaults: deepFreeze(JSON.parse(__weatherBridge.defaultsJson())),
                nowEpochMs: function() {
                  return Number(__weatherBridge.nowEpochMs());
                },
                http: {
                  request: async function(options) {
                    var req = typeof options === "string"
                      ? { method: "GET", url: options }
                      : (options || {});
                    var raw = await __weatherBridge.httpRequest(JSON.stringify(req));
                    var parsed = JSON.parse(raw);
                    if (!parsed.ok) {
                      var err = parsed.error || {};
                      throw createPluginError(err.code, err.message, err.httpCode);
                    }
                    return parsed.value;
                  },
                  get: async function(url, headers) {
                    return await globalThis.host.http.request({
                      method: "GET",
                      url: url,
                      headers: headers || {}
                    });
                  }
                },
                config: {
                  read: async function() {
                    return JSON.parse(await __weatherBridge.readConfig());
                  }
                },
                state: {
                  read: async function(key) {
                    var value = await __weatherBridge.stateRead(String(key));
                    return value === undefined ? null : value;
                  },
                  write: async function(key, value) {
                    await __weatherBridge.stateWrite(String(key), String(value));
                  },
                  remove: async function(key) {
                    await __weatherBridge.stateRemove(String(key));
                  }
                }
              };

              globalThis.__weatherInvoke = async function(methodName, argJson) {
                var payload;
                try {
                  var plugin = globalThis.weatherPlugin;
                  if (!plugin || typeof plugin[methodName] !== "function") {
                    payload = JSON.stringify({
                      ok: false,
                      error: { code: "MALFORMED", message: "Missing plugin method: " + methodName }
                    });
                  } else {
                    var arg = argJson ? JSON.parse(argJson) : undefined;
                    var result = await plugin[methodName](arg);
                    payload = JSON.stringify({
                      ok: true,
                      value: result === undefined ? null : result
                    });
                  }
                } catch (e) {
                  var isObj = e && typeof e === "object";
                  var code = isObj && e.code ? String(e.code) : "UNKNOWN";
                  var message = isObj && e.message ? String(e.message) : String(e);
                  var httpCode = isObj && typeof e.httpCode === "number" ? e.httpCode : null;
                  payload = JSON.stringify({
                    ok: false,
                    error: { code: code, message: message, httpCode: httpCode }
                  });
                }
                __weatherBridge.deliverResult(payload);
              };
            })();
        """.trimIndent()
    }
}
