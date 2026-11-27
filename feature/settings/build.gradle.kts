// Ekran ustawień: jednostki i język danych pogodowych.
plugins {
    id("weather.android.feature")
}

android {
    namespace = "emsoft.weather.feature.settings"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}
