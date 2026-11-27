// Atrapy repozytoriów i dane przykładowe: testy modułów funkcji oraz wtyczka `:backend:demo`.
// Czysty Kotlin/JVM — bez Hilta i bez Androida.
plugins {
    id("weather.jvm.library")
}

dependencies {
    implementation(projects.core.domain)
}
