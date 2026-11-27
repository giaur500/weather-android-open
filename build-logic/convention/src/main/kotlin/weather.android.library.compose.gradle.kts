import com.android.build.api.dsl.LibraryExtension
import emsoft.weather.buildlogic.addComposeDependencies
import emsoft.weather.buildlogic.configureComposeCompiler

// Biblioteka Androida z Jetpack Compose.
plugins {
    id("weather.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

extensions.configure<LibraryExtension> {
    buildFeatures {
        compose = true
    }
}

configureComposeCompiler()
addComposeDependencies()
