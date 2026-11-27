import emsoft.weather.buildlogic.forbidProjectDependencies

// Domena: modele, porty repozytoriów, przypadki użycia. Czysty Kotlin — bez Androida i bez sieci.
plugins {
    id("weather.jvm.library")
}

dependencies {
    // Tylko adnotacja @Inject (JSR-330); domena nie zależy od Hilta.
    implementation(libs.javax.inject)

    testImplementation(projects.core.dataFake)
}

forbidProjectDependencies(
    forbidden = setOf(":core:backend-api", ":core:data", ":core:storage", ":core:location"),
    forbiddenPrefixes = setOf(":backend:"),
    reason = "Domena nie może zależeć od żadnego backendu ani jego SPI.",
)
