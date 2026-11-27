import emsoft.weather.buildlogic.PackageWplugTask
import groovy.json.JsonSlurper

// Rejestruje zadania budowania zewnętrznych wtyczek dostawców pogody (.wplug):
// - package<Nazwa>Plugin dla każdego katalogu w tools/plugins/* z plikiem manifest.json
// - packageAllPlugins (buduje wszystkie wtyczki naraz do build/plugins/)
// - packageCustomPlugin -Pplugin.dir=<katalog> (pakuje dowolny własny katalog wtyczki)
// - verifyPlugins (pakuje wszystkie wtyczki i uruchamia testy silnika :core:plugin-quickjs)

private val groupName = "weather plugins"
private val pluginsSourceRoot = layout.projectDirectory.dir("tools/plugins")
private val pluginsOutputRoot = layout.buildDirectory.dir("plugins")

private val versionOverrideProp = providers.gradleProperty("plugin.version")
private val displayNameOverrideProp = providers.gradleProperty("plugin.displayName")
private val defaultsPathProp = providers.gradleProperty("plugin.defaults")
private val allowUserEditProp = providers.gradleProperty("plugin.allowUserEdit").map { raw ->
    raw.trim().toBooleanStrictOrNull()
        ?: error("Nieprawidłowa wartość '$raw' dla -Pplugin.allowUserEdit (oczekiwano true lub false)")
}
private val apiKeyProp = providers.gradleProperty("plugin.apiKey")
private val outPathProp = providers.gradleProperty("plugin.out")

private fun readManifestIdAndVersion(manifestFile: java.io.File): Pair<String, String> {
    @Suppress("UNCHECKED_CAST")
    val map = JsonSlurper().parse(manifestFile, "UTF-8") as? Map<String, Any?>
        ?: error("Plik ${manifestFile.path} musi być obiektem JSON")
    val id = (map["id"] as? String)?.trim().orEmpty().ifEmpty { manifestFile.parentFile.name }
    val version = (map["version"] as? String)?.trim().orEmpty().ifEmpty { "1.0.0" }
    return id to version
}

private fun PackageWplugTask.configureOverrides(defaultId: String, defaultVersion: String) {
    versionOverride.set(versionOverrideProp)
    displayNameOverride.set(displayNameOverrideProp)
    allowUserEditOverride.set(allowUserEditProp)
    apiKeyOverride.set(apiKeyProp)

    val customDefaults = defaultsPathProp.orNull?.trim()?.takeIf { it.isNotEmpty() }
    if (customDefaults != null) {
        defaultsOverrideFile.set(layout.projectDirectory.file(customDefaults))
    }

    val effectiveVersion = versionOverrideProp.orNull?.trim()?.takeIf { it.isNotEmpty() } ?: defaultVersion
    val explicitOut = outPathProp.orNull?.trim()?.takeIf { it.isNotEmpty() }
    if (explicitOut != null) {
        outputFile.set(layout.projectDirectory.file(explicitOut))
    } else {
        outputFile.set(pluginsOutputRoot.map { it.file("$defaultId-$effectiveVersion.wplug") })
    }
}

val discoveredPluginDirs = pluginsSourceRoot.asFile
    .listFiles { file -> file.isDirectory && java.io.File(file, "manifest.json").isFile }
    ?.sortedBy { it.name }
    .orEmpty()

val pluginTasks = discoveredPluginDirs.map { dir ->
    val taskSuffix = dir.name.replace(Regex("[^A-Za-z0-9]"), "")
        .replaceFirstChar { it.uppercaseChar() }
    val (manifestId, manifestVersion) = readManifestIdAndVersion(java.io.File(dir, "manifest.json"))

    tasks.register<PackageWplugTask>("package${taskSuffix}Plugin") {
        group = groupName
        description = "Pakuje wtyczkę '$manifestId' (${dir.name}) do pliku .wplug."
        pluginDir.set(pluginsSourceRoot.dir(dir.name))
        configureOverrides(defaultId = manifestId, defaultVersion = manifestVersion)
    }
}

tasks.register("packageAllPlugins") {
    group = groupName
    description = "Pakuje wszystkie wtyczki dostawców do katalogu build/plugins/."
    dependsOn(pluginTasks)
}

tasks.register<PackageWplugTask>("packageCustomPlugin") {
    group = groupName
    description = "Pakuje dowolny katalog wtyczki wskazany przez -Pplugin.dir=<ścieżka> do pliku .wplug."

    val customDirProp = providers.gradleProperty("plugin.dir")
    val customDirPath = customDirProp.orNull?.trim()?.takeIf { it.isNotEmpty() }
    if (customDirPath != null) {
        val dirFile = layout.projectDirectory.dir(customDirPath).asFile
        val manifestFile = java.io.File(dirFile, "manifest.json")
        if (manifestFile.isFile) {
            val (manifestId, manifestVersion) = readManifestIdAndVersion(manifestFile)
            pluginDir.set(layout.projectDirectory.dir(customDirPath))
            configureOverrides(defaultId = manifestId, defaultVersion = manifestVersion)
        } else {
            pluginDir.set(layout.projectDirectory.dir(customDirPath))
            outputFile.set(pluginsOutputRoot.map { it.file("custom-plugin.wplug") })
        }
    } else {
        doFirst {
            throw GradleException(
                "Podaj katalog wtyczki przez -Pplugin.dir=<ścieżka>, np. ./gradlew packageCustomPlugin -Pplugin.dir=tools/plugins/demo",
            )
        }
    }
}

tasks.register("verifyPlugins") {
    group = groupName
    description = "Pakuje wszystkie wtyczki i uruchamia testy silnika QuickJS (:core:plugin-quickjs:test)."
    dependsOn("packageAllPlugins", ":core:plugin-quickjs:test")
}
