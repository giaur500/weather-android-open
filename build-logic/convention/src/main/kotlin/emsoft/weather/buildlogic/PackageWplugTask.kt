package emsoft.weather.buildlogic

import groovy.json.JsonSlurper
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Deterministyczne zadanie Gradle pakujące katalog wtyczki JS (`manifest.json`, opcjonalny
 * `defaults.json`, skrypt `entry` i ewentualne dodatkowe pliki `.js`) do archiwum `.wplug` (ZIP).
 *
 * W pełni kompatybilne z Configuration Cache i Build Cache (zeruje znaczniki czasu wpisów ZIP
 * i sortuje je alfabetycznie, zapewniając powtarzalny skrót SHA-256).
 */
@CacheableTask
abstract class PackageWplugTask : DefaultTask() {

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val pluginDir: DirectoryProperty

    @get:Input
    @get:Optional
    abstract val versionOverride: Property<String>

    @get:Input
    @get:Optional
    abstract val displayNameOverride: Property<String>

    @get:InputFile
    @get:Optional
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val defaultsOverrideFile: RegularFileProperty

    @get:Input
    @get:Optional
    abstract val allowUserEditOverride: Property<Boolean>

    @get:Input
    @get:Optional
    abstract val apiKeyOverride: Property<String>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun packagePlugin() {
        val dir = pluginDir.get().asFile
        val manifestFile = File(dir, "manifest.json")
        if (!manifestFile.isFile) {
            throw GradleException("Brak pliku manifest.json w katalogu wtyczki: ${dir.absolutePath}")
        }

        val manifest = parseJsonObject(manifestFile)
        val apiVersion = (manifest["pluginApiVersion"] as? Number)?.toInt()
        if (apiVersion != 1) {
            throw GradleException("Nieobsługiwana wersja pluginApiVersion=$apiVersion w ${manifestFile.name} (oczekiwano 1)")
        }

        versionOverride.orNull?.trim()?.takeIf { it.isNotEmpty() }?.let { manifest["version"] = it }
        displayNameOverride.orNull?.trim()?.takeIf { it.isNotEmpty() }?.let { manifest["displayName"] = it }

        val id = (manifest["id"] as? String)?.trim().orEmpty()
        val version = (manifest["version"] as? String)?.trim().orEmpty()
        val displayName = (manifest["displayName"] as? String)?.trim().orEmpty()
        val entryRel = (manifest["entry"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: "plugin.js"

        if (id.isEmpty() || version.isEmpty() || displayName.isEmpty()) {
            throw GradleException("manifest.json musi zawierać niepuste pola id, version i displayName")
        }

        val entryFile = File(dir, entryRel)
        if (!entryFile.isFile || entryFile.readText(Charsets.UTF_8).isBlank()) {
            throw GradleException("Brak niepustego skryptu wejściowego '$entryRel' w ${dir.absolutePath}")
        }

        val explicitDefaults = defaultsOverrideFile.orNull?.asFile
        val defaultDefaults = File(dir, "defaults.json").takeIf { it.isFile }
        val defaultsSource = explicitDefaults ?: defaultDefaults
        val defaultsMap: MutableMap<String, Any?>? = when {
            defaultsSource != null -> parseJsonObject(defaultsSource)
            allowUserEditOverride.isPresent || apiKeyOverride.isPresent -> linkedMapOf()
            else -> null
        }

        if (defaultsMap != null) {
            allowUserEditOverride.orNull?.let { defaultsMap["allowUserEdit"] = it }
            apiKeyOverride.orNull?.let { key ->
                @Suppress("UNCHECKED_CAST")
                val values = (defaultsMap["values"] as? MutableMap<String, Any?>)
                    ?: linkedMapOf<String, Any?>().also { defaultsMap["values"] = it }
                values["api_key"] = key
            }
        }

        val archiveEntries = sortedMapOf<String, ByteArray>()
        archiveEntries["manifest.json"] = (formatJson(manifest) + "\n").toByteArray(Charsets.UTF_8)
        if (defaultsMap != null) {
            archiveEntries["defaults.json"] = (formatJson(defaultsMap) + "\n").toByteArray(Charsets.UTF_8)
        }

        // Dołączamy skrypt wejściowy oraz ewentualne inne moduły .js/.mjs w strukturze katalogu wtyczki.
        dir.walkTopDown()
            .filter { file ->
                file.isFile &&
                    !file.name.startsWith(".") &&
                    file.name != "manifest.json" &&
                    file.name != "defaults.json" &&
                    (file.extension.equals("js", ignoreCase = true) ||
                        file.extension.equals("mjs", ignoreCase = true))
            }
            .forEach { file ->
                val rel = file.relativeTo(dir).invariantSeparatorsPath
                archiveEntries[rel] = file.readBytes()
            }

        val normalizedEntry = entryFile.relativeTo(dir).invariantSeparatorsPath
        if (normalizedEntry !in archiveEntries) {
            archiveEntries[normalizedEntry] = entryFile.readBytes()
        }

        val out = outputFile.get().asFile
        out.parentFile.mkdirs()
        ZipOutputStream(out.outputStream().buffered()).use { zos ->
            for ((path, content) in archiveEntries) {
                val entry = ZipEntry(path).apply { time = 0L }
                zos.putNextEntry(entry)
                zos.write(content)
                zos.closeEntry()
            }
        }

        logger.lifecycle("Zapisano ${out.path} (${out.length()} B) [$id@$version]")
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseJsonObject(file: File): MutableMap<String, Any?> {
        val parsed = try {
            JsonSlurper().parse(file, "UTF-8")
        } catch (e: Exception) {
            throw GradleException("Nieprawidłowy JSON w ${file.absolutePath}: ${e.message}", e)
        }
        return (parsed as? Map<String, Any?>)?.toMutableMap()
            ?: throw GradleException("Plik ${file.name} musi zawierać obiekt JSON na poziomie głównym")
    }

    private fun formatJson(value: Any?, indent: Int = 0): String {
        val pad = "  ".repeat(indent)
        val childPad = "  ".repeat(indent + 1)
        return when (value) {
            null -> "null"
            is Boolean, is Number -> value.toString()
            is String -> escapeJsonString(value)
            is Map<*, *> -> {
                if (value.isEmpty()) return "{}"
                value.entries.joinToString(
                    separator = ",\n",
                    prefix = "{\n",
                    postfix = "\n$pad}",
                ) { (k, v) ->
                    "$childPad${escapeJsonString(k.toString())}: ${formatJson(v, indent + 1)}"
                }
            }
            is Collection<*> -> {
                if (value.isEmpty()) return "[]"
                value.joinToString(
                    separator = ",\n",
                    prefix = "[\n",
                    postfix = "\n$pad]",
                ) { item ->
                    "$childPad${formatJson(item, indent + 1)}"
                }
            }
            else -> escapeJsonString(value.toString())
        }
    }

    private fun escapeJsonString(raw: String): String = buildString(raw.length + 2) {
        append('"')
        for (ch in raw) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append(String.format("\\u%04x", ch.code))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }
}
