import emsoft.weather.buildlogic.catalog
import emsoft.weather.buildlogic.forbidProjectDependencies
import emsoft.weather.buildlogic.lib

// Moduł funkcji (ekran + ViewModel). Zna wyłącznie domenę i warstwę prezentacji — nigdy backend.
plugins {
    id("weather.android.library.compose")
    id("weather.hilt")
    id("org.jetbrains.kotlin.plugin.serialization")
}

dependencies {
    add("implementation", project(":core:domain"))
    add("implementation", project(":core:designsystem"))
    add("implementation", project(":core:ui"))

    add("implementation", catalog.lib("kotlinx-coroutines-android"))
    add("implementation", catalog.lib("androidx-lifecycle-runtime-compose"))
    add("implementation", catalog.lib("androidx-lifecycle-viewmodel-compose"))
    add("implementation", catalog.lib("androidx-hilt-lifecycle-viewmodel-compose"))
    add("implementation", catalog.lib("androidx-navigation3-runtime"))

    add("testImplementation", project(":core:data-fake"))
    add("testImplementation", project(":core:testing"))
}

forbidProjectDependencies(
    forbidden = setOf(":core:data", ":core:backend-api", ":core:storage", ":core:location"),
    forbiddenPrefixes = setOf(":backend:"),
    reason = "Warstwa UI korzysta tylko z :core:domain, :core:designsystem i :core:ui; w testach z :core:data-fake.",
)
