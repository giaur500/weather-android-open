// Lista lokalizacji (ekran startowy) i wyszukiwarka miejscowości.
plugins {
    id("weather.android.feature")
}

android {
    namespace = "emsoft.weather.feature.locations"
}

dependencies {
    // prośba o uprawnienie do lokalizacji
    implementation(libs.androidx.activity.compose)
    // zmiana kolejności zapisanych lokalizacji przeciąganiem kart w siatce leniwej
    implementation(libs.reorderable)
}
