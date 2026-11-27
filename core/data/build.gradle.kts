// Orkiestracja backendów pogodowych: rejestr aktywnej wtyczki i repozytoria delegujące do SPI.
// Moduł niezależny od konkretnego dostawcy — czysty Kotlin/JVM, bez Retrofit/OkHttp.
import emsoft.weather.buildlogic.forbidProjectDependencies

plugins {
    id("weather.jvm.library")
    id("weather.hilt")
}

dependencies {
    implementation(projects.core.domain)
    implementation(projects.core.backendApi)

    testImplementation(projects.core.testing)
}

forbidProjectDependencies(
    forbiddenPrefixes = setOf(":backend:"),
    reason = ":core:data orkiestruje wtyczki wyłącznie przez kontrakt :core:backend-api.",
)
