package emsoft.weather.core.plugin.quickjs

import emsoft.weather.core.backend.BackendEnvironment
import emsoft.weather.core.backend.CacheKey
import emsoft.weather.core.backend.CachedEntry
import emsoft.weather.core.backend.ScopedCacheStore
import emsoft.weather.core.backend.ScopedConfigStore
import emsoft.weather.core.backend.ScopedStateStore
import emsoft.weather.core.domain.model.BackendId
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal fun buildZipBytes(entries: Map<String, ByteArray>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zos ->
        for ((name, data) in entries) {
            zos.putNextEntry(ZipEntry(name))
            zos.write(data)
            zos.closeEntry()
        }
    }
    return out.toByteArray()
}

internal fun buildWplugBytes(
    manifestJson: String,
    pluginJs: String,
    entryName: String = "plugin.js",
    defaultsJson: String? = null,
): ByteArray = buildZipBytes(
    buildMap {
        put("manifest.json", manifestJson.toByteArray(Charsets.UTF_8))
        if (defaultsJson != null) {
            put("defaults.json", defaultsJson.toByteArray(Charsets.UTF_8))
        }
        put(entryName, pluginJs.toByteArray(Charsets.UTF_8))
    },
)

internal fun buildWplugFromDir(
    dir: File,
    manifestOverride: String? = null,
    defaultsOverride: String? = null,
): ByteArray {
    val entries = linkedMapOf<String, ByteArray>()
    val manifestText = manifestOverride ?: dir.resolve("manifest.json").readText(Charsets.UTF_8)
    entries["manifest.json"] = manifestText.toByteArray(Charsets.UTF_8)

    val defaultsFile = dir.resolve("defaults.json")
    val defaultsText = defaultsOverride ?: defaultsFile.takeIf { it.isFile }?.readText(Charsets.UTF_8)
    if (defaultsText != null) {
        entries["defaults.json"] = defaultsText.toByteArray(Charsets.UTF_8)
    }

    dir.walkTopDown()
        .filter { it.isFile && (it.extension == "js" || it.extension == "mjs") }
        .sortedBy { it.relativeTo(dir).invariantSeparatorsPath }
        .forEach { file ->
            entries[file.relativeTo(dir).invariantSeparatorsPath] = file.readBytes()
        }

    return buildZipBytes(entries)
}

internal class InMemoryScopedCacheStore : ScopedCacheStore {
    private val state = MutableStateFlow<Map<CacheKey, Map<String, CachedEntry>>>(emptyMap())

    override fun observe(key: CacheKey): Flow<List<CachedEntry>> =
        state.map { it[key]?.values?.toList().orEmpty() }

    override suspend fun read(key: CacheKey): List<CachedEntry> =
        state.value[key]?.values?.toList().orEmpty()

    override suspend fun upsert(key: CacheKey, entries: List<CachedEntry>) {
        val current = state.value.toMutableMap()
        val bucket = current[key].orEmpty().toMutableMap()
        for (entry in entries) {
            bucket[entry.entryId] = entry
        }
        current[key] = bucket
        state.value = current
    }
}

internal class InMemoryScopedConfigStore(
    initial: Map<String, String> = emptyMap(),
) : ScopedConfigStore {
    private val state = MutableStateFlow(initial)
    override val values: Flow<Map<String, String>> = state
    override suspend fun read(): Map<String, String> = state.value
    fun set(values: Map<String, String>) {
        state.value = values
    }
}

internal class InMemoryScopedStateStore : ScopedStateStore {
    private val map = linkedMapOf<String, String>()
    override suspend fun read(key: String): String? = map[key]
    override suspend fun write(key: String, value: String) {
        map[key] = value
    }

    override suspend fun remove(key: String) {
        map.remove(key)
    }

    fun snapshot(): Map<String, String> = map.toMap()
}

internal fun testBackendEnvironment(
    backendId: BackendId,
    cache: ScopedCacheStore = InMemoryScopedCacheStore(),
    config: ScopedConfigStore = InMemoryScopedConfigStore(),
    state: ScopedStateStore = InMemoryScopedStateStore(),
    now: Instant = Instant.parse("2026-11-26T12:00:00Z"),
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
): BackendEnvironment = BackendEnvironment(
    backendId = backendId,
    cache = cache,
    config = config,
    state = state,
    clock = Clock.fixed(now, ZoneOffset.UTC),
    ioDispatcher = ioDispatcher,
    defaultDispatcher = defaultDispatcher,
)
