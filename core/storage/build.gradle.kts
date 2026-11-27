import emsoft.weather.buildlogic.forbidProjectDependencies

// Trwałość na Androidzie: Room (cache odpowiedzi API) i DataStore (ustawienia, lokalizacje, konfiguracja backendów).
plugins {
    id("weather.android.library")
    id("weather.hilt")
    id("weather.android.room")
    id("weather.kotlin.serialization")
}

android {
    namespace = "emsoft.weather.core.storage"
}

dependencies {
    implementation(projects.core.domain)
    implementation(projects.core.backendApi)
    implementation(projects.core.data)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore)

    testImplementation(projects.core.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
}

forbidProjectDependencies(
    forbiddenPrefixes = setOf(":backend:"),
    reason = "Warstwa trwałości nie może znać konkretnych wtyczek backendu.",
)
