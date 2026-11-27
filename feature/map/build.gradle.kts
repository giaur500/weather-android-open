// Ekran „Opady”: pełnoekranowa mapa wektorowa z animowaną osią czasu opadów i rozwijaną legendą.
plugins {
    id("weather.android.feature")
}

android {
    namespace = "emsoft.weather.feature.map"
}

dependencies {
    implementation(projects.core.map)
}
