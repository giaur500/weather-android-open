import emsoft.weather.buildlogic.forbidProjectDependencies

// Silnik wtyczek dostawców pogody w JavaScript (QuickJS): walidator paczek .wplug/.zip,
// sandbox sieciowy OkHttp i adapter WeatherBackendPlugin.
plugins {
    id("weather.android.library")
    id("weather.kotlin.serialization")
}

android {
    namespace = "emsoft.weather.core.plugin.quickjs"
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(projects.core.domain)
    implementation(projects.core.backendApi)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.okhttp)
    implementation(libs.quickjs.kt)

    testImplementation(projects.core.testing)
    testImplementation(libs.okhttp.mockwebserver)
}

configurations.configureEach {
    // Testy jednostkowe działają na JVM Linuxa — podmieniamy wariant Android (AAR) na wariant JVM
    // zawierający natywną bibliotekę libquickjs dla hosta, dzięki czemu testy uruchamiają prawdziwy QuickJS.
    if (name.endsWith("UnitTestRuntimeClasspath")) {
        resolutionStrategy.dependencySubstitution {
            substitute(module("io.github.dokar3:quickjs-kt-android"))
                .using(module("io.github.dokar3:quickjs-kt-jvm:${libs.versions.quickjsKt.get()}"))
        }
    }
}

forbidProjectDependencies(
    forbidden = setOf(":core:data", ":core:storage", ":core:location", ":core:ui", ":core:map"),
    forbiddenPrefixes = setOf(":backend:"),
    reason = "Silnik wtyczek zależy wyłącznie od :core:domain i :core:backend-api.",
)
