// Wbudowana wtyczka backendu Open-Meteo: prognoza, oś 15-minutowa, EAQI, astronomia NOAA, wyszukiwarka.
// Czysty Kotlin/JVM — bez Androida, bez Hilta i bez KSP.
import emsoft.weather.buildlogic.forbidProjectDependencies

plugins {
    id("weather.jvm.library")
    id("weather.kotlin.serialization")
}

dependencies {
    implementation(projects.core.domain)
    implementation(projects.core.backendApi)

    implementation(libs.okhttp)

    testImplementation(projects.core.testing)
    testImplementation(libs.okhttp.mockwebserver)
}

forbidProjectDependencies(
    forbidden = setOf(":core:data", ":core:storage", ":core:location", ":core:ui", ":core:map"),
    reason = "Wtyczka backendu zależy wyłącznie od :core:domain i :core:backend-api.",
)
