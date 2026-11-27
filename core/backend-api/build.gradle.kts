import emsoft.weather.buildlogic.forbidProjectDependencies

// Kontrakt SPI dla wtyczek backendu pogodowego. Czysty Kotlin/JVM — bez Androida, Hilta i sieci.
plugins {
    id("weather.jvm.library")
}

dependencies {
    implementation(projects.core.domain)
}

forbidProjectDependencies(
    forbidden = setOf(":core:data", ":core:storage", ":core:location"),
    forbiddenPrefixes = setOf(":backend:"),
    reason = "Kontrakt SPI wtyczek zna wyłącznie :core:domain.",
)
