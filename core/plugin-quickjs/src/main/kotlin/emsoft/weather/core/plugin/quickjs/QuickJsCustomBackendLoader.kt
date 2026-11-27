package emsoft.weather.core.plugin.quickjs

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.define
import emsoft.weather.core.backend.CustomBackendLoader
import emsoft.weather.core.backend.ParsedCustomBackend
import emsoft.weather.core.domain.model.CustomBackendImportError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * Implementacja [CustomBackendLoader] oparta o silnik QuickJS.
 *
 * Waliduje archiwum `.wplug` (`.zip`), sprawdza `manifest.json` oraz wykonuje próbną inicjalizację
 * skryptu wejściowego w bezsieciowej, ograniczonej czasowo i pamięciowo piaskownicy QuickJS.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QuickJsCustomBackendLoader(
    private val baseHttpClient: OkHttpClient,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val evaluationTimeoutMs: Long = QuickJsBackendPlugin.DEFAULT_EVALUATION_TIMEOUT_MS,
    private val validationTimeoutMs: Long = DEFAULT_VALIDATION_TIMEOUT_MS,
    private val allowInsecureLoopbackForTests: Boolean = false,
) : CustomBackendLoader {

    private val reader = WplugPackageReader(allowLoopbackHostsForTests = allowInsecureLoopbackForTests)

    override val isSupported: Boolean = true

    override suspend fun parseAndValidate(bytes: ByteArray): ParsedCustomBackend {
        val unpacked = when (val read = reader.read(bytes)) {
            is WplugReadResult.Error -> return ParsedCustomBackend.Invalid(read.error, read.detail)
            is WplugReadResult.Ok -> read.pkg
        }

        val validationError = verifyEntryScript(unpacked)
        if (validationError != null) {
            return ParsedCustomBackend.Invalid(
                error = CustomBackendImportError.SCRIPT_LOAD_FAILED,
                detail = validationError,
            )
        }

        val manifest = unpacked.manifest
        return ParsedCustomBackend.Valid(
            backendId = manifest.backendId,
            manifestId = manifest.manifestId,
            version = manifest.version,
            descriptor = manifest.descriptor,
            sha256 = unpacked.sha256,
            allowedHosts = manifest.allowedHosts,
            createPlugin = { env ->
                QuickJsBackendPlugin(
                    pkg = unpacked,
                    env = env,
                    baseHttpClient = baseHttpClient,
                    evaluationTimeoutMs = evaluationTimeoutMs,
                    allowInsecureLoopbackForTests = allowInsecureLoopbackForTests,
                )
            },
        )
    }

    private suspend fun verifyEntryScript(pkg: UnpackedWplugPackage): String? {
        val validationDispatcher = defaultDispatcher.limitedParallelism(1)
        return withContext(validationDispatcher) {
            val qjs = try {
                QuickJs.create(
                    jobDispatcher = validationDispatcher,
                    moduleLoader = WplugModuleSupport.createModuleLoader(pkg.scripts),
                )
            } catch (t: Throwable) {
                return@withContext t.message ?: "Nie udało się uruchomić silnika QuickJS"
            }
            try {
                qjs.memoryLimit = VALIDATION_MEMORY_LIMIT_BYTES
                qjs.maxStackSize = QuickJsBackendPlugin.RUNTIME_MAX_STACK_BYTES
                qjs.evaluationTimeoutMillis = validationTimeoutMs

                // Podczas walidacji przy imporcie sieć i zapis stanu są zablokowane.
                qjs.define("__weatherBridge") {
                    asyncFunction("httpRequest") {
                        """{"ok":false,"error":{"code":"HOST_NOT_ALLOWED","message":"Network disabled during import validation"}}"""
                    }
                    asyncFunction("readConfig") { "{}" }
                    asyncFunction("stateRead") { null }
                    asyncFunction("stateWrite") { Unit }
                    asyncFunction("stateRemove") { Unit }
                    function("nowEpochMs") { 0L }
                    function("defaultsJson") { pkg.manifest.defaultsValuesJson }
                    function("deliverResult") { Unit }
                }

                qjs.evaluate<Any?>(code = QuickJsBackendPlugin.HOST_BOOTSTRAP_JS, filename = "host-bootstrap.js")
                WplugModuleSupport.evaluateEntryPoint(qjs, pkg)

                val requiredMethods = buildList {
                    add("refreshForecast")
                    val caps = pkg.manifest.descriptor.capabilities
                    if (caps.supportsLocationSearch) add("searchLocations")
                    if (caps.supportsReverseGeocoding) add("reverseGeocode")
                    if (caps.mapLayers.isNotEmpty()) add("loadRadarTimeline")
                    if (pkg.manifest.supportsConnectionTest) add("testConnection")
                }

                val requiredJson = Json.encodeToString(requiredMethods)
                val checkScript = """
                    (function() {
                      var p = globalThis.weatherPlugin;
                      if (!p || typeof p !== "object") {
                        return "Brak obiektu globalThis.weatherPlugin";
                      }
                      var required = $requiredJson;
                      for (var i = 0; i < required.length; i++) {
                        if (typeof p[required[i]] !== "function") {
                          return "Brak wymaganej funkcji weatherPlugin." + required[i];
                        }
                      }
                      return "";
                    })();
                """.trimIndent()
                val missing = qjs.evaluate<String>(code = checkScript, filename = "validate-exports.js")
                missing.takeIf { it.isNotEmpty() }
            } catch (t: Throwable) {
                t.message ?: t::class.simpleName ?: "Nieznany błąd ładowania skryptu"
            } finally {
                runCatching { qjs.close() }
            }
        }
    }

    companion object {
        const val DEFAULT_VALIDATION_TIMEOUT_MS = 5_000L
        private const val VALIDATION_MEMORY_LIMIT_BYTES = 8L * 1024 * 1024
    }
}
