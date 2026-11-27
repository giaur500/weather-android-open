import com.android.build.api.dsl.LibraryExtension
import emsoft.weather.buildlogic.COMPILE_SDK
import emsoft.weather.buildlogic.MIN_SDK
import emsoft.weather.buildlogic.addUnitTestDependencies
import emsoft.weather.buildlogic.configureKotlinJvmToolchain

// Biblioteka Androida (AGP z wbudowanym Kotlinem — bez osobnej wtyczki kotlin-android).
plugins {
    id("com.android.library")
}

extensions.configure<LibraryExtension> {
    compileSdk = COMPILE_SDK

    defaultConfig {
        minSdk = MIN_SDK
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            // Robolectric potrzebuje zasobów i manifestu w testach jednostkowych.
            isIncludeAndroidResources = true
        }
    }
}

configureKotlinJvmToolchain()
addUnitTestDependencies()
