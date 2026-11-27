package emsoft.weather.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension

const val COMPILE_SDK = 37
const val TARGET_SDK = 37
const val MIN_SDK = 26
const val JAVA_VERSION = 17

/** Katalog wersji `gradle/libs.versions.toml` (w skryptach konwencji nie ma generowanych akcesorów). */
val Project.catalog: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

fun VersionCatalog.lib(alias: String): Provider<MinimalExternalModuleDependency> =
    findLibrary(alias).orElseThrow { GradleException("Brak biblioteki '$alias' w katalogu wersji") }

/** Wspólny toolchain JVM dla modułów Kotlin/JVM i Android (wbudowany Kotlin AGP). */
fun Project.configureKotlinJvmToolchain() {
    extensions.configure<KotlinProjectExtension> {
        jvmToolchain(JAVA_VERSION)
    }
}

/** Biblioteki testów jednostkowych wspólne dla wszystkich modułów. */
fun Project.addUnitTestDependencies() {
    dependencies.apply {
        add("testImplementation", catalog.lib("junit"))
        add("testImplementation", catalog.lib("kotlin-test"))
        add("testImplementation", catalog.lib("kotlinx-coroutines-test"))
        add("testImplementation", catalog.lib("turbine"))
    }
}

/** Compose + Material 3 z BOM oraz testy kompozycji na JVM (Robolectric). */
fun Project.addComposeDependencies() {
    dependencies.apply {
        val bom = platform(catalog.lib("androidx-compose-bom"))
        add("implementation", bom)
        add("implementation", catalog.lib("androidx-compose-ui"))
        add("implementation", catalog.lib("androidx-compose-material3"))
        add("implementation", catalog.lib("androidx-compose-ui-tooling-preview"))
        add("debugImplementation", catalog.lib("androidx-compose-ui-tooling"))
        add("debugImplementation", catalog.lib("androidx-compose-ui-test-manifest"))
        add("testImplementation", bom)
        add("testImplementation", catalog.lib("androidx-compose-ui-test-junit4"))
        add("testImplementation", catalog.lib("robolectric"))
        add("testImplementation", catalog.lib("androidx-test-ext-junit"))
        add("testImplementation", catalog.lib("androidx-test-core"))
    }
}

/** Wspólna konfiguracja kompilatora Compose: lista typów stabilnych i opcjonalne raporty (`-PcomposeCompilerReports=true`). */
fun Project.configureComposeCompiler() {
    extensions.configure<ComposeCompilerGradlePluginExtension> {
        stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose-stability.conf"))
        if (providers.gradleProperty("composeCompilerReports").orNull.toBoolean()) {
            val out = layout.buildDirectory.dir("compose-compiler")
            metricsDestination.set(out)
            reportsDestination.set(out)
        }
    }
}

/**
 * Granica architektury: moduł, który stosuje tę kontrolę, nie może zależeć od wskazanych
 * modułów (ani od modułów o podanym prefiksie, np. `:backend:`) w żadnej konfiguracji (także
 * testowej). Naruszenie przerywa konfigurację builda.
 */
fun Project.forbidProjectDependencies(
    forbidden: Set<String> = emptySet(),
    forbiddenPrefixes: Set<String> = emptySet(),
    reason: String,
) {
    afterEvaluate {
        configurations.forEach { configuration ->
            configuration.dependencies.withType<ProjectDependency>().forEach { dependency ->
                val matchesExact = dependency.path in forbidden
                val matchesPrefix = forbiddenPrefixes.any { dependency.path.startsWith(it) }
                if (matchesExact || matchesPrefix) {
                    throw GradleException(
                        "Moduł $path nie może zależeć od ${dependency.path} " +
                            "(konfiguracja '${configuration.name}'). $reason",
                    )
                }
            }
        }
    }
}
