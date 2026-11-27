plugins {
    `kotlin-dsl`
}

group = "emsoft.weather.buildlogic"

kotlin {
    jvmToolchain(17)
}

// Wtyczki stosowane przez skrypty konwencji muszą być na ścieżce klas build-logic.
dependencies {
    implementation(libs.android.gradlePlugin)
    implementation(libs.kotlin.gradlePlugin)
    implementation(libs.kotlin.compose.gradlePlugin)
    implementation(libs.kotlin.serialization.gradlePlugin)
    implementation(libs.ksp.gradlePlugin)
    implementation(libs.hilt.gradlePlugin)
    implementation(libs.room.gradlePlugin)
}
