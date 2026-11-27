// Aplikacja: jedyne miejsce, które zna wszystkie moduły i konfiguruje wbudowanego dostawcę
// (`:backend:openmeteo`) oraz obsługę zewnętrznych wtyczek dostawców (.wplug / QuickJS).
// Globalny przełącznik edycji konfiguracji dostawców w Ustawieniach: `-Pweather.allowBackendConfigEdit=true|false`
// (domyślnie `true`).
// Przełącznik obsługi zewnętrznych wtyczek dostawców (.wplug / QuickJS): `-Pweather.enableCustomBackends=true|false`
// (domyślnie `true`).
import java.io.StringReader
import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
    id("weather.android.application")
    id("weather.hilt")
}

// Katalog wbudowanych wtyczek backendu: klucz -> (ścieżka modułu Gradle, FQN obiektu fabryki).
data class BackendPluginSpec(
    val modulePath: String,
    val factoryFqn: String,
)

val availableBackends: Map<String, BackendPluginSpec> = mapOf(
    "openmeteo" to BackendPluginSpec(
        modulePath = ":backend:openmeteo",
        factoryFqn = "emsoft.weather.backend.openmeteo.OpenMeteoBackendPlugin",
    ),
)

val localProps: Properties = providers
    .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText
    .map { text -> Properties().apply { load(StringReader(text)) } }
    .orElse(Properties())
    .get()

fun resolveBackends(defaultIds: List<String>): List<BackendPluginSpec> {
    val raw = providers.gradleProperty("weather.backends").orNull
        ?: localProps.getProperty("weather.backends")
    val ids = raw
        ?.split(',')
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.distinct()
        ?: defaultIds
    require(ids.isNotEmpty()) {
        "Aplikacja musi zawierać co najmniej jedną wtyczkę backendu (dostępne: ${availableBackends.keys})."
    }
    return ids.map { id ->
        availableBackends[id] ?: error(
            "Nieznana wtyczka backendu „$id”. Dostępne: ${availableBackends.keys.sorted()}.",
        )
    }
}

val registeredBackends = resolveBackends(defaultIds = listOf("openmeteo"))

fun resolveBooleanProp(name: String, defaultValue: Boolean): Boolean {
    val raw = providers.gradleProperty(name).orNull
        ?: localProps.getProperty(name)
        ?: return defaultValue
    return raw.trim().toBooleanStrictOrNull()
        ?: error("Nieprawidłowa wartość „$raw” dla właściwości „$name” (oczekiwano true albo false).")
}

val allowBackendConfigEditFlag = resolveBooleanProp("weather.allowBackendConfigEdit", defaultValue = true)
val enableCustomBackendsFlag = resolveBooleanProp("weather.enableCustomBackends", defaultValue = true)

abstract class GenerateRegisteredBackendsTask : DefaultTask() {
    @get:Input
    abstract val factories: ListProperty<String>

    @get:Input
    abstract val allowUserConfigEdit: Property<Boolean>

    @get:Input
    abstract val enableCustomBackends: Property<Boolean>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        val file = out.resolve("emsoft/weather/RegisteredBackends.kt")
        file.parentFile.mkdirs()
        val entries = factories.get().joinToString("\n") { fqn ->
            "        $fqn.create(factory.create($fqn.ID, allowUserConfigEdit = $fqn.DESCRIPTOR.configSchema.allowUserEdit)),"
        }
        val allowEdit = allowUserConfigEdit.get()
        val customEnabled = enableCustomBackends.get()
        val loaderBody = if (customEnabled) {
            "emsoft.weather.core.plugin.quickjs.QuickJsCustomBackendLoader(baseHttpClient = okhttp3.OkHttpClient(), defaultDispatcher = defaultDispatcher)"
        } else {
            "CustomBackendLoader.Unsupported"
        }
        file.writeText(
            """
            |package emsoft.weather
            |
            |import emsoft.weather.core.backend.CustomBackendLoader
            |import emsoft.weather.core.backend.WeatherBackendPlugin
            |import emsoft.weather.core.data.backend.BackendEnvironmentFactory
            |import kotlinx.coroutines.CoroutineDispatcher
            |
            |/** Lista wtyczek backendu wkompilowanych w APK. Plik generowany — nie edytować. */
            |internal object RegisteredBackends {
            |    const val ALLOW_USER_CONFIG_EDIT: Boolean = $allowEdit
            |    const val ENABLE_CUSTOM_BACKENDS: Boolean = $customEnabled
            |
            |    fun createAll(factory: BackendEnvironmentFactory): List<WeatherBackendPlugin> = listOf(
            |$entries
            |    )
            |
            |    fun createCustomBackendLoader(defaultDispatcher: CoroutineDispatcher): CustomBackendLoader =
            |        $loaderBody
            |}
            |
            """.trimMargin(),
        )
    }
}

android {
    namespace = "emsoft.weather"

    defaultConfig {
        applicationId = "emsoft.weather"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    // Osobny lekki APK dla każdej architektury zamiast jednej uniwersalnej paczki ~42 MB
    // (silnik natywny MapLibre występuje wtedy w każdej paczce tylko raz).
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    lint {
        // Źródła testów aplikacji obejmują kod generowany przez Hilta (KSP); analiza lint potrafi
        // się na nim wywrócić przy równoległym budowaniu, a test dymny nic z niej nie zyskuje.
        ignoreTestSources = true
    }
}

androidComponents {
    onVariants { variant ->
        val taskName = "generate${variant.name.replaceFirstChar { it.uppercaseChar() }}RegisteredBackends"
        val taskProvider = tasks.register<GenerateRegisteredBackendsTask>(taskName) {
            description = "Generuje RegisteredBackends dla wariantu ${variant.name}."
            factories.set(registeredBackends.map { it.factoryFqn })
            allowUserConfigEdit.set(allowBackendConfigEditFlag)
            enableCustomBackends.set(enableCustomBackendsFlag)
        }
        variant.sources.kotlin?.addGeneratedSourceDirectory(
            taskProvider,
            GenerateRegisteredBackendsTask::outputDir,
        )
    }
}

dependencies {
    implementation(projects.core.domain)
    implementation(projects.core.backendApi)
    implementation(projects.core.data)
    implementation(projects.core.storage)
    implementation(projects.core.location)
    implementation(projects.core.designsystem)
    implementation(projects.core.ui)
    implementation(projects.core.map)
    implementation(projects.feature.airquality)
    implementation(projects.feature.daily)
    implementation(projects.feature.forecast)
    implementation(projects.feature.locations)
    implementation(projects.feature.map)
    implementation(projects.feature.metric)
    implementation(projects.feature.settings)
    implementation(projects.feature.sun)

    // Wbudowane wtyczki backendu (domyślnie wyłącznie :backend:openmeteo).
    registeredBackends.forEach { implementation(project(it.modulePath)) }

    // Silnik wtyczek QuickJS dołączany, gdy włączona jest obsługa zewnętrznych dostawców (.wplug).
    if (enableCustomBackendsFlag) {
        implementation(projects.core.pluginQuickjs)
        implementation(libs.okhttp)
    }

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(projects.core.dataFake)
    testImplementation(libs.hilt.android.testing)
    "kspTest"(libs.hilt.compiler)
}
