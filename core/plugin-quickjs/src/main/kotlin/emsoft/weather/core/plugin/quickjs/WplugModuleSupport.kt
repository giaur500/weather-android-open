package emsoft.weather.core.plugin.quickjs

import com.dokar.quickjs.ModuleContent
import com.dokar.quickjs.ModuleLoader
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.moduleLoader

/**
 * Obsługa wieloplikowych wtyczek ES6 (`import` / `export`) zamkniętych wewnątrz archiwum `.wplug`.
 *
 * Moduły są ładowane wyłącznie z mapy skryptów rozpakowanych z archiwum (brak dostępu do systemu plików),
 * a każda próba ucieczki poza katalog główny paczki (`../...`) jest odrzucana.
 */
internal object WplugModuleSupport {

    private const val MISSING_MODULE_SENTINEL = "__wplug_missing__"
    private val ES_MODULE_SYNTAX = Regex(
        """(^|\n)\s*(import\s+[\s\S]*?\s+from\s+["']|import\s+["']|export\s+(default|const|let|var|function|class|\{|\*))""",
    )

    fun createModuleLoader(scripts: Map<String, String>): ModuleLoader = moduleLoader {
        normalize { baseName, name ->
            resolveModulePath(baseName, name, scripts.keys) ?: MISSING_MODULE_SENTINEL
        }
        load { normalizedName ->
            if (normalizedName == MISSING_MODULE_SENTINEL) {
                null
            } else {
                scripts[normalizedName]?.let { ModuleContent.Source(it) }
            }
        }
    }

    /**
     * Ładuje punkt wejścia wtyczki:
     * - wieloplikowe paczki lub skrypty używające `import`/`export` ładowane są jako moduły ES6
     *   (wspierając zarówno `export default { ... }`, jak i `globalThis.weatherPlugin = { ... }`),
     * - jednoplikowe klasyczne skrypty działają w trybie skryptu dla pełnej wstecznej kompatybilności.
     */
    suspend fun evaluateEntryPoint(qjs: QuickJs, pkg: UnpackedWplugPackage) {
        val entryPath = pkg.entryPath
        val loadAsModule = pkg.scripts.size > 1 || usesEsModuleSyntax(pkg.entryScript)
        if (!loadAsModule) {
            qjs.evaluate<Any?>(code = pkg.entryScript, filename = entryPath, asModule = false)
            return
        }
        val importTarget = "./$entryPath"
        val loaderCode = """
            import * as __wplugEntry from ${QuickJsBackendPlugin.jsStringLiteral(importTarget)};
            if (!globalThis.weatherPlugin && __wplugEntry && __wplugEntry.default && typeof __wplugEntry.default === "object") {
              globalThis.weatherPlugin = __wplugEntry.default;
            }
        """.trimIndent()
        qjs.evaluate<Any?>(code = loaderCode, filename = "__wplug_entry_loader__.js", asModule = true)
    }

    internal fun usesEsModuleSyntax(script: String): Boolean = ES_MODULE_SYNTAX.containsMatchIn(script)

    internal fun resolveModulePath(
        baseName: String,
        requestName: String,
        availableScripts: Set<String>,
    ): String? {
        val raw = requestName.trim()
        if (raw.isEmpty() || raw.contains('\\') || raw.contains("://")) return null

        val combinedParts = mutableListOf<String>()
        if (raw.startsWith("./") || raw.startsWith("../")) {
            val baseDir = baseName.trim().removePrefix("./").substringBeforeLast('/', missingDelimiterValue = "")
            if (baseDir.isNotEmpty() && baseDir != "__wplug_entry_loader__.js") {
                combinedParts += baseDir.split('/').filter { it.isNotEmpty() }
            }
        } else if (raw.startsWith("/")) {
            return null
        }

        for (segment in raw.split('/')) {
            when (segment) {
                "", "." -> continue
                ".." -> {
                    if (combinedParts.isEmpty()) return null
                    combinedParts.removeAt(combinedParts.lastIndex)
                }
                else -> combinedParts.add(segment)
            }
        }
        if (combinedParts.isEmpty()) return null
        val candidate = combinedParts.joinToString("/")
        if (candidate in availableScripts) return candidate
        if ("$candidate.js" in availableScripts) return "$candidate.js"
        if ("$candidate.mjs" in availableScripts) return "$candidate.mjs"
        if ("$candidate/index.js" in availableScripts) return "$candidate/index.js"
        return null
    }
}
