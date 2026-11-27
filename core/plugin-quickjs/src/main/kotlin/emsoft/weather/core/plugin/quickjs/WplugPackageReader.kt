package emsoft.weather.core.plugin.quickjs

import emsoft.weather.core.domain.model.CustomBackendIds
import emsoft.weather.core.domain.model.CustomBackendImportError
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal data class UnpackedWplugPackage(
    val manifest: ParsedManifestModel,
    val entryPath: String,
    val entryScript: String,
    /** Wszystkie skrypty `.js`/`.mjs` w archiwum `.wplug` (klucz = znormalizowana ścieżka względna). */
    val scripts: Map<String, String>,
    val sha256: String,
)

internal sealed interface WplugReadResult {
    data class Ok(val pkg: UnpackedWplugPackage) : WplugReadResult

    data class Error(
        val error: CustomBackendImportError,
        val detail: String? = null,
    ) : WplugReadResult
}

/**
 * Czyta i waliduje archiwum `.wplug` (ZIP) w pamięci, chroniąc przed Zip Slip, zip bombą,
 * nieobsługiwaną wersją API oraz niepoprawnym manifestem lub brakiem skryptu wejściowego.
 */
internal class WplugPackageReader(
    private val allowLoopbackHostsForTests: Boolean = false,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun read(bytes: ByteArray): WplugReadResult {
        if (bytes.size > MAX_ARCHIVE_BYTES) {
            return WplugReadResult.Error(
                CustomBackendImportError.FILE_TOO_LARGE,
                "Plik przekracza limit ${MAX_ARCHIVE_BYTES / (1024 * 1024)} MB (${bytes.size} B)",
            )
        }
        if (!hasZipSignature(bytes)) {
            return WplugReadResult.Error(
                CustomBackendImportError.INVALID_ARCHIVE,
                "Plik nie jest poprawnym archiwum ZIP (.wplug)",
            )
        }

        val entries = readZipEntries(bytes)
            ?: return WplugReadResult.Error(
                CustomBackendImportError.INVALID_ARCHIVE,
                "Uszkodzone archiwum ZIP, niedozwolona ścieżka albo przekroczony limit rozpakowania",
            )

        val manifestBytes = entries[MANIFEST_PATH]
            ?: return WplugReadResult.Error(
                CustomBackendImportError.MISSING_MANIFEST,
                "Brak pliku $MANIFEST_PATH w katalogu głównym archiwum",
            )

        val manifestDto = try {
            json.decodeFromString<PluginManifestDto>(manifestBytes.toString(Charsets.UTF_8))
        } catch (e: SerializationException) {
            return WplugReadResult.Error(CustomBackendImportError.INVALID_MANIFEST, e.message)
        } catch (e: IllegalArgumentException) {
            return WplugReadResult.Error(CustomBackendImportError.INVALID_MANIFEST, e.message)
        }

        val defaultsDto = entries[DEFAULTS_PATH]?.let { defaultsBytes ->
            try {
                val parsed = json.decodeFromString<PluginDefaultsDto>(defaultsBytes.toString(Charsets.UTF_8))
                require(parsed.values.keys.none { it.isBlank() }) {
                    "Plik $DEFAULTS_PATH zawiera pusty klucz w polu values"
                }
                parsed
            } catch (e: SerializationException) {
                return WplugReadResult.Error(CustomBackendImportError.INVALID_MANIFEST, "$DEFAULTS_PATH: ${e.message}")
            } catch (e: IllegalArgumentException) {
                return WplugReadResult.Error(CustomBackendImportError.INVALID_MANIFEST, "$DEFAULTS_PATH: ${e.message}")
            }
        }
        val defaultsValuesJson = if (defaultsDto == null || defaultsDto.values.isEmpty()) {
            "{}"
        } else {
            json.encodeToString(JsonObject(defaultsDto.values))
        }

        if (manifestDto.pluginApiVersion != SUPPORTED_PLUGIN_API_VERSION) {
            return WplugReadResult.Error(
                CustomBackendImportError.UNSUPPORTED_API_VERSION,
                "Oczekiwano pluginApiVersion=$SUPPORTED_PLUGIN_API_VERSION, otrzymano ${manifestDto.pluginApiVersion}",
            )
        }

        val normId = manifestDto.id.trim().lowercase()
        val normVersion = manifestDto.version.trim().lowercase()
        if (!CustomBackendIds.isValidSegment(normId) || !CustomBackendIds.isValidSegment(normVersion)) {
            return WplugReadResult.Error(
                CustomBackendImportError.INVALID_MANIFEST,
                "Nieprawidłowy format id='$normId' lub version='$normVersion'",
            )
        }

        val allowedHosts = validateAllowedHosts(manifestDto.allowedHosts)
            ?: return WplugReadResult.Error(
                CustomBackendImportError.INVALID_MANIFEST,
                "Nieprawidłowy wpis w allowedHosts: ${manifestDto.allowedHosts.joinToString()}",
            )

        val backendId = CustomBackendIds.create(normId, normVersion)
        val parsedManifest = try {
            ManifestMapper.map(
                dto = manifestDto,
                defaults = defaultsDto,
                defaultsValuesJson = defaultsValuesJson,
                backendId = backendId,
                normId = normId,
                normVersion = normVersion,
                allowedHosts = allowedHosts,
            )
        } catch (e: IllegalArgumentException) {
            return WplugReadResult.Error(CustomBackendImportError.INVALID_MANIFEST, e.message)
        }

        val normalizedEntry = normalizeRelativePath(parsedManifest.entryPath)
            ?: return WplugReadResult.Error(
                CustomBackendImportError.MISSING_ENTRY_SCRIPT,
                "Nieprawidłowa ścieżka entry: '${parsedManifest.entryPath}'",
            )

        val scriptBytes = entries[normalizedEntry]
            ?: return WplugReadResult.Error(
                CustomBackendImportError.MISSING_ENTRY_SCRIPT,
                "Brak pliku skryptu '$normalizedEntry' w archiwum",
            )

        val scriptText = scriptBytes.toString(Charsets.UTF_8)
        if (scriptText.isBlank()) {
            return WplugReadResult.Error(
                CustomBackendImportError.MISSING_ENTRY_SCRIPT,
                "Skrypt '$normalizedEntry' jest pusty",
            )
        }

        val scripts = linkedMapOf<String, String>()
        for ((path, data) in entries) {
            if (path == normalizedEntry || path.endsWith(".js", ignoreCase = true) || path.endsWith(".mjs", ignoreCase = true)) {
                scripts[path] = data.toString(Charsets.UTF_8)
            }
        }

        return WplugReadResult.Ok(
            UnpackedWplugPackage(
                manifest = parsedManifest,
                entryPath = normalizedEntry,
                entryScript = scriptText,
                scripts = scripts,
                sha256 = sha256Hex(bytes),
            ),
        )
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, ByteArray>? {
        val result = linkedMapOf<String, ByteArray>()
        var totalBytes = 0L
        var entryCount = 0
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                val buffer = ByteArray(8192)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ARCHIVE_ENTRIES) return null

                    val normalized = normalizeRelativePath(entry.name) ?: return null
                    if (entry.isDirectory) {
                        zis.closeEntry()
                        continue
                    }

                    val out = ByteArrayOutputStream()
                    while (true) {
                        val read = zis.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_UNCOMPRESSED_BYTES) return null
                        out.write(buffer, 0, read)
                    }
                    zis.closeEntry()
                    result[normalized] = out.toByteArray()
                }
            }
        } catch (_: Exception) {
            return null
        }
        if (entryCount == 0) return null
        return result
    }

    private fun validateAllowedHosts(rawHosts: List<String>): Set<String>? {
        val normalized = linkedSetOf<String>()
        for (raw in rawHosts) {
            val host = raw.trim().lowercase()
            if (host.isEmpty()) return null
            if (host.contains("://") || host.contains('/') || host.contains('*') || host.contains(':')) {
                return null
            }
            val isLoopback = host == "localhost" || host == "127.0.0.1"
            if (isLoopback) {
                if (!allowLoopbackHostsForTests) return null
                normalized.add(host)
                continue
            }
            if (IPV4_PATTERN.matches(host)) return null
            if (!FQDN_PATTERN.matches(host)) return null
            normalized.add(host)
        }
        return normalized
    }

    companion object {
        const val SUPPORTED_PLUGIN_API_VERSION = 1
        const val MANIFEST_PATH = "manifest.json"
        const val DEFAULTS_PATH = "defaults.json"
        const val MAX_ARCHIVE_BYTES = 2 * 1024 * 1024
        const val MAX_UNCOMPRESSED_BYTES = 4 * 1024 * 1024L
        const val MAX_ARCHIVE_ENTRIES = 64

        private val FQDN_PATTERN = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$")
        private val IPV4_PATTERN = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")

        internal fun hasZipSignature(bytes: ByteArray): Boolean =
            bytes.size >= 4 &&
                bytes[0] == 0x50.toByte() &&
                bytes[1] == 0x4B.toByte() &&
                (
                    (bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()) ||
                        (bytes[2] == 0x05.toByte() && bytes[3] == 0x06.toByte())
                    )

        internal fun normalizeRelativePath(rawName: String): String? {
            if (rawName.isBlank()) return null
            if (rawName.startsWith("/") || rawName.startsWith("\\") || rawName.contains('\\')) return null
            val parts = rawName.trimEnd('/').split('/')
            if (parts.isEmpty()) return null
            val cleaned = mutableListOf<String>()
            for (part in parts) {
                if (part.isEmpty() || part == ".") continue
                if (part == "..") return null
                cleaned.add(part)
            }
            return cleaned.takeIf { it.isNotEmpty() }?.joinToString("/")
        }

        internal fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) {
                sb.append(String.format("%02x", b))
            }
            return sb.toString()
        }
    }
}
