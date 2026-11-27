// Motyw i podstawowe komponenty Compose współdzielone przez moduły funkcji.
plugins {
    id("weather.android.library.compose")
}

android {
    namespace = "emsoft.weather.core.designsystem"
}

dependencies {
    implementation(libs.androidx.core.ktx)
}
