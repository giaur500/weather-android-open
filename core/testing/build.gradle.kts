// Narzędzia testowe współdzielone między modułami (reguła dyspozytora, zegar testowy).
plugins {
    id("weather.jvm.library")
}

dependencies {
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
}
