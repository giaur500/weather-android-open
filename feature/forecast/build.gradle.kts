// Ekran szczegółów prognozy jednej lokalizacji.
plugins {
    id("weather.android.feature")
}

android {
    namespace = "emsoft.weather.feature.forecast"
}

dependencies {
    implementation(projects.core.map)
}
