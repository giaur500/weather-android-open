import emsoft.weather.buildlogic.forbidProjectDependencies

// Pozycja urządzenia dla „aktualnej lokalizacji" — platformowy LocationManager, bez Usług Google Play.
plugins {
    id("weather.android.library")
    id("weather.hilt")
}

android {
    namespace = "emsoft.weather.core.location"
}

dependencies {
    implementation(projects.core.data)

    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
}

forbidProjectDependencies(
    forbiddenPrefixes = setOf(":backend:"),
    reason = "Moduł lokalizacji urządzenia nie może zależeć od konkretnych wtyczek backendu.",
)
