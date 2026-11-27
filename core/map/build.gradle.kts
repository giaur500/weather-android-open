// Silnik map wektorowych (MapLibre Native + OpenFreeMap + nakładki TileServer v3 + MapSnapshotter).
// Jedno miejsce w projekcie zależne od natywnego SDK map — ekrany korzystają z gotowych kompozycji.
import emsoft.weather.buildlogic.forbidProjectDependencies
import java.io.StringReader
import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
    id("weather.android.library.compose")
    id("weather.hilt")
}

android {
    namespace = "emsoft.weather.core.map"
}

dependencies {
    implementation(projects.core.domain)
    implementation(projects.core.backendApi)
    implementation(projects.core.designsystem)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.maplibre.android)
    implementation(libs.okhttp)

    testImplementation(projects.core.testing)
    testImplementation(libs.okhttp.mockwebserver)
}

forbidProjectDependencies(
    forbidden = setOf(":core:data", ":core:storage", ":core:location"),
    forbiddenPrefixes = setOf(":backend:"),
    reason = "Moduł mapy zna wyłącznie :core:domain, :core:designsystem i :core:backend-api.",
)

abstract class GenerateMapBuildConfigTask : DefaultTask() {
    @get:Input
    abstract val overrides: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val map = overrides.get()
        fun literal(key: String, default: String): String =
            (map[key] ?: default).replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")

        val lightUrl = literal("map.style.light", "https://tiles.openfreemap.org/styles/positron")
        val darkUrl = literal("map.style.dark", "https://tiles.openfreemap.org/styles/dark")
        val attribution = literal("map.attribution", "© OSM · OpenFreeMap")

        val root = outputDir.get().asFile
        root.deleteRecursively()
        val file = root.resolve("emsoft/weather/core/map/MapBuildConfig.kt")
        file.parentFile.mkdirs()
        file.writeText(
            """
            package emsoft.weather.core.map

            /** Adresy stylów mapy wektorowej (domyślnie OpenFreeMap; opcjonalnie nadpisane w `local.properties`). */
            internal object MapBuildConfig {
                const val LIGHT_STYLE_URL = "$lightUrl"
                const val DARK_STYLE_URL = "$darkUrl"
                const val ATTRIBUTION = "$attribution"
            }
            """.trimIndent() + "\n",
        )
    }
}

// Opcjonalne nadpisanie stylów podkładu mapy w `local.properties` (np. własny klucz Stadia Maps / MapTiler).
// Domyślnie używa darmowego OpenFreeMap (`positron` w dzień, `dark` w nocy), bez wymagania klucza.
val localMapProperties: Provider<Map<String, String>> = providers
    .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText
    .map { text ->
        val props = Properties().apply { load(StringReader(text)) }
        listOf("map.style.light", "map.style.dark", "map.attribution")
            .mapNotNull { key -> props.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }?.let { key to it } }
            .toMap()
    }
    .orElse(emptyMap())

androidComponents {
    onVariants { variant ->
        val capName = variant.name.replaceFirstChar { it.uppercaseChar() }
        val taskProvider = tasks.register<GenerateMapBuildConfigTask>("generate${capName}MapBuildConfig") {
            description = "Generuje domyślne adresy stylów mapy z opcjonalnym nadpisaniem z local.properties."
            overrides.set(localMapProperties)
            outputDir.set(layout.buildDirectory.dir("generated/mapconfig/${variant.name}/kotlin"))
        }
        variant.sources.kotlin?.addGeneratedSourceDirectory(taskProvider, GenerateMapBuildConfigTask::outputDir)
    }
}
