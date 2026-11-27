import emsoft.weather.buildlogic.forbidProjectDependencies

// Warstwa prezentacji współdzielona przez ekrany: formatowanie wartości, modele UI, mapowanie
// domeny na modele UI oraz kompozycje używane na więcej niż jednym ekranie.
plugins {
    id("weather.android.library.compose")
    id("weather.hilt")
}

android {
    namespace = "emsoft.weather.core.ui"
}

dependencies {
    implementation(projects.core.domain)
    implementation(projects.core.designsystem)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(projects.core.dataFake)
    testImplementation(projects.core.testing)
}

forbidProjectDependencies(
    forbidden = setOf(":core:data", ":core:backend-api", ":core:storage", ":core:location"),
    forbiddenPrefixes = setOf(":backend:"),
    reason = "Warstwa prezentacji zna tylko :core:domain i :core:designsystem.",
)
